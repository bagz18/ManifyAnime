package com.zax.manifyanime.play

import android.content.Context
import android.graphics.Rect
import android.view.TextureView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.zax.manifyanime.MainActivity
import com.zax.manifyanime.Manify
import com.zax.manifyanime.data.Core
import com.zax.manifyanime.data.Watch
import com.zax.manifyanime.data.number
import com.zax.manifyanime.ui.Edge
import com.zax.manifyanime.ui.IconAction
import com.zax.manifyanime.ui.Icons
import com.zax.manifyanime.ui.LocalNav
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** The one running video. It belongs to the app and not to the player page, so it plays on in a window while other pages are open. */
@Stable
class Theater(private val app: Context, private val core: Core, private val scope: CoroutineScope) {
    var now by mutableStateOf<Playback?>(null); private set
    /** The corner the window was last put in. */
    var right by mutableStateOf(true)
    var low by mutableStateOf(true)

    /** Carries on with what is already running, or starts something else in its place. */
    fun show(w: Watch): Playback {
        val p = now
        if (p != null && p.item.episode == w.episode && p.item.party == w.party) return p
        if (p != null && !p.inParty && w.party.isEmpty()) { p.open(w); return p }
        close()
        return Playback(app, core, scope, w).also { now = it }
    }
    fun close() { val p = now; now = null; p?.release() }
}
val LocalTheater = staticCompositionLocalOf<Theater> { error("Theater missing") }

/** Keeps the running video going whatever page is open, and shows it in a window on every page but its own. */
@Composable
fun BoxScope.Screening(theater: Theater, activity: MainActivity) { theater.now?.let { p -> key(p) { Running(p, theater, activity) } } }

@Composable
private fun BoxScope.Running(p: Playback, theater: Theater, activity: MainActivity) {
    val core = Manify.core; val nav = LocalNav.current; val view = LocalView.current
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { p.sleep() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { p.wake() }
    LaunchedEffect(p.over) { p.over?.let { core.say(it); if (nav.top.name == "watch") nav.back(); theater.close() } }
    val wakes by core.wakes.collectAsState()
    LaunchedEffect(wakes) { if (p.lost && p.phase is Phase.Failed) p.retry() }
    LaunchedEffect(p.playing) { activity.canFloat = p.playing }
    DisposableEffect(p.playing) { view.keepScreenOn = p.playing; onDispose { view.keepScreenOn = false } }
    DisposableEffect(Unit) { onDispose { activity.canFloat = false } }
    if (nav.top.name != "watch") Window(p, theater, activity)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BoxScope.Window(p: Playback, theater: Theater, activity: MainActivity) {
    val core = Manify.core; val nav = LocalNav.current; val scope = rememberCoroutineScope()
    val floating by activity.floating
    val auto by core.store.autoplay.collectAsState(); val signed by core.session.signed.collectAsState()
    val next = p.detail?.beside(p.item.episode, 1)?.takeIf { !p.inParty }
    // Someone who leaves a video that is over or broken is done with it.
    LaunchedEffect(Unit) { if (p.phase == Phase.Ended || p.phase is Phase.Failed && !p.lost) theater.close() }
    LaunchedEffect(p.phase, p.item.episode) { if (p.phase == Phase.Ended && auto && signed && next != null) { delay(4000); p.open(next) } }

    // Above the navigation bar, and above the line being written in the chat
    val lift = (if (WindowInsets.isImeVisible) 8.dp else 80.dp) + if (nav.top.name == "chat") 72.dp else 0.dp
    BoxWithConstraints(Modifier.matchParentSize().then(if (floating) Modifier.background(Color.Black) else Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(start = Edge, end = Edge, top = 8.dp, bottom = lift))) {
        val density = LocalDensity.current
        val wide = minOf(maxWidth * .58f, 300.dp); val tall = wide * 9f / 16f
        val room = with(density) { Offset(constraints.maxWidth - wide.toPx(), (constraints.maxHeight - tall.toPx()).coerceAtLeast(0f)) }
        val rest = Offset(if (theater.right) room.x else 0f, if (theater.low) room.y else 0f)
        val at = remember { Animatable(rest, Offset.VectorConverter) }
        // It starts as large as it was on its own page and shrinks into the corner.
        val shrink = remember { Animatable(0f) }
        LaunchedEffect(Unit) { shrink.animateTo(1f, tween(340, easing = FastOutSlowInEasing)) }
        LaunchedEffect(rest) { at.animateTo(rest, spring(dampingRatio = .82f, stiffness = Spring.StiffnessMediumLow)) }
        val f = if (floating) 0f else shrink.value
        val width = lerp(maxWidth + if (floating) 0.dp else Edge * 2, wide, f); val corner = RoundedCornerShape(lerp(0.dp, 18.dp, f))
        val name = "${p.item.title} episode ${number(p.item.number)}"
        Box(
            (if (floating) Modifier.fillMaxSize() else Modifier
                .offset { IntOffset(lerp(-Edge.toPx(), at.value.x, f).roundToInt(), lerp(0f, at.value.y, f).roundToInt()) }.size(width, width * 9f / 16f)
                .shadow(14.dp, corner).clip(corner).background(Color.Black)
                .pointerInput(room) {
                    detectDragGestures(
                        onDragEnd = {
                            val x = at.value.x; val y = at.value.y; val away = size.width * .3f
                            if (x < -away || x > room.x + away) theater.close() // pushed off the side
                            else { theater.right = x > room.x / 2; theater.low = y > room.y / 2; scope.launch { at.animateTo(Offset(if (theater.right) room.x else 0f, if (theater.low) room.y else 0f), spring(dampingRatio = .78f, stiffness = Spring.StiffnessMediumLow)) } }
                        },
                    ) { change, move -> change.consume(); scope.launch { at.snapTo(at.value + move) } }
                }
                .clickable(onClickLabel = "Perbesar") { nav.open("watch", p.item.toJson().toString()) })
                .semantics { contentDescription = "Video $name" }
                .onGloballyPositioned { val r = it.boundsInWindow(); activity.frame = Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt()) },
        ) {
            AndroidView(
                { TextureView(it).also(p.player::setVideoTextureView) }, Modifier.align(Alignment.Center).aspectRatio(p.shape, p.shape < 16f / 9f), onRelease = { p.player.clearVideoTextureView(it) },
            )
            if (!floating && f > .9f) {
                val ground = Color.Black.copy(.58f); val spot = Modifier.padding(6.dp)
                IconAction(Icons.Close, "Tutup video", spot.align(Alignment.TopEnd), ground, Color.White, 36.dp, 15.dp) { theater.close() }
                when {
                    p.phase == Phase.Ended && next != null -> IconAction(Icons.Next, "Putar episode ${number(next.number)}", spot.align(Alignment.BottomStart), ground, Color.White, 40.dp, 19.dp) { p.open(next) }
                    p.phase is Phase.Failed -> IconAction(Icons.Replay, "Coba lagi", spot.align(Alignment.BottomStart), ground, Color.White, 40.dp, 19.dp) { p.retry() }
                    p.waiting || p.phase == Phase.Loading -> Box(spot.align(Alignment.BottomStart).size(40.dp).background(ground, CircleShape), Alignment.Center) { CircularProgressIndicator(Modifier.size(20.dp), Color.White, 2.5.dp) }
                    else -> IconAction(if (p.playing) Icons.Pause else if (p.phase == Phase.Ended) Icons.Replay else Icons.Play, if (p.playing) "Jeda" else "Putar", spot.align(Alignment.BottomStart), ground, Color.White, 40.dp, 19.dp) { p.toggle() }
                }
                Line(p, Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}
