package com.zax.manifyanime.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.dp
import com.zax.manifyanime.data.*
import kotlin.math.PI
import kotlin.math.sin

/** The lines of one conversation: what the server listed, what arrived since, and what is still on its way out. */
@Stable
class Lines {
    private val known = mutableStateMapOf<Long, Remark>()
    private val out = mutableStateListOf<Remark>()
    private val keys = HashMap<Long, Long>()
    /** Lines that were there before, or have made their entrance. */
    private val old = HashSet<Long>()
    private var count = 0L
    var loaded by mutableStateOf(false); private set
    /** Newest first. */
    val list: List<Remark> by derivedStateOf { out.asReversed() + known.values.sortedByDescending { it.id } }

    /** A listing of the newest lines. Whatever it should contain but does not has been taken down. */
    fun take(rows: List<Remark>) {
        if (!loaded) old += rows.map { it.id }
        val ids = rows.map { it.id }.toSet()
        if (ids.isEmpty()) { if (loaded) known.clear() } else known.keys.filter { it in ids.min()..ids.max() && it !in ids }.forEach { known.remove(it) }
        rows.forEach { known[it.id] = it }
        loaded = true
    }
    fun earlier(rows: List<Remark>) { old += rows.map { it.id }; rows.forEach { known[it.id] = it } }
    /** A line that came in by itself. One's own comes back from the server too, sometimes before the answer does. */
    fun add(m: Remark, me: Int) {
        val mine = if (m.by == me) out.firstOrNull { it.text == m.text } else null
        if (mine != null) sent(mine.id, m) else known[m.id] = m
    }
    fun drop(id: Long) { known.remove(id) }
    fun change(id: Long, f: (Remark) -> Remark) { known[id]?.let { known[id] = f(it) } }

    /** Shown at once, while the server is still being told. */
    fun send(m: Remark): Long { val id = --count; out += m.copy(id = id); return id }
    fun sent(temp: Long, real: Remark?) {
        // The line keeps its place and does not make a second entrance
        if (real != null && real.id > 0) { keys.putIfAbsent(real.id, temp); known[real.id] = real }
        out.removeAll { it.id == temp }
    }
    fun key(m: Remark): Long = keys[m.id] ?: m.id
    fun fresh(m: Remark): Boolean = key(m) !in old
    fun shown(m: Remark) { old += key(m) }
}

/** A new line swells out of the corner its tail points to, goes a little too far and settles. */
@Composable
fun Modifier.pop(fresh: Boolean, mine: Boolean, done: () -> Unit): Modifier {
    val grown = remember { Animatable(if (fresh) 0f else 1f) }
    LaunchedEffect(Unit) { if (fresh) { done(); grown.animateTo(1f, spring(.52f, 430f)) } }
    return graphicsLayer {
        val g = grown.value
        scaleX = .4f + .6f * g; scaleY = .4f + .6f * g; alpha = (g * 1.8f).coerceIn(0f, 1f)
        transformOrigin = TransformOrigin(if (mine) 1f else .09f, 1f)
    }
}

/** Whoever is writing: their pictures jump in one by one, beside three dots that hop. */
@Composable
fun Writing(room: Room, modifier: Modifier = Modifier) {
    val now = room.typists
    // Kept while the row folds away, so that it is not empty before it is gone
    var people by remember { mutableStateOf(now) }
    LaunchedEffect(now) { if (now.isNotEmpty()) people = now }
    AnimatedVisibility(
        now.isNotEmpty(), modifier, label = "writing",
        enter = fadeIn(tween(120)) + expandVertically(spring(.8f, 420f), Alignment.Bottom) + scaleIn(spring(.6f, 420f), .5f, TransformOrigin(0f, 1f)),
        exit = fadeOut(tween(110)) + shrinkVertically(tween(170), Alignment.Bottom),
    ) {
        val told = writing(people)
        Row(Modifier.padding(top = 12.dp).clearAndSetSemantics { contentDescription = told; liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(8.dp), Alignment.Bottom) {
            // The rim around each picture would push them out of line with the pictures above
            Row(Modifier.offset(x = (-2).dp), horizontalArrangement = Arrangement.spacedBy((-12).dp)) { people.take(4).forEach { t -> key(t.id) { Jumper(t) } } }
            Box(Modifier.clip(RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp)).background(c.tile).padding(horizontal = 15.dp, vertical = 12.dp)) { Dots() }
            Note(if (people.size == 1) people[0].name else "${people.size} orang", Modifier.padding(bottom = 9.dp))
        }
    }
}

@Composable
private fun Jumper(t: Typist) {
    val grown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grown.animateTo(1f, spring(.45f, 480f)) }
    Box(Modifier.graphicsLayer { scaleX = grown.value; scaleY = grown.value; translationY = (1 - grown.value) * 14.dp.toPx() }.border(2.dp, c.tray, CircleShape).padding(2.dp)) { Avatar(t.avatar, t.name, 32.dp, plus = t.plus) }
}

@Composable
fun Dots(modifier: Modifier = Modifier) {
    val beat = rememberInfiniteTransition(label = "dots").animateFloat(0f, 1f, infiniteRepeatable(tween(1150, easing = LinearEasing)), label = "hop")
    val ink = c.link
    Canvas(modifier.size(34.dp, 16.dp)) {
        val r = 3.7.dp.toPx(); val step = (size.width - 2 * r) / 2
        repeat(3) { i ->
            val t = (beat.value - i * .15f + 1f) % 1f
            val hop = if (t < .42f) sin(t / .42f * PI).toFloat() else 0f
            drawCircle(ink, r * (1f + .12f * hop), Offset(r + i * step, size.height - r - hop * (size.height - 2 * r)), alpha = .42f + .58f * hop)
        }
    }
}
