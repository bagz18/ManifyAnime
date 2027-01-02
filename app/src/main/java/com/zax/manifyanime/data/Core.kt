package com.zax.manifyanime.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException

data class Load(val body: JSONObject? = null, val at: Long = 0, val busy: Boolean = false, val error: String? = null)

/** Addresses of videos run out after a while, so prepared ones are only good for some minutes. */
private const val FRESH = 8 * 60_000L

/** Everything that outlives a screen. All state is touched on the main thread; blocking work is inside the transport. */
class Core(app: Context, transport: Transport? = null) {
    /** Test doubles for the server answer on both ways. */
    val wire: Wire = transport as? Wire ?: Socket()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val session = Session(app)
    val store = Store(app)
    val net: Transport = transport ?: Http(session)
    val shelf = Shelf(app)
    val notices = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val me = MutableStateFlow<JSONObject?>(null)
    /** Counts returns to the foreground, so visible screens can refresh what went stale. */
    val wakes = MutableStateFlow(0)
    /** What a tapped tile already knew, shown on the next screen while the full page loads. */
    val seeds = HashMap<Int, Anime>()
    private val pages = LinkedHashMap<String, MutableStateFlow<Load>>(32, .75f, true)
    private var generation = 0
    private var leaving = false
    private val sending = Mutex()
    /** People whose words are not shown here. The server keeps the list and leaves them out by itself; this is for what arrives live. */
    var blocked by mutableStateOf<Set<Int>>(emptySet()); private set
    private var blocksAt = 0L
    /** An anime that a notification was tapped for. */
    val wanted = MutableStateFlow(0)

    init {
        store.open(session.account)
        // Back online: visible screens fill themselves and waiting progress is sent.
        runCatching {
            app.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { scope.launch { awake() } }
            })
        }
        scope.launch {
            var was = session.signed.value
            session.signed.collect { now ->
                if (now == was) return@collect
                if (!now && !leaving) say("Sesi berakhir. Masuk lagi untuk melanjutkan.")
                was = now; leaving = false; generation++; me.value = null
                pages.values.forEach { it.value = Load() }
                blocked = emptySet(); blocksAt = 0; ready.clear()
                store.open(session.account)
                syncHistory(); syncBlocks()
            }
        }
    }

    fun say(text: String) { notices.tryEmit(text) }
    fun awake() { wakes.value++; syncHistory(); syncBlocks() }

    private fun syncBlocks() {
        if (!session.signed.value || System.currentTimeMillis() - blocksAt < 600_000) return
        blocksAt = System.currentTimeMillis(); val born = generation
        scope.launch {
            val reply = try { net.call("blocks") } catch (e: CancellationException) { throw e } catch (_: Exception) { blocksAt = 0; return@launch }
            if (born == generation) blocked = reply.rows().map { it.optInt("id") }.toSet()
        }
    }
    /** Blocks someone or takes it back. Everything that lists people is asked for again. */
    fun block(id: Int, name: String, on: Boolean, done: () -> Unit = {}) = act("users/$id/block", if (on) JSONObject() else null, if (on) "POST" else "DELETE") {
        blocked = if (on) blocked + id else blocked - id
        say(if (on) "$name diblokir" else "Blokir $name dibuka")
        pages.keys.filter { it == "blocks" || it == "friends" || it.startsWith("users/$id/") || it.startsWith("messages/") || it.startsWith("chat/") }.forEach { refresh(it, 0) }
        done()
    }

    /** Shared response: in memory so going back is instant, optionally on disk so a cold start is too. */
    fun page(route: String): MutableStateFlow<Load> {
        pages[route]?.let { return it }
        if (pages.size > 48) pages.entries.firstOrNull { it.value.subscriptionCount.value == 0 }?.key?.let { pages.remove(it) }
        return MutableStateFlow(Load()).also { pages[route] = it }
    }
    fun refresh(route: String, maxAge: Long = 90_000, keep: Boolean = false) {
        val flow = page(route); val born = generation
        if (flow.value.busy || flow.value.body != null && System.currentTimeMillis() - flow.value.at < maxAge) return
        flow.value = flow.value.copy(busy = true, error = null)
        scope.launch {
            if (keep && flow.value.body == null) {
                val old = withContext(Dispatchers.IO) { store.cached(route) }
                if (old != null && born == generation) flow.value = flow.value.copy(body = old)
            }
            val result = runCatching { patiently(route) }
            (result.exceptionOrNull() as? CancellationException)?.let { throw it }
            if (born != generation) return@launch
            result.onSuccess { body ->
                flow.value = Load(body, System.currentTimeMillis())
                if (keep) withContext(Dispatchers.IO) { store.cache(route, body.toString()) }
            }.onFailure { flow.value = flow.value.copy(busy = false, error = it.told()) }
        }
    }

    /** A dropped connection often returns within seconds, so a page asks three times before giving up. */
    private suspend fun patiently(route: String): JSONObject {
        for (wait in longArrayOf(800, 2500)) try { return net.call(route) } catch (e: Told) { throw e } catch (_: IOException) { delay(wait) }
        return net.call(route)
    }

    /** Runs a request started by a tap and reports failure as a short notice. */
    fun act(route: String, body: JSONObject? = null, method: String = if (body == null) "GET" else "POST", failed: () -> Unit = {}, done: (JSONObject) -> Unit) {
        scope.launch {
            runCatching { net.call(route, body, method) }.onSuccess(done).onFailure {
                if (it is CancellationException) throw it
                say(it.told()); failed()
            }
        }
    }

    fun callback(uri: Uri?) {
        val payload = try { session.callback(uri) ?: return } catch (e: Told) { say(e.told()); return }
        scope.launch {
            runCatching {
                val token = net.call("auth/exchange", payload).getString("token")
                withContext(Dispatchers.IO) { session.remember(token) }
            }.onSuccess { say("Berhasil masuk") }.onFailure { if (it is CancellationException) throw it; say(it.told()) }
        }
    }
    fun logout() {
        leaving = true
        scope.launch { runCatching { net.call("auth/logout", JSONObject()) }; session.forget() }
    }

    fun record(item: Watch, upload: Boolean) {
        if (item.seconds <= 0) return
        val now = item.copy(updated = System.currentTimeMillis(), party = "", host = false)
        store.record(now)
        if (session.signed.value) {
            store.queue(session.account, json("anime_id" to now.anime, "episode_id" to now.episode, "progress_seconds" to now.seconds, "duration_seconds" to now.length))
            if (upload) flush()
        }
    }
    /** Sends queued progress. Whatever fails stays queued for the next save or app start. */
    private fun flush() {
        if (!session.signed.value || !sending.tryLock()) return
        scope.launch {
            try {
                val account = session.account
                for (body in store.queued(account)) {
                    if (account != session.account) break
                    val result = runCatching { net.call("user/history", body) }
                    (result.exceptionOrNull() as? CancellationException)?.let { throw it }
                    if (result.isFailure) break
                    store.sent(account, body)
                }
            } finally { sending.unlock() }
        }
    }
    fun syncHistory() {
        if (!session.signed.value) return
        flush()
        scope.launch {
            val account = session.account
            val reply = runCatching { net.call("user/history") }.getOrNull() ?: return@launch
            if (account == session.account) store.keep(merge(store.history.value, reply.rows().map { Watch.of(it) }))
        }
    }

    private class Ready(val at: Long, val work: Deferred<List<Stream>?>)
    private val ready = LinkedHashMap<Int, Ready>()
    /** Asks for the addresses of an episode that is likely to be played next, so that they are there when it is. Never for guests, whom it would cost a key. */
    fun prepare(w: Watch) {
        if (!session.signed.value || shelf.has(w.episode) || ready[w.episode]?.let { System.currentTimeMillis() - it.at < FRESH } == true) return
        if (ready.size > 5) ready.remove(ready.keys.first())
        ready[w.episode] = Ready(System.currentTimeMillis(), scope.async { try { net.streams(w.anime, w.episode) } catch (e: CancellationException) { throw e } catch (_: Exception) { null } })
    }
    fun stale(episode: Int) { ready.remove(episode) }
    /** The prepared addresses if they are fresh, each used once, or else new ones. */
    suspend fun sources(w: Watch): List<Stream> =
        ready.remove(w.episode)?.takeIf { System.currentTimeMillis() - it.at < FRESH }?.work?.await()?.takeIf { it.isNotEmpty() } ?: net.streams(w.anime, w.episode)

    /** Picks up where the person stopped, unless the episode was already finished. */
    fun resume(item: Watch): Watch {
        if (item.party.isNotEmpty()) return item
        val past = store.history.value.firstOrNull { it.episode == item.episode } ?: return item.copy(seconds = 0)
        return item.copy(seconds = if (unfinished(past.seconds, past.length)) past.seconds else 0, length = past.length)
    }
}
