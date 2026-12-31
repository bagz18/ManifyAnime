package com.zax.manifyanime.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zax.manifyanime.Manify
import com.zax.manifyanime.R
import com.zax.manifyanime.data.*
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.random.Random

const val CHAT = "chat/messages?room=global&limit=30"
val Indonesia: Locale = Locale.forLanguageTag("id-ID")
val dayName: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE", Indonesia)
/** Release days follow Jakarta time, wherever the phone is. */
fun today(): LocalDate = LocalDate.now(ZoneOffset.ofHours(7))
fun number(n: Int): String = "%,d".format(Indonesia, n)
fun episodes(a: Anime) = if (a.type == "Movie" && a.episodes <= 1) "Film" else "${number(a.episodes)} episode"

@Composable
fun HomeScreen() {
    val core = Manify.core; val nav = LocalNav.current; val gate = LocalGate.current
    val page = load("home", keep = true)
    val home = page.read { Home.of(it) }
    val history by core.store.history.collectAsState()
    val upnext by core.store.next.collectAsState()
    val going = remember(history, upnext) { continuing(history, upnext) }
    val across = traysAcross

    Refreshable(page.busy && home != null, { core.refresh("home", 0, true); core.refresh(CHAT, 0); core.refresh("schedule", 0, true) }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = Edge, end = Edge, bottom = 24.dp)) {
            item("top") { HomeTop(offline = page.error != null && home != null) }
            if (home == null) item("wait") {
                if (page.error != null) Unreachable(page.error) { core.refresh("home", 0, true) }
                else Column(verticalArrangement = Arrangement.spacedBy(Gap)) { Waiting(Trays.lead); Waiting(Trays.today); Waiting(Trays.left) }
            } else {
                item("lead") {
                    if (across == 2) Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                        Lead(going.firstOrNull(), home.spotlight, Modifier.weight(1f), 2); TodayTray(Modifier.weight(1f))
                    } else Column(verticalArrangement = Arrangement.spacedBy(Gap)) { Lead(going.firstOrNull(), home.spotlight, Modifier, 3); TodayTray(Modifier) }
                }
                if (going.size > 2) item("going") {
                    Section("Lanjut nonton", link = "Riwayat") { nav.tab("library") }
                    Bento(Trays.links) { going.drop(1).take(2).forEach { w -> StripTile(w.title, w.poster, unit = "Episode ${number(w.number)}", progress = w.fraction) { gate.play(w) } } }
                }
                trays("Baru rilis", home.latest, across, 3, "Semua", { nav.tab("search") }) { a, big ->
                    if (big) PosterTile(a, "new", note = "Episode ${number(a.latest)}", big = true)
                    else { val open = rememberOpen("new"); StripTile(a.title, a.poster, unit = "Ep", lead = number(a.latest), hero = "new-${a.id}") { open(a) } }
                }
                item("genres") { GenreWall(Modifier.padding(top = 28.dp)) { nav.open("search", it) } }
                if (home.popular.size >= 7) item("popular") { Section("Paling ditonton"); Podium(home.popular.take(7)) }
                item("people") { Section("Obrolan dan peringkat"); People() }
                if (home.completed.isNotEmpty()) item("done") {
                    Section("Tamat, siap maraton")
                    LazyRow(Modifier.bleed(), contentPadding = PaddingValues(horizontal = Edge), horizontalArrangement = Arrangement.spacedBy(Gap)) {
                        items(home.completed, { it.id }) { a -> PosterTile(a, "done", Modifier.size(150.dp, 244.dp), episodes(a)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeTop(offline: Boolean) {
    val core = Manify.core; val nav = LocalNav.current
    val signed by core.session.signed.collectAsState()
    val me by core.me.collectAsState()
    if (signed) load("auth/me", 300_000).body?.optJSONObject("data")?.let { u -> LaunchedEffect(u) { core.me.value = u } }
    Row(Modifier.windowInsetsPadding(topEdge).padding(top = 12.dp, bottom = 12.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.logo), null, Modifier.height(32.dp).aspectRatio(432f / 304f))
        Spacer(Modifier.width(11.dp))
        Text("Manify", Modifier.weight(1f).semantics { heading() }, style = Type.title.copy(fontSize = 36.sp))
        if (offline) Note("Salinan offline", Modifier.padding(end = 10.dp))
        val user = me
        if (signed && user != null) Box(Modifier.press("Buka profil") { nav.tab("profile") }.padding(3.dp).semantics { contentDescription = "Profil ${user.str("name")}" }) { Avatar(imageUrl(user.str("avatar_url")), user.str("name").ifEmpty { user.str("username") }, 42.dp) }
        else if (!signed) Text("Masuk", Modifier.press("Buka profil") { nav.tab("profile") }.background(c.tile).padding(horizontal = 18.dp, vertical = 14.dp), style = Type.strong)
    }
}

/** Alternates mirrored trays of four, so the eye travels down in a zigzag. */
fun LazyListScope.trays(title: String, list: List<Anime>, across: Int, most: Int, link: String = "", open: () -> Unit = {}, tile: @Composable (Anime, Boolean) -> Unit) {
    val groups = list.chunked(4).filter { it.size == 4 }.take(if (across == 2) most + most % 2 else most)
    if (groups.isEmpty()) return
    item(title) { Section(title, link = link, action = open) }
    val sets = groups.chunked(across)
    sets.forEachIndexed { row, set ->
        item("$title-$row") {
            Row(Modifier.padding(bottom = if (row < sets.lastIndex) Gap else 0.dp), Arrangement.spacedBy(Gap)) {
                set.forEachIndexed { i, group ->
                    Bento(if ((row + i) % 2 == 0) Trays.left else Trays.right, Modifier.weight(1f)) { group.forEachIndexed { n, a -> tile(a, n == 0) } }
                }
                if (set.size < across) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Lead(going: Watch?, spotlight: List<Anime>, modifier: Modifier, rows: Int) {
    val gate = LocalGate.current; val open = rememberOpen("lead")
    val rest = remember(going, spotlight) { spotlight.filter { it.id != going?.anime } }
    val first = if (going != null) 1 else 0
    val count = rest.size + first
    if (count == 0) return
    val pager = rememberPagerState { count }
    Bento(listOf(Cell(0, 0, 4, rows)), modifier) {
        Box {
            HorizontalPager(pager, Modifier.fillMaxSize(), pageSpacing = Gap, key = { if (it < first) "going" else rest[it - first].id }) { index ->
                val w = going.takeIf { index < first }
                val a = if (w == null) rest[index - first] else null
                val title = a?.title ?: w!!.title; val poster = a?.poster ?: w!!.poster
                val hue = hue(poster, title)
                Tile(Modifier.fillMaxSize(), hue.slab, Color.White, if (w != null) "Lanjutkan $title" else "Buka $title", { if (w != null) gate.play(w) else open(a!!) }) {
                    Row {
                        Column(Modifier.weight(1f).fillMaxHeight().padding(16.dp)) {
                            Text(
                                if (w != null) (if (w.seconds > 0) "Lanjut episode ${number(w.number)}" else "Berikutnya, episode ${number(w.number)}")
                                else listOf(a!!.type, a.score?.let { "Skor $it" }.orEmpty()).filter { it.isNotEmpty() }.joinToString("   "),
                                style = Type.small, color = hue.tint, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Text(title, Modifier.weight(1f).padding(top = 10.dp, bottom = 10.dp).snug(30.sp), style = Type.title, autoSize = TextAutoSize.StepBased(22.sp, 44.sp, 1.sp), overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Disc(if (w != null) Icons.Play else Icons.Forward)
                                Spacer(Modifier.width(11.dp))
                                Text(if (w != null) (if (w.seconds > 0) clock(w.seconds) else "Mulai") else "${number(a!!.episodes)} eps", style = Type.strong, maxLines = 1)
                            }
                        }
                        Poster(poster, title, Modifier.fillMaxHeight().aspectRatio(.667f, true).hero(if (a != null) "lead-${a.id}" else ""))
                    }
                    if (w != null && w.seconds > 0) Progress(w.fraction, hue.tint, Modifier.align(Alignment.BottomStart), 6.dp)
                }
            }
            if (count > 1) Row(Modifier.align(Alignment.TopEnd).padding(12.dp).clip(CircleShape).background(Color.Black.copy(.55f)).padding(7.dp), Arrangement.spacedBy(4.dp)) {
                repeat(count) { val on = it == pager.currentPage; Box(Modifier.size(if (on) 14.dp else 5.dp, 5.dp).clip(CircleShape).background(if (on) c.sky else Color.White.copy(.7f))) }
            }
        }
    }
}

@Composable
fun Disc(icon: ImageVector, modifier: Modifier = Modifier) = Box(modifier.size(44.dp).clip(CircleShape).background(Color.White), Alignment.Center) { Glyph(icon, 20.dp, tint = c.deep) }

@Composable
private fun TodayTray(modifier: Modifier) {
    val nav = LocalNav.current
    val schedule = load("schedule", 600_000, true).body?.optJSONObject("data")
    val online = load(CHAT, 30_000).body?.optInt("online_count") ?: 0
    val rooms = load("watch-parties", 30_000).body?.rows()?.size ?: 0
    val date = today(); val name = date.format(dayName)
    val airing = remember(schedule, name) { schedule?.rows(name)?.map { Anime.of(it) }.orEmpty().sortedBy { it.releaseTime.ifEmpty { "99" } } }
    Bento(Trays.today, modifier) {
        BrandTile(Ribbon.Sky, label = "Buka jadwal", onClick = { nav.tab("schedule") }) {
            Column(Modifier.fillMaxSize().padding(14.dp)) {
                Text("$name, ${date.format(DateTimeFormatter.ofPattern("MMMM", Indonesia))}", style = Type.small, maxLines = 1)
                Text("${date.dayOfMonth}", Modifier.padding(top = 11.dp).weight(1f).snug(92.sp), style = Type.figure.copy(fontSize = 92.sp), maxLines = 1)
                val next = airing.firstOrNull { it.airsAt > System.currentTimeMillis() } ?: airing.firstOrNull()
                Text(
                    when { schedule == null -> "Buka jadwal"; next == null -> "Tidak ada rilis hari ini"; else -> "${next.releaseTime} ${next.title}".trim() },
                    style = Type.small, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        BrandTile(Ribbon.Cobalt, label = "Buka nonton bareng", onClick = { nav.open("party") }) {
            Row(Modifier.fillMaxSize().padding(start = 14.dp, end = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Nonton bareng", style = Type.item, maxLines = 1)
                    Text(if (rooms > 0) "$rooms ruang aktif" else "Gabung dengan kode", Modifier.padding(top = 5.dp), style = Type.small, color = Color.White.copy(.86f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Glyph(Icons.People, 28.dp)
            }
        }
        DiceTile()
        Tile(label = "Buka obrolan", onClick = { nav.open("chat") }) { Corner(Icons.Chat, if (online > 1) "$online online" else "Obrolan") }
    }
}

@Composable
private fun DiceTile() {
    val core = Manify.core; val open = rememberOpen("dice")
    var rolling by remember { mutableStateOf(false) }
    val first = "catalog?limit=100&page=1"
    BrandTile(Ribbon.Azure, label = "Buka anime acak", onClick = {
        if (!rolling) {
            rolling = true
            // Picks a page first, then a title on it, so the whole catalogue is in play.
            fun roll(pages: Int) = core.act("catalog?limit=100&page=${Random.nextInt(pages.coerceAtLeast(1)) + 1}", failed = { rolling = false }) { r ->
                rolling = false
                r.rows().randomOrNull()?.let { open(Anime.of(it)) }
            }
            fun pages(r: org.json.JSONObject?) = r?.optJSONObject("pagination")?.optInt("total_pages") ?: 0
            val known = pages(core.page(first).value.body)
            if (known > 0) roll(known) else core.act(first, failed = { rolling = false }) { r -> core.page(first).value = Load(r, System.currentTimeMillis()); roll(pages(r)) }
        }
    }) { Corner(Icons.Dice, if (rolling) "Mengocok" else "Acak") }
}

/** Icon in one corner, word in the opposite one: the standard face of a small compartment. */
@Composable
fun BoxScope.Corner(icon: ImageVector, text: String) {
    Glyph(icon, 26.dp, Modifier.align(Alignment.TopStart).offset(12.dp, 12.dp))
    Text(text, Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 4.dp, bottom = 12.dp), style = Type.small, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
}
/** Number in one corner, unit in the other. */
@Composable
fun BoxScope.Figure(value: String, unit: String) {
    Text(value, Modifier.align(Alignment.TopStart).padding(start = 12.dp, end = 4.dp, top = 13.dp), style = Type.head.copy(fontSize = if (value.length > 4) 25.sp else 30.sp), maxLines = 1, softWrap = false)
    Text(unit, Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 4.dp, bottom = 12.dp), style = Type.small, color = LocalContentColor.current.copy(alpha = .74f), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Podium(list: List<Anime>) {
    val open = rememberOpen("top")
    Bento(Trays.podium) {
        list.forEachIndexed { i, a ->
            when (i) {
                0 -> {
                    val hue = hue(a.poster, a.title)
                    Tile(color = hue.slab, ink = Color.White, label = "Buka ${a.title}", onClick = { open(a) }) {
                        Row {
                            Poster(a.poster, a.title, Modifier.fillMaxHeight().aspectRatio(.75f, true).hero("top-${a.id}"))
                            Column(Modifier.weight(1f).fillMaxHeight().padding(14.dp)) {
                                Text("1", Modifier.snug(64.sp), style = Type.figure, color = hue.tint)
                                Text(a.title, Modifier.weight(1f).padding(top = 10.dp, bottom = 8.dp), style = Type.head, autoSize = TextAutoSize.StepBased(19.sp, 32.sp, 1.sp), overflow = TextOverflow.Ellipsis)
                                Text(episodes(a), style = Type.small, color = hue.tint, maxLines = 1)
                            }
                        }
                    }
                }
                1, 2 -> PosterTile(a, "top", rank = i + 1)
                else -> StripTile(a.title, a.poster, unit = episodes(a), hero = "top-${a.id}") { open(a) }
            }
        }
    }
}

private val familiar = listOf(
    "Action", "Fantasy", "Comedy", "Drama", "Adventure", "Slice of Life", "Romance", "Sports", "Mystery", "Sci-Fi", "Supernatural", "Horror", "Suspense",
    "Gourmet", "Award Winning", "Avant Garde", "Girls Love",
)
private val adult = setOf("Ecchi", "Erotica", "Hentai")

/** Genres as words on a wall instead of boxed into chips. Adult genres stay off the home screen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GenreWall(modifier: Modifier = Modifier, everything: Boolean = false, pick: (String) -> Unit) {
    val all = load("genres", 3_600_000, true).body
    val names = remember(all, everything) {
        all?.rows()?.map { it.str("name") }?.filter { it.length > 2 && (everything || it !in adult) }.orEmpty()
            .sortedBy { g -> if (g in adult) 99 else familiar.indexOf(g).let { if (it < 0) 50 else it } }
    }
    if (names.isEmpty()) return
    Tile(modifier.fillMaxWidth()) {
        FlowRow(Modifier.padding(10.dp)) {
            names.forEachIndexed { i, g ->
                val loud = i % 5 == 1 && i < 12
                Text(
                    g, Modifier.align(Alignment.CenterVertically).press("Cari genre $g") { pick(g) }.heightIn(min = 44.dp).wrapContentHeight().padding(horizontal = 8.dp),
                    style = if (loud) Type.title.copy(fontSize = 38.sp) else Type.head.copy(fontSize = 27.sp),
                    color = when { loud -> c.link; i % 2 == 0 -> c.mute; else -> c.ink }, maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun People() {
    val nav = LocalNav.current
    val ranks = load("leaderboard?type=level", 300_000).body?.rows().orEmpty()
    val chat = load(CHAT, 30_000).body?.rows("messages").orEmpty()
    Bento(Trays.pair) {
        BrandTile(Ribbon.Cobalt, label = "Buka obrolan", onClick = { nav.open("chat") }) {
            Column(Modifier.fillMaxSize().padding(14.dp), Arrangement.spacedBy(12.dp)) {
                Glyph(Icons.Chat, 28.dp)
                Spacer(Modifier.weight(1f))
                if (chat.isEmpty()) Text("Belum ada obrolan. Mulai duluan.", style = Type.head)
                // Larger phones have room for a third message
                chat.takeLast(if (windowWidth >= 385.dp && LocalDensity.current.fontScale < 1.15f) 3 else 2).forEach { m ->
                    Column {
                        Text(m.str("display_name").ifEmpty { m.str("username") }, style = Type.small, color = Color(0xFFA9DCFF), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(m.str("text").ifEmpty { "Lampiran" }, style = Type.note, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Tile(label = "Buka peringkat", onClick = { nav.open("ranks") }) {
            Column(Modifier.fillMaxSize().padding(14.dp)) {
                Glyph(Icons.Trophy, 28.dp)
                Spacer(Modifier.weight(1f))
                if (ranks.isEmpty()) Text("Peringkat", style = Type.head)
                ranks.take(3).forEach { r ->
                    Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                        Avatar(imageUrl(r.str("avatar_url")), r.str("username"), 36.dp)
                        Column {
                            Text(r.str("username"), style = Type.strong.copy(fontSize = 14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Level ${r.optInt("level")}", style = Type.small, color = c.mute, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
