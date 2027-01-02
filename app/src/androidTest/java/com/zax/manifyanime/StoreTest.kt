package com.zax.manifyanime

import android.content.Context
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.zax.manifyanime.data.Session
import com.zax.manifyanime.data.Store
import com.zax.manifyanime.data.Stream
import com.zax.manifyanime.data.Watch
import com.zax.manifyanime.data.json
import com.zax.manifyanime.data.unseal
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyPairGenerator
import java.security.spec.MGF1ParameterSpec
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
import javax.crypto.spec.SecretKeySpec

/** An update from 0.2.0 must not lose anything. The strings below are what that version writes. */
@RunWith(AndroidJUnit4::class)
class StoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefs = context.getSharedPreferences("manify-native", Context.MODE_PRIVATE)
    @Before @After fun clean() { prefs.edit().clear().commit(); context.getSharedPreferences("manify-session", Context.MODE_PRIVATE).edit().clear().commit() }

    @Test fun remembersWhatIsFollowedAndWhatIsKept() {
        val store = Store(context); store.open("guest"); val now = System.currentTimeMillis()
        store.record(Watch(5, "Lama", "", "", 51, 1, 60, 1400, now - 90 * 86_400_000L)); store.record(Watch(6, "Baru", "", "", 61, 1, 60, 1400, now))
        store.toggleSaved(com.zax.manifyanime.data.Anime(7, "Disimpan", ""))
        assertEquals("watched lately and saved, but not what was left long ago", listOf(6, 7), store.follows())
        store.mark(mapOf(6 to 3, 7 to 12, 99 to 1)); assertEquals("marks of what nobody follows go", mapOf(6 to 3, 7 to 12), Store(context).apply { open("guest") }.marks())
        val a = "a".repeat(64); val b = "b".repeat(64); store.keepSticker(a); store.keepSticker(b); store.keepSticker(a); assertEquals(listOf(a, b), Store(context).stickers.value); store.dropSticker(a); assertEquals(listOf(b), Store(context).stickers.value)
        assertTrue("news is on until switched off", Store(context).news.value); store.setNews(false); assertFalse(Store(context).news.value); store.pass(9); assertEquals(9, Store(context).passed.value)
    }

    @Test fun keepsTheLibraryFromTheOldVersion() {
        prefs.edit()
            .putString("bookmarks", """{"824":{"id":824,"title":"One Piece","poster_url":"/storage/posters/a.webp","saved":20},"1971":{"id":1971,"title":"Sousou no Frieren","poster_url":"https://a.test/b.webp","saved":30}}""")
            .putString("watched", """{"29832":true,"29833":true}""").putBoolean("night", true).putString("quality", "720p").putBoolean("migrated", true)
            .putString("history-guest", """{"data":[{"anime_id":824,"anime_title":"One Piece","anime_slug":"one-piece","poster_url":"https://a.test/a.webp","episode_id":29834,"episode_number":3,"progress_seconds":611,"duration_seconds":1440,"updated_at":1798649011000}]}""")
            .putString("anime-824", """{"success":true,"data":{"id":824,"title":"One Piece"}}""").putString("home", "{}").commit()
        val store = Store(context); store.open("guest")
        assertEquals(listOf(1971, 824), store.saved.value.map { it.id })
        assertTrue(store.saved.value[1].poster.endsWith("/keiplay/v1/storage/posters/a.webp"))
        assertEquals(setOf(29832, 29833), store.watched.value)
        assertEquals("dark", store.theme.value); assertTrue(store.migrated)
        assertEquals("everyone begins at the usual quality once", "", store.quality)
        store.quality = "1080p"; assertEquals("a choice after that is kept", "1080p", Store(context).quality)
        val w = store.history.value.single()
        assertEquals(29834, w.episode); assertEquals(611, w.seconds); assertEquals(1440, w.length); assertEquals("One Piece", w.title)
        assertEquals("One Piece", store.cached("anime/824")!!.getJSONObject("data").getString("title"))
        assertFalse("large responses leave the preferences", prefs.contains("anime-824") || prefs.contains("home"))
    }

    @Test fun removedHistoryStaysRemovedUntilWatchedAgain() {
        val store = Store(context); store.open("guest")
        val w = Watch(1, "A", "", "", 10, 1, 60, 1440, System.currentTimeMillis() - 5000)
        store.record(w); store.forget(w)
        assertTrue(store.history.value.isEmpty())
        store.keep(listOf(w)) // the account copy comes back on the next sync
        assertTrue(store.history.value.isEmpty())
        store.record(w.copy(seconds = 90, updated = System.currentTimeMillis() + 5000))
        assertEquals(90, store.history.value.single().seconds)
    }

    @Test fun unsentProgressWaitsPerAccount() {
        val store = Store(context)
        fun body(seconds: Int) = json("anime_id" to 1, "episode_id" to 10, "progress_seconds" to seconds, "duration_seconds" to 1440)
        store.queue("a", body(60)); store.queue("a", body(90)); store.queue("b", body(5))
        assertEquals(listOf(90), store.queued("a").map { it.getInt("progress_seconds") })
        store.sent("a", body(60)) // an older upload finishing late must not drop the newer position
        assertEquals(1, store.queued("a").size)
        store.sent("a", body(90))
        assertTrue(store.queued("a").isEmpty()); assertEquals(1, store.queued("b").size)
    }

    @Test fun loginSurvivesARestartAndIsNotStoredInTheClear() {
        val first = Session(context); val guest = first.guest
        first.remember("token-rahasia")
        val raw = context.getSharedPreferences("manify-session", Context.MODE_PRIVATE).all.values.joinToString()
        assertFalse(raw.contains("token-rahasia"))
        val again = Session(context)
        assertTrue(again.signed.value); assertEquals("token-rahasia", again.token); assertEquals(guest, again.guest); assertEquals(first.account, again.account)
        again.forget(); assertFalse(Session(context).signed.value)
    }

    /** Seals an answer the way the server does, then opens it the way the app does. */
    @Test fun sealedStreamsOpenOnlyForTheirEpisode() {
        val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val key = ByteArray(32) { it.toByte() }; val iv = ByteArray(12) { 7 }
        val aes = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv)); updateAAD("manify:episode:9".toByteArray()) }
        val rsa = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding").apply { init(Cipher.ENCRYPT_MODE, pair.public, OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT)) }
        fun b(x: ByteArray) = Base64.encodeToString(x, Base64.NO_WRAP)
        val box = json("wrapped" to b(rsa.doFinal(key)), "iv" to b(iv), "body" to b(aes.doFinal("""{"streams":[{"direct_url":"https://a.test/v.mp4","resolution":"720p","size_mb":"85.4"}]}""".toByteArray())))
        val stream = Stream.list(unseal(box, pair.private, 9)).single()
        assertEquals("720p", stream.quality); assertEquals(85, stream.size)
        assertThrows(Exception::class.java) { unseal(box, pair.private, 10) }
    }

    @Test fun webVersionDataIsMergedOnce() {
        val store = Store(context); store.open("guest")
        store.import(JSONObject("""{"5":{"id":5,"title":"Lama","poster_url":"","saved":1}}"""), JSONObject("""{"50":true,"51":false}"""), true)
        assertEquals(listOf(5), store.saved.value.map { it.id }); assertEquals(setOf(50), store.watched.value); assertEquals("dark", store.theme.value); assertTrue(store.migrated)
    }
}
