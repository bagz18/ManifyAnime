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
class FakeTransport(private val context: Context) : Transport, Wire {
    val posted: MutableList<Pair<String, JSONObject>> = Collections.synchronizedList(mutableListOf())
    var keys = 4
    @Volatile var role = "user"
    val opened: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())
    @Volatile var offline = false

    // The host of a watch party, whose clock runs while they are playing
    private var hostFrom = 300_000L; private var hostSince = 0L; private var hostState = "playing"
    fun host(state: String, at: Long = hostAt()) { hostFrom = at; hostSince = SystemClock.elapsedRealtime(); hostState = state }
    fun hostAt() = hostFrom + if (hostState == "playing" && hostSince > 0) SystemClock.elapsedRealtime() - hostSince else 0
    /** The episode the host of the other room is at. */
    @Volatile var hostEpisode = 5
    /** The room opened from this phone. Like on the server, it is where its host last said it was, and runs on from there. */
    private var own: JSONObject? = null; private var ownSince = 0L
    private fun ownRoom() = JSONObject(own!!.toString()).apply { if (optString("playback_state") == "playing") put("position_ms", optLong("position_ms") + SystemClock.elapsedRealtime() - ownSince) }
    private fun steer(b: JSONObject) { val o = own ?: JSONObject(); b.keys().forEach { o.put(it, b.get(it)) }; o.put("playback_state", if (b.optString("action") == "pause") "paused" else "playing"); own = o; ownSince = SystemClock.elapsedRealtime() }
    private fun party() = json("anime_id" to 824, "anime_title" to "One Piece", "poster_url" to "https://api-anime.zax.biz.id/keiplay/v1/storage/posters/one-piece-OreGjicNb0Fh.webp",
        "episode_id" to 8_240_000 + hostEpisode, "episode_number" to hostEpisode, "is_host" to false, "playback_state" to hostState, "position_ms" to hostAt())
    private val files = HashMap<String, JSONObject>()
    private fun asset(name: String) = JSONObject(files.getOrPut(name) { JSONObject(context.assets.open("$name.json").bufferedReader().readText()) }.toString())
    private fun ok(vararg f: Pair<String, Any?>) = json("success" to true, *f)
    private fun list(vararg o: JSONObject) = JSONArray().apply { o.forEach { put(it) } }

    private val people = listOf("Arga", "Sekar", "Dimas", "Nara", "Raka")

    // Open lines, by room. What a test lets arrive goes straight to whoever is listening.
    private val lines = java.util.concurrent.ConcurrentHashMap<String, (JSONObject?) -> Unit>()
    val told: MutableList<JSONObject> = Collections.synchronizedList(mutableListOf())
    override fun open(room: String, ticket: String, hear: (JSONObject?) -> Unit): Line {
        lines[room] = hear; hear(json("type" to "connected", "room" to room, "online_count" to 3))
        return object : Line { override fun say(message: JSONObject) { told += message }; override fun close() { lines.remove(room, hear) } }
    }
    fun listening(room: String) = lines.containsKey(room)
    fun arrive(room: String, m: JSONObject) { (lines[room] ?: error("nobody listens to $room")).invoke(m) }
    fun types(room: String, who: Int, on: Boolean = true) = arrive(room, json("type" to "typing", "room" to room, "on" to on, "user" to json("id" to who, "name" to people[who - 1], "avatar_url" to if (who == 2) MOVING else "", "is_premium" to (who == 2))))

    // Friends, as the signed-in Raka (5) knows them
    private val friends = linkedSetOf(4, 1); private val incoming = linkedSetOf(2); private val outgoing = linkedSetOf(3)
    private fun bond(id: Int) = if (id == 1) json("points" to 210, "level" to 3, "name" to "Akrab", "from" to 150, "next" to 400, "messages" to 96, "together" to 3, "anime" to 12, "days" to 41)
        else json("points" to 52, "level" to 2, "name" to "Teman nonton", "from" to 40, "next" to 150, "messages" to 14, "together" to 0, "anime" to 4, "days" to 9)
    private fun person(id: Int) = json(
        "id" to id, "name" to people[id - 1], "username" to people[id - 1].lowercase(), "tag" to "#0000$id", "avatar_url" to if (id == 2) MOVING else "", "level" to 35 - id * 4, "is_premium" to (id == 2 || id == 5), "role" to "user", "online" to (id == 1),
        "comment_bg" to if (id == 2) MOVING else JSONObject.NULL, "bio" to if (id == 1) "Penggemar anime petualangan. Ajak nobar kapan saja." else "", "total_anime_watched" to 96 - id * 7, "total_minutes_watched" to 30_000 / id,
        "relation" to when (id) { 5 -> "self"; in friends -> "friends"; in incoming -> "incoming"; in outgoing -> "requested"; else -> "none" }, "affinity" to if (id in friends) bond(id) else JSONObject.NULL,
    )
    fun letter(id: Int, from: Int, to: Int, text: String, at: String, read: Boolean = false) = json("id" to id, "sender_id" to from, "receiver_id" to to, "sender_name" to people[from - 1], "sender_avatar" to "", "text" to text, "created_at" to at, "is_read" to if (read) 1 else 0)
    val letters: MutableList<JSONObject> = Collections.synchronizedList(mutableListOf(
        letter(1, 4, 5, "Makasih rekomendasinya kemarin", "2026-12-30 20:00:00", true), letter(2, 1, 5, "Sudah nonton Frieren episode 12?", "2026-12-31 08:00:00", true), letter(3, 5, 1, "Sudah, bagus banget. Kamu sampai mana?", "2026-12-31 08:02:00", true),
        letter(4, 1, 5, "Baru episode 9, jangan spoiler ya", "2026-12-31 08:03:00"), letter(5, 1, 5, "Yuk nonton bareng One Piece bersamaku!\n[WATCH_PARTY:KP-7XK2QD|824|One Piece|5|https://api-anime.zax.biz.id/keiplay/v1/storage/posters/one-piece-OreGjicNb0Fh.webp]", "2026-12-31 08:05:00"),
    ))
    private fun between(o: JSONObject, a: Int) = o.getInt("sender_id") == a || o.getInt("receiver_id") == a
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
        if (method == "DELETE") { if (path.endsWith("/block")) { blocked -= path.split('/')[1].toInt(); return ok() }; path.removePrefix("friends/").toIntOrNull()?.let { friends -= it; incoming -= it; outgoing -= it }; chat.removeAll { path == "chat/messages/${it.getInt("id")}" }; removed += path; comments.removeAll { path == "anime/1971/comments/${it.getInt("id")}" }; return ok() }
        if (body != null) posted += path to JSONObject(body.toString())
        return when {
            path.endsWith("/react") && body != null -> body.getString("emoji").let { e -> ok("reactions" to json(e to 1, "🔥" to 2), "my_reactions" to JSONArray(listOf(e))) }
            path.endsWith("/comments") && body != null -> comment(90 + posted.size, 5, body.getString("content"), "2027-01-01 08:00:00", body.optInt("parent_id")).also { comments.add(0, it) }.let { ok("data" to it) }
            path == "schedule" -> asset(path).put("upcoming", JSONObject().apply { listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu").forEach { put(it, list(json("anilist_id" to 77, "title" to "Musim baru contoh", "poster_url" to "", "next_episode" to 1, "release_time" to "00:05"))) } })
            path == "home" || path == "genres" -> asset(path)
            path == "auth/ws-ticket" -> ok("ticket" to "test")
            path == "manify/version" -> ok("data" to (release ?: JSONObject.NULL))
            path == "manify/news" -> ok("data" to JSONArray(route.substringAfter("ids=").split(',').map { it.toInt() }.map { id -> json("asked" to id, "anime_id" to id, "anime_title" to if (id == 1971) "Sousou no Frieren" else "Anime $id", "poster_url" to "", "episode_id" to id * 10_000 + (newest[id] ?: 1), "episode_number" to (newest[id] ?: 1)) }))
            path == "blocks" -> ok("data" to JSONArray(blocked.map(::person)))
            path.endsWith("/block") -> { val id = path.split('/')[1].toInt(); blocked += id; friends -= id; ok() }
            path == "devcp/chat-reports" && body == null -> ok("data" to list(json("id" to 1, "kind" to "chat", "author_id" to 4, "author_name" to "nara", "text" to "Beli pulsa murah di sini", "reason" to "Spam atau promosi", "reporter_name" to "Arga", "created_at" to "2026-12-31 10:20:00", "still_there" to true)))
            path == "devcp/reports" -> ok("comment_reports" to list(json("id" to 2, "comment_author" to "dimas", "comment_text" to "Ternyata dia selamat.", "reason" to "Spoiler tanpa tanda", "reporter_name" to "Sekar", "created_at" to "2026-12-31 09:00:00", "is_comment_deleted" to false)))
            path == "friends" -> json("status" to "success", "friends" to JSONArray(friends.map(::person)), "incoming" to JSONArray(incoming.map(::person)), "outgoing" to JSONArray(outgoing.map(::person)))
            path == "friends/add" -> { val id = body!!.optInt("friend_id").takeIf { it > 0 } ?: (people.indexOfFirst { it.equals(body.optString("friend_tag").substringBefore('#'), true) } + 1); if (id <= 0) throw Told("Pengguna tidak ditemukan."); outgoing += id; ok("message" to "Permintaan pertemanan terkirim ke ${people[id - 1]}.") }
            path.startsWith("friends/") && path.endsWith("/accept") -> { val id = path.split('/')[1].toInt(); incoming -= id; friends += id; ok("message" to "Sekarang kamu berteman dengan ${people[id - 1]}!") }
            path.startsWith("users/") && path.endsWith("/profile") -> ok("data" to person(path.split('/')[1].toInt()))
            path.startsWith("users/") && path.endsWith("/presence") -> ok("data" to json("online" to (path.split('/')[1] == "1"), "last_seen_at" to System.currentTimeMillis() - 7_200_000))
            path == "messages/conversations" -> ok("conversations" to JSONArray((listOf(999_999) + letters.map { if (it.getInt("sender_id") == 5) it.getInt("receiver_id") else it.getInt("sender_id") }.distinct()).map { id ->
                val last = letters.lastOrNull { between(it, id) }
                (if (id == 999_999) json("id" to id, "display_name" to "Admin & CS KeiPlay", "is_premium" to true, "role" to "cs", "avatar_url" to "", "last_message" to "Halo!") else person(id).put("display_name", people[id - 1]).put("last_message", last!!.getString("text")))
                    .put("last_message_at", last?.getString("created_at") ?: JSONObject.NULL).put("unread_count", letters.count { it.getInt("sender_id") == id && it.getInt("is_read") == 0 })
            }))
            path == "messages/direct" && body == null -> { val id = Regex("user_id=(\\d+)").find(route)!!.groupValues[1].toInt(); letters.filter { it.getInt("sender_id") == id }.forEach { it.put("is_read", 1) }; ok("messages" to JSONArray(letters.filter { between(it, id) })) }
            path == "messages/direct" -> { wire(700); val m = letter(100 + letters.size, 5, body!!.getInt("receiver_id"), body.getString("text"), java.time.Instant.now().toString()); letters += m; ok("data" to m) }
            path == "chat/messages" && body != null -> { wire(500); val m = message(100 + chat.size, 5, body.getString("text"), java.time.Instant.now().toString(), chat.firstOrNull { it.getInt("id") == body.optInt("reply_to_id") }?.getString("text")); chat += m; ok("message" to m) }
            path == "catalog" -> {
                val q = Regex("[?&]q=([^&]*)").find(route)?.groupValues?.get(1)?.let { java.net.URLDecoder.decode(it, "UTF-8") }.orEmpty()
                val home = asset("home").getJSONObject("data")
                val rows = (asset("catalog").rows() + home.rows("spotlight") + home.rows("completed_anime")).distinctBy { it.getInt("id") }.filter { it.getString("title").contains(q, true) }
                ok("data" to JSONArray(rows), "pagination" to json("current_page" to 1, "total_pages" to 1, "total_items" to rows.size))
            }
            path.endsWith("/comments") -> ok("data" to JSONArray(comments.map { JSONObject(it.toString()) }))
            path.startsWith("anime/") && body == null -> detail(path.removePrefix("anime/").toInt())
            path == "chat/messages" -> json("success" to true, "online_count" to 3, "messages" to JSONArray(chat.map { JSONObject(it.toString()) }))
            path == "leaderboard" -> ok("data" to JSONArray().apply { people.forEachIndexed { i, n -> put(json("rank" to i + 1, "user_id" to i + 1, "username" to n, "level" to 31 - i * 4, "score_label" to if ("donor" in route) "${9 - i}x Plus" else "Level ${31 - i * 4}")) } })
            path == "watch-parties" && body == null -> ok("data" to list(json("party_code" to "KP-7XK2QD", "host_name" to "Dimas", "anime_id" to 824, "anime_title" to "One Piece", "poster_url" to "https://api-anime.zax.biz.id/keiplay/v1/storage/posters/one-piece-OreGjicNb0Fh.webp", "episode_id" to 8_240_005, "episode_number" to 5)))
            path == "watch-parties" -> { steer(body!!); ok("party_code" to "KP-AB34CD") }
            path == "watch-parties/KP-AB34CD/sync" -> { steer(body!!); ok() }
            path == "watch-parties/KP-AB34CD" && own != null -> ok("party" to ownRoom())
            path.startsWith("watch-parties/") && (body == null || path.endsWith("/join")) -> ok("party" to party())
            path == "guest/keys" -> ok("data" to json("remaining_keys" to keys, "cooldown_seconds" to if (keys == 0) 5400 else 0, "unlocked_episodes" to JSONArray(opened.toList())))
            path == "auth/me" -> ok("data" to json("id" to 5, "name" to "Raka", "username" to "raka", "email" to "raka@example.com", "level" to 14, "exp" to 2760, "total_anime_watched" to 37, "total_minutes_watched" to 12840, "birthday" to "2001-05-17", "is_premium" to true, "comment_bg" to MOVING, "role" to role))
            path == "user/history" && body == null -> ok("data" to JSONArray())
            body != null -> ok()
            else -> throw Told("Tidak ada data uji untuk $route")
        }
    }

    /** What the server would say about a newer app, and the last episode of each anime. Tests change both. */
    @Volatile var release: JSONObject? = null
    val newest = java.util.concurrent.ConcurrentHashMap<Int, Int>()
    private val blocked = Collections.synchronizedSet(linkedSetOf<Int>())
    val uploaded: MutableList<String> = Collections.synchronizedList(mutableListOf())
    override suspend fun upload(route: String, picture: ByteArray, type: String, field: String): JSONObject { wire(300); uploaded += "$route $type ${picture.size}"; return ok("hash" to STICKER) }

    private val chat: MutableList<JSONObject> = Collections.synchronizedList(mutableListOf(
        message(1, 3, "Siapa yang mau nobar One Piece malam ini?", "2026-12-31 09:01:00"), message(2, 2, "Aku ikut, kirim kodenya ya", "2026-12-31 09:03:00"),
        message(3, 5, "Gas, aku bawa camilan", "2026-12-31 09:04:00", "Siapa yang mau nobar One Piece malam ini?"), message(4, 4, "Episode terbaru Frieren bikin diam sebentar", "2026-12-31 10:20:00"), message(5, 4, "Musiknya juga juara", "2026-12-31 10:21:00").put("is_premium", true).put("comment_bg", MOVING),
        // A real sticker, and codes that must never be read out as they are
        message(6, 1, "[STICKER_U:$STICKER]", "2026-12-31 10:30:00"), message(7, 1, "[GIVEAWAY_KP:7]", "2026-12-31 10:31:00").put("is_system", 1),
    ))
    fun says(id: Int, who: Int, text: String) = message(id, who, text, java.time.Instant.now().toString())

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

    companion object { const val STICKER = "fab894831404f63a8d2952c2494edbbf8318dea434ad9d0483fbe5400f065b09"; const val MOVING = "https://www.gstatic.com/webp/animated/1.webp" }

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
