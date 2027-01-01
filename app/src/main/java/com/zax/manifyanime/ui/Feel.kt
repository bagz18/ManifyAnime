package com.zax.manifyanime.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zax.manifyanime.data.FEELINGS
import com.zax.manifyanime.data.LIKE
import com.zax.manifyanime.data.Remark
import com.zax.manifyanime.data.nameOf
import kotlinx.coroutines.delay

/** An emoji keeps its size when the phone's text is enlarged, so six of them always fit in a row. */
@Composable
private fun Face(emoji: String, size: Dp, modifier: Modifier = Modifier) =
    Text(emoji, modifier, fontSize = with(LocalDensity.current) { size.toSp() }, maxLines = 1, softWrap = false)

/** All feelings side by side. The one under a finger grows, rises out of its compartment and says its name. */
@Composable
fun Feelings(mine: Set<String>, ground: Color, modifier: Modifier = Modifier, over: Int = -1, pick: (String) -> Unit) {
    Box(modifier) {
        Box(Modifier.matchParentSize().clip(RoundedCornerShape(17.dp)).background(ground))
        Row(Modifier.fillMaxSize()) {
            FEELINGS.forEachIndexed { i, (emoji, name) ->
                val pop = remember { Animatable(.3f) }
                LaunchedEffect(Unit) { delay(i * 26L); pop.animateTo(1f, spring(dampingRatio = .52f, stiffness = Spring.StiffnessMedium)) }
                val rise by animateFloatAsState(if (over == i) 1f else 0f, spring(dampingRatio = .6f, stiffness = Spring.StiffnessMedium), label = "rise")
                Box(Modifier.weight(1f).fillMaxHeight(), Alignment.Center) {
                    // The press is cut to its compartment, the face that rises out of it is not.
                    Box(Modifier.matchParentSize().press(name) { pick(emoji) }.semantics { contentDescription = name; selected = emoji in mine }, Alignment.Center) {
                        if (emoji in mine) Box(Modifier.size(38.dp).background(c.azure.copy(.24f), CircleShape))
                    }
                    Face(emoji, 25.dp, Modifier.graphicsLayer { val s = pop.value * (1f + rise * .62f); scaleX = s; scaleY = s; alpha = pop.value.coerceIn(0f, 1f); translationY = -30.dp.toPx() * rise })
                }
            }
        }
        if (over >= 0) Row(Modifier.fillMaxWidth()) {
            FEELINGS.forEachIndexed { i, (_, name) ->
                Box(Modifier.weight(1f), Alignment.Center) {
                    if (over == i) Text(
                        name, Modifier.wrapContentWidth(unbounded = true).offset(y = (-44).dp).clip(CircleShape).background(c.deep).padding(horizontal = 10.dp, vertical = 4.dp),
                        style = Type.small.copy(fontSize = 12.sp), color = Color.White, maxLines = 1, softWrap = false,
                    )
                }
            }
        }
    }
}

/** The feelings already given, most common first, with their number. */
@Composable
fun Tally(m: Remark, ink: Color, modifier: Modifier = Modifier) {
    if (m.count == 0) return
    val said = m.favourites.joinToString { "${m.tally[it]} ${nameOf(it)}" }
    Row(modifier.semantics(mergeDescendants = true) { contentDescription = "${m.count} reaksi: $said" }, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy((-3).dp)) { m.favourites.take(3).forEach { Face(it, 14.dp) } }
        Text("${m.count}", style = Type.small, color = ink)
    }
}

/**
 * The line under a comment. A tap gives a thumbs up, or takes back whatever was given. Holding turns the whole line into
 * the six feelings, and a finger that stays down can slide to one and let go, or lift and tap.
 */
@Composable
fun FeelBar(m: Remark, light: Boolean, pick: (String) -> Unit, answer: () -> Unit) {
    val quiet = if (light) Color.White.copy(.88f) else c.mute; val loud = if (light) Color.White else c.link
    var open by remember(m.id) { mutableStateOf(false) }
    var over by remember { mutableIntStateOf(-1) }
    var held by remember { mutableStateOf(false) }
    var reach by remember { mutableIntStateOf(0) }
    val now by rememberUpdatedState(m); val choose by rememberUpdatedState(pick)
    val haptic = LocalHapticFeedback.current
    fun tap() = choose(now.mine.firstOrNull() ?: LIKE)
    LaunchedEffect(open, over) { if (open && over < 0) { delay(5000); open = false } }
    Box(
        Modifier.fillMaxWidth().height(46.dp).pointerInput(m.id, m.rich) {
            awaitEachGesture {
                val down = awaitFirstDown()
                if (open || down.position.x > reach) return@awaitEachGesture
                held = true
                var long = false
                val up = try { withTimeout(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation() } } catch (_: PointerEventTimeoutCancellationException) { long = true; null }
                held = false
                if (up != null) { up.consume(); tap() }
                if (!long) return@awaitEachGesture
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (!m.rich) { waitForUpOrCancellation()?.let { it.consume(); tap() }; return@awaitEachGesture }
                open = true
                var moved = false
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                    val near = change.position.y > -90.dp.toPx() && change.position.y < size.height + 60.dp.toPx()
                    val at = if (moved && near) (change.position.x / size.width * FEELINGS.size).toInt().coerceIn(0, FEELINGS.lastIndex) else -1
                    if (at != over) { over = at; if (at >= 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                    change.consume()
                    if (!change.pressed) break
                }
                val at = over; over = -1
                if (at >= 0) { open = false; choose(FEELINGS[at].first) }
            }
        },
    ) {
        Crossfade(open, Modifier.fillMaxSize(), tween(110), label = "feel") { wide ->
            if (wide) Feelings(m.mine, if (light) Color.White.copy(.2f) else c.done, Modifier.fillMaxSize().padding(end = 8.dp, top = 1.dp, bottom = 1.dp), over) { open = false; choose(it) }
            else Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                val chosen = m.mine.firstOrNull()
                val dip by animateFloatAsState(if (held) .92f else 1f, label = "dip")
                Row(
                    Modifier.onSizeChanged { reach = it.width }.fillMaxHeight().graphicsLayer { scaleX = dip; scaleY = dip }.padding(end = 16.dp).semantics(mergeDescendants = true) {
                        role = Role.Button; selected = chosen != null
                        onClick(if (chosen != null) "Batalkan reaksi" else "Suka") { tap(); true }
                        if (m.rich) customActions = FEELINGS.map { (e, name) -> CustomAccessibilityAction("Beri reaksi $name") { choose(e); true } }
                    },
                    Arrangement.spacedBy(7.dp), Alignment.CenterVertically,
                ) {
                    if (chosen != null) Face(chosen, 17.dp) else Glyph(Icons.Thumb, 19.dp, tint = quiet)
                    Text(if (chosen != null) nameOf(chosen) else "Suka", style = Type.small, color = if (chosen != null) loud else quiet)
                }
                Word(Icons.Reply, "Balas", quiet, answer)
                Spacer(Modifier.weight(1f))
                Tally(m, quiet, Modifier.padding(end = 10.dp))
            }
        }
    }
}

@Composable
private fun Word(icon: ImageVector, text: String, ink: Color, go: () -> Unit) =
    Row(Modifier.fillMaxHeight().press(action = go).padding(horizontal = 10.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
        Glyph(icon, 18.dp, tint = ink); Text(text, style = Type.small, color = ink)
    }
