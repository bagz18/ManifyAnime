package com.zax.manifyanime.data

import org.json.JSONObject

/** The last episode of an anime that can be played. [asked] is the number this phone knows the anime by, which an older entry may still use. */
data class Arrival(val asked: Int, val watch: Watch) {
    companion object {
        fun of(o: JSONObject) = Arrival(o.optInt("asked"), Watch.of(o))
        fun list(root: JSONObject): List<Arrival> = root.rows().map { of(it) }.filter { it.asked > 0 && it.watch.anime > 0 && it.watch.number > 0 }
    }
}

/**
 * What is worth telling. An anime seen for the first time only sets the mark, so nobody is told about episodes that were there all along.
 * Nor is anyone told about an episode they have already begun.
 */
fun arrivals(known: Map<Int, Int>, now: List<Arrival>, seen: Set<Int>): List<Arrival> =
    now.filter { a -> known[a.asked]?.let { a.watch.number > it } == true && a.watch.episode !in seen }.distinctBy { it.watch.anime }

/** The marks after a look. They only ever go up, because an episode can be taken down for a day and come back. */
fun marked(known: Map<Int, Int>, now: List<Arrival>): Map<Int, Int> = known + now.associate { it.asked to maxOf(it.watch.number, known[it.asked] ?: 0) }

/** A newer version of this app, as the owner has announced it. */
data class Release(val code: Int, val name: String, val notes: String, val url: String, val size: Long) {
    companion object {
        /** Nothing when there is none, or when the file would come from anywhere but the app's own server. */
        fun of(root: JSONObject): Release? = root.optJSONObject("data")?.let { o ->
            Release(o.optInt("version_code"), o.str("version_name"), o.str("notes"), o.str("download_url"), o.optLong("size_bytes"))
        }?.takeIf { it.code > 0 && it.name.isNotEmpty() && it.url.startsWith(BASE + "storage/manify/") && it.url.endsWith(".apk") }
    }
}

private val call = Regex("(?<![A-Za-z0-9_])@([A-Za-z0-9_.]{3,32})")
/** Where people are called by name in a line, without the full stop that ends a sentence. */
fun calls(text: String): List<Pair<IntRange, String>> = call.findAll(text).map { m ->
    val name = m.groupValues[1].trimEnd('.'); m.range.first..m.range.first + name.length to name
}.filter { it.second.length >= 3 }.toList()
/** The name being typed right before the cursor, or null when none is. */
fun calling(text: String, at: Int): String? = Regex("(?:^|[^A-Za-z0-9_])@([A-Za-z0-9_.]{0,32})$").find(text.take(at))?.groupValues?.get(1)
/** Only such names reach anyone: the server looks for letters, digits, dots and underscores. */
fun callable(handle: String) = Regex("[A-Za-z0-9_.]{3,32}").matches(handle)

/** Something somebody asked the team to look at. */
data class Complaint(val id: Int, val kind: String, val author: String, val authorId: Int, val text: String, val reason: String, val by: String, val at: Long, val there: Boolean) {
    /** Where the decision goes, and what it is called there. */
    val route get() = if (kind == "comment") "devcp/reports/comment/$id/action" else "devcp/chat-reports/$id"
    val remove get() = if (kind == "comment") "delete_comment" else "delete"
    companion object {
        fun chat(o: JSONObject) = Complaint(o.optInt("id"), o.str("kind"), o.str("author_name"), o.optInt("author_id"), o.str("text"), o.str("reason"), o.str("reporter_name"), time(o.opt("created_at")), o.optBoolean("still_there", true))
        fun comment(o: JSONObject) = Complaint(o.optInt("id"), "comment", o.str("comment_author"), 0, o.str("comment_text"), o.str("reason"), o.str("reporter_name"), time(o.opt("created_at")), !o.flag("is_comment_deleted"))
    }
}
