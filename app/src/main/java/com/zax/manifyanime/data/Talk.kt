package com.zax.manifyanime.data

import org.json.JSONArray
import org.json.JSONObject

/** What people can answer with instead of words, in the order they are offered. The server accepts exactly these. */
val FEELINGS = listOf("👍" to "Suka", "❤️" to "Cinta", "😂" to "Ngakak", "😱" to "Kaget", "😭" to "Sedih", "🔥" to "Keren")
const val LIKE = "👍"
private fun bare(emoji: String) = emoji.replace("\uFE0F", "")
/** Keyboards write the same emoji with or without a variation mark. */
fun feeling(raw: String): String = FEELINGS.firstOrNull { bare(it.first) == bare(raw) }?.first ?: raw
fun nameOf(emoji: String): String = FEELINGS.firstOrNull { it.first == emoji }?.second ?: emoji

private fun Map<String, Int>.more(e: String) = this + (e to (this[e] ?: 0) + 1)
private fun Map<String, Int>.less(e: String) = if ((this[e] ?: 0) > 1) this + (e to getValue(e) - 1) else this - e

/** One thing somebody said: a comment under an episode or a line in the chat. */
data class Remark(
    val id: Long, val by: Int, val name: String, val avatar: String = "", val text: String = "", val at: Long = 0,
    val plus: Boolean = false, val staff: Boolean = false, val spoiler: Boolean = false, val system: Boolean = false,
    /** What this answers, 0 for nothing, and what is known about it. */
    val parent: Long = 0, val parentName: String = "", val quote: String = "",
    /** How many chose each feeling, and which are this person's own. */
    val tally: Map<String, Int> = emptyMap(), val mine: Set<String> = emptySet(),
    /** False while the server only knows a plain like. */
    val rich: Boolean = false,
    val banner: Backdrop? = null,
    /** What others type after an @ to call this person. */
    val handle: String = "",
    /** In a private conversation: whether the other person has seen it. */
    val read: Boolean = false,
) {
    val count get() = tally.values.sum()
    /** The most chosen first. */
    val favourites get() = tally.entries.sortedByDescending { it.value }.map { it.key }

    /** Under a comment everyone has one feeling: another replaces it, the same one takes it back. */
    fun feel(emoji: String): Remark {
        val rest = mine.fold(tally) { t, e -> t.less(e) }
        return if (emoji in mine) copy(tally = rest, mine = emptySet()) else copy(tally = rest.more(emoji), mine = setOf(emoji))
    }
    /** In the chat each feeling is switched on and off by itself. */
    fun toggle(emoji: String): Remark =
        if (emoji in mine) copy(tally = tally.less(emoji), mine = mine - emoji) else copy(tally = tally.more(emoji), mine = mine + emoji)
    /** Takes over the count the server gives after a change. */
    fun counted(o: JSONObject): Remark = felt(o)?.let { (t, m) -> copy(tally = t, mine = m) } ?: this

    companion object {
        private val staffRoles = setOf("admin", "dev", "developer", "cs")
        private fun knows(o: JSONObject) = o.opt("reactions").let { it is JSONObject || it is JSONArray }
        private fun felt(o: JSONObject): Pair<Map<String, Int>, Set<String>>? = when {
            knows(o) -> {
                val all = o.optJSONObject("reactions")
                val tally = all?.keys()?.asSequence()?.map { feeling(it) to all.optInt(it) }?.filter { it.second > 0 }?.toMap().orEmpty()
                tally to o.words("my_reactions", 1).map(::feeling).toSet()
            }
            o.has("likes") -> (if (o.optInt("likes") > 0) mapOf(LIKE to o.optInt("likes")) else emptyMap()) to (if (o.flag("liked_by_me") || o.flag("liked")) setOf(LIKE) else emptySet())
            else -> null
        }
        /** A line of a private conversation. */
        fun direct(o: JSONObject) = Remark(
            id = o.optLong("id"), by = o.optInt("sender_id"), name = o.str("sender_name").ifEmpty { "Anggota" }, avatar = imageUrl(o.str("sender_avatar")),
            text = o.str("text"), at = time(o.opt("created_at")), read = o.flag("is_read"),
        )
        fun of(o: JSONObject): Remark {
            val (tally, mine) = felt(o) ?: (emptyMap<String, Int>() to emptySet())
            return Remark(
                id = o.optLong("id"), by = o.optInt("user_id"),
                name = o.str("display_name").ifEmpty { o.str("user_name") }.ifEmpty { o.str("username") }.ifEmpty { "Anggota" },
                avatar = imageUrl(o.str("avatar_url")), text = o.str("text").ifEmpty { o.str("content") }, at = time(o.opt("created_at")),
                plus = o.flag("is_premium"), staff = o.str("role").lowercase() in staffRoles, spoiler = o.flag("is_spoiler"), system = o.flag("is_system"),
                parent = o.optLong("parent_id").takeIf { it > 0 } ?: o.optLong("reply_to_id"),
                parentName = o.str("parent_username").ifEmpty { o.str("reply_to_username") }, quote = o.str("reply_to_text"),
                tally = tally, mine = mine, rich = knows(o), banner = Backdrop.of(o), handle = o.str("username").substringBefore('#'),
            )
        }
    }
}

/**
 * Comments with their answers beneath them, the oldest answer first. An answer to an answer joins the same thread,
 * and one whose parent is gone or not loaded yet stands on its own.
 */
fun threads(all: List<Remark>): List<Pair<Remark, List<Remark>>> {
    val byId = all.associateBy { it.id }
    fun root(m: Remark): Long { var at = m; repeat(20) { at = byId[at.parent]?.takeIf { it.id != at.id } ?: return at.id }; return at.id }
    val roots = all.associate { it.id to root(it) }
    val answers = all.filter { roots[it.id] != it.id }.groupBy { roots[it.id] }
    return all.filter { roots[it.id] == it.id }.map { it to answers[it.id].orEmpty().sortedWith(compareBy({ a -> a.at }, { a -> a.id })) }
}

/** What a chat line shows. Some carry a code instead of words. */
sealed interface Said {
    data class Words(val text: String) : Said
    data class Sticker(val url: String, val id: String = url.substringAfterLast('/').substringBefore('.')) : Said
    /** A ready-made cheer: one big emoji and a shout. */
    data class Cheer(val emoji: String, val shout: String) : Said
    /** Something that happened, told in passing. */
    data class Event(val text: String) : Said
    /** An invitation into a watch party. */
    data class Invite(val code: String, val title: String, val number: Int, val poster: String) : Said
}
private val invite = Regex("\\[WATCH_PARTY:(KP-[A-Z0-9]{6})\\|\\d+\\|([^|\\]]*)\\|(\\d+)[^|\\]]*\\|([^|\\]]*)]")
private val sticker = Regex("^\\[STICKER_U:([a-f0-9]{64})]$")
private val cheer = Regex("^\\[STICKER:([^\\]]+)]$")
private val gift = Regex("^\\[GIVEAWAY_KP:\\d+]$")
private val clan = Regex("^\\[CLAN_BC:\\d+]([\\s\\S]*)$")
/** Where a kept sticker is found, and how it is written in a message. */
fun stickerUrl(id: String) = BASE + "storage/stickers/$id.webp"
fun stickerCode(id: String) = "[STICKER_U:$id]"
fun said(text: String): Said {
    val line = text.trim()
    invite.find(line)?.let { val (code, title, number, poster) = it.destructured; return Said.Invite(code, title, number.toIntOrNull() ?: 1, imageUrl(poster)) }
    sticker.find(line)?.let { return Said.Sticker(stickerUrl(it.groupValues[1])) }
    cheer.find(line)?.let { found ->
        val parts = found.groupValues[1].split('|').map { it.trim() }.filter { it.isNotEmpty() }
        val emoji = parts.firstOrNull { p -> p.codePoints().anyMatch { it > 0x2190 } }.orEmpty()
        val shout = parts.filter { it != emoji }.maxByOrNull { p -> p.count { it.isUpperCase() } }.orEmpty()
        return Said.Cheer(emoji.ifEmpty { "✨" }, shout)
    }
    if (gift.matches(line)) return Said.Event("Membagikan giveaway Plus")
    clan.find(line)?.let { found -> return found.groupValues[1].trim().let { if (it.isEmpty()) Said.Event("Siaran klan") else Said.Words(it) } }
    return Said.Words(text)
}
/** One line for a quote or a heading. */
fun brief(text: String): String = when (val s = said(text)) {
    is Said.Words -> s.text.replace("||", "").replace(Regex("\\s+"), " ").trim()
    is Said.Sticker -> "Stiker"
    is Said.Cheer -> "${s.emoji} ${s.shout}".trim()
    is Said.Event -> s.text
    is Said.Invite -> "Undangan nonton bareng ${s.title}".trim()
}

/** Whoever is signed in, as far as it matters for what they may take down. The server checks it again. */
data class Me(val id: Int = -1, val role: String = "", val plus: Boolean = false, val handle: String = "") {
    val signed get() = id > 0
    val staff get() = role.lowercase() in setOf("admin", "dev", "developer")
    fun mayRemove(m: Remark) = signed && (m.by == id || staff)
    /** The server's own rule: Plus members and staff open rooms, everyone may join one. */
    val mayHost get() = signed && (plus || staff)
}
