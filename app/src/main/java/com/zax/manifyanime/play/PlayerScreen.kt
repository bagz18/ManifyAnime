package com.zax.manifyanime.play

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.view.OrientationEventListener
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.zax.manifyanime.MainActivity
import com.zax.manifyanime.Manify
import com.zax.manifyanime.data.*
import com.zax.manifyanime.ui.*
import kotlinx.coroutines.delay
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToInt

private val speeds = listOf(.5f, .75f, 1f, 1.25f, 1.5f, 2f)
private fun pace(v: Float) = (if (v % 1f == 0f) "${v.toInt()}" else "$v".replace('.', ',')) + "x"

@Composable
fun PlayerScreen(arg: String, activity: MainActivity) {
    val nav = LocalNav.current; val gate = LocalGate.current; val theater = LocalTheater.current
    var current by rememberSaveable { mutableStateOf(arg) }
    // What plays in the window grows back into this page. Only a restored page has to start it itself.
    val p = remember { theater.now ?: theater.show(Watch.of(JSONObject(current))) }
    LaunchedEffect(p.item) { current = p.item.toJson().toString() }

    val page = load("anime/${p.item.anime}", 300_000, true)
    val detail = page.read { Detail.of(it) }
    LaunchedEffect(detail) { p.detail = detail }
    val next = detail?.beside(p.item.episode, 1)?.takeIf { p.steers }
    val previous = detail?.beside(p.item.episode, -1)?.takeIf { p.steers }
    // The next episode is got ready during the last part of this one
    val late by remember(p) { derivedStateOf { p.duration > 0 && p.position > p.duration * 7 / 10 } }
    LaunchedEffect(next?.episode, late) { if (late) next?.let(Manify.core::prepare) }
    val go: (Watch) -> Unit = { w -> gate.ask(w) { p.open(it) } }

    // Full screen follows the button, or the phone being turned.
    val config = LocalConfiguration.current
    val phone = config.smallestScreenWidthDp < 600
    val sideways = config.orientation == Configuration.ORIENTATION_LANDSCAPE
    var pinned by rememberSaveable { mutableStateOf(false) }
    val floating by activity.floating
    val full = pinned || phone && sideways
    fun fill(on: Boolean) {
        pinned = on
        if (phone) activity.requestedOrientation = if (on) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
    }
    BackHandler(full) { fill(false) }
    DisposableEffect(Unit) {
        // After leaving full screen by button, give rotation back once the phone is upright again.
        val upright = object : OrientationEventListener(activity) {
            override fun onOrientationChanged(degrees: Int) {
                if (degrees != ORIENTATION_UNKNOWN && (degrees < 25 || degrees > 335) && activity.requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT)
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
        if (upright.canDetectOrientation()) upright.enable()
        onDispose { upright.disable(); activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
    val bars = remember { WindowCompat.getInsetsController(activity.window, activity.window.decorView) }
    LaunchedEffect(full) {
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (full) bars.hide(WindowInsetsCompat.Type.systemBars()) else bars.show(WindowInsetsCompat.Type.systemBars())
    }
    // Turning the phone restores the theme's own bar colours, which would be dark icons on the black strip here.
    LaunchedEffect(config, full) { repeat(3) { bars.isAppearanceLightStatusBars = false; delay(250) } }
    DisposableEffect(Unit) {
        val light = bars.isAppearanceLightStatusBars
        bars.isAppearanceLightStatusBars = false
        onDispose {
            bars.isAppearanceLightStatusBars = light; bars.show(WindowInsetsCompat.Type.systemBars())
            activity.window.attributes = activity.window.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
        }
    }

    var menu by remember { mutableStateOf("") }
    val alone = full || floating
    Column(Modifier.fillMaxSize().background(if (alone) Color.Black else c.tray)) {
        if (!alone) Spacer(Modifier.fillMaxWidth().background(Color.Black).windowInsetsPadding(topEdge))
        Box(if (alone) Modifier.weight(1f).fillMaxWidth() else Modifier.fillMaxWidth().background(Color.Black).heightIn(max = windowHeight * .6f).wrapContentWidth().aspectRatio(16f / 9f)) {
            Stage(p, activity, full, floating, next, previous, go, { fill(!full) }, { if (full) fill(false) else nav.back() }, { menu = it })
            if (full && !LocalAlone.current) SidePanel(menu, { menu = "" }) { Options(menu, p) { menu = "" } }
        }
        if (!alone) Box(Modifier.weight(1f)) {
            Below(p, detail, next, go) { menu = it }
            // Button navigation needs solid ground; the thin gesture bar does not.
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsBottomHeight(WindowInsets.tappableElement).background(c.tray))
        }
    }
    if (!full && !floating && menu.isNotEmpty()) Sheet({ menu = "" }) { Options(menu, p) { menu = "" } }
}

// The picture and what is drawn over it

private data class Jump(val seconds: Int, val left: Boolean, val turn: Int)
private data class Hud(val icon: ImageVector, val text: String, val level: Float = -1f)

@Composable
private fun Stage(
    p: Playback, activity: Activity, full: Boolean, floating: Boolean, next: Watch?, previous: Watch?, go: (Watch) -> Unit,
    fill: () -> Unit, back: () -> Unit, open: (String) -> Unit,
) {
    var shown by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var zoom by rememberSaveable { mutableStateOf(false) }
    var scrub by remember { mutableStateOf<Long?>(null) }
    var touched by remember { mutableIntStateOf(0) }
    var jump by remember { mutableStateOf<Jump?>(null) }
    var hud by remember { mutableStateOf<Hud?>(null) }
    var rushing by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(shown, p.playing, scrub == null, touched) { if (shown && p.playing && scrub == null) { delay(3600); shown = false } }
    LaunchedEffect(jump) { if (jump != null) { delay(750); jump = null } }
    LaunchedEffect(full) { if (!full) locked = false }
    BackHandler(locked) { locked = false; shown = true }
    fun step(seconds: Int) {
        p.nudge(seconds * 1000L); touched++
        val left = seconds < 0; val old = jump
        jump = Jump(if (old != null && old.left == left) old.seconds + abs(seconds) else abs(seconds), left, (old?.turn ?: 0) + 1)
    }

    Box(Modifier.fillMaxSize().background(Color.Black).reports(p, activity as MainActivity)) {
        Picture(p, Modifier.fillMaxSize(), zoom = full && zoom)
        // The buttons go the moment someone leaves, so they never ride along into the floating window
        if (floating || LocalAlone.current) return@Box
        Box(
            Modifier.fillMaxSize().semantics { contentDescription = "Video"; onClick("Tampilkan kontrol") { shown = !shown; true } }
                .pointerInput(locked, p.following) {
                    detectTapGestures(
                        onPress = { tryAwaitRelease(); if (rushing) { rushing = false; p.rush(false); hud = null } },
                        onLongPress = { if (!locked && p.playing && !p.inParty) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); rushing = true; p.rush(true); shown = false; hud = Hud(Icons.Speed, "2x") } },
                        onDoubleTap = { at -> if (!locked && !p.following) { if (at.x < size.width * .36f) step(-10) else if (at.x > size.width * .64f) step(10) else p.toggle() } },
                        onTap = { shown = !shown; touched++ },
                    )
                }
                .pointerInput(full, locked, p.following) { if (full && !locked) swipes(activity, p, { scrub = it }, { hud = it }) },
        )
        AnimatedVisibility(shown || p.phase is Phase.Failed || p.phase == Phase.Ended, Modifier.fillMaxSize(), enter = fadeIn(tween(140)), exit = fadeOut(tween(220))) {
            if (locked) Box(Modifier.fillMaxSize().displayCutoutPadding()) { IconAction(Icons.Lock, "Buka kunci layar", Modifier.align(Alignment.CenterStart).padding(start = 24.dp), Color.White, c.deep, 56.dp) { locked = false; touched++ } }
            else Controls(p, full, zoom, next, previous, scrub, go, { step(it) }, { scrub = it; touched++ }, fill, back, { touched++; open(it) }, { zoom = !zoom }, { locked = true }) { (activity as MainActivity).float() }
        }
        jump?.let { j -> Leap(j, Modifier.align(if (j.left) Alignment.CenterStart else Alignment.CenterEnd)) }
        hud?.let { h -> Level(h, Modifier.align(Alignment.TopCenter)) }
        AnimatedVisibility(p.turning.isNotEmpty() && hud == null, Modifier.align(Alignment.TopCenter), enter = fadeIn(tween(160)), exit = fadeOut(tween(400))) {
            var to by remember { mutableStateOf(p.turning) }; if (p.turning.isNotEmpty()) to = p.turning
            Row(Modifier.padding(top = 14.dp).clip(CircleShape).background(Color.Black.copy(.66f)).padding(horizontal = 15.dp, vertical = 9.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(15.dp), c.sky, 2.dp); Text("Menyiapkan $to", style = Type.small, color = Color.White)
            }
        }
        if (!shown && p.waiting && p.phase != Phase.Ended && p.phase !is Phase.Failed) CircularProgressIndicator(Modifier.align(Alignment.Center).size(46.dp), Color.White, 4.dp)
        if (!shown && p.phase == Phase.Ready && !full) Line(p, Modifier.align(Alignment.BottomCenter))
    }
}

/** Sideways to scrub; up and down for brightness on the left half and volume on the right. */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.swipes(activity: Activity, p: Playback, scrub: (Long?) -> Unit, hud: (Hud?) -> Unit) {
    val audio = activity.getSystemService(AudioManager::class.java)
    val most = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    var mode = 0; var level = 0f; var target = 0L; var skip = false
    fun end(keep: Boolean) { if (mode == 1 && keep) p.seek(target); mode = 0; scrub(null); hud(null) }
    detectDragGestures(
        onDragStart = { at -> skip = at.y < size.height * .09f || at.y > size.height * .91f || at.x < size.width * .04f || at.x > size.width * .96f; mode = 0 },
        onDragEnd = { end(true) }, onDragCancel = { end(false) },
    ) { change, move ->
        if (skip) return@detectDragGestures
        if (mode == 0) {
            mode = if (abs(move.x) > abs(move.y)) (if (p.following || p.duration <= 0) 9 else 1) else if (change.position.x < size.width / 2f) 2 else 3
            target = p.position
            level = when (mode) {
                2 -> activity.window.attributes.screenBrightness.takeIf { it >= 0 } ?: .5f
                3 -> audio.getStreamVolume(AudioManager.STREAM_MUSIC) / most.toFloat()
                else -> 0f
            }
        }
        change.consume()
        when (mode) {
            1 -> { target = (target + (move.x / size.width * 150_000).toLong()).coerceIn(0, p.duration); scrub(target); hud(Hud(if (target >= p.position) Icons.Skip else Icons.Rewind, clock((target / 1000).toInt()))) }
            2 -> { level = (level - move.y / size.height * 1.3f).coerceIn(.01f, 1f); activity.window.attributes = activity.window.attributes.apply { screenBrightness = level }; hud(Hud(Icons.Sun, "${(level * 100).roundToInt()}%", level)) }
            3 -> { level = (level - move.y / size.height * 1.3f).coerceIn(0f, 1f); runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, (level * most).roundToInt(), 0) }; hud(Hud(Icons.Volume, "${(level * 100).roundToInt()}%", level)) }
        }
    }
}

@Composable
private fun Leap(j: Jump, modifier: Modifier) {
    val pop = remember(j.turn) { androidx.compose.animation.core.Animatable(.8f) }
    LaunchedEffect(j.turn) { pop.animateTo(1f, tween(160)) }
    Column(modifier.fillMaxHeight().fillMaxWidth(.34f).clip(RoundedCornerShape(topStart = if (j.left) 0.dp else 200.dp, bottomStart = if (j.left) 0.dp else 200.dp, topEnd = if (j.left) 200.dp else 0.dp, bottomEnd = if (j.left) 200.dp else 0.dp)).background(Color.White.copy(.18f)), Arrangement.Center, Alignment.CenterHorizontally) {
        Column(Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }, horizontalAlignment = Alignment.CenterHorizontally) {
            Glyph(if (j.left) Icons.Rewind else Icons.Skip, 30.dp, tint = Color.White)
            Text("${j.seconds} detik", Modifier.padding(top = 6.dp), style = Type.small, color = Color.White)
        }
    }
}

@Composable
private fun Level(h: Hud, modifier: Modifier) {
    Row(modifier.padding(top = 26.dp).clip(CircleShape).background(Color.Black.copy(.72f)).padding(horizontal = 18.dp, vertical = 11.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Glyph(h.icon, 22.dp, tint = Color.White)
        if (h.level >= 0) Box(Modifier.width(110.dp).height(5.dp).clip(CircleShape).background(Color.White.copy(.3f))) { Box(Modifier.fillMaxWidth(h.level).fillMaxHeight().background(c.sky)) }
        Text(h.text, style = Type.strong, color = Color.White)
    }
}

/** Thin progress line that stays when the controls are hidden. */
@Composable
internal fun Line(p: Playback, modifier: Modifier) {
    val sky = c.sky
    Canvas(modifier.fillMaxWidth().height(3.dp)) {
        drawRect(Color.White.copy(.25f)); if (p.duration > 0) drawRect(sky, size = Size(size.width * (p.position.toFloat() / p.duration).coerceIn(0f, 1f), size.height))
    }
}

@Composable
private fun Controls(
    p: Playback, full: Boolean, zoom: Boolean, next: Watch?, previous: Watch?, scrub: Long?, go: (Watch) -> Unit, step: (Int) -> Unit, drag: (Long?) -> Unit,
    fill: () -> Unit, back: () -> Unit, open: (String) -> Unit, stretch: () -> Unit, lock: () -> Unit, float: () -> Unit,
) {
    val phase = p.phase
    // The camera cut-out sits on one side only. Giving both sides the same room keeps the play button in the middle.
    val cut = WindowInsets.displayCutout.asPaddingValues()
    val side = maxOf(cut.calculateLeftPadding(LayoutDirection.Ltr), cut.calculateRightPadding(LayoutDirection.Ltr))
    CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Color.White) {
        Column(Modifier.fillMaxSize().background(Color.Black.copy(if (phase == Phase.Ready || phase == Phase.Loading) .5f else .72f)).then(if (full) Modifier.padding(horizontal = side + 18.dp, vertical = 8.dp) else Modifier.padding(horizontal = 6.dp, vertical = 2.dp)), Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconAction(Icons.Back, if (full) "Keluar dari layar penuh" else "Kembali", onClick = back)
                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    if (full) { Text(p.item.title, style = Type.item, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("Episode ${number(p.item.number)}", Modifier.padding(top = 4.dp), style = Type.small, color = Color.White.copy(.8f)) }
                }
                if (full) { IconAction(Icons.Lock, "Kunci layar", onClick = lock); IconAction(Icons.Fill, if (zoom) "Tampilkan utuh" else "Penuhi layar", ink = if (zoom) c.sky else Color.White, onClick = stretch) }
                if (p.playing) IconAction(Icons.Pip, "Layar mengambang", onClick = float)
                if (full && !p.inParty) IconAction(Icons.Speed, "Kecepatan ${pace(p.speed)}") { open("speed") }
                IconAction(Icons.Tune, "Kualitas", enabled = p.streams.isNotEmpty()) { open("quality") }
            }
            when (phase) {
                is Phase.Failed -> Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                    Text(phase.text, style = Type.strong, textAlign = TextAlign.Center)
                    Row(Modifier.press { p.retry() }.background(Color.White).padding(horizontal = 20.dp, vertical = 13.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Glyph(Icons.Replay, 19.dp, tint = c.deep); Text("Coba lagi", style = Type.strong, color = c.deep) }
                }
                Phase.Ended -> Ending(p, next, go)
                else -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(if (full) 30.dp else 16.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                    IconAction(Icons.Previous, "Episode sebelumnya", enabled = previous != null) { previous?.let(go) }
                    IconAction(Icons.Rewind, "Mundur 10 detik", glyph = 28.dp, enabled = !p.following) { step(-10) }
                    val size = if (full) 76.dp else 64.dp
                    if (phase == Phase.Loading || p.waiting) Box(Modifier.size(size), Alignment.Center) { CircularProgressIndicator(Modifier.size(size * .72f), Color.White, 4.dp) }
                    else Box(
                        Modifier.size(size).graphicsLayer { shape = CircleShape; clip = true }.press { p.toggle() }.background(Color.White, CircleShape)
                            .semantics { contentDescription = if (p.playing) "Jeda" else "Putar" }, Alignment.Center,
                    ) { Glyph(if (p.playing) Icons.Pause else Icons.Play, size * .44f, tint = c.deep) }
                    IconAction(Icons.Skip, "Maju 10 detik", glyph = 28.dp, enabled = !p.following) { step(10) }
                    IconAction(Icons.Next, "Episode berikutnya", enabled = next != null) { next?.let(go) }
                }
            }
            Column {
                // Openings run about a minute and a half, so one tap clears them.
                if (full && !p.following && phase == Phase.Ready && p.duration > 600_000 && p.position < 330_000)
                    Text("Lewati 1:25", Modifier.align(Alignment.End).press { p.nudge(85_000) }.background(Color.White.copy(.22f)).padding(horizontal = 18.dp, vertical = 13.dp), style = Type.strong)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(clock(((scrub ?: p.position) / 1000).toInt()), Modifier.padding(start = 8.dp).widthIn(min = 34.dp), style = Type.small)
                    Timeline(p, scrub, drag, Modifier.weight(1f).padding(horizontal = 12.dp))
                    Text(if (p.duration > 0) clock((p.duration / 1000).toInt()) else "-:--", style = Type.small)
                    IconAction(if (full) Icons.Shrink else Icons.Expand, if (full) "Keluar dari layar penuh" else "Layar penuh", onClick = fill)
                }
            }
        }
    }
}

@Composable
private fun Timeline(p: Playback, scrub: Long?, drag: (Long?) -> Unit, modifier: Modifier) {
    val enabled = p.duration > 0 && !p.following
    var held by remember { mutableStateOf<Long?>(null) }
    val thumb by animateFloatAsState(if (held != null || scrub != null) 1f else .72f, label = "thumb")
    val sky = c.sky
    Canvas(
        modifier.fillMaxWidth().height(46.dp).semantics {
            contentDescription = "Posisi video"
            progressBarRangeInfo = ProgressBarRangeInfo(p.position.toFloat(), 0f..p.duration.coerceAtLeast(1).toFloat())
            stateDescription = "${clock((p.position / 1000).toInt())} dari ${clock((p.duration / 1000).toInt())}"
            if (enabled) setProgress { p.seek(it.toLong()); true }
        }.pointerInput(enabled) {
            if (!enabled) return@pointerInput
            detectTapGestures { p.seek((it.x / size.width * p.duration).toLong()) }
        }.pointerInput(enabled) {
            if (!enabled) return@pointerInput
            detectHorizontalDragGestures(
                onDragStart = { held = (it.x / size.width * p.duration).toLong(); drag(held) },
                onDragEnd = { held?.let { p.seek(it) }; held = null; drag(null) }, onDragCancel = { held = null; drag(null) },
            ) { change, move -> change.consume(); held = ((held ?: p.position) + (move / size.width * p.duration).toLong()).coerceIn(0, p.duration); drag(held) }
        },
    ) {
        val y = size.height / 2; val h = 5.dp.toPx(); val r = CornerRadius(h / 2)
        fun part(to: Float, color: Color) = drawRoundRect(color, Offset(0f, y - h / 2), Size(size.width * to.coerceIn(0f, 1f), h), r)
        part(1f, Color.White.copy(.28f))
        if (p.duration > 0) {
            part(p.buffered.toFloat() / p.duration, Color.White.copy(.35f))
            val at = ((scrub ?: p.position).toFloat() / p.duration).coerceIn(0f, 1f)
            part(at, sky)
            if (enabled) drawCircle(Color.White, 10.dp.toPx() * thumb, Offset(size.width * at, y))
        }
    }
}

/** Counts down to the next episode, unless the person turned that off or a guest key would be spent. */
@Composable
private fun Ending(p: Playback, next: Watch?, go: (Watch) -> Unit) {
    val core = Manify.core; val auto by core.store.autoplay.collectAsState(); val signed by core.session.signed.collectAsState()
    var stay by remember(p.item.episode) { mutableStateOf(false) }
    val counting = next != null && auto && signed && !stay
    val left = remember(p.item.episode) { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(counting) { if (counting) { left.animateTo(0f, tween(6000, easing = androidx.compose.animation.core.LinearEasing)); next?.let(go) } else left.snapTo(1f) }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
        Text(if (next != null || p.following) "Episode ${number(p.item.number)} selesai" else "Kamu sudah sampai episode terakhir", style = Type.item)
        Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            if (next != null) Box(Modifier.press { go(next) }.background(Color.White)) {
                if (counting) Box(Modifier.matchParentSize()) { Box(Modifier.fillMaxHeight().fillMaxWidth(1f - left.value).background(c.sky)) }
                Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Glyph(Icons.Next, 19.dp, tint = c.deep); Text("Putar episode ${number(next.number)}", style = Type.strong, color = c.deep) }
            }
            Text(if (counting) "Nanti saja" else "Ulangi", Modifier.press { if (counting) stay = true else p.toggle() }.background(Color.White.copy(.22f)).padding(horizontal = 20.dp, vertical = 14.dp), style = Type.strong)
        }
    }
}

@Composable
private fun BoxScope.SidePanel(menu: String, close: () -> Unit, content: @Composable () -> Unit) {
    BackHandler(menu.isNotEmpty(), close)
    AnimatedVisibility(menu.isNotEmpty(), Modifier.fillMaxSize(), enter = fadeIn(tween(120)), exit = fadeOut(tween(120))) { Box(Modifier.background(Color.Black.copy(.45f)).clickable(null, null, onClick = close)) }
    AnimatedVisibility(menu.isNotEmpty(), Modifier.align(Alignment.CenterEnd), enter = slideInHorizontally { it }, exit = slideOutHorizontally { it }) {
        Column(Modifier.fillMaxHeight().width(330.dp).background(c.tray, RoundedCornerShape(topStart = 30.dp, bottomStart = 30.dp)).verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End)).padding(18.dp)) { content() }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(close: () -> Unit, content: @Composable () -> Unit) {
    if (!LocalAlone.current) ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(true), shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp), containerColor = c.tray, contentColor = c.ink) {
        Fitted { Column(Modifier.verticalScroll(rememberScrollState()).padding(start = Edge, end = Edge, bottom = 20.dp)) { content() } }
    }
}

@Composable
private fun Options(menu: String, p: Playback, close: () -> Unit) {
    var last by remember { mutableStateOf(menu) }
    if (menu.isNotEmpty()) last = menu
    Column(verticalArrangement = Arrangement.spacedBy(Gap)) {
        Text(if (last == "speed") "Kecepatan" else "Kualitas", Modifier.padding(start = 6.dp, bottom = 8.dp).semantics { heading() }, style = Type.head)
        if (last == "speed") speeds.forEach { v -> Option(if (v == 1f) "1x, normal" else pace(v), "", v == p.speed) { p.pace(v); close() } }
        // One line per quality. Which of its sources plays is the app's business.
        else qualities(p.streams).forEach { q ->
            val on = q == p.turning.ifEmpty { p.quality }; val s = if (q == p.quality) p.streams[p.active] else p.streams.first { it.quality == q }
            Option(q, if (s.size > 0) "${s.size} MB" else "", on) { p.choose(q); close() }
        }
    }
}
@Composable
private fun Option(text: String, note: String, on: Boolean, pick: () -> Unit) {
    val ink = if (on) Color.White else c.ink
    Row(Modifier.fillMaxWidth().press(action = pick).background(if (on) c.azure else c.tile).heightIn(min = 54.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = Type.strong, color = ink)
        if (note.isNotEmpty()) Text(note, style = Type.note, color = ink.copy(.8f))
        if (on) Glyph(Icons.Check, 20.dp, Modifier.padding(start = 12.dp).requiredSize(20.dp), ink)
    }
}

// Everything under the picture

@Composable
private fun Below(p: Playback, detail: Detail?, next: Watch?, go: (Watch) -> Unit, open: (String) -> Unit) {
    val core = Manify.core; val nav = LocalNav.current; val context = LocalContext.current; val theater = LocalTheater.current
    val signed by core.session.signed.collectAsState()
    val saved by core.store.saved.collectAsState(); val watched by core.store.watched.collectAsState()
    val item = p.item; val kept = saved.any { it.id == item.anime }
    val talk = rememberTalk("anime/${item.anime}/comments", item.number)
    /** The moment at which the host-to-be asked. */
    var inviting by remember { mutableStateOf<Watch?>(null) }
    inviting?.let { at -> RoomAsk(at, "Dari sini, episode ${number(at.number)}", { inviting = null }) { w ->
        inviting = null
        val here = w === at
        openRoom(if (here) w.copy(seconds = (p.position / 1000).toInt(), length = (p.duration / 1000).toInt()) else w, {}) { code -> if (here) p.host(code) else p.open(w.copy(party = code, host = true)) }
    } }
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(start = Edge, end = Edge, bottom = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
        item("title") {
            val hue = hue(item.poster, item.title)
            Tile(
                Modifier.padding(top = Edge, bottom = Gap).fillMaxWidth().height(136.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.3f)), hue.slab, Color.White, "Buka halaman anime",
                { if (nav.stack.any { it.name == "anime" && it.arg == "${item.anime}" }) nav.back() else nav.open("anime", "${item.anime}") },
            ) {
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    Poster(item.poster, item.title, Modifier.cover(.7f))
                    Column(Modifier.weight(1f).padding(start = 16.dp, end = 8.dp), Arrangement.spacedBy(8.dp)) {
                        OneLine("Episode ${number(item.number)}", Modifier.semantics { heading() }, Type.title.copy(fontSize = 34.sp), Color.White)
                        Text(item.title, style = Type.strong, color = hue.tint, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Glyph(Icons.Forward, 18.dp, Modifier.padding(end = 16.dp).requiredSize(18.dp), hue.tint)
                }
            }
        }
        item("tray") {
            Bento(Trays.player) {
                val ribbon = if (next != null) Ribbon.Azure else null
                val face: @Composable BoxScope.() -> Unit = {
                    Row(Modifier.fillMaxSize().padding(start = 14.dp, end = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                            Text(if (next != null) "Berikutnya" else if (p.inParty) "Nonton bareng" else "Paling baru", style = Type.small, maxLines = 1)
                            OneLine(if (next != null) "Episode ${number(next.number)}" else if (p.inParty) (if (item.host) "Kamu host" else "Ikuti host") else "Sudah di ujung", style = Type.item.copy(fontSize = 24.sp))
                        }
                        Glyph(if (next != null) Icons.Next else if (p.inParty) Icons.People else Icons.Check, 26.dp)
                    }
                }
                if (ribbon != null) BrandTile(ribbon, label = "Putar episode berikutnya", onClick = { next?.let(go) }, content = face) else Tile(content = face)
                Tile(label = "Pilih kualitas", onClick = { if (p.streams.isNotEmpty()) open("quality") }) { Figure(p.turning.ifEmpty { p.quality }.ifEmpty { "…" }, if (p.turning.isEmpty()) "kualitas" else "menyiapkan") }
                Tile(label = "Pilih kecepatan", onClick = { if (!p.inParty) open("speed") else core.say("Kecepatan tetap 1x saat nonton bareng.") }) { Figure(pace(p.speed), "kecepatan") }
                BrandTile(Ribbon.Cobalt, onClick = {
                    when {
                        p.inParty -> share(context, "Nonton ${item.title} episode ${item.number} bareng di Manify. Kode ruang: ${item.party}")
                        !signed -> { core.say("Masuk dulu untuk nonton bareng."); core.session.login(context) }
                        else -> inviting = item.copy(seconds = (p.position / 1000).toInt().coerceAtLeast(1))
                    }
                }) { Corner(if (p.inParty) Icons.Share else Icons.People, if (p.inParty) "Bagikan ${item.party}" else "Ajak nonton bareng") }
                KeepTile(item, p.streams)
                Toggle(kept, if (kept) "Disimpan" else "Simpan", if (kept) Icons.ShelfFull else Icons.Shelf, "Simpan ke koleksi") { core.store.toggleSaved(Anime(item.anime, item.title, item.poster)) }
            }
        }
        if (p.inParty) item("room") {
            Quiet(if (item.host) "Tutup ruang" else "Tinggalkan ruang", Modifier.fillMaxWidth().padding(top = Gap), Icons.Exit) { val host = item.host; p.part(); if (!host) { nav.back(); theater.close() } }
        }
        val list = detail?.episodes.orEmpty()
        if (list.size > 1 && p.steers) item("strip") {
            val at = list.indexOfFirst { it.id == item.episode }; val row = rememberLazyListState((at - 2).coerceAtLeast(0))
            LaunchedEffect(at) { if (at >= 0) row.animateScrollToItem((at - 2).coerceAtLeast(0)) }
            LazyRow(Modifier.padding(top = Gap).bleed(), row, PaddingValues(horizontal = Edge), horizontalArrangement = Arrangement.spacedBy(Gap)) {
                items(list, { it.id }) { e ->
                    val now = e.id == item.episode; val done = e.id in watched
                    Box(Modifier.size(64.dp).press("Putar") { if (!now) go(detail!!.watch(e)) }.background(if (now) c.azure else if (done) c.done else c.tile).semantics { contentDescription = "Episode ${e.number}" }, Alignment.Center) {
                        Text("${e.number}", style = Type.head.copy(fontSize = 26.sp), color = if (now) Color.White else if (done) c.onDone else c.ink, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        val like = detail?.similar.orEmpty()
        if (like.isNotEmpty() && !p.inParty) item("like") {
            Section("Mirip dengan ini")
            LazyRow(Modifier.bleed(), contentPadding = PaddingValues(horizontal = Edge), horizontalArrangement = Arrangement.spacedBy(Gap)) { items(like, { it.id }) { a -> PosterTile(a, "next", Modifier.size(136.dp, 222.dp), episodes(a)) } }
        }
        talkItems(talk, "Komentar", "Tulis komentar")
    }
}

@Composable
private fun Toggle(on: Boolean, text: String, icon: ImageVector, label: String, flip: () -> Unit) =
    Tile(Modifier.semantics { toggleableState = if (on) ToggleableState.On else ToggleableState.Off }, if (on) c.done else c.tile, if (on) c.onDone else c.ink, label, flip) { Corner(icon, text) }

private fun share(context: android.content.Context, text: String) {
    runCatching { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)) }
}
