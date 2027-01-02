package com.zax.manifyanime.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zax.manifyanime.Manify
import com.zax.manifyanime.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.URLEncoder

private fun q(s: String) = URLEncoder.encode(s, "UTF-8")
private val wholeRow: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
private val gridColumns: Int
    @Composable get() = (windowWidth.value / 125).toInt().coerceIn(3, 8)

/** Results survive navigation because they live outside the composition. */
@Stable
private class Results(val key: String) {
    val list = mutableStateListOf<Anime>()
    var page by mutableIntStateOf(0); private set
    var pages by mutableIntStateOf(1); private set
    var total by mutableIntStateOf(0); private set
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null)
    /** Runs outside the screen: a layout change must not throw away an answer that is on its way, or the page stays empty. */
    fun more() {
        if (busy || page >= pages) return
        busy = true; error = null
        Manify.core.scope.launch {
            try {
                val r = Manify.core.net.call("$key&page=${page + 1}&limit=24")
                val have = list.map { it.id }.toSet()
                list += r.rows().map { Anime.of(it) }.filter { it.id > 0 && it.id !in have }.distinctBy { it.id }
                val p = r.optJSONObject("pagination")
                page++; pages = p?.optInt("total_pages") ?: 1; total = p?.optInt("total_items") ?: list.size
            } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.told() } finally { busy = false }
        }
    }
}
private val recent = ArrayDeque<Results>()
private fun resultsFor(key: String): Results = recent.firstOrNull { it.key == key } ?: Results(key).also { recent.addFirst(it); if (recent.size > 4) recent.removeLast() }

@Composable
fun SearchScreen(start: String) {
    val nav = LocalNav.current; val keyboard = LocalSoftwareKeyboardController.current
    var text by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var genre by rememberSaveable { mutableStateOf(start) }
    var sort by rememberSaveable { mutableStateOf("updated") }
    LaunchedEffect(text) { delay(400); query = text.trim() }
    val key = "catalog?q=${q(query)}&genre=${q(genre)}&order_by=$sort"
    val results = remember(key) { resultsFor(key) }
    val grid = rememberLazyGridState()
    var shown by rememberSaveable { mutableStateOf(key) }
    LaunchedEffect(key) { if (shown != key) { shown = key; grid.scrollToItem(0) } }
    var attempt by remember { mutableIntStateOf(0) }
    val wakes by Manify.core.wakes.collectAsState()
    LaunchedEffect(wakes) { if (results.error != null) { results.error = null; attempt++ } }
    val nearEnd by remember(results) { derivedStateOf { (grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= grid.layoutInfo.totalItemsCount - 10 } }
    LaunchedEffect(results, nearEnd, results.page, attempt) { if (results.page == 0 || nearEnd && results.error == null) results.more() }

    LazyVerticalGrid(
        GridCells.Fixed(gridColumns), Modifier.fillMaxSize().imePadding(), grid, PaddingValues(start = Edge, end = Edge, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(Gap), horizontalArrangement = Arrangement.spacedBy(Gap),
    ) {
        item("head", wholeRow) {
            Column(Modifier.windowInsetsPadding(topEdge).padding(top = 12.dp), Arrangement.spacedBy(Gap)) {
                Row(Modifier.heightIn(min = 48.dp).padding(bottom = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    if (nav.stack.size > 1) IconAction(Icons.Back, "Kembali", color = c.tile) { nav.back() }
                    Text(genre.ifEmpty { "Jelajah" }, Modifier.weight(1f).semantics { heading() }, style = Type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (genre.isNotEmpty() && nav.stack.size == 1) IconAction(Icons.Close, "Hapus genre", color = c.tile, glyph = 20.dp) { genre = "" }
                }
                Field(text, { text = it }, if (genre.isEmpty()) "Judul anime" else "Judul dalam $genre", Modifier.fillMaxWidth(), Icons.Search, ime = ImeAction.Search) { query = text.trim(); keyboard?.hide() }
                Choices(listOf("updated" to "Baru", "popular" to "Populer", "score" to "Skor", "title" to "A–Z"), sort) { sort = it }
            }
        }
        if (query.isEmpty() && genre.isEmpty()) item("wall", wholeRow) { GenreWall(everything = true) { genre = it } }
        if (results.total > 0) item("count", wholeRow) { Note("${number(results.total)} judul", Modifier.padding(start = 4.dp, top = 6.dp)) }
        // Now and then a result opens up to show what a poster alone cannot.
        itemsIndexed(results.list, { _, a -> a.id }, { i, _ -> if (i % 13 == 0) GridItemSpan(maxLineSpan) else GridItemSpan(1) }) { i, a ->
            if (i % 13 == 0) WideResult(a) else PosterTile(a, "find", Modifier.fillMaxWidth().aspectRatio(.5f), if (a.episodes > 0) "${number(a.episodes)} eps" else a.type)
        }
        item("tail", wholeRow) {
            val error = results.error
            when {
                error != null -> Trouble(error) { results.error = null; attempt++ }
                results.list.isEmpty() && results.page == 0 -> Waiting(Trays.pair)
                results.list.isEmpty() -> Blank("Tidak ketemu", "Tidak ada judul yang cocok dengan “${query.ifEmpty { genre }}”. Coba judul Jepang atau Inggrisnya.")
                results.page < results.pages -> Waiting(Trays.links)
            }
        }
    }
}

@Composable
private fun WideResult(a: Anime) {
    val open = rememberOpen("find"); val hue = hue(a.poster, a.title)
    Tile(Modifier.fillMaxWidth(), hue.slab, Color.White, "Buka ${a.title}", { open(a) }) {
        Column(Modifier.heightIn(min = 156.dp).padding(start = 124.dp, end = 14.dp, top = 15.dp, bottom = 14.dp), Arrangement.Center) {
            Text(a.title, style = Type.head, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (a.genres.isNotEmpty()) Text(a.genres.take(3).joinToString(", "), Modifier.padding(top = 8.dp), style = Type.note, maxLines = 2)
            Text(listOf(a.score?.let { "Skor $it" }.orEmpty(), episodes(a)).filter { it.isNotEmpty() }.joinToString("   "), Modifier.padding(top = 8.dp), style = Type.small, color = hue.tint, maxLines = 1)
        }
        Box(Modifier.matchParentSize()) { Poster(a.poster, a.title, Modifier.width(110.dp).fillMaxHeight().hero("find-${a.id}")) }
    }
}

@Composable
fun ScheduleScreen() {
    val core = Manify.core
    val page = load("schedule", 600_000, true)
    val data = page.body?.optJSONObject("data")
    var chosen by rememberSaveable { mutableIntStateOf(0) }
    val start = today()
    val week = remember(data, start) {
        (0L..6L).map { n -> start.plusDays(n).let { d -> d to (data?.rows(d.format(dayName))?.map { Anime.of(it) }.orEmpty() + announced(page.body, d.format(dayName))).distinctBy { it.id }.sortedBy { it.releaseTime.ifEmpty { "99" } } } }
    }
    val most = week.maxOf { it.second.size }.coerceAtLeast(1)
    Refreshable(page.busy && data != null, { core.refresh("schedule", 0, true) }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = Edge, end = Edge, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(Gap)) {
            item("head") {
                Column(Modifier.windowInsetsPadding(topEdge).padding(top = 16.dp, bottom = 6.dp)) {
                    Text("Jadwal", Modifier.semantics { heading() }, style = Type.title)
                    Note("Perkiraan subtitle Indonesia tersedia, WIB", Modifier.padding(top = 7.dp, bottom = 16.dp))
                    // The taller the column, the more releases that day.
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.Bottom) {
                        week.forEachIndexed { i, (date, items) ->
                            val on = i == chosen; val ink = if (on) c.deep else c.ink
                            Column(
                                Modifier.weight(1f).heightIn(min = (88 + 58 * items.size / most).dp).press { chosen = i }.background(if (on) c.sky else c.tile).padding(vertical = 11.dp)
                                    .semantics(mergeDescendants = true) { role = Role.Tab; selected = on; contentDescription = "${date.format(dayName)} ${date.dayOfMonth}, ${items.size} rilis" },
                                Arrangement.SpaceBetween, Alignment.CenterHorizontally,
                            ) {
                                Text("${items.size}", style = Type.small, color = if (on) c.deep else c.mute)
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(date.format(dayName).take(3), Modifier.padding(top = 14.dp), style = Type.small, color = ink)
                                    Text("${date.dayOfMonth}", Modifier.padding(top = 6.dp), style = Type.head, color = ink)
                                }
                            }
                        }
                    }
                }
            }
            when {
                data == null && page.error != null -> item { Trouble(page.error) { core.refresh("schedule", 0, true) } }
                data == null -> item { Waiting(Trays.rows) }
                // The chosen day first, then the rest of the week, so the page never ends abruptly.
                else -> (chosen..6).forEach { n ->
                    val (date, list) = week[n]
                    item("day-$n") {
                        Text(when (n) { 0 -> "Hari ini"; 1 -> "Besok"; else -> date.format(dayName) }, Modifier.padding(top = if (n == chosen) 12.dp else 22.dp, bottom = 5.dp).semantics { heading() }, style = Type.head)
                        if (list.isEmpty()) Note("Tidak ada rilis.", Modifier.padding(top = 38.dp))
                    }
                    items(list, { "$n-${it.id}" }) { a -> Airing(a, n == 0) }
                }
            }
        }
    }
}

/** Hour on the left, title on the right, both as tall as the longer of the two. */
@Composable
private fun Airing(a: Anime, today: Boolean) {
    val open = rememberOpen("air"); val hue = hue(a.poster, a.title); val soon = a.id < 0
    Box {
        Tile(Modifier.fillMaxWidth().padding(start = 86.dp), hue.slab, Color.White, if (soon) "Kapan tersedia" else "Buka ${a.title}", { if (soon) Manify.core.say("Belum ada di Manify. Muncul di sini begitu episodenya tersedia.") else open(a) }) {
            Column(Modifier.heightIn(min = 112.dp).padding(start = 92.dp, end = 12.dp, top = 13.dp, bottom = 12.dp), Arrangement.spacedBy(9.dp, Alignment.CenterVertically)) {
                if (soon) Tag("Segera")
                Text(a.title, style = Type.item, maxLines = 3, overflow = TextOverflow.Ellipsis)
                val note = listOf(if (a.nextEpisode > 0) "Episode ${number(a.nextEpisode)}" else "", if (today) away(a.airsAt) else "").filter { it.isNotEmpty() }.joinToString(", ")
                if (note.isNotEmpty()) Text(note, style = Type.small, color = hue.tint)
            }
            Box(Modifier.matchParentSize()) { Poster(a.poster, a.title, Modifier.width(80.dp).fillMaxHeight().hero(if (soon) "" else "air-${a.id}")) }
        }
        Box(Modifier.matchParentSize()) {
            Tile(Modifier.width(78.dp).fillMaxHeight()) {
                Text(a.releaseTime.ifEmpty { "–" }, Modifier.align(Alignment.Center), style = Type.head.copy(fontSize = Type.head.fontSize * .94f), maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
fun LibraryScreen(first: String = "") {
    val core = Manify.core; val store = core.store; val nav = LocalNav.current; val gate = LocalGate.current
    val saved by store.saved.collectAsState(); val history by store.history.collectAsState()
    val kept by core.shelf.items.collectAsState(); val states by core.shelf.states.collectAsState(); val keeper = LocalKeeper.current
    FollowShelf()
    var part by rememberSaveable { mutableStateOf(first.ifEmpty { if (saved.isEmpty() && history.isNotEmpty()) "history" else "saved" }) }
    LazyVerticalGrid(
        GridCells.Fixed(gridColumns), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = Edge, end = Edge, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(Gap), horizontalArrangement = Arrangement.spacedBy(Gap),
    ) {
        item("head", wholeRow) {
            Column(Modifier.windowInsetsPadding(topEdge).padding(top = 16.dp), Arrangement.spacedBy(16.dp)) {
                Text("Koleksi", Modifier.semantics { heading() }, style = Type.title)
                Choices(listOf("saved" to "Disimpan ${saved.size}", "history" to "Riwayat ${history.size}", "kept" to "Unduhan ${kept.size}"), part) { part = it }
            }
        }
        if (part == "saved") {
            if (saved.isEmpty()) item("none", wholeRow) { Blank("Rak masih kosong", "Simpan anime dari halamannya. Yang kamu simpan tetap bisa dibuka di sini saat offline.", "Cari anime", Icons.Search) { nav.tab("search") } }
            itemsIndexed(saved, { _, a -> a.id }) { _, a -> PosterTile(Anime(a.id, a.title, a.poster), "shelf", Modifier.fillMaxWidth().aspectRatio(.5f)) }
        } else if (part == "kept") {
            if (kept.isEmpty()) item("none", wholeRow) { Blank("Belum ada unduhan", "Ketuk Unduh di halaman nonton. Berkasnya masuk ke folder Download/ManifyAnime dan bisa ditonton di sini tanpa internet.", "Cari anime", Icons.Search) { nav.tab("search") } }
            itemsIndexed(kept, { _, k -> "k${k.watch.episode}" }, { _, _ -> GridItemSpan(maxLineSpan) }) { _, k ->
                val w = k.watch; val f = states[w.episode]; val ready = f?.state == Fetch.State.Ready
                Row(Modifier.height(100.dp), Arrangement.spacedBy(Gap)) {
                    StripTile(w.title, w.poster, Modifier.weight(1f).fillMaxHeight(), unit = "Episode ${number(w.number)}, ${told(f)}", progress = if (f != null && !ready && f.state != Fetch.State.Failed) f.share else -1f) {
                        if (f?.state == Fetch.State.Failed) gate.ask(w) { keeper.ask(w) } else if (ready) gate.play(w) else core.say("Tunggu sampai unduhannya selesai.")
                    }
                    Tile(Modifier.width(52.dp).fillMaxHeight().semantics { contentDescription = (if (ready) "Hapus unduhan " else "Batalkan unduhan ") + "${w.title} episode ${w.number}" }, onClick = { keeper.removing = w }) { Glyph(if (ready) Icons.Trash else Icons.Close, 18.dp, Modifier.align(Alignment.Center), c.mute) }
                }
            }
        } else {
            if (history.isEmpty()) item("none", wholeRow) { Blank("Belum ada tontonan", "Episode yang kamu putar tercatat di sini, lengkap dengan menit terakhirnya.", "Cari anime", Icons.Search) { nav.tab("search") } }
            itemsIndexed(history, { _, w -> "h${w.episode}" }, { _, _ -> GridItemSpan(maxLineSpan) }) { _, w ->
                Row(Modifier.height(100.dp), Arrangement.spacedBy(Gap)) {
                    StripTile(w.title, w.poster, Modifier.weight(1f).fillMaxHeight(), unit = "Episode ${number(w.number)}, " + if (finished(w.seconds, w.length)) "selesai" else clock(w.seconds), progress = w.fraction) { gate.play(w) }
                    Tile(Modifier.width(52.dp).fillMaxHeight().semantics { contentDescription = "Hapus ${w.title} episode ${w.number} dari riwayat" }, onClick = { store.forget(w) }) { Glyph(Icons.Close, 18.dp, Modifier.align(Alignment.Center), c.mute) }
                }
            }
        }
    }
}
