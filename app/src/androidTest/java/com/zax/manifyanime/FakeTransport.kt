package com.zax.manifyanime

import android.content.Context
import android.os.SystemClock
import com.zax.manifyanime.data.*
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Collections

/** Stands in for the server: real catalogue data from a capture, invented people, and nothing is ever sent out. */
class FakeTransport(private val context: Context) : Transport {
    val posted: MutableList<Pair<String, JSONObject>> = Collections.synchronizedList(mutableListOf())
    var keys = 4
    val opened: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())
    @Volatile var offline = false

    // The host of a watch party, whose clock runs while they are playing
    private var hostFrom = 300_000L; private var hostSince = 0L; private var hostState = "playing"
    fun host(state: String, at: Long = hostAt()) { hostFrom = at; hostSince = SystemClock.elapsedRealtime(); hostState = state }
    fun hostAt() = hostFrom + if (hostState == "playing" && hostSince > 0) SystemClock.elapsedRealtime() - hostSince else 0
    private fun party() = json("anime_id" to 824, "anime_title" to "One Piece", "poster_url" to "https://api-anime.zax.biz.id/keiplay/v1/storage/posters/one-piece-OreGjicNb0Fh.webp",
        "episode_id" to 8_240_005, "episode_number" to 5, "is_host" to false, "playback_state" to hostState, "position_ms" to hostAt())
    private val files = HashMap<String, JSONObject>()
    private fun asset(name: String) = JSONObject(files.getOrPut(name) { JSONObject(context.assets.open("$name.json").bufferedReader().readText()) }.toString())
    private fun ok(vararg f: Pair<String, Any?>) = json("success" to true, *f)
    private fun list(vararg o: JSONObject) = JSONArray().apply { o.forEach { put(it) } }

    private val people = listOf("Arga", "Sekar", "Dimas", "Nara", "Raka")
    private fun message(id: Int, who: Int, text: String, at: String, reply: String? = null) = json(
        "id" to id, "user_id" to who, "username" to people[who - 1].lowercase(), "display_name" to people[who - 1], "text" to text, "created_at" to at,
        "reply_to_text" to reply, "reply_to_username" to reply?.let { "Dimas" }, "is_system" to 0, "level" to 10 + who,
        "reactions" to if (id == 1) json("😂" to 3, "🔥" to 1) else JSONObject(), "my_reactions" to JSONArray(),
    )

    private fun detail(id: Int): JSONObject {
        val base = asset("detail").getJSONObject("data")
        val pool = listOf("home", "catalog", "schedule").map { asset(it).get("data") }.flatMap { d -> if (d is JSONArray) (0 until d.length()).map { d.getJSONObject(it) } else (d as JSONObject).keys().asSequence().flatMap { k -> d.rows(k) }.toList() }
        val known = pool.firstOrNull { it.optInt("anime_id", it.optInt("id")) == id }
        if (id != base.getInt("id") && known != null) {
            val a = Anime.of(known)
            base.put("id", id).put("title", a.title).put("title_alt", "").put("poster_url", known.getString("poster_url")).put("score", known.str("score")).put("type", a.type.ifEmpty { "TV" })
                .put("status", a.status.ifEmpty { "Sedang Tayang" }).put("episode_total", a.episodes.coerceAtLeast(a.latest)).put("genres", known.optJSONArray("genres") ?: JSONArray())
            if (a.synopsis.isNotEmpty()) base.put("synopsis", a.synopsis)
        }
        val total = base.optInt("episode_total").coerceIn(1, 1300)
        base.put("episodes", JSONArray().apply { for (n in 1..total) put(json("episode_id" to id * 10_000 + n, "episode_number" to n, "title" to "Episode $n", "release_date" to "2025-01-01")) })
        return ok("data" to base)
    }

    /** Like the real connection, a request that has left cannot be called back, however often the screen changes its mind. */
    private suspend fun wire(time: Long) = withContext(NonCancellable) { delay(time) }

    override suspend fun call(route: String, body: JSONObject?, method: String): JSONObject {
        wire(120)
        if (offline) throw java.io.IOException("no network")
        val path = route.substringBefore('?')
        if (method == "DELETE") { removed += path; comments.removeAll { path == "anime/1971/comments/${it.getInt("id")}" }; return ok() }
        if (body != null) posted += path to JSONObject(body.toString())
        return when {
            path.endsWith("/react") && body != null -> body.getString("emoji").let { e -> ok("reactions" to json(e to 1, "🔥" to 2), "my_reactions" to JSONArray(listOf(e))) }
            path.endsWith("/comments") && body != null -> comment(90 + posted.size, 5, body.getString("content"), "2027-01-01 08:00:00", body.optInt("parent_id")).also { comments.add(0, it) }.let { ok("data" to it) }
            path == "home" || path == "schedule" || path == "genres" -> asset(path)
            path == "catalog" -> {
                val q = Regex("[?&]q=([^&]*)").find(route)?.groupValues?.get(1)?.let { java.net.URLDecoder.decode(it, "UTF-8") }.orEmpty()
                val home = asset("home").getJSONObject("data")
                val rows = (asset("catalog").rows() + home.rows("spotlight") + home.rows("completed_anime")).distinctBy { it.getInt("id") }.filter { it.getString("title").contains(q, true) }
                ok("data" to JSONArray(rows), "pagination" to json("current_page" to 1, "total_pages" to 1, "total_items" to rows.size))
            }
            path.endsWith("/comments") -> ok("data" to JSONArray(comments.map { JSONObject(it.toString()) }))
            path.startsWith("anime/") && body == null -> detail(path.removePrefix("anime/").toInt())
            path == "chat/messages" && body == null -> json("success" to true, "online_count" to 3, "messages" to list(
                message(1, 3, "Siapa yang mau nobar One Piece malam ini?", "2026-12-31 09:01:00"), message(2, 2, "Aku ikut, kirim kodenya ya", "2026-12-31 09:03:00"),
                message(3, 5, "Gas, aku bawa camilan", "2026-12-31 09:04:00", "Siapa yang mau nobar One Piece malam ini?"), message(4, 4, "Episode terbaru Frieren bikin diam sebentar", "2026-12-31 10:20:00"), message(5, 4, "Musiknya juga juara", "2026-12-31 10:21:00").put("is_premium", true).put("comment_bg", MOVING),
                // A real sticker, and codes that must never be read out as they are
                message(6, 1, "[STICKER_U:fab894831404f63a8d2952c2494edbbf8318dea434ad9d0483fbe5400f065b09]", "2026-12-31 10:30:00"), message(7, 1, "[GIVEAWAY_KP:7]", "2026-12-31 10:31:00").put("is_system", 1),
            ))
            path == "leaderboard" -> ok("data" to JSONArray().apply { people.forEachIndexed { i, n -> put(json("rank" to i + 1, "user_id" to i + 1, "username" to n, "level" to 31 - i * 4, "score_label" to if ("donor" in route) "${9 - i}x Plus" else "Level ${31 - i * 4}")) } })
            path == "watch-parties" && body == null -> ok("data" to list(json("party_code" to "KP-7XK2QD", "host_name" to "Dimas", "anime_id" to 824, "anime_title" to "One Piece", "poster_url" to "https://api-anime.zax.biz.id/keiplay/v1/storage/posters/one-piece-OreGjicNb0Fh.webp", "episode_id" to 8_240_005, "episode_number" to 5)))
            path == "watch-parties" -> ok("party_code" to "KP-AB34CD")
            path.startsWith("watch-parties/") && (body == null || path.endsWith("/join")) -> ok("party" to party())
            path == "guest/keys" -> ok("data" to json("remaining_keys" to keys, "cooldown_seconds" to if (keys == 0) 5400 else 0, "unlocked_episodes" to JSONArray(opened.toList())))
            path == "auth/me" -> ok("data" to json("id" to 5, "name" to "Raka", "username" to "raka", "email" to "raka@example.com", "level" to 14, "exp" to 2760, "total_anime_watched" to 37, "total_minutes_watched" to 12840, "birthday" to "2001-05-17", "is_premium" to true, "comment_bg" to MOVING, "role" to "user"))
            path == "user/history" && body == null -> ok("data" to JSONArray())
            body != null -> ok()
            else -> throw Told("Tidak ada data uji untuk $route")
        }
    }

    /** In the shape the server has used since comments learned feelings. */
    private fun comment(id: Int, who: Int, text: String, at: String, parent: Int = 0, vararg more: Pair<String, Any?>) = json(
        "id" to id, "user_id" to who, "user_name" to people[who - 1].lowercase(), "username" to people[who - 1].lowercase(), "display_name" to people[who - 1], "role" to "user", "episode_number" to 12,
        "parent_id" to if (parent > 0) parent else JSONObject.NULL, "parent_username" to if (parent > 0) "sekar" else JSONObject.NULL, "content" to text, "text" to text, "created_at" to at,
        "likes" to 0, "liked_by_me" to false, "reactions" to JSONObject(), "my_reactions" to JSONArray(), *more,
    )
    val removed = mutableListOf<String>()
    private val comments = mutableListOf(
        comment(1, 2, "Animasinya makin rapi di episode ini.", "2026-12-31 08:10:00", 0, "is_premium" to true, "comment_bg" to MOVING, "comment_bg_pos" to "50% 40%", "avatar_url" to MOVING,
            "likes" to 12, "reactions" to json("👍" to 7, "❤️" to 4, "😂" to 1)),
        // Someone whose Plus has ended: banner and moving picture are still on file but must stay still or hidden.
        comment(3, 1, "Lagu penutupnya pas banget.", "2026-12-31 07:00:00", 0, "is_premium" to false, "comment_bg" to MOVING, "avatar_url" to MOVING, "likes" to 3, "reactions" to json("🔥" to 2, "👍" to 1)),
        comment(4, 3, "Setuju, latarnya juga detail banget.", "2026-12-31 08:20:00", 1), comment(5, 5, "Studio yang sama dengan musim lalu?", "2026-12-31 08:25:00", 4),
        comment(6, 4, "Iya, sutradaranya juga sama.", "2026-12-31 08:30:00", 1),
        comment(2, 3, "Ternyata dia selamat.", "2026-12-31 05:00:00", 0, "is_spoiler" to true),
    )

    companion object { const val MOVING = "https://www.gstatic.com/webp/animated/1.webp" }

    override suspend fun streams(anime: Int, episode: Int): List<Stream> {
        wire(160)
        if (offline) throw java.io.IOException("no network")
        opened += "$anime:$episode"
        posted += "streams" to json("anime_id" to anime, "episode_id" to episode)
        val video = "https://storage.googleapis.com/exoplayer-test-media-0/BigBuckBunny_320x180.mp4"
        // The watch party episode is a segmented stream, so both kinds of source are played.
        if (episode == 8_240_005) return listOf(Stream("https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_ts/master.m3u8", "Otomatis", "hls", emptyMap()))
        // The first address of the usual quality is dead on purpose: playback must move on by itself, to the same quality elsewhere.
        val dead = "https://storage.googleapis.com/exoplayer-test-media-0/missing.mp4"
        return listOf(
            Stream(dead, "1080p", "mp4", emptyMap()), Stream(video, "720p", "mp4", mapOf("Referer" to "https://example.com/"), 62),
            Stream("$video?c", "720p", "mp4", emptyMap(), 62), Stream("$dead?480", "480p", "mp4", emptyMap(), 62), Stream("$video?e", "480p", "mp4", emptyMap(), 62), Stream("$video?b", "360p", "mp4", emptyMap(), 62), Stream("$video?d", "360p", "mp4", emptyMap(), 62),
            // Five minutes in three megabytes, so that keeping it does not depend on how fast the network is today
            Stream("https://media.w3.org/2010/05/video/movie_300.mp4", "240p", "mp4", emptyMap(), 3),
        )
    }
}
