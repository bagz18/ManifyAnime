package com.zax.manifyanime.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import java.io.File

data class Saved(val id: Int, val title: String, val poster: String, val at: Long)

/** Local library. Preference names and formats stay compatible with 0.2.0, so an update keeps everything. */
class Store(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("manify-native", Context.MODE_PRIVATE)
    private val folder = File(context.filesDir, "responses").apply { mkdirs() }
    private var owner = "guest"

    val saved = MutableStateFlow(readSaved())
    val watched = MutableStateFlow(readWatched())
    val history = MutableStateFlow<List<Watch>>(emptyList())
    val next = MutableStateFlow(readNext())
    val theme = MutableStateFlow(
        prefs.getString("theme", null) ?: if (prefs.contains("night")) (if (prefs.getBoolean("night", false)) "dark" else "light") else "system"
    )
    val autoplay = MutableStateFlow(prefs.getBoolean("autoplay", true))
    /** Whether to say so when a followed anime gets a new episode. */
    val news = MutableStateFlow(prefs.getBoolean("news", true))
    /** Set once the phone's own question about notifications has been explained, so nobody is asked twice. */
    var toldOfNews: Boolean
        get() = prefs.getBoolean("news-told", false)
        set(v) = prefs.edit().putBoolean("news-told", v).apply()
    /** The newer version someone has said "later" to. The one after that is offered again. */
    val passed = MutableStateFlow(prefs.getInt("passed", 0))
    /** Stickers kept to send again, the last used first. */
    val stickers = MutableStateFlow(prefs.getString("stickers", "").orEmpty().split(',').filter { it.length == 64 })
    /** "small", "large", or nothing for what suits the screen. */
    val size = MutableStateFlow(prefs.getString("size", "").orEmpty())
    /** Whether the banners and pictures of Plus members may move. */
    val motion = MutableStateFlow(prefs.getBoolean("motion", true))
    /** The quality chosen last, for example "720p". Nothing until someone chooses. */
    val start = MutableStateFlow(firstQuality())
    var quality: String
        get() = start.value
        set(v) { start.value = v; prefs.edit().putString("quality", v).apply() }
    var migrated: Boolean
        get() = prefs.getBoolean("migrated", false)
        set(v) = prefs.edit().putBoolean("migrated", v).apply()

    init {
        // 0.2.0 kept whole responses in preferences, which slowed every start.
        val old = prefs.all.keys.filter { it.startsWith("anime-") || it == "home" || it == "schedule" }
        if (old.isNotEmpty()) {
            val edit = prefs.edit()
            old.forEach { key ->
                if (key.startsWith("anime-")) prefs.getString(key, null)?.let { cache("anime/" + key.drop(6), it) }
                edit.remove(key)
            }
            edit.apply()
        }
    }

    /** Older versions went by the size of the screen. With 0.4.0 everyone begins at the usual quality once, and every choice after that is kept. */
    private fun firstQuality(): String {
        if (!prefs.getBoolean("usual", false)) prefs.edit().remove("quality").putBoolean("usual", true).apply()
        return prefs.getString("quality", "").orEmpty()
    }
    private fun read(key: String) = runCatching { JSONObject(prefs.getString(key, "{}")!!) }.getOrDefault(JSONObject())
    private fun write(key: String, value: JSONObject) = prefs.edit().putString(key, value.toString()).apply()

    private fun savedFrom(o: JSONObject): List<Saved> = o.keys().asSequence().mapNotNull { k ->
        val v = o.optJSONObject(k) ?: return@mapNotNull null
        Saved(v.optInt("id", k.toIntOrNull() ?: 0), v.str("title"), imageUrl(v.str("poster_url")), v.optLong("saved")).takeIf { it.id > 0 }
    }.sortedByDescending { it.at }.toList()
    private fun marksFrom(o: JSONObject): Set<Int> = o.keys().asSequence().filter { o.optBoolean(it) }.mapNotNull { it.toIntOrNull() }.toSet()
    private fun readSaved() = savedFrom(read("bookmarks"))
    private fun readWatched() = marksFrom(read("watched"))
    private fun readNext(): Map<Int, Watch> = read("upnext").let { o ->
        o.keys().asSequence().mapNotNull { k -> o.optJSONObject(k)?.let { Watch.of(it) } }.filter { it.anime > 0 && it.episode > 0 }.associateBy { it.anime }
    }

    fun toggleSaved(anime: Anime): Boolean {
        val had = saved.value.any { it.id == anime.id }
        saved.value = if (had) saved.value.filter { it.id != anime.id } else listOf(Saved(anime.id, anime.title, anime.poster, System.currentTimeMillis())) + saved.value
        writeSaved()
        return !had
    }
    private fun writeSaved() = write("bookmarks", JSONObject().also { o ->
        saved.value.forEach { o.put(it.id.toString(), json("id" to it.id, "title" to it.title, "poster_url" to it.poster, "saved" to it.at)) }
    })

    fun mark(episodes: Collection<Int>, done: Boolean) {
        watched.value = if (done) watched.value + episodes else watched.value - episodes.toSet()
        write("watched", JSONObject().also { o -> watched.value.forEach { o.put(it.toString(), true) } })
    }
    /** Remembers which episode follows the one just finished, so the home screen can offer it. */
    fun suggest(anime: Int, episode: Watch?) {
        if (next.value[anime]?.episode == episode?.episode) return
        next.value = if (episode == null) next.value - anime else next.value + (anime to episode.copy(seconds = 0, length = 0))
        write("upnext", JSONObject().also { o -> next.value.forEach { (id, w) -> o.put(id.toString(), w.toJson()) } })
    }

    fun open(account: String) {
        owner = account
        history.value = visible(read("history-$owner").rows().map { Watch.of(it) }.filter { it.episode > 0 })
    }
    fun record(item: Watch) = keep(merge(listOf(item), history.value))
    /** The account copy cannot be deleted from here, so the entry is hidden until that episode is played again. */
    fun forget(item: Watch) {
        write("hidden", read("hidden").put(item.episode.toString(), System.currentTimeMillis()))
        keep(history.value)
    }
    private fun visible(items: List<Watch>): List<Watch> {
        val hidden = read("hidden")
        return if (hidden.length() == 0) items else items.filter { it.updated > hidden.optLong(it.episode.toString(), -1) }
    }
    fun keep(items: List<Watch>) {
        history.value = visible(items)
        write("history-$owner", history.value.toJson())
    }

    fun setTheme(value: String) { theme.value = value; prefs.edit().putString("theme", value).apply() }
    fun setSize(value: String) { size.value = value; prefs.edit().putString("size", value).apply() }
    fun setNews(value: Boolean) { news.value = value; prefs.edit().putBoolean("news", value).apply() }
    fun pass(version: Int) { passed.value = version; prefs.edit().putInt("passed", version).apply() }
    fun keepSticker(id: String) = putStickers((listOf(id) + stickers.value.filter { it != id }).take(80))
    fun dropSticker(id: String) = putStickers(stickers.value - id)
    private fun putStickers(all: List<String>) { stickers.value = all; prefs.edit().putString("stickers", all.joinToString(",")).apply() }

    /** What someone follows: everything saved, and whatever they watched in the last two months. */
    fun follows(now: Long = System.currentTimeMillis()): List<Int> =
        (history.value.filter { now - it.updated < 60 * 86_400_000L }.sortedByDescending { it.updated }.map { it.anime } + saved.value.map { it.id }).distinct().take(150)
    /** The last episode known of each followed anime. */
    fun marks(): Map<Int, Int> = read("marks").let { o -> o.keys().asSequence().mapNotNull { k -> k.toIntOrNull()?.let { it to o.optInt(k) } }.toMap() }
    fun mark(all: Map<Int, Int>) { val still = follows().toSet(); write("marks", JSONObject().also { o -> all.forEach { (k, v) -> if (k in still) o.put(k.toString(), v) } }) }
    fun setMotion(value: Boolean) { motion.value = value; prefs.edit().putBoolean("motion", value).apply() }
    fun setAutoplay(value: Boolean) { autoplay.value = value; prefs.edit().putBoolean("autoplay", value).apply() }

    /** Merges data written by the 0.1 web version. Anything already on this device wins. */
    fun import(bookmarks: JSONObject?, marks: JSONObject?, night: Boolean?) {
        if (bookmarks != null) {
            val known = saved.value.map { it.id }.toSet()
            saved.value = (saved.value + savedFrom(bookmarks).filter { it.id !in known }).sortedByDescending { it.at }
            writeSaved()
        }
        if (marks != null) mark(marksFrom(marks), true)
        if (night != null && !prefs.contains("theme") && !prefs.contains("night")) setTheme(if (night) "dark" else "light")
        migrated = true
    }

    // Progress that has not reached the account yet, keyed by account and episode.
    fun queue(account: String, body: JSONObject) = write("pending", read("pending").put(account + ":" + body.optInt("episode_id"), body))
    fun queued(account: String): List<JSONObject> = read("pending").let { o ->
        o.keys().asSequence().filter { it.startsWith("$account:") }.mapNotNull { o.optJSONObject(it) }.toList()
    }
    fun sent(account: String, body: JSONObject) {
        val all = read("pending"); val key = account + ":" + body.optInt("episode_id")
        // Stays queued if a newer position was written while this one was in flight.
        if (all.optJSONObject(key)?.optInt("progress_seconds") == body.optInt("progress_seconds")) { all.remove(key); write("pending", all) }
    }

    private fun file(route: String) = File(folder, route.replace(Regex("[^A-Za-z0-9-]"), "_") + ".json")
    fun cache(route: String, body: String) {
        runCatching {
            val target = file(route); val part = File(folder, target.name + ".part")
            part.writeText(body); part.renameTo(target)
            val files = folder.listFiles().orEmpty()
            if (files.size > 90) {
                // Saved anime must stay readable offline, however long ago they were opened.
                val safe = saved.value.map { file("anime/${it.id}").name }.toSet() + listOf("home", "schedule", "genres").map { file(it).name }
                files.filter { it.name !in safe }.sortedBy { it.lastModified() }.take(files.size - 70).forEach { it.delete() }
            }
        }
    }
    fun cached(route: String): JSONObject? = runCatching { JSONObject(file(route).readText()) }.getOrNull()
}
