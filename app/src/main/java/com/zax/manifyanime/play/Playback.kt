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
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.MediaSession
import com.zax.manifyanime.data.Core
import com.zax.manifyanime.data.Detail
import com.zax.manifyanime.data.Stream
import com.zax.manifyanime.data.Told
import com.zax.manifyanime.data.USUAL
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
import kotlinx.coroutines.withTimeoutOrNull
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

private fun gone(error: Throwable?) = (error as? HttpDataSource.InvalidResponseCodeException)?.let { gone(it.responseCode) } == true

/** A host that refuses will refuse again, and one that is gone stays gone, so the next address gets its turn at once instead of after three more tries. */
@OptIn(UnstableApi::class)
private object Brisk : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(info: LoadErrorHandlingPolicy.LoadErrorInfo): Long =
        if (refusal(info.exception) != null || gone(info.exception)) C.TIME_UNSET else super.getRetryDelayMsFor(info)
}

/** One picture on screen and how much of it shows. */
data class Layer(val player: ExoPlayer, val alpha: Float)

/** One viewing session: sources, progress, the next episode and watch-party sync. Lives as long as the player screen. */
@OptIn(UnstableApi::class)
@Stable
class Playback(private val context: Context, private val core: Core, parent: CoroutineScope, first: Watch) : Player.Listener {
    private val scope = CoroutineScope(parent.coroutineContext + SupervisorJob(parent.coroutineContext[Job]))
    private val sound = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build()
    /** Only the player that is heard asks for the sound. A little less than usual has to be loaded before it starts. */
    private fun build(heard: Boolean) = ExoPlayer.Builder(context).setAudioAttributes(sound, heard).setHandleAudioBecomingNoisy(heard)
        .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(50_000, 50_000, 700, 1_500).build()).build()
    /** The one in charge. It is replaced by another when the quality changes. */
    var player by mutableStateOf(build(true)); private set
    /** Gets the new quality ready, unseen and unheard, while the other one plays on. */
    private var heir by mutableStateOf<ExoPlayer?>(null)
    /** Still visible underneath until the new picture has come through by [fade]. */
    private var elder by mutableStateOf<ExoPlayer?>(null)
    private var fade by mutableFloatStateOf(1f)
    /** The lowest first. A picture that is fully clear would not be drawn at all, so a waiting one keeps a trace. */
    val layers: List<Layer> get() = listOfNotNull(elder?.let { Layer(it, 1f) }, Layer(player, if (elder != null) fade.coerceAtLeast(.004f) else 1f), heir?.let { Layer(it, .004f) })
    /** The quality that is being made ready, empty most of the time. */
    var turning by mutableStateOf(""); private set
    private var change: Job? = null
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
    private var scouts: Job? = null
    /** Hosts that have answered since this episode was opened. */
    private val proven = mutableSetOf<String>()
    private var wants by mutableStateOf(first.playing)
    /** Somebody is watching: it plays, or would if enough of it had arrived. Leaving at such a moment still takes the window along. */
    val running get() = playing || waiting && wants && phase == Phase.Ready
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
    /** A host who was away for a moment. The room went on meanwhile, so they catch up with it instead of pulling it back. */
    private var returning = false

    val inParty get() = item.party.isNotEmpty()
    /** A guest in someone else's room: the host drives. */
    val following get() = inParty && !item.host
    /** Whoever may change the episode: anyone alone, and in a room its host. */
    val steers get() = !following

    init {
        player.addListener(this)
        open(item)
        scope.launch { while (true) { tick(); delay(if (playing) 250 else 500) } }
        scope.launch { while (true) { delay(4000); if (inParty && !asleep) follow() } }
    }

    /** A saved copy on the phone plays first, which costs no data and works without a connection. [online] passes it over. */
    fun open(next: Watch, online: Boolean = false) {
        save(true)
        job?.cancel(); change?.cancel(); scouts?.cancel(); proven.clear()
        player.stop(); player.clearMediaItems()
        val moved = next.episode != item.episode
        // A room moves on together with its host, and everyone begins the new episode at its start
        item = if (inParty && item.host && next.party.isEmpty() && next.anime == item.anime) next.copy(party = item.party, host = true, seconds = if (moved) 0 else next.seconds) else next
        streams = emptyList(); active = 0; dead.clear(); started = false; waiting = true; stepped = false; lost = false; fault = 0
        savedAt = -1; sentAt = -1; buffered = 0
        position = item.seconds * 1000L; duration = item.length * 1000L
        phase = Phase.Loading
        if (moved) tell("pause") // the others open it too, and wait until the host's picture is there
        job = scope.launch {
            val kept = if (online) null else core.shelf.file(next.episode)
            if (kept != null) { streams = listOf(kept); aim = kept.lines; load(0, position); return@launch }
            val result = runCatching { core.sources(next) }
            (result.exceptionOrNull() as? CancellationException)?.let { throw it }
            result.onSuccess { found ->
                streams = found
                if (found.isEmpty()) phase = Phase.Failed("Video episode ini belum tersedia.")
                else { aim = wish(found); load(best(), position); scout(found) }
            }.onFailure { lost = it !is Told; phase = Phase.Failed(it.told()) }
        }
    }

    /** While the first address loads, the other hosts are asked at the same time, so a dead one costs a moment instead of a row of waits. */
    private fun scout(found: List<Stream>) {
        val some = found.distinctBy { it.host }.take(8)
        if (some.size < 2) return
        scouts = scope.launch {
            some.forEach { s ->
                launch {
                    when (answers(s)) {
                        true -> { proven += s.host; trouble.remove(s.host) }
                        false -> {
                            trouble[s.host] = SystemClock.elapsedRealtime()
                            if (phase == Phase.Loading && streams.getOrNull(active)?.host == s.host && found === streams) failed()
                        }
                        null -> {}
                    }
                }
            }
        }
    }

    /**
     * Hosts compare the name an app goes by with the way it connects, and turn away a phone that calls itself Chrome on Windows.
     * So the phone goes by its own name first. [pose] uses the suggested one, for a host that insists on it.
     */
    private fun load(index: Int, at: Long, hls: Boolean = false, pose: Boolean = false) {
        change?.cancel()
        active = index; asHls = hls; posed = pose; waiting = true; phase = Phase.Loading; since = SystemClock.elapsedRealtime()
        player.setMediaSource(source(streams[index], hls, pose), at.coerceAtLeast(0))
        player.setPlaybackSpeed(speed)
        player.playWhenReady = wants && !asleep
        player.prepare()
    }
    private fun source(s: Stream, hls: Boolean, pose: Boolean): MediaSource {
        val http = DefaultHttpDataSource.Factory().setConnectTimeoutMs(8_000).setReadTimeoutMs(20_000)
        if (pose) http.setUserAgent(s.agent)
        http.setDefaultRequestProperties(s.manners)
        val media = MediaItem.Builder().setUri(Uri.parse(s.url)).setMimeType(if (hls) MimeTypes.APPLICATION_M3U8 else mimeOf(s.url, s.format))
            .setMediaMetadata(MediaMetadata.Builder().setTitle(item.title).setArtist("Episode ${item.number}").setArtworkUri(item.poster.takeIf { it.isNotEmpty() }?.let(Uri::parse)).build()).build()
        return DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http)).setLoadErrorHandlingPolicy(Brisk).createMediaSource(media)
    }

    /** What to aim for: the quality chosen before, or else the usual one. */
    private fun wish(all: List<Stream>): Int {
        val asked = core.store.quality
        return all.firstOrNull { it.quality == asked }?.lines ?: asked.filter { it.isDigit() }.toIntOrNull() ?: USUAL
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
    fun retry() { core.stale(item.episode); open(now()) }
    private fun now() = item.copy(seconds = (position / 1000).toInt(), length = (duration / 1000).toInt())
    fun choose(quality: String) {
        val lines = streams.firstOrNull { it.quality == quality }?.lines ?: return
        core.store.quality = quality; aim = lines; dead.clear(); change?.cancel()
        // With nothing running there is nothing to keep, and the last seconds are not worth the trouble.
        if (phase != Phase.Ready || duration - position < 8_000) load(best(), position)
        else if (quality != this.quality) change = scope.launch { relay(quality) }
    }

    /** Gets [quality] ready behind the running picture and lets it take over at the same moment, so nothing stops and the picture simply turns sharper, or softer. */
    private suspend fun relay(quality: String) {
        turning = quality
        val tried = mutableSetOf<Int>(); var mine: ExoPlayer? = null
        try {
            while (true) {
                val index = pick(streams, aim, tried, troubled())?.takeIf { streams[it].quality == quality } ?: break
                tried += index
                for (pose in if (streams[index].agent != null) listOf(false, true) else listOf(false)) {
                    val next = build(false); mine = next; heir = next
                    if (ready(next, source(streams[index], false, pose))) { mine = null; takeOver(next, index, pose); return }
                    val refused = refusal(next.playerError?.cause) != null
                    heir = null; mine = null; next.release()
                    if (!refused) break
                }
                trouble[streams[index].host] = SystemClock.elapsedRealtime()
            }
            core.say("$quality belum bisa dimuat. Tetap di ${this.quality}.")
        } finally { mine?.let { if (heir === it) heir = null; it.release() }; turning = "" }
    }

    /** True once [next] runs in step with the picture on screen, or stands on the same frame when that one is paused. */
    private suspend fun ready(next: ExoPlayer, source: MediaSource): Boolean {
        val pace = player.playbackParameters.speed; var lead = 2_000L; var seen = false
        fun goal() = player.currentPosition + if (player.isPlaying) (lead * pace).toLong() else 0L
        next.addListener(object : Player.Listener { override fun onRenderedFirstFrame() { seen = true } })
        next.volume = 0f; next.setPlaybackSpeed(pace); next.setMediaSource(source, goal()); next.prepare()
        val end = SystemClock.elapsedRealtime() + 30_000
        while (SystemClock.elapsedRealtime() < end) {
            if (next.playerError != null || next.playbackState == Player.STATE_ENDED) return false
            if (next.playbackState != Player.STATE_READY) { delay(25); continue }
            val gap = next.currentPosition - player.currentPosition
            if (!player.isPlaying) {
                if (abs(gap) < 40) { withTimeoutOrNull(900) { while (!seen) delay(15) }; return true }
                next.seekTo(player.currentPosition); delay(25); continue
            }
            // That moment has gone by, or the person jumped elsewhere: aim again, further ahead.
            if (gap < 60 || gap > lead * pace + 3_000) { lead = (lead * 17 / 10).coerceAtMost(14_000); next.seekTo(goal()); delay(25); continue }
            if (gap > 150) { delay(((gap - 110) / pace).toLong().coerceIn(10, 200)); continue }
            next.playWhenReady = true
            val from = next.currentPosition
            if (withTimeoutOrNull(1_500) { while (!next.isPlaying || next.currentPosition < from + 60) delay(10); true } != null && inStep(next, pace)) {
                withTimeoutOrNull(900) { while (!seen) delay(15) }
                return true
            }
            next.playWhenReady = false
        }
        return false
    }
    /** Closes the last few hundredths of a second while nobody sees or hears it. */
    private suspend fun inStep(next: ExoPlayer, pace: Float): Boolean {
        repeat(8) {
            if (!player.isPlaying || !next.isPlaying) return false
            val off = next.currentPosition - player.currentPosition
            if (abs(off) <= 40 * pace) return true
            val time = (abs(off) * 5 / pace).toLong().coerceIn(150, 900)
            next.setPlaybackSpeed(pace * (1 - off / (time * pace)).coerceIn(.75f, 1.25f)); delay(time); next.setPlaybackSpeed(pace); delay(120)
        }
        return false
    }
    private fun takeOver(next: ExoPlayer, index: Int, pose: Boolean) {
        val old = player
        old.removeListener(this)
        next.playWhenReady = old.playWhenReady
        fade = 0f; elder = old; heir = null; player = next
        active = index; posed = pose; asHls = false
        next.addListener(this); session.player = next
        playing = next.isPlaying; waiting = next.playbackState == Player.STATE_BUFFERING; onVideoSizeChanged(next.videoSize)
        trouble.remove(streams[index].host)
        // The sound changes hands first: the old one gives it up, or Android would pause it.
        old.setAudioAttributes(sound, false); old.setHandleAudioBecomingNoisy(false)
        next.setAudioAttributes(sound, true); next.setHandleAudioBecomingNoisy(true)
        scope.launch {
            try {
                for (i in 1..6) { next.volume = i / 6f; old.volume = 1 - i / 6f; delay(18) }
                val begin = SystemClock.uptimeMillis()
                while (fade < 1f) { val t = ((SystemClock.uptimeMillis() - begin) / 650f).coerceIn(0f, 1f); fade = t * t * (3 - 2 * t); delay(12) }
            } finally { next.volume = 1f; fade = 1f; if (elder === old) elder = null; old.release() }
        }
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
            position = player.currentPosition; if (player.duration != C.TIME_UNSET) duration = player.duration
            streams.getOrNull(active)?.let { trouble.remove(it.host) }
            if (fresh && item.host) tell(if (wants) "play" else "pause")
        } else if (playbackState == Player.STATE_ENDED && started) {
            position = duration; save(true)
            // The room waits at the end, or the server would send the others on without their host
            if (following) scope.launch { follow() } else { phase = Phase.Ended; tell("pause") }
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
        } else if (phase == Phase.Loading && streams.isNotEmpty() && !asleep) {
            // Silence is borne for long, unless another host of the same quality has answered meanwhile and this one has not
            val s = streams[active]; val better = s.host !in proven && streams.withIndex().any { (i, o) -> i !in dead && o.host in proven && o.lines == s.lines }
            if (now - since > if (better) 3_500 else 25_000) { fault = 0; failed() }
        }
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

    fun sleep() { change?.cancel(); asleep = true; resumeLater = player.playWhenReady; player.pause(); save(true) }
    fun wake() {
        if (!asleep) return
        asleep = false; returning = item.host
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
        val body = json("action" to action, "position_ms" to position, "duration_ms" to duration, "episode_id" to item.episode, "episode_number" to item.number); val code = item.party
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
        if (item.host) { keepUp(p); return }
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

    /** The host is the clock. Where the room has drifted from it, by a stall for example, it is set right. */
    private fun keepUp(p: JSONObject) {
        val there = p.optInt("episode_id"); val at = p.optLong("position_ms"); val runs = p.str("playback_state") == "playing"
        if (returning) {
            returning = false
            if (there > 0 && there != item.episode) open(item.copy(episode = there, number = p.optInt("episode_number"), seconds = (at / 1000).toInt(), length = 0))
            else if (phase == Phase.Ready && abs(player.currentPosition - at) > 2400) player.seekTo(at)
            return
        }
        when (phase) {
            Phase.Ready -> if (there != item.episode || runs != wants || abs(player.currentPosition - at) > 2400) { position = player.currentPosition; tell(if (wants) "play" else "pause") }
            Phase.Ended -> if (there != item.episode || runs) tell("pause")
            else -> {}
        }
    }

    fun release() {
        save(true)
        released = true
        if (following) part()
        job?.cancel()
        player.removeListener(this); session.release(); player.release()
        scope.cancel() // what is still waiting or fading releases itself
    }

    private companion object {
        /** Hosts that failed, and when. Shared by all episodes, so the next one does not run into the same wall. */
        val trouble = HashMap<String, Long>()
    }
}
