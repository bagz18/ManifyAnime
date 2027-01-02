package com.zax.manifyanime.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.zax.manifyanime.Manify
import com.zax.manifyanime.data.*
import org.json.JSONObject

const val FRIENDS = "friends"

/** Whose card lies on top of everything, 0 for nobody's. */
@Stable
class Cards { var shown by mutableIntStateOf(0); private set; fun show(id: Int) { if (id > 0 && id != Person.DESK) shown = id }; fun close() { shown = 0 } }
val LocalCards = staticCompositionLocalOf { Cards() }

/** A picture that opens the person's card. */
@Composable
fun Face(id: Int, url: String, name: String, size: Dp, plus: Boolean = false, modifier: Modifier = Modifier) {
    val cards = LocalCards.current
    Box(modifier.clip(CircleShape).clickable(onClickLabel = "Lihat profil") { cards.show(id) }.semantics { contentDescription = "Kartu $name" }) { Avatar(url, name, size, plus = plus) }
}

/** Something green where someone is here right now. */
@Composable
fun BoxScope.Here(ground: Color, size: Dp = 15.dp) = Box(Modifier.align(Alignment.BottomEnd).size(size).clip(CircleShape).background(ground).padding(3.dp).clip(CircleShape).background(Color(0xFF1FC16B)))

/** The ring around a friend's picture fills up with the closeness of this level. */
@Composable
fun Ringed(bond: Bond?, modifier: Modifier = Modifier, width: Dp = 3.dp, content: @Composable BoxScope.() -> Unit) {
    val turn = remember { Animatable(0f) }; val share = bond?.share ?: 0f
    LaunchedEffect(share) { turn.animateTo(share, tween(900, 160)) }
    val lit = c.sky; val deep = c.azure; val ground = c.done
    Box(modifier.drawWithContent {
        drawContent()
        val w = width.toPx(); val box = Size(size.width - w, size.height - w); val at = Offset(w / 2, w / 2)
        drawArc(ground, 0f, 360f, false, at, box, style = Stroke(w))
        if (turn.value > 0) drawArc(Brush.sweepGradient(listOf(deep, lit, deep)), -90f, 360f * turn.value, false, at, box, style = Stroke(w, cap = StrokeCap.Round))
    }.padding(width + 2.dp), Alignment.Center, content = content)
}

/** How close two people are: the name of the level, how far into it they are, and what it was made of. */
@Composable
private fun BondTile(b: Bond, ground: Color) {
    val grown = remember { Animatable(0f) }
    LaunchedEffect(b.points) { grown.animateTo(b.share, spring(.75f, 90f)) }
    val deep = c.azure; val lit = c.sky
    Tile(Modifier.fillMaxWidth(), ground) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Glyph(Icons.Heart, 20.dp, tint = c.link); Text(b.name, Modifier.weight(1f).padding(start = 9.dp), style = Type.item)
                Text(if (b.next > 0) "${number(b.next - b.points)} poin lagi" else "${number(b.points)} poin", style = Type.small, color = c.mute)
            }
            Box(Modifier.fillMaxWidth().height(9.dp).clip(CircleShape).background(if (c.night) c.tray else c.done).drawWithContent {
                drawRoundRect(Brush.horizontalGradient(listOf(deep, lit)), size = Size(size.width * grown.value.coerceIn(0f, 1f), size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2))
            })
            if (b.story.isNotEmpty()) Note(b.story)
        }
    }
}

/** Somebody's card: who they are, how close the two of you are, and what can be done. */
@Composable
fun PersonCard(id: Int, close: () -> Unit) {
    val core = Manify.core; val nav = LocalNav.current; val context = LocalContext.current; val me = whoAmI()
    val signed by core.session.signed.collectAsState()
    val route = "users/$id/profile"; val page = load(route, 5_000); val p = page.read { Person.of(it.getJSONObject("data")) }
    val here = if (signed && id != me.id) load("users/$id/presence", 10_000).body?.optJSONObject("data")?.flag("online") == true else false
    var busy by remember { mutableStateOf(false) }; var sure by remember { mutableStateOf(false) }; var away by remember { mutableStateOf(false) }
    val fresh = { busy = false; core.refresh(route, 0); core.refresh(FRIENDS, 0) }
    fun ask(where: String, body: JSONObject?, method: String = "POST") { if (!busy) { busy = true; core.act(where, body, method, failed = { busy = false }) { r -> r.str("message").let { if (it.isNotEmpty()) core.say(it) }; fresh() } } }
    if (!LocalAlone.current) Dialog(close) {
        Fitted {
            // Turned towards the reader like a card from a deck
            val turned = remember { Animatable(0f) }
            LaunchedEffect(Unit) { turned.animateTo(1f, spring(.66f, 300f)) }
            val ground = if (c.night) c.tile else c.tray; val inner = inset
            Column(
                Modifier.graphicsLayer { val g = turned.value; rotationY = (1 - g) * -48f; scaleX = .78f + .22f * g; scaleY = .78f + .22f * g; alpha = (g * 2f).coerceIn(0f, 1f); cameraDistance = 14 * density }
                    .fillMaxWidth().widthIn(max = 400.dp).clip(RoundedCornerShape(30.dp)).background(ground).verticalScroll(rememberScrollState()).semantics { contentDescription = "Kartu profil" },
            ) {
                Box(Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().height(128.dp).then(if (p?.banner == null) Modifier.ribbon(Ribbon.Azure) else Modifier.background(c.deep))) {
                        p?.banner?.let { Banner(it) }
                        if (p != null && p.level > 0) Column(Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = 18.dp), horizontalAlignment = Alignment.End) {
                            Text("Level", style = Type.small, color = Color.White); Text("${p.level}", Modifier.snug(52.sp).padding(top = 2.dp), style = Type.figure.copy(fontSize = 52.sp), color = Color.White)
                        }
                    }
                    Box(Modifier.padding(start = 18.dp, top = 82.dp)) {
                        Box(Modifier.clip(CircleShape).background(ground).padding(4.dp)) { Avatar(p?.avatar.orEmpty(), p?.name.orEmpty(), 88.dp, plus = p?.plus == true) }
                        if (here) Here(ground, 24.dp)
                    }
                }
                Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 18.dp), Arrangement.spacedBy(Gap)) {
                    when {
                        p == null && page.error != null -> Trouble(page.error) { core.refresh(route, 0) }
                        p == null -> Waiting(Trays.links)
                        else -> {
                            Row(Modifier.padding(bottom = 2.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                                Text(p.name, Modifier.weight(1f, false), style = Type.title.copy(fontSize = 32.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (p.staff) Tag("Admin", color = c.cobalt, ink = Color.White); if (p.plus) Tag("Plus")
                            }
                            Note("@${p.call}" + if (here) ", sedang online" else "")
                            if (p.bio.isNotEmpty()) Text(p.bio, maxLines = 4, overflow = TextOverflow.Ellipsis)
                            Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(Gap)) {
                                Tile(Modifier.weight(1f).height(84.dp), inner) { Figure(number(p.anime), "anime ditonton") }
                                Tile(Modifier.weight(1f).height(84.dp), inner) { Figure(if (p.minutes >= 60) number(p.minutes / 60) else "${p.minutes}", if (p.minutes >= 60) "jam menonton" else "menit menonton") }
                            }
                            p.bond?.let { BondTile(it, inner) }
                            if (id == me.id) Quiet("Edit profil", Modifier.fillMaxWidth(), Icons.Pencil, inner) { close(); nav.open("edit") }
                            else if (!signed) Action("Masuk untuk berteman", Modifier.fillMaxWidth(), Icons.Person) { close(); if (!core.session.login(context)) core.say("Tidak ada browser untuk membuka halaman masuk.") }
                            else if (id in core.blocked) {
                                Note("Kamu memblokir ${p.name}. Pesannya tidak sampai, dan tulisannya tidak tampil untukmu.", Modifier.padding(vertical = 4.dp))
                                Action("Buka blokir", Modifier.fillMaxWidth(), Icons.Block) { core.block(id, p.name, false) }
                            } else {
                                when (p.relation) {
                                    "incoming" -> Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                                        Action("Terima", Modifier.weight(1f), Icons.Check, enabled = !busy) { ask("friends/$id/accept", JSONObject()) }
                                        Quiet("Tolak", Modifier.weight(1f), color = inner) { ask("friends/$id", null, "DELETE") }
                                    }
                                    "none" -> Action("Tambah teman", Modifier.fillMaxWidth(), Icons.Befriend, enabled = !busy) { ask("friends/add", json("friend_id" to id)) }
                                    "requested" -> Quiet("Batalkan permintaan", Modifier.fillMaxWidth(), Icons.Close, inner) { ask("friends/$id", null, "DELETE") }
                                }
                                val write = { close(); nav.open("direct", p.toJson().toString()) }
                                if (p.relation == "friends") Action("Kirim pesan", Modifier.fillMaxWidth(), Icons.Send, onClick = write) else Quiet("Kirim pesan", Modifier.fillMaxWidth(), Icons.Send, inner, write)
                                Row(Modifier.align(Alignment.CenterHorizontally)) {
                                    if (p.relation == "friends") Text("Hapus dari teman", Modifier.press { sure = true }.padding(horizontal = 16.dp, vertical = 12.dp), style = Type.small, color = c.mute)
                                    Text("Blokir", Modifier.press { away = true }.padding(horizontal = 16.dp, vertical = 12.dp), style = Type.small, color = c.mute)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (away) Ask("Blokir ${p?.name.orEmpty()}?", "Kalian tidak lagi berteman, pesannya tidak sampai kepadamu, dan tulisannya tidak tampil untukmu. Orangnya tidak diberi tahu.", { away = false }) {
        Action("Blokir", Modifier.fillMaxWidth(), Icons.Block, c.coral, if (c.night) c.deep else Color.White) { away = false; core.block(id, p?.name.orEmpty(), true, close) }
        Quiet("Batal", Modifier.fillMaxWidth(), color = inset) { away = false }
    }
    if (sure) Ask("Hapus ${p?.name.orEmpty()} dari teman?", "Kalian berdua tidak lagi berteman. Pesannya tetap ada.", { sure = false }) {
        Action("Hapus", Modifier.fillMaxWidth(), Icons.Trash, c.coral, if (c.night) c.deep else Color.White) { sure = false; ask("friends/$id", null, "DELETE") }
        Quiet("Batal", Modifier.fillMaxWidth(), color = inset) { sure = false }
    }
}

/** Everyone this person has blocked, and the way back. */
@Composable
fun BlockedScreen() {
    val core = Manify.core; val page = load("blocks", 0); val out = core.blocked
    val list = remember(page.body, out) { page.body?.rows().orEmpty().map { Person.of(it) }.filter { it.id in out } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = Edge, end = Edge, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(Gap)) {
        item("top") { Top("Diblokir") }
        if (page.body == null) item("wait") { if (page.error != null) Trouble(page.error) { core.refresh("blocks", 0) } else Waiting(Trays.rows) }
        else if (list.isEmpty()) item("none") { Blank("Tidak ada yang diblokir", "Untuk memblokir seseorang, ketuk fotonya di komentar atau obrolan, lalu pilih Blokir.") }
        items(list, { it.id }) { p -> PersonRow(p, "@${p.call}", {}, Modifier.animateItem()) { Text("Buka blokir", Modifier.press { core.block(p.id, p.name, false) }.padding(14.dp), style = Type.strong, color = c.link) } }
    }
}

/** Friends, the closest first, and whoever would like to become one. */
@Composable
fun FriendsScreen() {
    val core = Manify.core; val nav = LocalNav.current; val context = LocalContext.current; val cards = LocalCards.current
    val signed by core.session.signed.collectAsState()
    if (!signed) { Column(Modifier.fillMaxSize().padding(horizontal = Edge)) { Top("Teman"); Blank("Masuk dulu", "Dengan akun, kamu bisa berteman, berkirim pesan, dan melihat afinitas kalian.", "Masuk dengan Google", Icons.Person) { core.session.login(context) } }; return }
    val page = load(FRIENDS, 5_000)
    fun people(key: String) = page.body?.rows(key).orEmpty().map { Person.of(it) }.filter { it.id > 0 }
    val friends = remember(page.body) { people("friends").sortedByDescending { it.bond?.points ?: 0 } }; val incoming = remember(page.body) { people("incoming") }; val outgoing = remember(page.body) { people("outgoing") }
    val mine = load("auth/me", 300_000).read { Person.of(it.getJSONObject("data")) }
    var who by rememberSaveable { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    fun ask(where: String, body: JSONObject?, method: String = "POST", done: () -> Unit = {}) { if (!busy) { busy = true; core.act(where, body, method, failed = { busy = false }) { r -> busy = false; r.str("message").let { if (it.isNotEmpty()) core.say(it) }; done(); core.refresh(FRIENDS, 0) } } }
    fun add() { val tag = who.trim(); if (tag.isEmpty()) core.say("Tulis nama pengguna atau tag temanmu.") else ask("friends/add", json("friend_tag" to tag)) { who = "" } }
    Refreshable(page.busy && page.body != null, { core.refresh(FRIENDS, 0) }) {
        LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(start = Edge, end = Edge, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(Gap)) {
            item("top") { Top("Teman") }
            item("add") {
                BrandTile(Ribbon.Cobalt, Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                        Text("Cari teman dengan tag", style = Type.head)
                        Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                            Field(who, { who = it.take(60) }, "nama#00001", Modifier.weight(1f), ground = if (c.night) c.tray else Color.White, ime = ImeAction.Go, submit = ::add)
                            Action("Tambah", color = Color.White, ink = c.deep, enabled = !busy, onClick = ::add)
                        }
                        if (mine != null && mine.handle.isNotEmpty()) Row(Modifier.press("Salin tagmu") { copy(context, mine.call); core.say("Tagmu disalin") }.padding(vertical = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Glyph(Icons.Copy, 16.dp); Text("Tagmu ${mine.call}", style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
            if (page.body == null) item("wait") { if (page.error != null) Trouble(page.error) { core.refresh(FRIENDS, 0) } else Waiting(Trays.rows) }
            if (incoming.isNotEmpty()) item("in") { Section("Ingin berteman") }
            items(incoming, { "in${it.id}" }) { p ->
                PersonRow(p, "Level ${p.level}", { cards.show(p.id) }, Modifier.animateItem()) {
                    IconAction(Icons.Close, "Tolak ${p.name}", color = inset, ink = c.mute, size = 46.dp, glyph = 18.dp) { ask("friends/${p.id}", null, "DELETE") }
                    IconAction(Icons.Check, "Terima ${p.name}", color = c.azure, ink = Color.White, size = 46.dp, glyph = 22.dp) { ask("friends/${p.id}/accept", JSONObject()) }
                }
            }
            if (page.body != null) item("list") { Section(if (friends.isEmpty()) "Belum ada teman" else "${friends.size} teman") }
            if (page.body != null && friends.isEmpty()) item("none") { Note("Tambahkan lewat tag di atas, atau ketuk foto seseorang di komentar dan obrolan.", Modifier.padding(horizontal = 4.dp)) }
            items(friends, { it.id }) { p ->
                PersonRow(p, p.bond?.let { "${it.name}, ${number(it.points)} poin" }.orEmpty(), { cards.show(p.id) }, Modifier.animateItem()) {
                    IconAction(Icons.Chat, "Pesan ke ${p.name}", color = inset, ink = c.link, size = 46.dp, glyph = 21.dp) { nav.open("direct", p.toJson().toString()) }
                }
            }
            if (outgoing.isNotEmpty()) item("out") { Section("Menunggu jawaban") }
            items(outgoing, { "out${it.id}" }) { p ->
                PersonRow(p, "Level ${p.level}", { cards.show(p.id) }, Modifier.animateItem()) { IconAction(Icons.Close, "Batalkan permintaan ke ${p.name}", color = inset, ink = c.mute, size = 46.dp, glyph = 18.dp) { ask("friends/${p.id}", null, "DELETE") } }
            }
        }
    }
}

/** One person in a list, with the ring of closeness around the picture. */
@Composable
fun PersonRow(p: Person, note: String, open: () -> Unit, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit) {
    Tile(modifier.fillMaxWidth(), label = "Lihat profil ${p.name}", onClick = open) {
        Row(Modifier.padding(start = 12.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Box { if (p.bond != null) Ringed(p.bond) { Avatar(p.avatar, p.name, 44.dp, plus = p.plus) } else Avatar(p.avatar, p.name, 50.dp, plus = p.plus); if (p.online) Here(c.tile, 18.dp) }
            Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
                Text(p.name, style = Type.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (note.isNotEmpty()) Note(note)
            }
            actions()
        }
    }
}
