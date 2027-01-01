package com.zax.manifyanime.ui

import android.os.SystemClock
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zax.manifyanime.Manify
import com.zax.manifyanime.data.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** One place in the ranks. */
private class Place(val rank: Int, val who: Int, val name: String, val avatar: String, val plus: Boolean, val score: Int, val unit: String)

@Composable
fun RanksScreen() {
    val core = Manify.core; val cards = LocalCards.current; val me = whoAmI()
    var type by rememberSaveable { mutableStateOf("level") }
    val route = "leaderboard?type=$type"; val page = load(route, 300_000)
    val list = remember(page.body) {
        page.body?.rows().orEmpty().mapIndexed { i, r ->
            val level = type == "level"
            Place(i + 1, r.optInt("user_id"), r.str("display_name").ifEmpty { r.str("username") }.ifEmpty { "Anggota" }, imageUrl(r.str("avatar_url")), r.flag("is_premium"), if (level) r.optInt("level") else r.optInt("purchases").takeIf { it > 0 } ?: Regex("\\d+").find(r.str("score_label"))?.value?.toIntOrNull() ?: 0, if (level) "Level" else "Plus")
        }
    }
    // The show starts anew for each kind, once there is someone to show
    val since = remember(type, list.isEmpty()) { SystemClock.uptimeMillis() }
    Refreshable(page.busy && page.body != null, { core.refresh(route, 0) }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = Edge, end = Edge, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(Gap)) {
            item("top") { Top("Peringkat") }
            item("kind") { Choices(listOf("level" to "Level", "donor" to "Donatur"), type) { type = it } }
            if (type == "donor") item("why") { Note("Dihitung dari berapa kali membeli Manify Plus.", Modifier.padding(start = 4.dp, top = 4.dp)) }
            when {
                page.body == null && page.error != null -> item { Trouble(page.error) { core.refresh(route, 0) } }
                page.body == null -> item { Waiting(Trays.ranks) }
                list.isEmpty() -> item { Note("Belum ada peringkat.", Modifier.padding(vertical = 20.dp)) }
                else -> item("stand-$type") { Stand(list.take(3), type) { cards.show(it) } }
            }
            itemsIndexed(list.drop(3), { _, p -> "$type-${p.rank}" }) { i, p -> Runner(p, list.first().score, p.who == me.id, if (SystemClock.uptimeMillis() - since < 900) 420L + i.coerceAtMost(8) * 60L else 0L, type) { cards.show(p.who) } }
        }
    }
}

/** The first three on a stand that rises out of the ground: third, second, and then the winner. */
@Composable
private fun Stand(top: List<Place>, type: String, open: (Int) -> Unit) {
    val rise = remember(type) { List(3) { Animatable(0f) } }
    LaunchedEffect(type) { listOf(2, 1, 0).forEachIndexed { turn, i -> launch { delay(80L + turn * 170L); rise[i].animateTo(1f, spring(.58f, 150f)) } } }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp).height(366.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.35f)), Arrangement.spacedBy(Gap), Alignment.Bottom) {
        listOf(1, 0, 2).forEach { i -> val p = top.getOrNull(i); val side = Modifier.weight(if (i == 0) 1.28f else 1f); if (p == null) Spacer(side) else Step(p, rise[i], side) { open(p.who) } }
    }
}

@Composable
private fun Step(p: Place, rise: Animatable<Float, AnimationVector1D>, modifier: Modifier, open: () -> Unit) {
    val won = p.rank == 1; val tall = when (p.rank) { 1 -> 164.dp; 2 -> 122.dp; else -> 88.dp }
    Column(modifier.press("Lihat profil ${p.name}", action = open), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.graphicsLayer { val g = rise.value; alpha = (g * 2f - .5f).coerceIn(0f, 1f); scaleX = .5f + .5f * g; scaleY = .5f + .5f * g; translationY = (1 - g) * -30.dp.toPx() }.padding(horizontal = 4.dp),
            Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally,
        ) {
            if (won) Crown()
            Box(Modifier.border(3.dp, if (won) c.sky else c.done, CircleShape).padding(5.dp)) { Avatar(p.avatar, p.name, if (won) 78.dp else 56.dp, plus = p.plus) }
            Text(p.name, style = if (won) Type.item else Type.strong, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Score(p, { rise.value }, c.mute)
        }
        Box(
            Modifier.padding(top = 9.dp).fillMaxWidth().layout { item, limits ->
                // Only the height follows the movement, so nothing has to be drawn up anew
                val h = (tall.toPx() * rise.value.coerceAtLeast(0f)).roundToInt(); val placed = item.measure(limits.copy(minHeight = h, maxHeight = h)); layout(placed.width, h) { placed.place(0, 0) }
            }.clip(RoundedCornerShape(22.dp, 22.dp, 12.dp, 12.dp)).then(if (won) Modifier.ribbon(Ribbon.Cobalt).gleam() else Modifier.background(c.tile)), Alignment.TopCenter,
        ) {
            val size = if (won) 92.sp else if (p.rank == 2) 64.sp else 50.sp
            Text("${p.rank}", Modifier.padding(top = 16.dp).snug(size), style = Type.figure.copy(fontSize = size), color = if (won) Color.White else c.link, maxLines = 1)
        }
    }
}

/** Counts up while the place is being taken. */
@Composable
private fun Score(p: Place, share: () -> Float, color: Color) {
    val n by remember(p) { derivedStateOf { (p.score * share().coerceIn(0f, 1f)).roundToInt() } }
    Text(if (p.unit == "Level") "Level $n" else "${number(n)}× Plus", style = Type.small, color = color, maxLines = 1)
}

@Composable
private fun Crown() {
    val sway = rememberInfiniteTransition(label = "crown").animateFloat(-7f, 7f, infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "sway")
    Glyph(Icons.Crown, 32.dp, Modifier.graphicsLayer { rotationZ = sway.value; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 1f) }, c.link)
}

/** A light that passes over the winner now and then. */
@Composable
private fun Modifier.gleam(): Modifier {
    val x = rememberInfiniteTransition(label = "gleam").animateFloat(-1.2f, 3.4f, infiniteRepeatable(tween(3600, easing = LinearEasing)), label = "pass")
    return drawWithContent {
        drawContent()
        val at = x.value * size.width
        if (at < size.width * 1.2f) drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(.34f), Color.Transparent), Offset(at, 0f), Offset(at + size.width * .55f, size.height * .4f)))
    }
}

/** Everyone else comes running in, with a bar that shows how close they are to the first. */
@Composable
private fun Runner(p: Place, best: Int, mine: Boolean, wait: Long, type: String, open: () -> Unit) {
    val come = remember(type) { Animatable(0f) }
    LaunchedEffect(type) { delay(wait); come.animateTo(1f, spring(.76f, 210f)) }
    val bar = if (mine) c.azure.copy(alpha = .30f) else c.done.copy(alpha = if (c.night) .65f else .55f); val share = if (best > 0) p.score.toFloat() / best else 0f
    Tile(
        Modifier.fillMaxWidth().graphicsLayer { alpha = (come.value * 1.5f).coerceIn(0f, 1f); translationX = (1 - come.value) * 56.dp.toPx() }.then(if (mine) Modifier.border(2.dp, c.link, Round) else Modifier),
        label = "Lihat profil ${p.name}", onClick = open,
    ) {
        Row(
            // Starts outside the left edge, so that only its far end is round
            Modifier.drawBehind { val r = size.height / 2.6f; drawRoundRect(bar, Offset(-r, 0f), Size(r + size.width * share * come.value.coerceIn(0f, 1f), size.height), CornerRadius(r)) }.padding(horizontal = 16.dp, vertical = 11.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            Text("${p.rank}", Modifier.widthIn(min = 26.dp), style = Type.head)
            Avatar(p.avatar, p.name, 42.dp, plus = p.plus)
            Text(if (mine) "${p.name}, kamu" else p.name, Modifier.weight(1f), style = Type.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Score(p, { come.value }, if (mine) c.link else c.mute)
        }
    }
}
