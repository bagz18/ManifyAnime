package com.zax.manifyanime.data

import org.json.JSONObject

/** How close two friends are. The server works it out from what they did together, so nothing here can drift. */
data class Bond(
    val level: Int, val name: String, val points: Int, val from: Int, val next: Int,
    val messages: Int = 0, val together: Int = 0, val anime: Int = 0, val days: Int = 0,
) {
    /** How much of this level is behind them. The highest level is always full. */
    val share: Float get() = if (next <= from) 1f else ((points - from).toFloat() / (next - from)).coerceIn(0f, 1f)
    /** What it was made of, the largest part first, leaving out what never happened. */
    val story: String get() = listOf(together to "hari nobar", anime to "anime yang sama", messages to "pesan", days to "hari berteman")
        .filter { it.first > 0 }.joinToString(", ") { "${it.first} ${it.second}" }
    companion object {
        fun of(o: JSONObject?): Bond? = o?.takeIf { it.optInt("level") > 0 }?.let {
            Bond(it.optInt("level"), it.str("name"), it.optInt("points"), it.optInt("from"), it.optInt("next"), it.optInt("messages"), it.optInt("together"), it.optInt("anime"), it.optInt("days"))
        }
    }
}

/** Anyone with an account, as others may see them. */
data class Person(
    val id: Int, val name: String, val handle: String = "", val tag: String = "", val avatar: String = "", val bio: String = "",
    val plus: Boolean = false, val staff: Boolean = false, val level: Int = 0, val anime: Int = 0, val minutes: Int = 0,
    /** "friends", "requested", "incoming", "none", "self", or nothing for guests. */
    val relation: String = "", val bond: Bond? = null, val banner: Backdrop? = null, val online: Boolean = false,
) {
    /** What someone else types to find this person, for example raka#00005. */
    val call get() = handle + tag
    fun toJson(): JSONObject = json("id" to id, "name" to name, "username" to handle, "avatar_url" to avatar, "is_premium" to plus)
    companion object {
        /** The account that answers for the team. It is a desk, not a person. */
        const val DESK = 999_999
        fun of(o: JSONObject): Person {
            val id = o.optInt("id").takeIf { it > 0 } ?: o.optInt("partner_id")
            return Person(
                id, if (id == DESK) "Admin Manify" else o.str("name").trim().ifEmpty { o.str("display_name").trim() }.ifEmpty { o.str("username") }.ifEmpty { "Anggota" },
                o.str("username"), o.str("tag"), imageUrl(o.str("avatar_url")), o.str("bio").trim(), o.flag("is_premium"), o.str("role").lowercase() in setOf("admin", "dev", "developer", "cs"),
                o.optInt("level"), o.optInt("total_anime_watched"), o.optInt("total_minutes_watched"), o.str("relation"), Bond.of(o.optJSONObject("affinity")), Backdrop.of(o), o.flag("online"),
            )
        }
    }
}

/** One conversation in the inbox. */
data class Conversation(val who: Person, val last: String, val at: Long, val unread: Int) {
    companion object {
        fun of(o: JSONObject) = Conversation(Person.of(o), if (o.isNull("last_message_at")) "" else brief(o.str("last_message")), time(o.opt("last_message_at")), o.optInt("unread_count"))
    }
}

/** The room two people share, whoever of them opens it. */
fun roomOf(a: Int, b: Int) = "dm:${minOf(a, b)}_${maxOf(a, b)}"
