package com.zax.manifyanime.data

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** A title or name that every file system accepts. */
fun fileName(text: String): String = text.replace(Regex("[\\\\/:*?\"<>|#%\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim().take(80).trimEnd('.', ' ').ifEmpty { "Tanpa judul" }
/** Where an episode goes inside the phone's Download folder. */
fun keepFolder(title: String) = "ManifyAnime/${fileName(title)}"
fun keepPath(title: String, number: Int) = "${keepFolder(title)}/Episode $number ¤ Manify Anime.mp4"

/** One episode kept on the phone, and the number Android's download service knows it by. */
data class Kept(val watch: Watch, val quality: String, val job: Long, val at: Long) {
    fun toJson() = watch.copy(seconds = 0, party = "").toJson().put("quality", quality).put("job", job).put("at", at)
    companion object { fun of(o: JSONObject) = Kept(Watch.of(o), o.str("quality"), o.optLong("job"), o.optLong("at")) }
}

/** How far a download has come. [fault] is Android's reason or an HTTP code when it failed. */
data class Fetch(val done: Long = 0, val total: Long = 0, val state: State = State.Running, val fault: Int = 0) {
    enum class State { Running, Waiting, Ready, Failed }
    val share get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
}

/** Episodes saved to the phone. Android's own download service does the work, so it carries on when the app is closed. */
class Shelf(private val app: Context) {
    private val prefs = app.getSharedPreferences("manify-downloads", Context.MODE_PRIVATE)
    private val service = app.getSystemService(DownloadManager::class.java)
    val items = MutableStateFlow(read())
    /** By episode. Empty until looked at for the first time. */
    val states = MutableStateFlow<Map<Int, Fetch>>(emptyMap())

    private fun read(): List<Kept> = runCatching {
        val a = JSONArray(prefs.getString("items", "[]")); (0 until a.length()).map { Kept.of(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())
    private fun write(list: List<Kept>) {
        items.value = list
        prefs.edit().putString("items", JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()).apply()
    }
    fun has(episode: Int) = items.value.any { it.watch.episode == episode }

    /** Throws when Android refuses, for example without permission to write on an old version. */
    fun add(w: Watch, s: Stream) {
        remove(w.episode)
        val request = DownloadManager.Request(Uri.parse(s.url)).setMimeType("video/mp4")
            .setTitle("${w.title}, episode ${w.number}").setDescription("Manify Anime, ${s.quality}")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, keepPath(w.title, w.number))
        s.manners.forEach { (k, v) -> request.addRequestHeader(k, v) }
        // The phone's own name, for the same reason as in the player.
        System.getProperty("http.agent")?.let { request.addRequestHeader("User-Agent", it) }
        write(listOf(Kept(w, s.quality, service.enqueue(request), System.currentTimeMillis())) + items.value)
        states.value += w.episode to Fetch(total = s.size * 1_000_000L)
    }
    /** Stops or deletes it, file included. */
    fun remove(episode: Int) {
        val gone = items.value.filter { it.watch.episode == episode }
        if (gone.isEmpty()) return
        runCatching { service.remove(*gone.map { it.job }.toLongArray()) }
        write(items.value - gone.toSet()); states.value -= episode
    }

    /** Asks how far everything is, and forgets what was deleted outside the app. */
    suspend fun look() = withContext(Dispatchers.IO) {
        val list = items.value
        if (list.isEmpty()) return@withContext
        val found = HashMap<Long, Fetch>()
        runCatching {
            service.query(DownloadManager.Query().setFilterById(*list.map { it.job }.toLongArray()))?.use { c ->
                fun long(name: String) = c.getLong(c.getColumnIndexOrThrow(name))
                while (c.moveToNext()) {
                    val state = when (long(DownloadManager.COLUMN_STATUS).toInt()) {
                        DownloadManager.STATUS_SUCCESSFUL -> Fetch.State.Ready
                        DownloadManager.STATUS_FAILED -> Fetch.State.Failed
                        DownloadManager.STATUS_RUNNING -> Fetch.State.Running
                        else -> Fetch.State.Waiting
                    }
                    found[long(DownloadManager.COLUMN_ID)] = Fetch(long(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR), long(DownloadManager.COLUMN_TOTAL_SIZE_BYTES), state, if (state == Fetch.State.Failed) long(DownloadManager.COLUMN_REASON).toInt() else 0)
                }
            }
        }.onFailure { return@withContext }
        val known = states.value
        val gone = list.filter { k -> val f = found[k.job]; f == null || f.state == Fetch.State.Ready && known[k.watch.episode]?.state != Fetch.State.Ready && !opens(k.job) }.toSet()
        withContext(Dispatchers.Main.immediate) {
            val rest = items.value - gone
            if (gone.isNotEmpty()) write(rest)
            states.value = rest.mapNotNull { k -> found[k.job]?.let { k.watch.episode to it } }.toMap()
        }
    }
    private fun opens(job: Long) = runCatching { app.contentResolver.openFileDescriptor(service.getUriForDownloadedFile(job)!!, "r")!!.close() }.isSuccess

    /** The saved file as something to play, or null when it is not complete. */
    suspend fun file(episode: Int): Stream? = withContext(Dispatchers.IO) {
        val k = items.value.firstOrNull { it.watch.episode == episode } ?: return@withContext null
        val uri = runCatching { service.getUriForDownloadedFile(k.job) }.getOrNull() ?: return@withContext null
        if (opens(k.job)) Stream(uri.toString(), k.quality, "mp4", emptyMap()) else null
    }
}

/** Whether a source really hands out its file. Links expire and hosts refuse, and the download service would only say so later. */
suspend fun Stream.answers(): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 8000; c.readTimeout = 8000; c.setRequestProperty("Range", "bytes=0-1")
            manners.forEach { (k, v) -> c.setRequestProperty(k, v) }
            c.responseCode in 200..206 && !c.contentType.orEmpty().startsWith("text/")
        } finally { c.disconnect() }
    }.getOrDefault(false)
}
