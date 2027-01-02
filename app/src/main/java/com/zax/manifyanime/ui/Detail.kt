package com.zax.manifyanime.ui

import android.content.Intent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zax.manifyanime.Manify
import com.zax.manifyanime.data.*
import kotlinx.coroutines.delay

private const val PAGE = 50

@Composable
fun DetailScreen(id: Int, hero: String) {
    val core = Manify.core; val store = core.store; val gate = LocalGate.current; val nav = LocalNav.current; val keeper = LocalKeeper.current
    val page = load("anime/$id", 300_000, true)
    val detail = page.read { Detail.of(it) }
    val anime = detail?.anime ?: core.seeds[id]
    val history by store.history.collectAsState(); val watched by store.watched.collectAsState(); val upnext by store.next.collectAsState()
    val mine = remember(history, id) { history.filter { it.anime == id }.associateBy { it.episode } }
    val list = detail?.episodes.orEmpty()

    // What the big button offers: the episode in progress, the one after the last finished, or the first.
    val target = remember(detail, history, upnext, watched) {
        val d = detail ?: return@remember null
        continuing(history.filter { it.anime == id }, upnext).firstOrNull()
            ?: d.episodes.indexOfLast { it.id in watched }.takeIf { it in 0 until d.episodes.lastIndex }?.let { d.watch(d.episodes[it + 1]) }
            ?: d.episodes.firstOrNull()?.let { d.watch(it) }
    }
    LaunchedEffect(target?.episode) { delay(500); target?.let(core::prepare) }
    var newestFirst by rememberSaveable { mutableStateOf(false) }
    var chosen by rememberSaveable { mutableIntStateOf(-1) }
    var flash by remember { mutableIntStateOf(0) }
    var held by remember { mutableStateOf<Episode?>(null) }
    val current = list.indexOfFirst { it.id == target?.episode }.coerceAtLeast(0)
    val part = if (chosen >= 0) chosen else current / PAGE
    val shown = remember(list, part, newestFirst) { list.drop(part * PAGE).take(PAGE).let { if (newestFirst) it.asReversed() else it } }
    val columns = (windowWidth.value / 76).toInt().coerceIn(5, 14)
    val state = rememberLazyListState()
    LaunchedEffect(flash) { if (flash > 0) { delay(2200); flash = 0 } }
    val wide = windowWidth >= 700.dp

    LazyColumn(Modifier.fillMaxSize().imePadding(), state, PaddingValues(start = Edge, end = Edge, bottom = 24.dp)) {
        item("head") {
            Column(Modifier.windowInsetsPadding(topEdge).padding(top = 10.dp)) {
                IconAction(Icons.Back, "Kembali", color = c.tile) { nav.back() }
                if (anime != null) {
                    Text(anime.title, Modifier.padding(top = 14.dp).semantics { heading() }, style = Type.title.copy(fontSize = if (anime.title.length < 34) 42.sp else 34.sp), maxLines = 5, overflow = TextOverflow.Ellipsis)
                    val alt = detail?.alt.orEmpty()
                    if (alt.isNotEmpty() && !alt.equals(anime.title, true)) Note(alt, Modifier.padding(top = 7.dp))
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        if (anime == null) item("wait") {
            if (page.error != null) Trouble(page.error) { core.refresh("anime/$id", 0, true) } else Waiting(Trays.detail)
        } else item("tray") {
            val more: @Composable () -> Unit = {
                if (target != null) PlayTile(target, core.resume(target).seconds, detail) { gate.play(target) }
                else if (detail != null) Tile(Modifier.fillMaxWidth()) { Text("Episode belum tersedia. Simpan dulu supaya mudah ditemukan lagi.", Modifier.padding(18.dp)) }
                if (page.error != null && detail == null) Trouble(page.error) { core.refresh("anime/$id", 0, true) }
                if (detail != null) About(detail) { nav.open("search", it) }
            }
            if (wide) Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Facts(anime, detail, hero, Modifier.weight(1f)); Column(Modifier.weight(1f)) { more() }
            } else Column { Facts(anime, detail, hero, Modifier); Spacer(Modifier.height(Gap)); more() }
        }
        if (detail == null && anime != null && page.error == null) item("coming") { Waiting(Trays.rows, Modifier.padding(top = 28.dp)) }
        if (list.isNotEmpty()) {
            item("episodes") {
                Section("Episode", link = if (newestFirst) "Mulai dari awal" else "Terbaru dulu") { newestFirst = !newestFirst; if (list.size > PAGE) chosen = if (newestFirst) list.lastIndex / PAGE else 0 }
                if (list.size > PAGE) Ranges(list, part, { chosen = it }) { n ->
                    val at = list.indexOfFirst { it.number == n }
                    if (at < 0) core.say("Episode $n tidak ada.") else { chosen = at / PAGE; flash = list[at].id }
                }
            }
            items(shown.chunked(columns), { it.first().id }) { row ->
                Row(Modifier.padding(bottom = Gap), Arrangement.spacedBy(Gap)) {
                    row.forEach { e -> EpisodeTile(e, Modifier.weight(1f), e.id in watched, mine[e.id]?.takeIf { unfinished(it.seconds, it.length) }?.fraction ?: 0f, e.id == target?.episode, e.id == flash, { held = e }) { gate.play(detail!!.watch(e)) } }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            item("hint") { Note("Tahan nomor episode untuk menandainya sudah ditonton.", Modifier.padding(top = 6.dp)) }
        }
        val similar = detail?.similar.orEmpty()
        if (similar.isNotEmpty()) item("similar") {
            Section("Mirip dengan ini")
            LazyRow(Modifier.bleed(), contentPadding = PaddingValues(horizontal = Edge), horizontalArrangement = Arrangement.spacedBy(Gap)) { items(similar, { it.id }) { a -> PosterTile(a, "like$id", Modifier.size(150.dp, 244.dp), episodes(a)) } }
        }
    }
    held?.let { e -> EpisodeSheet(e, list, watched, { held = null }, { gate.ask(detail!!.watch(e)) { w -> keeper.ask(w) } }) { gate.play(detail!!.watch(e)) } }
}

@Composable
private fun Facts(anime: Anime, detail: Detail?, hero: String, modifier: Modifier) {
    val store = Manify.core.store; val context = LocalContext.current
    val saved by store.saved.collectAsState(); val kept = saved.any { it.id == anime.id }
    Bento(Trays.detail, modifier) {
        Tile { Poster(anime.poster, anime.title, Modifier.fillMaxSize().hero(hero)) }
        BrandTile(Ribbon.Sky) { Figure(anime.score?.let { "%.1f".format(java.util.Locale.ROOT, it) } ?: "–", "skor") }
        Tile { Figure(if (anime.episodes > 0) number(anime.episodes) else "–", if (anime.type == "Movie") "film" else "episode") }
        Tile {
            Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 13.dp), Arrangement.SpaceBetween) {
                OneLine(if (anime.status.isEmpty()) anime.type.ifEmpty { "Anime" } else if (anime.airing) "Sedang tayang" else "Sudah tamat", style = Type.item)
                Text(listOf(detail?.season.orEmpty(), detail?.studio.orEmpty()).filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { anime.type }, style = Type.small, color = c.mute, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val save = { val now = store.toggleSaved(anime); Manify.core.say(if (now) "Disimpan ke koleksi" else "Dihapus dari koleksi") }
        val state = Modifier.semantics { toggleableState = if (kept) ToggleableState.On else ToggleableState.Off }
        if (kept) BrandTile(Ribbon.Azure, state, "Hapus dari koleksi", save) { Corner(Icons.ShelfFull, "Disimpan") } else Tile(state, label = "Simpan ke koleksi", onClick = save) { Corner(Icons.Shelf, "Simpan") }
        Tile(label = "Bagikan", onClick = {
            val text = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "${anime.title}, ditonton di Manify Anime")
            runCatching { context.startActivity(Intent.createChooser(text, null)) }
        }) { Corner(Icons.Share, "Bagikan") }
    }
}

@Composable
private fun PlayTile(w: Watch, seconds: Int, detail: Detail?, go: () -> Unit) {
    BrandTile(Ribbon.Azure, Modifier.fillMaxWidth(), "Putar episode ${w.number}", go) {
        Row(Modifier.heightIn(min = 80.dp).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(15.dp), Alignment.CenterVertically) {
            Disc(Icons.Play)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val film = detail?.anime?.type == "Movie" && detail.episodes.size == 1
                Text(if (film) (if (seconds > 0) "Lanjut menonton" else "Tonton film") else (if (seconds > 0 || w.number > 1) "Lanjut episode " else "Mulai episode ") + number(w.number), style = Type.item.copy(fontSize = 25.sp), maxLines = 1)
                Text(if (seconds > 0) clock(seconds) + (if (w.length > 0) " dari ${clock(w.length)}" else "") else detail?.duration.orEmpty().removeSuffix(" per episode").ifEmpty { "Dari awal" }, style = Type.small, color = Color.White.copy(.88f), maxLines = 1)
            }
        }
        if (seconds > 0) Progress(w.fraction, Color.White, Modifier.align(Alignment.BottomStart), 5.dp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun About(d: Detail, genre: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val text = d.anime.synopsis.replace(Regex("\\s+"), " ").replace(Regex("\\.(?=\\p{Lu})"), ". ")
    // Guessed from the length first, so the page does not shift once the text has been measured.
    var long by remember(text) { mutableStateOf(text.length > 170) }
    Column(Modifier.animateContentSize()) {
        if (text.isNotEmpty()) {
            Text(text, Modifier.padding(top = 20.dp), maxLines = if (open) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis, onTextLayout = { if (!open) long = it.hasVisualOverflow })
            if (long || open) Text(if (open) "Ringkas" else "Selengkapnya", Modifier.press { open = !open }.padding(vertical = 13.dp), style = Type.strong, color = c.link)
        }
        if (d.anime.genres.isNotEmpty()) FlowRow(Modifier.padding(top = 4.dp).offset(x = (-8).dp)) {
            d.anime.genres.forEach { g -> Text(g, Modifier.press("Cari genre $g") { genre(g) }.heightIn(min = 44.dp).wrapContentHeight().padding(horizontal = 8.dp), style = Type.item.copy(fontSize = 22.sp), color = c.link) }
        }
    }
}

@Composable
private fun Ranges(list: List<Episode>, part: Int, choose: (Int) -> Unit, jump: (Int) -> Unit) {
    val parts = remember(list) { list.chunked(PAGE).map { "${it.first().number}–${it.last().number}" } }
    val row = rememberLazyListState((part - 1).coerceAtLeast(0)); val keyboard = LocalSoftwareKeyboardController.current
    var text by remember { mutableStateOf("") }
    LaunchedEffect(part) { row.animateScrollToItem((part - 1).coerceAtLeast(0)) }
    Row(Modifier.padding(bottom = Gap), Arrangement.spacedBy(Gap)) {
        Field(text, { v -> text = v.filter { it.isDigit() }.take(5) }, "Nomor", Modifier.width(104.dp), ime = ImeAction.Go, keyboard = KeyboardType.Number) {
            text.toIntOrNull()?.let(jump); text = ""; keyboard?.hide()
        }
        LazyRow(Modifier.weight(1f).bleed(start = false), row, PaddingValues(end = Edge), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(parts) { i, label ->
                val on = i == part
                Box(Modifier.press { choose(i) }.background(if (on) c.azure else c.tile).heightIn(min = 54.dp).padding(horizontal = 16.dp), Alignment.Center) { Text(label, style = Type.strong, color = if (on) Color.White else c.ink) }
            }
        }
    }
}

@Composable
private fun EpisodeTile(e: Episode, modifier: Modifier, done: Boolean, progress: Float, next: Boolean, flash: Boolean, hold: () -> Unit, play: () -> Unit) {
    val fill = if (next) c.azure else if (done) c.done else c.tile
    val ink = if (next) Color.White else if (done) c.onDone else c.ink
    Box(
        modifier.aspectRatio(1f).press("Putar", hold = hold, holdLabel = "Pilihan episode", action = play).background(fill)
            .then(if (flash) Modifier.border(3.dp, c.sky, Round) else Modifier)
            .semantics { contentDescription = "Episode ${e.number}"; stateDescription = if (done) "sudah ditonton" else if (progress > 0) "belum selesai" else "" },
        Alignment.Center,
    ) {
        Text("${e.number}", Modifier.padding(top = if (e.number > 999) 5.dp else 0.dp), style = Type.head.copy(fontSize = if (e.number > 999) 24.sp else 29.sp), color = ink, maxLines = 1, softWrap = false)
        if (done) Glyph(Icons.Check, 12.dp, Modifier.align(Alignment.TopEnd).offset((-8).dp, 7.dp), ink)
        if (progress > 0) Progress(progress, if (next) Color.White else c.sky, Modifier.align(Alignment.BottomStart), 5.dp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EpisodeSheet(e: Episode, list: List<Episode>, watched: Set<Int>, close: () -> Unit, keep: () -> Unit, play: () -> Unit) {
    val store = Manify.core.store; val done = e.id in watched; val before = list.filter { it.number <= e.number }.map { it.id }
    if (!LocalAlone.current) ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(true), shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp), containerColor = if (c.night) c.tile else c.tray, contentColor = c.ink) {
        Fitted { Column(Modifier.padding(start = Edge, end = Edge, bottom = 20.dp), Arrangement.spacedBy(Gap)) {
            Text("Episode ${e.number}", Modifier.padding(start = 6.dp, bottom = 10.dp), style = Type.title)
            val ground = if (c.night) c.done else c.tile
            Action("Putar", Modifier.fillMaxWidth(), Icons.Play) { close(); play() }
            if (!Manify.core.shelf.has(e.id)) Quiet("Unduh", Modifier.fillMaxWidth(), Icons.Down, ground) { close(); keep() }
            Quiet(if (done) "Tandai belum ditonton" else "Tandai sudah ditonton", Modifier.fillMaxWidth(), if (done) Icons.Close else Icons.Check, ground) { store.mark(listOf(e.id), !done); close() }
            if (before.size > 1) Quiet("Tandai sudah ditonton sampai sini", Modifier.fillMaxWidth(), Icons.Check, ground) { store.mark(before, true); close() }
        } }
    }
}
