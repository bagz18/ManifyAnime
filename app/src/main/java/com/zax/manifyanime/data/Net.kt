package com.zax.manifyanime.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.zax.manifyanime.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.spec.MGF1ParameterSpec
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
import javax.crypto.spec.SecretKeySpec

/** An error whose message was written for the person using the app. */
class Told(message: String) : IOException(message)
/** How the app introduces itself to its own server. */
const val AGENT = "ManifyAnime/${BuildConfig.VERSION_NAME} Android"
const val OFFLINE = "Tidak tersambung ke internet."
fun Throwable.told() = if (this is Told) message.orEmpty() else OFFLINE

private const val SAFE = Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
private fun sha(text: String) = Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(text.toByteArray()), SAFE)

/** Login token, sealed with a key that stays in the Android Keystore. */
class Session(private val app: Context) {
    private val prefs = app.getSharedPreferences("manify-session", Context.MODE_PRIVATE)
    val guest: String = prefs.getString("guest", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("guest", it).apply() }
    @Volatile var token = ""; private set
    val signed = MutableStateFlow(false)
    val account get() = if (token.isEmpty()) "guest" else sha(token)

    init {
        if (prefs.contains("session")) runCatching {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(prefs.getString("iv", ""), Base64.DEFAULT)))
            token = String(c.doFinal(Base64.decode(prefs.getString("session", ""), Base64.DEFAULT)))
        }.onFailure { forget() }
        signed.value = token.isNotEmpty()
    }
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey("manify-login", null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance("AES", "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder("manify-login", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build()
            )
        }.generateKey()
    }
    fun remember(value: String) {
        if (value.isEmpty()) throw IOException()
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        prefs.edit().putString("iv", Base64.encodeToString(c.iv, Base64.NO_WRAP))
            .putString("session", Base64.encodeToString(c.doFinal(value.toByteArray()), Base64.NO_WRAP)).apply()
        token = value; signed.value = true
    }
    fun forget() {
        token = ""; signed.value = false
        prefs.edit().remove("session").remove("iv").remove("verifier").remove("state").apply()
    }

    /** Opens the browser. The random verifier never leaves this device until the one-time code is exchanged. */
    fun login(from: Context): Boolean {
        val verifier = Base64.encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) }, SAFE)
        val state = "ma1_" + sha(verifier)
        prefs.edit().putString("verifier", verifier).putString("state", state).putLong("since", System.currentTimeMillis()).apply()
        return runCatching {
            from.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://zax.biz.id/keiplay-login/oauth?app_state=$state")))
        }.isSuccess
    }
    /** Returns the exchange payload for a genuine callback, null for unrelated links. */
    fun callback(uri: Uri?): JSONObject? {
        if (uri == null || uri.scheme != "com.zax.manifyanime" || uri.host != "auth-callback") return null
        val state = uri.getQueryParameter("state"); val code = uri.getQueryParameter("code")
        val fresh = System.currentTimeMillis() - prefs.getLong("since", 0) < 600_000
        if (state == null || code == null || state != prefs.getString("state", null) || !fresh) throw Told("Sesi login tidak cocok. Coba lagi.")
        val verifier = prefs.getString("verifier", "").orEmpty()
        prefs.edit().remove("state").remove("verifier").apply()
        return json("code" to code, "state" to state, "verifier" to verifier)
    }
}

interface Transport {
    suspend fun call(route: String, body: JSONObject? = null, method: String = if (body == null) "GET" else "POST"): JSONObject
    suspend fun streams(anime: Int, episode: Int): List<Stream>
    /** Sends a picture: as the whole body, or as the [field] of a form. */
    suspend fun upload(route: String, picture: ByteArray, type: String, field: String = ""): JSONObject
}

/** What the server calls it when a sticker does not work out. */
private fun sticker(code: String) = when (code) {
    "TOO_LARGE" -> "Gambarnya terlalu besar. Paling besar 8 MB."
    "CONVERSION_TOO_LARGE" -> "Gambar bergeraknya terlalu panjang untuk stiker."
    "BAD_FORMAT", "UNSUPPORTED" -> "Jenis gambar ini tidak didukung. Pakai JPG, PNG, WebP, atau GIF."
    "CONVERSION_FAILED" -> "Gambar ini tidak bisa dijadikan stiker. Coba gambar lain."
    else -> ""
}

class Http(private val session: Session) : Transport {
    private val type = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(16, TimeUnit.SECONDS)
        .followRedirects(false).build()
    private val slow = client.newBuilder().readTimeout(50, TimeUnit.SECONDS).build()
    private val pair by lazy { KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair() }

    override suspend fun call(route: String, body: JSONObject?, method: String): JSONObject = withContext(Dispatchers.IO) {
        require(!route.startsWith("/") && ".." !in route.substringBefore('?'))
        val bearer = session.token
        answer(route, bearer, method, body?.toString()?.toRequestBody(type), if (route.endsWith("/streams")) slow else client)
    }
    override suspend fun upload(route: String, picture: ByteArray, type: String, field: String): JSONObject = withContext(Dispatchers.IO) {
        val file = picture.toRequestBody(type.toMediaType())
        answer(route, session.token, "POST", if (field.isEmpty()) file else MultipartBody.Builder().setType(MultipartBody.FORM).addFormDataPart(field, "gambar", file).build(), slow)
    }

    private fun answer(route: String, bearer: String, method: String, body: RequestBody?, by: OkHttpClient): JSONObject {
        val request = Request.Builder().url(BASE + route).method(method, body)
            .header("Accept", "application/json").header("User-Agent", AGENT)
            .header("X-Guest-Device-Hash", session.guest).header("X-Device-Id", session.guest)
            .apply { if (bearer.isNotEmpty()) header("Authorization", "Bearer $bearer") }.build()
        return by.newCall(request).execute().use { reply ->
            if (reply.code == 401 && bearer.isNotEmpty()) {
                if (bearer == session.token) session.forget()
                throw Told("Sesi berakhir. Masuk kembali.")
            }
            val source = reply.body.source()
            if (source.request(8_000_001)) throw IOException("Response too large")
            val json = runCatching { JSONObject(source.readUtf8()) }.getOrNull()
            if (reply.code >= 500 || json == null) throw Told("Layanan sedang sibuk.")
            if (!reply.isSuccessful || !json.optBoolean("success", true))
                throw Told(json.str("message").ifEmpty { json.str("detail") }.ifEmpty { sticker(json.str("error")) }.ifEmpty { "Permintaan gagal (${reply.code})." })
            json
        }
    }

    override suspend fun streams(anime: Int, episode: Int): List<Stream> = withContext(Dispatchers.IO) {
        if (!session.signed.value) {
            val quota = call("guest/keys/consume", json("anime_id" to anime, "episode_id" to episode)).getJSONObject("data")
            if (!quota.getBoolean("allowed")) throw Told("Kunci tamu habis. Coba lagi dalam ${span(quota.optInt("cooldown_seconds"))}.")
        }
        val box = call("android/episode/$episode/streams", json("recipient" to Base64.encodeToString(pair.public.encoded, Base64.NO_WRAP))).getJSONObject("data")
        Stream.list(unseal(box, pair.private, episode))
    }
}

/** Opens an answer that was sealed for this device alone and for this one episode. */
fun unseal(box: JSONObject, key: PrivateKey, episode: Int): JSONObject {
    fun bytes(k: String) = Base64.decode(box.getString(k), Base64.DEFAULT)
    val rsa = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding")
    rsa.init(Cipher.DECRYPT_MODE, key, OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT))
    val aes = Cipher.getInstance("AES/GCM/NoPadding")
    aes.init(Cipher.DECRYPT_MODE, SecretKeySpec(rsa.doFinal(bytes("wrapped")), "AES"), GCMParameterSpec(128, bytes("iv")))
    aes.updateAAD("manify:episode:$episode".toByteArray())
    return JSONObject(String(aes.doFinal(bytes("body"))))
}
