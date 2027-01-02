package com.zax.manifyanime.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.toBitmap
import com.zax.manifyanime.data.Anime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

const val COLUMNS = 4
val Gap = 8.dp
val Edge = 14.dp
val Round = RoundedCornerShape(22.dp)

/** A compartment, measured in grid units from the top-left corner. */
data class Cell(val x: Int, val y: Int, val w: Int, val h: Int)

/** Every arrangement the app uses. Tests check that each one fills its box with no hole or overlap. */
object Trays {
    /** Date, watch party, random pick, chat. */
    val today = listOf(Cell(0, 0, 2, 2), Cell(2, 0, 2, 1), Cell(2, 1, 1, 1), Cell(3, 1, 1, 1))
    /** One poster beside three episode strips, then its mirror image. */
    val left = listOf(Cell(0, 0, 2, 3), Cell(2, 0, 2, 1), Cell(2, 1, 2, 1), Cell(2, 2, 2, 1))
    val right = listOf(Cell(2, 0, 2, 3), Cell(0, 0, 2, 1), Cell(0, 1, 2, 1), Cell(0, 2, 2, 1))
    /** First place, second and third, then four strips. */
    val podium = listOf(Cell(0, 0, 4, 2), Cell(0, 2, 2, 3), Cell(2, 2, 2, 3), Cell(0, 5, 2, 1), Cell(2, 5, 2, 1), Cell(0, 6, 2, 1), Cell(2, 6, 2, 1))
    val pair = listOf(Cell(0, 0, 2, 3), Cell(2, 0, 2, 3))
    /** Poster, score, episode count, facts, save, format. */
    val detail = listOf(Cell(0, 0, 2, 3), Cell(2, 0, 1, 1), Cell(3, 0, 1, 1), Cell(2, 1, 2, 1), Cell(2, 2, 1, 1), Cell(3, 2, 1, 1))
    /** Next episode, quality, speed, watch party, download, save. */
    val player = listOf(Cell(0, 0, 2, 1), Cell(2, 0, 1, 1), Cell(3, 0, 1, 1), Cell(0, 1, 2, 1), Cell(2, 1, 1, 1), Cell(3, 1, 1, 1))
    /** Level, then three totals. */
    val profile = listOf(Cell(0, 0, 2, 2), Cell(2, 0, 2, 1), Cell(2, 1, 1, 1), Cell(3, 1, 1, 1))
    val ranks = listOf(Cell(0, 0, 2, 2), Cell(2, 0, 2, 1), Cell(2, 1, 2, 1))
    val lead = listOf(Cell(0, 0, 4, 3))
    val links = listOf(Cell(0, 0, 2, 1), Cell(2, 0, 2, 1))
    /** Edit, leave, and who is blocked. */
    val account = listOf(Cell(0, 0, 2, 1), Cell(2, 0, 2, 1), Cell(0, 1, 4, 1))
    val trio = listOf(Cell(0, 0, 2, 1), Cell(2, 0, 1, 1), Cell(3, 0, 1, 1))
    /** What is chosen, then the four it is chosen from. */
    val choice = listOf(Cell(0, 0, 2, 2), Cell(2, 0, 1, 1), Cell(3, 0, 1, 1), Cell(2, 1, 1, 1), Cell(3, 1, 1, 1))
    val middle = listOf(Cell(0, 0, 1, 1), Cell(1, 0, 2, 1), Cell(3, 0, 1, 1))
    /** Watch party, chat, ranks, friends, messages. */
    val people = listOf(Cell(0, 0, 2, 1), Cell(2, 0, 1, 1), Cell(3, 0, 1, 1), Cell(0, 1, 2, 1), Cell(2, 1, 2, 1))
    val rows = listOf(Cell(0, 0, 4, 1), Cell(0, 1, 4, 1), Cell(0, 2, 4, 1))
    val all = mapOf(
        "today" to today, "left" to left, "right" to right, "podium" to podium, "pair" to pair, "detail" to detail, "player" to player,
        "profile" to profile, "ranks" to ranks, "lead" to lead, "links" to links, "account" to account, "trio" to trio, "choice" to choice, "middle" to middle, "people" to people, "rows" to rows,
    )
}

// Read from the configuration because it also follows a window that is resized while the app is open.
val windowWidth: Dp
    @Composable get() = LocalConfiguration.current.screenWidthDp.dp
val windowHeight: Dp
    @Composable get() = (LocalConfiguration.current.screenHeightDp / LocalFit.current).dp

/** Status bar, or the camera cut-out where that reaches lower. */
val topEdge: WindowInsets
    @Composable get() = WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top)

/** Type keeps the font's full height above and below a line. For large figures this takes that empty part away, so they sit where they look like they sit. */
fun Modifier.snug(size: TextUnit) = layout { item, limits ->
    val top = (size.toPx() * .20f).roundToInt(); val bottom = (size.toPx() * .15f).roundToInt()
    val placed = item.measure(limits.copy(minHeight = 0, maxHeight = if (limits.hasBoundedHeight) limits.maxHeight + top + bottom else limits.maxHeight))
    layout(placed.width, limits.constrainHeight(placed.height - top - bottom)) { placed.place(0, -top) }
}

/** A cover beside text: as wide as its height asks for, but never more than half the tile, so large text keeps its room. */
fun Modifier.cover(ratio: Float) = layout { item, limits ->
    val width = minOf((limits.maxHeight * ratio).roundToInt(), limits.maxWidth / 2)
    val placed = item.measure(Constraints.fixed(width, limits.maxHeight))
    layout(placed.width, placed.height) { placed.place(0, 0) }
}

/** One line that shrinks before it is ever cut off. */
@Composable
fun OneLine(text: String, modifier: Modifier = Modifier, style: TextStyle = Type.small, color: Color = Color.Unspecified, least: Float = .72f) =
    Text(text, modifier, color, style = style, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, autoSize = TextAutoSize.StepBased(style.fontSize * least, style.fontSize, style.fontSize * ((1 - least) / 8.01f)))

/** A name as large as its space allows, with the longest word deciding, so words are never split. */
@Composable
fun BigName(text: String, modifier: Modifier, style: TextStyle, most: Int, least: Int = 17) = BoxWithConstraints(modifier) {
    val longest = remember(text) { text.split(' ', '-', '/').maxOf { it.length }.coerceAtLeast(1) }
    val fits = maxWidth.value / (longest * .40f) / LocalDensity.current.fontScale
    val top = fits.toInt().coerceIn(least + 1, most)
    Text(text, Modifier.fillMaxSize(), style = style, overflow = TextOverflow.Ellipsis, autoSize = TextAutoSize.StepBased(least.sp, top.sp, 1.sp))
}

/** Lets a sideways row run to the screen edge although its page is padded. */
fun Modifier.bleed(start: Boolean = true) = layout { item, limits ->
    val edge = Edge.roundToPx(); val left = if (start) edge else 0
    val placed = item.measure(limits.copy(minWidth = limits.maxWidth + left + edge, maxWidth = limits.maxWidth + left + edge))
    layout(placed.width - left - edge, placed.height) { placed.place(-left, 0) }
}

/** Phones get one tray across; tablets and landscape get two side by side. */
val traysAcross: Int
    @Composable get() = if (windowWidth >= 700.dp) 2 else 1

@Composable
fun Bento(cells: List<Cell>, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    // Units are square, and grow taller when the person uses larger text so nothing gets cut.
    val stretch = LocalDensity.current.fontScale.coerceIn(1f, 1.7f)
    Layout(content, modifier.fillMaxWidth()) { items, limits ->
        val gap = Gap.toPx()
        val unit = (limits.maxWidth - gap * (COLUMNS - 1)) / COLUMNS
        val tall = unit * stretch
        fun left(n: Int) = (n * (unit + gap)).roundToInt()
        fun right(n: Int) = (n * (unit + gap) - gap).roundToInt()
        fun top(n: Int) = (n * (tall + gap)).roundToInt()
        fun bottom(n: Int) = (n * (tall + gap) - gap).roundToInt()
        val used = cells.take(items.size)
        val placed = used.mapIndexed { i, t -> items[i].measure(Constraints.fixed(right(t.x + t.w) - left(t.x), bottom(t.y + t.h) - top(t.y))) }
        layout(limits.maxWidth, used.maxOfOrNull { bottom(it.y + it.h) } ?: 0) { placed.forEachIndexed { i, p -> p.place(left(used[i].x), top(used[i].y)) } }
    }
}

/** Tappable compartment: sinks slightly under the finger. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.press(label: String? = null, enabled: Boolean = true, hold: (() -> Unit)? = null, holdLabel: String? = null, action: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val down by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (down) .965f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }.clip(Round).combinedClickable(
        interactionSource = source, indication = ripple(), enabled = enabled, role = Role.Button, onClickLabel = label,
        onLongClick = hold, onLongClickLabel = holdLabel, onClick = action,
    )
}

@Composable
fun Tile(
    modifier: Modifier = Modifier, color: Color = c.tile, ink: Color = c.ink, label: String? = null,
    onClick: (() -> Unit)? = null, content: @Composable BoxScope.() -> Unit,
) {
    Box((if (onClick != null) modifier.press(label, action = onClick) else modifier.clip(Round)).background(color)) {
        CompositionLocalProvider(LocalContentColor provides ink) { content() }
    }
}

/** One of the app's own compartments, wearing the logo's ribbon. */
@Composable
fun BrandTile(ribbon: Ribbon, modifier: Modifier = Modifier, label: String? = null, onClick: (() -> Unit)? = null, content: @Composable BoxScope.() -> Unit) {
    Box((if (onClick != null) modifier.press(label, action = onClick) else modifier.clip(Round)).ribbon(ribbon)) {
        CompositionLocalProvider(LocalContentColor provides ribbon.ink) { content() }
    }
}

@Immutable
data class Hue(val slab: Color, val tint: Color)
private fun hueOf(slab: Int) = Hue(Color(slab), Color(Swatch.tint(slab)))
private val hues = mutableStateMapOf<String, Hue>()
private val unread = hueOf(0xFF1B2A4A.toInt())

/** Slab and tint for a poster. Starts neutral and settles once the picture has been read. */
@Composable
fun hue(url: String, title: String): Hue {
    val target = if (url.isEmpty()) remember(title) { hueOf(Swatch.fallback(title)) } else hues[url] ?: unread
    val slab by animateColorAsState(target.slab, tween(260), label = "slab")
    val tint by animateColorAsState(target.tint, tween(260), label = "tint")
    return Hue(slab, tint)
}

@Composable
fun Poster(url: String, title: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var missing by remember(url) { mutableStateOf(url.isEmpty()) }
    val hue = hue(url, title)
    Box(modifier.background(hue.slab)) {
        if (missing) Monogram(title, hue.tint, Modifier.matchParentSize())
        else AsyncImage(
            model = remember(url) { ImageRequest.Builder(context).data(url).placeholderMemoryCacheKey(url).build() },
            contentDescription = null, contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, -.4f), modifier = Modifier.matchParentSize(),
            onError = { missing = true; hues[url] = hueOf(Swatch.fallback(title)) },
            onSuccess = { state ->
                if (url !in hues) scope.launch {
                    val slab = withContext(Dispatchers.Default) {
                        runCatching {
                            val small = android.graphics.Bitmap.createScaledBitmap(state.result.image.toBitmap(), 20, 28, true)
                            IntArray(560).also { small.getPixels(it, 0, 20, 0, 0, 20, 28) }.let(Swatch::slab)
                        }.getOrNull()
                    }
                    if (slab != null) hues[url] = hueOf(slab)
                }
            },
        )
    }
}

/** A missing cover becomes a type poster instead of a grey hole. */
@Composable
private fun Monogram(title: String, tint: Color, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val letters = title.trim().take(2)
    Box(modifier.clipToBounds().drawWithCache {
        val text = measurer.measure(letters, Type.figure.copy(fontSize = (size.width * 1.15f).toSp()), softWrap = false, maxLines = 1)
        onDrawBehind { drawText(text, tint.copy(alpha = .30f), Offset(-size.width * .05f, size.height - text.size.height * .86f)) }
    })
}

/** Full poster on top, name on a slab of the poster's own colour. */
@Composable
fun PosterTile(anime: Anime, from: String, modifier: Modifier = Modifier, note: String = "", big: Boolean = false, rank: Int = 0) {
    val open = rememberOpen(from)
    val hue = hue(anime.poster, anime.title)
    Tile(modifier, hue.slab, Color.White, "Buka ${anime.title}", { open(anime) }) {
        Column(Modifier.fillMaxSize()) {
            Poster(anime.poster, anime.title, Modifier.weight(1f).fillMaxWidth().hero("$from-${anime.id}"))
            Row(Modifier.padding(start = 12.dp, end = 10.dp, top = 10.dp, bottom = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                if (rank > 0) { Text("$rank", style = Type.title, color = hue.tint); Spacer(Modifier.width(10.dp)) }
                Column {
                    Text(anime.title, style = if (big) Type.item.copy(fontSize = Type.item.fontSize * 1.15f) else Type.item, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (note.isNotEmpty()) Text(note, Modifier.padding(top = 5.dp), style = Type.small, color = hue.tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Narrow poster at the edge with words beside it. */
@Composable
fun StripTile(
    title: String, poster: String, modifier: Modifier = Modifier, unit: String = "", lead: String = "", progress: Float = -1f,
    hero: String = "", onClick: () -> Unit,
) {
    val hue = hue(poster, title)
    Tile(modifier, hue.slab, Color.White, "Buka $title", onClick) {
        Row(Modifier.fillMaxSize()) {
            Poster(poster, title, Modifier.fillMaxHeight().aspectRatio(.7f).hero(hero))
            Column(Modifier.weight(1f).fillMaxHeight().padding(start = 10.dp, end = 8.dp, top = 10.dp, bottom = if (progress >= 0) 12.dp else 9.dp), Arrangement.SpaceBetween) {
                Text(title, style = Type.item.copy(fontSize = Type.item.fontSize * .85f, lineHeight = Type.item.lineHeight * .98f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row {
                    if (unit.isNotEmpty()) Text(unit, Modifier.alignByBaseline(), style = Type.small, color = hue.tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (lead.isNotEmpty()) Text(lead, Modifier.alignByBaseline().padding(start = 5.dp), style = Type.head.copy(fontSize = Type.head.fontSize * .77f), color = Color.White, maxLines = 1)
                }
            }
        }
        if (progress >= 0) Progress(progress, hue.tint, Modifier.align(Alignment.BottomStart))
    }
}

@Composable
fun Progress(value: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 4.dp) {
    Box(modifier.fillMaxWidth().height(height).background(Color.Black.copy(.35f))) {
        Box(Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).fillMaxHeight().background(color))
    }
}
