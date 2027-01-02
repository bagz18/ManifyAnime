package com.zax.manifyanime.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

const val HOST = "https://api-anime.zax.biz.id"
const val BASE = "$HOST/keiplay/v1/"

fun JSONObject.str(key: String): String = if (isNull(key)) "" else optString(key).trim()
fun JSONObject.rows(key: String = "data"): List<JSONObject> {
    val array = optJSONArray(key) ?: return emptyList()
    return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
}
fun JSONObject.words(key: String, least: Int = 2): List<String> {
    val array = optJSONArray(key) ?: return emptyList()
    return (0 until array.length()).map { array.optString(it).trim() }.filter { it.length >= least }
}
/** The server is not consistent about flags: true, 1 and "1" all mean yes. */
fun JSONObject.flag(key: String): Boolean = when (val v = opt(key)) {
    is Boolean -> v
    is Number -> v.toInt() != 0
    is String -> v == "1" || v.equals("true", true)
    else -> false
}
fun json(vararg fields: Pair<String, Any?>): JSONObject = JSONObject().apply { fields.forEach { (k, v) -> put(k, v) } }

private val googlePicture = Regex("^(https://lh\\d+\\.googleusercontent\\.com/.+)=[swh]\\d+[\\w-]*$")
/**
 * Google sends a profile picture in any size, moving or still, depending on how its address ends.
 * [kind] is "rwa" for a moving WebP, "rg" for a GIF and "k" for a still. Other addresses stay as they are.
 */
fun avatarUrl(raw: String, kind: String, side: Int = 160): String {
    val url = imageUrl(raw)
    return googlePicture.find(url)?.let { "${it.groupValues[1]}=s$side-c-$kind" } ?: url
}

/** Server paths arrive absolute, rooted at the host, or rooted at the API storage folder. */
fun imageUrl(raw: String): String = when {
    raw.startsWith("https://") -> raw
    raw.startsWith("/storage/") -> BASE + raw.drop(1)
    raw.startsWith("/") && !raw.startsWith("//") -> HOST + raw
    else -> ""
}

/** Scores come as "8.67", "8.23 / 10.00" or an empty string. */
fun score(raw: String): Double? = raw.substringBefore('/').trim().toDoubleOrNull()?.takeIf { it > 0 }

/** Accepts epoch seconds, epoch millis, ISO-8601, or the server's "yyyy-MM-dd HH:mm:ss", which is UTC. Unknown becomes 0. */
fun time(raw: Any?): Long {
    val text = raw?.toString()?.trim().orEmpty()
    text.toDoubleOrNull()?.toLong()?.let { return if (it in 1..99_999_999_999L) it * 1000 else it.coerceAtLeast(0) }
    runCatching { Instant.parse(text).toEpochMilli() }.getOrNull()?.let { return it }
    return runCatching {
        LocalDateTime.parse(text.replace('T', ' ').take(19), DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
            .toInstant(ZoneOffset.UTC).toEpochMilli()
    }.getOrDefault(0)
}

fun clock(seconds: Int): String {
    val s = seconds.coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(Locale.ROOT, s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(Locale.ROOT, s / 60, s % 60)
}

/** The last stretch is credits, so an episode counts as finished a little before its end. */
fun finished(position: Int, length: Int) = length > 0 && position >= length * .92
fun unfinished(position: Int, length: Int) = position > 0 && !finished(position, length)

data class Anime(
    val id: Int, val title: String, val poster: String, val type: String = "", val status: String = "",
    val score: Double? = null, val episodes: Int = 0, val genres: List<String> = emptyList(),
    val synopsis: String = "", val releaseTime: String = "", val nextEpisode: Int = 0,
    val airsAt: Long = 0, val latest: Int = 0,
) {
    val airing get() = status.contains("Sedang", true)
    companion object {
        fun of(o: JSONObject) = Anime(
            id = o.optInt("anime_id", o.optInt("id")),
            title = o.str("anime_title").ifEmpty { o.str("title") }.ifEmpty { "Tanpa judul" },
            poster = imageUrl(o.str("poster_url")), type = o.str("type"), status = o.str("status"),
            score = score(o.str("score")), episodes = o.optInt("episode_count"), genres = o.words("genres"),
            synopsis = o.str("synopsis"), releaseTime = o.str("release_time"), nextEpisode = o.optInt("next_episode"),
            airsAt = time(o.opt("next_airing_at")), latest = o.optInt("episode_number"),
        )
    }
}

/** Announced for this week but not in the catalogue yet. It has no page, so it goes by a number below zero. */
fun announced(root: JSONObject?, day: String): List<Anime> = root?.optJSONObject("upcoming")?.rows(day).orEmpty()
    .filter { it.optInt("anilist_id") > 0 }.map { Anime.of(it).copy(id = -it.optInt("anilist_id")) }

data class Episode(val id: Int, val number: Int, val date: String = "")

data class Detail(
    val anime: Anime, val slug: String, val alt: String, val studio: String, val season: String,
    val duration: String, val rating: String, val episodes: List<Episode>, val similar: List<Anime>,
) {
    fun watch(e: Episode) = Watch(anime.id, anime.title, anime.poster, slug, e.id, e.number)
    /** The neighbour in episode order, or null at either end. */
    fun beside(episode: Int, step: Int): Watch? {
        val at = episodes.indexOfFirst { it.id == episode }
        return if (at < 0) null else episodes.getOrNull(at + step)?.let(::watch)
    }
    companion object {
        fun of(root: JSONObject): Detail? {
            val o = root.optJSONObject("data") ?: return null
            val list = o.rows("episodes").map { Episode(it.optInt("episode_id"), it.optInt("episode_number"), it.str("release_date")) }
                .filter { it.id > 0 }.distinctBy { it.id }.sortedBy { it.number }
            return Detail(
                Anime.of(o).copy(episodes = maxOf(o.optInt("episode_total"), list.size)), o.str("slug"), o.str("title_alt"),
                o.str("studio"), o.str("season"), o.str("duration"), o.str("rating").substringBefore(':').trim(),
                list, o.rows("similar_anime").map { Anime.of(it) }.distinctBy { it.id },
            )
        }
    }
}

data class Home(val spotlight: List<Anime>, val latest: List<Anime>, val popular: List<Anime>, val completed: List<Anime>) {
    companion object {
        fun of(root: JSONObject): Home {
            val d = root.optJSONObject("data") ?: JSONObject()
            fun list(key: String) = d.rows(key).map { Anime.of(it) }.filter { it.id > 0 }.distinctBy { it.id }
            return Home(list("spotlight"), list("latest_episodes"), list("popular_anime"), list("completed_anime"))
        }
    }
}

/** One watchable episode. Field names match the storage format used since 0.2.0. */
data class Watch(
    val anime: Int, val title: String, val poster: String, val slug: String, val episode: Int, val number: Int,
    val seconds: Int = 0, val length: Int = 0, val updated: Long = 0,
    val party: String = "", val host: Boolean = false, val playing: Boolean = true,
) {
    val fraction get() = if (length > 0) (seconds.toFloat() / length).coerceIn(0f, 1f) else 0f
    fun toJson(): JSONObject = json(
        "anime_id" to anime, "anime_title" to title, "poster_url" to poster, "anime_slug" to slug,
        "episode_id" to episode, "episode_number" to number, "progress_seconds" to seconds,
        "duration_seconds" to length, "updated_at" to updated,
    ).apply {
        if (party.isNotEmpty()) put("party_code", party).put("is_host", host).put("playback_state", if (playing) "playing" else "paused")
    }
    companion object {
        fun of(o: JSONObject) = Watch(
            o.optInt("anime_id"), o.str("anime_title").ifEmpty { o.str("title") }.ifEmpty { "Tanpa judul" }, imageUrl(o.str("poster_url")),
            o.str("anime_slug"), o.optInt("episode_id"), o.optInt("episode_number"),
            if (o.has("position_ms")) o.optInt("position_ms") / 1000 else o.optInt("progress_seconds"),
            o.optInt("duration_seconds"), time(o.opt("updated_at")),
            o.str("party_code"), o.optBoolean("is_host"), o.str("playback_state") != "paused",
        )
    }
}

fun List<Watch>.toJson(): JSONObject = json("data" to JSONArray().also { a -> forEach { a.put(it.toJson()) } })

/** Newest entry per episode wins, whichever device wrote it. */
fun merge(local: List<Watch>, remote: List<Watch>): List<Watch> =
    (local + remote).filter { it.episode > 0 }.sortedByDescending { it.updated }.distinctBy { it.episode }.take(120)

/** One suggestion per anime: the episode left halfway, or the one after the last finished. */
fun continuing(history: List<Watch>, next: Map<Int, Watch>): List<Watch> =
    history.sortedByDescending { it.updated }.distinctBy { it.anime }.mapNotNull { if (unfinished(it.seconds, it.length)) it else next[it.anime] }

/** One playable address. size is in megabytes, 0 when the server does not know. */
data class Stream(val url: String, val quality: String, val format: String, val headers: Map<String, String>, val size: Int = 0) {
    /** The name the server suggests for the app to go by, usually that of a desktop browser. */
    val agent: String? get() = headers.entries.firstOrNull { it.key.equals("user-agent", true) }?.value
    /** Everything the host needs to hear besides a name. */
    val manners: Map<String, String> get() = headers.filterKeys { !it.equals("user-agent", true) }
    val host: String get() = url.substringAfter("://").substringBefore('/')
    /** Lines in the picture, 0 when the source picks for itself. */
    val lines: Int get() = quality.filter { it.isDigit() }.toIntOrNull() ?: 0
    /** One file that can be kept, unlike a playlist of pieces. */
    val whole: Boolean get() = !format.contains("hls", true) && !format.contains("dash", true) && !url.substringBefore('?').lowercase().let { it.endsWith(".m3u8") || it.endsWith(".mpd") }
    companion object {
        private val allowed = setOf("user-agent", "referer", "origin", "accept")
        private fun headers(o: JSONObject?): Map<String, String> = o?.keys()?.asSequence()
            ?.filter { it.lowercase(Locale.ROOT) in allowed }?.associateWith { k -> o.str(k) }
            ?.filterValues { v -> v.isNotEmpty() && v.none { it == '\r' || it == '\n' } }.orEmpty()
        fun list(root: JSONObject): List<Stream> {
            val common = root.optJSONObject("stream_headers")
            return root.rows("streams").filter { it.str("direct_url").startsWith("https://") }.distinctBy { it.str("direct_url") }.map {
                Stream(
                    it.str("direct_url"), it.str("resolution").ifEmpty { it.str("quality") }.ifEmpty { "Otomatis" },
                    it.str("format"), headers(it.optJSONObject("stream_headers") ?: common), it.str("size_mb").toDoubleOrNull()?.toInt() ?: 0,
                )
            }
        }
    }
}

/** One entry per quality, sharpest first, however many hosts offer it. */
fun qualities(all: List<Stream>): List<String> = all.sortedByDescending { it.lines }.map { it.quality }.distinct()

/** The quality everyone starts with until they choose another. It starts quickly and is easy on data. */
const val USUAL = 480
/** What a start can be set to, and what people call it. */
val STARTS = listOf(360 to "hemat", 480 to "bawaan", 720 to "HD", 1080 to "Full HD")

/**
 * The best source for a wish. The same quality comes first, then the nearest lower one, then a higher one.
 * Among equals a host that caused [trouble] lately waits behind the others, and sources in [dead] are out.
 */
fun pick(all: List<Stream>, lines: Int, dead: Set<Int> = emptySet(), trouble: Set<String> = emptySet()): Int? =
    all.indices.filter { it !in dead }.minWithOrNull(
        compareBy<Int> { i -> val gap = all[i].lines - lines; if (gap == 0) 0 else if (gap < 0) -gap else 10_000 + gap }.thenBy { all[it].host in trouble }.thenBy { it },
    )

/** Banner behind a Plus member's comments, often a moving picture. x and y say which part must stay in view, from -1 to 1. */
data class Backdrop(val url: String, val x: Float, val y: Float) {
    companion object {
        fun of(o: JSONObject): Backdrop? {
            if (o.has("is_premium") && !o.flag("is_premium")) return null
            val url = imageUrl(o.str("comment_bg"))
            if (url.isEmpty()) return null
            val at = Regex("-?[0-9.]+(?=%)").findAll(o.str("comment_bg_pos")).mapNotNull { it.value.toFloatOrNull() }.map { (it / 50 - 1).coerceIn(-1f, 1f) }.toList()
            return Backdrop(url, at.getOrElse(0) { 0f }, at.getOrElse(1) { 0f })
        }
    }
}

/** A waiting time in words, rounded up. */
fun span(seconds: Int): String = when {
    seconds < 60 -> "$seconds detik"
    seconds < 3600 -> "${(seconds + 59) / 60} menit"
    else -> "${seconds / 3600} jam" + ((seconds % 3600 + 59) / 60).let { if (it in 1..59) " $it menit" else "" }
}

fun away(at: Long, now: Long = System.currentTimeMillis()): String {
    val minutes = Math.floorDiv(at - now, 60_000L)
    return when {
        at <= 0 || minutes >= 7 * 1440 || minutes < -720 -> ""
        minutes < 0 -> "sudah tayang"
        minutes < 60 -> "${maxOf(minutes, 1)} menit lagi"
        minutes < 1440 -> "${minutes / 60} jam lagi"
        else -> "${minutes / 1440} hari lagi"
    }
}

private val shortDate = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("id-ID"))
fun ago(at: Long, now: Long = System.currentTimeMillis()): String {
    val minutes = (now - at) / 60_000
    return when {
        at <= 0 -> ""
        minutes < 1 -> "baru saja"
        minutes < 60 -> "$minutes mnt lalu"
        minutes < 1440 -> "${minutes / 60} jam lalu"
        minutes < 7 * 1440 -> "${minutes / 1440} hari lalu"
        else -> Instant.ofEpochMilli(at).atOffset(ZoneOffset.ofHours(7)).format(shortDate)
    }
}
