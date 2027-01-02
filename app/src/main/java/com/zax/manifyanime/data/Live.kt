package com.zax.manifyanime.data

import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** An open line to one room of the server. */
interface Line { fun say(message: JSONObject); fun close() }
/** Opens a line. [hear] gets every message, and null when the line is gone. */
fun interface Wire { fun open(room: String, ticket: String, hear: (JSONObject?) -> Unit): Line }

class Socket : Wire {
    private val client by lazy { OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).pingInterval(20, TimeUnit.SECONDS).build() }
    override fun open(room: String, ticket: String, hear: (JSONObject?) -> Unit): Line {
        val url = BASE + "ws/chat/" + Uri.encode(room) + if (ticket.isEmpty()) "" else "?ticket=" + Uri.encode(ticket)
        val socket = client.newWebSocket(Request.Builder().url(url).header("User-Agent", AGENT).build(), object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) { runCatching { JSONObject(text) }.onSuccess(hear) }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(1000, null); hear(null) }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = hear(null)
        })
        return object : Line {
            override fun say(message: JSONObject) { socket.send(message.toString()) }
            override fun close() { socket.close(1000, null) }
        }
    }
}

/** Someone who is writing at this moment. */
data class Typist(val id: Int, val name: String, val avatar: String, val plus: Boolean, val until: Long)
fun writing(people: List<Typist>): String = when (people.size) {
    0 -> ""
    1 -> "${people[0].name} sedang mengetik"
    2 -> "${people[0].name} dan ${people[1].name} sedang mengetik"
    else -> "${people[0].name} dan ${people.size - 1} lainnya sedang mengetik"
}

/** One room while its page is open. What others say arrives by itself, and so does the news that they are writing. */
@Stable
class Room(private val core: Core, val name: String) {
    var typists by mutableStateOf<List<Typist>>(emptyList()); private set
    /** True while the line is up. Without it the page has to ask every few seconds. */
    var linked by mutableStateOf(false); private set
    private var line: Line? = null
    private var told = 0L

    /** Holds the line until cancelled, and opens it again when it drops. */
    suspend fun live(hear: (JSONObject) -> Unit): Unit = coroutineScope {
        // Whoever closes the app in the middle of a word must not be writing forever
        launch { while (true) { delay(600); val now = SystemClock.elapsedRealtime(); if (typists.any { it.until < now }) typists = typists.filter { it.until >= now } } }
        var tries = 0
        while (true) {
            val ticket = if (!core.session.signed.value) "" else try { core.net.call("auth/ws-ticket", JSONObject()).str("ticket") } catch (e: CancellationException) { throw e } catch (_: Exception) { "" }
            val heard = Channel<JSONObject?>(Channel.UNLIMITED)
            val open = core.wire.open(name, ticket) { heard.trySend(it) }
            line = open
            try {
                for (m in heard) {
                    if (m == null) break
                    when (m.str("type")) {
                        "connected" -> { linked = true; tries = 0 }
                        "typing" -> note(m)
                        else -> hear(m)
                    }
                }
            } finally { open.close(); line = null; linked = false; told = 0; typists = emptyList() }
            delay(1500L shl tries.coerceAtMost(4)); tries++
        }
    }
    private fun note(m: JSONObject) {
        val u = m.optJSONObject("user") ?: return; val id = u.optInt("id"); if (id in core.blocked) return
        if (!m.optBoolean("on", true)) { spoke(id); return }
        val one = Typist(id, u.str("name").ifEmpty { "Seseorang" }, imageUrl(u.str("avatar_url")), u.flag("is_premium"), SystemClock.elapsedRealtime() + 4500)
        typists = if (typists.any { it.id == id }) typists.map { if (it.id == id) one else it } else typists + one
    }
    /** Saying it ends the writing. */
    fun spoke(id: Int) { if (typists.any { it.id == id }) typists = typists.filter { it.id != id } }

    /** Called with every change of the field. The others hear of it every two seconds at most, and once more when the field is empty again. */
    fun typed(text: String) {
        val now = SystemClock.elapsedRealtime()
        if (text.isBlank()) { if (told > 0) { told = 0; say(false) } } else if (now - told > 2000) { told = now; say(true) }
    }
    private fun say(on: Boolean) { line?.say(json("type" to "typing", "room" to name, "on" to on)) }
}
