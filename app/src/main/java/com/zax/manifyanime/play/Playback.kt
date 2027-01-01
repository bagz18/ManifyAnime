package com.zax.manifyanime.play

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.MediaSession
import com.zax.manifyanime.data.Core
import com.zax.manifyanime.data.Detail
import com.zax.manifyanime.data.Stream
import com.zax.manifyanime.data.Told
import com.zax.manifyanime.data.Watch
import com.zax.manifyanime.data.finished
import com.zax.manifyanime.data.json
import com.zax.manifyanime.data.pick
import com.zax.manifyanime.data.str
import com.zax.manifyanime.data.told
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.abs

sealed interface Phase {
    data object Loading : Phase
    data object Ready : Phase
    data object Ended : Phase
    data class Failed(val text: String) : Phase
}

/** Works out the container when the address does not say. Null leaves the choice to the player. */
fun mimeOf(url: String, format: String): String? {
    val path = url.substringBefore('?').substringBefore('#').lowercase(); val hint = format.lowercase()
    return when {
        path.endsWith(".m3u8") || "m3u8" in hint || "hls" in hint -> MimeTypes.APPLICATION_M3U8
        path.endsWith(".mpd") || "dash" in hint || "mpd" in hint -> MimeTypes.APPLICATION_MPD
        else -> null
    }
}

/** The answer of a host that turned a request down, null for any other trouble. */
@OptIn(UnstableApi::class)
private fun refusal(error: Throwable?): Int? = (error as? HttpDataSource.InvalidResponseCodeException)?.responseCode?.takeIf { it in 400..499 && it != 408 && it != 429 }

/** A host that refuses will refuse again, so the next address gets its turn at once instead of after three more tries. */
@OptIn(UnstableApi::class)
private object Brisk : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(info: LoadErrorHandlingPolicy.LoadErrorInfo): Long =
        if (refusal(info.exception) != null) C.TIME_UNSET else super.getRetryDelayMsFor(info)
}

/** One viewing session: sources, progress, the next episode and watch-party sync. Lives as long as the player screen. */
@OptIn(UnstableApi::class)
@Stable
class Playback(private val context: Context, private val core: Core, parent: CoroutineScope, first: Watch) : Player.Listener {
    private val scope = CoroutineScope(parent.coroutineContext + SupervisorJob(parent.coroutineContext[Job]))
    val player: ExoPlayer = ExoPlayer.Builder(context)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
        .setHandleAudioBecomingNoisy(true).build()
    /** Lets headphones and the floating window play and pause. */
    private val session = MediaSession.Builder(context, player).setId("manify-${SystemClock.elapsedRealtimeNanos()}").build()

    var item by mutableStateOf(core.resume(first)); private set
    var streams by mutableStateOf<List<Stream>>(emptyList()); private set
    var active by mutableIntStateOf(0); private set
    var phase by mutableStateOf<Phase>(Phase.Loading); private set
    var playing by mutableStateOf(false); private set
    /** Picture has stalled while data arrives. */
    var waiting by mutableStateOf(true); private set
    var position by mutableLongStateOf(item.seconds * 1000L); private set
    var duration by mutableLongStateOf(item.length * 1000L); private set
    var buffered by mutableLongStateOf(0L); private set
    var speed by mutableFloatStateOf(1f); private set
    /** Set once when the room has closed. */
    var over by mutableStateOf<String?>(null); private set
    var detail: Detail? = null
    /** Width of the picture for each unit of height. */
    var shape by mutableFloatStateOf(16f / 9f); private set
    val quality get() = streams.getOrNull(active)?.quality.orEmpty()
    /** Plays from the phone's own storage. */
    val kept get() = streams.getOrNull(active)?.url?.startsWith("content:") == true

    private var job: Job? = null
    private var wants = first.playing
    private var started = false
    /** Sources of this episode that have failed, and the quality to stay close to meanwhile. */
    private val dead = mutableSetOf<Int>()
    private var aim = 0
    private var asHls = false
    private var posed = false
    /** What went wrong last, in a number that can be passed on. */
    private var fault = 0
    private var since = 0L
    private var savedAt = -1; private var sentAt = -1
    private var lastSave = 0L; private var lastSend = 0L
    private var asleep = false; private var resumeLater = false
    private var released = false
    /** The connection dropped, so playback may pick itself up once it returns. */
    var lost = false; private set
    /** A guest who paused for a moment. The host's clock runs on, and is caught up with on return. */
    private var stepped = false

    val inParty get() = item.party.isNotEmpty()
    /** A guest in someone else's room: the host drives. */
    val following get() = inParty && !item.host

    init {
        player.addListener(this)
        open(item)
        scope.launch { while (true) { tick(); delay(if (playing) 250 else 500) } }
        scope.launch { while (true) { delay(4000); if (inParty && !asleep) follow() } }
    }

    /** A saved copy on the phone plays first, which costs no data and works without a connection. [online] passes it over. */
    fun open(next: Watch, online: Boolean = false) {
        save(true)
        job?.cancel()
        player.stop(); player.clearMediaItems()
        item = next; streams = emptyList(); active = 0; dead.clear(); started = false; waiting = true; stepped = false; lost = false; fault = 0
        savedAt = -1; sentAt = -1; buffered = 0
        position = next.seconds * 1000L; duration = next.length * 1000L
        phase = Phase.Loading
        job = scope.launch {
            val kept = if (online) null else core.shelf.file(next.episode)
            if (kept != null) { streams = listOf(kept); aim = kept.lines; load(0, position); return@launch }
            val result = runCatching { core.net.streams(next.anime, next.episode) }
            (result.exceptionOrNull() as? CancellationException)?.let { throw it }
            result.onSuccess { found ->
                streams = found
                if (found.isEmpty()) phase = Phase.Failed("Video episode ini belum tersedia.")
                else { aim = wish(found); load(best(), position) }
            }.onFailure { lost = it !is Told; phase = Phase.Failed(it.told()) }
        }
    }

    /**
     * Hosts compare the name an app goes by with the way it connects, and turn away a phone that calls itself Chrome on Windows.
     * So the phone goes by its own name first. [pose] uses the suggested one, for a host that insists on it.
     */
    private fun load(index: Int, at: Long, hls: Boolean = false, pose: Boolean = false) {
        val s = streams[index]
        active = index; asHls = hls; posed = pose; waiting = true; phase = Phase.Loading; since = SystemClock.elapsedRealtime()
        val http = DefaultHttpDataSource.Factory().setConnectTimeoutMs(12_000).setReadTimeoutMs(20_000)
        if (pose) http.setUserAgent(s.agent)
        http.setDefaultRequestProperties(s.manners)
        val media = MediaItem.Builder().setUri(Uri.parse(s.url)).setMimeType(if (hls) MimeTypes.APPLICATION_M3U8 else mimeOf(s.url, s.format))
            .setMediaMetadata(MediaMetadata.Builder().setTitle(item.title).setArtist("Episode ${item.number}").setArtworkUri(item.poster.takeIf { it.isNotEmpty() }?.let(Uri::parse)).build()).build()
        player.setMediaSource(DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http)).setLoadErrorHandlingPolicy(Brisk).createMediaSource(media), at.coerceAtLeast(0))
        player.setPlaybackSpeed(speed)
        player.playWhenReady = wants && !asleep
        player.prepare()
    }

    /** What to aim for: the quality chosen before, or else no more lines than this screen can show. */
    private fun wish(all: List<Stream>): Int {
        val asked = core.store.quality
        all.firstOrNull { it.quality == asked }?.let { return it.lines }
        val side = context.resources.displayMetrics.let { minOf(it.widthPixels, it.heightPixels) }
        return if (asked.isNotEmpty()) asked.filter { it.isDigit() }.toIntOrNull() ?: side else side.coerceAtLeast(480)
    }
    private fun best() = pick(streams, aim, dead, troubled()) ?: 0
    private fun troubled(): Set<String> { val now = SystemClock.elapsedRealtime(); return trouble.filterValues { now - it < 600_000 }.keys }

    /** Another source at the same moment: the same quality elsewhere if there is one. Gives up after eight. */
    private fun failed() {
        if (kept) { open(now(), online = true); return }
        dead += active
        streams.getOrNull(active)?.let { trouble[it.host] = SystemClock.elapsedRealtime() }
        val next = if (dead.size < 8) pick(streams, aim, dead, troubled()) else null
        if (next != null) load(next, position)
        else { player.stop(); phase = Phase.Failed(if (lost) "Koneksi terputus. Video lanjut sendiri begitu tersambung lagi." else "Video tidak bisa dimuat. Coba lagi, atau pilih kualitas lain." + if (fault != 0) " (kode $fault)" else "") }
    }
    /** Addresses expire, so trying again asks the server for fresh ones. */
    fun retry() = open(now())
    private fun now() = item.copy(seconds = (position / 1000).toInt(), length = (duration / 1000).toInt())
    fun choose(quality: String) {
        aim = streams.firstOrNull { it.quality == quality }?.lines ?: return
        core.store.quality = quality; dead.clear(); load(best(), position)
    }

    fun toggle() {
        if (following) {
            stepped = player.playWhenReady
            if (stepped) player.pause() else { player.playWhenReady = wants; scope.launch { follow() } }
        } else if (phase == Phase.Ended) { seek(0); play() } else if (player.playWhenReady) pause() else play()
    }
    fun play() { wants = true; player.play(); tell("play") }
    fun pause() { wants = false; player.pause(); save(true); tell("pause") }
    fun seek(to: Long) {
        if (following) return
        val at = to.coerceIn(0, if (duration > 0) duration else Long.MAX_VALUE)
        position = at
        if (phase == Phase.Ended) phase = Phase.Ready
        player.seekTo(at); tell("seek")
    }
    fun nudge(by: Long) = seek(position + by)
    fun pace(value: Float) { if (!inParty) { speed = value; player.setPlaybackSpeed(value) } }
    /** Double speed while a finger is held down. */
    fun rush(on: Boolean) { if (!inParty) player.setPlaybackSpeed(if (on) 2f else speed) }

    override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
    /** Keeps up with pauses that came from headphones or the floating window. */
    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (asleep || phase != Phase.Ready || playWhenReady == wants) return
        // A call or unplugged headphones must never be overruled, not even by the host.
        if (following) stepped = !playWhenReady else { wants = playWhenReady; tell(if (wants) "play" else "pause") }
    }
    override fun onPlaybackStateChanged(playbackState: Int) {
        waiting = playbackState == Player.STATE_BUFFERING
        if (playbackState == Player.STATE_READY) {
            val fresh = phase == Phase.Loading
            phase = Phase.Ready; started = true
            streams.getOrNull(active)?.let { trouble.remove(it.host) }
            if (fresh && item.host) tell(if (wants) "play" else "pause")
        } else if (playbackState == Player.STATE_ENDED && started) {
            position = duration; save(true)
            if (following) scope.launch { follow() } else phase = Phase.Ended
        }
    }
    override fun onVideoSizeChanged(videoSize: VideoSize) {
        if (videoSize.width > 0 && videoSize.height > 0) shape = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
    }
    override fun onPlayerError(error: PlaybackException) {
        lost = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED || error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
        val refused = refusal(error.cause); fault = refused ?: error.errorCode
        val unreadable = error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED || error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
        when {
            streams.isEmpty() -> failed()
            refused != null && !posed && streams[active].agent != null -> load(active, position, asHls, true)
            unreadable && !asHls -> load(active, position, true, posed)
            else -> failed()
        }
    }

    private fun tick() {
        val now = SystemClock.elapsedRealtime()
        if (phase == Phase.Ready) {
            position = player.currentPosition
            if (player.duration != C.TIME_UNSET) duration = player.duration
            buffered = player.bufferedPosition
            if (playing && now - lastSave > 10_000) { lastSave = now; val send = now - lastSend > 45_000; if (send) lastSend = now; save(send) }
        } else if (phase == Phase.Loading && streams.isNotEmpty() && now - since > 25_000 && !asleep) { fault = 0; failed() }
    }

    private fun save(send: Boolean) {
        if (!started) return
        val at = (position / 1000).toInt(); val length = (duration / 1000).toInt()
        if (at <= 0 || at == savedAt && (!send || at == sentAt)) return
        savedAt = at; if (send) sentAt = at
        core.record(item.copy(seconds = at, length = length), send)
        val done = finished(at, length)
        if (done && item.episode !in core.store.watched.value) core.store.mark(listOf(item.episode), true)
        core.store.suggest(item.anime, if (done) detail?.beside(item.episode, 1) else null)
    }

    fun sleep() { asleep = true; resumeLater = player.playWhenReady; player.pause(); save(true) }
    fun wake() {
        if (!asleep) return
        asleep = false
        if (resumeLater && wants) player.play()
        if (inParty) scope.launch { follow() }
    }

    // Watch party
    fun host(code: String) { item = item.copy(party = code, host = true); tell(if (player.playWhenReady) "play" else "pause") }
    fun part() {
        val code = item.party; val host = item.host
        if (code.isEmpty()) return
        item = item.copy(party = "", host = false)
        core.scope.launch { runCatching { core.net.call("watch-parties/$code/" + if (host) "disband" else "leave", JSONObject()) } }
    }
    private fun tell(action: String) {
        if (!inParty || !item.host || released) return
        val body = json("action" to action, "position_ms" to position, "duration_ms" to duration); val code = item.party
        core.scope.launch { runCatching { core.net.call("watch-parties/$code/sync", body) } }
    }
    private suspend fun follow() {
        val code = item.party
        val reply = try { core.net.call("watch-parties/$code") } catch (e: CancellationException) { throw e } catch (e: Exception) {
            if (e is Told && e.message.orEmpty().contains("berakhir")) over = e.told()
            return
        }
        val p = reply.optJSONObject("party") ?: return
        if (code != item.party) return
        if (p.str("playback_state") == "ended") { over = "Ruang sudah ditutup."; return }
        if (item.host) return // the host is the clock
        wants = p.str("playback_state") == "playing"
        val moved = p.optInt("episode_id")
        if (moved > 0 && moved != item.episode) {
            open(item.copy(episode = moved, number = p.optInt("episode_number"), seconds = p.optInt("position_ms") / 1000, length = 0))
            return
        }
        if (following && phase == Phase.Ready) {
            if (stepped) return
            val target = p.optLong("position_ms")
            if (abs(player.currentPosition - target) > 2400) player.seekTo(target)
            if (player.playWhenReady != wants) player.playWhenReady = wants
        }
    }

    fun release() {
        save(true)
        released = true
        if (following) part()
        job?.cancel()
        player.removeListener(this); session.release(); player.release()
        scope.cancel()
    }

    private companion object {
        /** Hosts that failed, and when. Shared by all episodes, so the next one does not run into the same wall. */
        val trouble = HashMap<String, Long>()
    }
}
