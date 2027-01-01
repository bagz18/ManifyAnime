package com.zax.manifyanime.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zax.manifyanime.Manify
import com.zax.manifyanime.data.*
import org.json.JSONObject

private fun JSONObject.author() = str("display_name").ifEmpty { str("username") }.ifEmpty { "Anggota" }
@Composable
fun RanksScreen() {
    val core = Manify.core
    var type by rememberSaveable { mutableStateOf("level") }
    val route = "leaderboard?type=$type"; val page = load(route, 300_000)
    val list = page.body?.rows().orEmpty()
    Refreshable(page.busy && page.body != null, { core.refresh(route, 0) }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = Edge, end = Edge, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(Gap)) {
            item("top") { Top("Peringkat") }
            item("kind") { Choices(listOf("level" to "Level", "donor" to "Donatur"), type) { type = it } }
            if (type == "donor") item("why") { Note("Dihitung dari berapa kali membeli Manify Plus.", Modifier.padding(start = 4.dp, top = 4.dp)) }
            when {
                page.body == null && page.error != null -> item { Trouble(page.error) { core.refresh(route, 0) } }
                page.body == null -> item { Waiting(Trays.ranks) }
                list.isEmpty() -> item { Note("Belum ada peringkat.", Modifier.padding(vertical = 20.dp)) }
                else -> item("first") {
                    Bento(Trays.ranks.take(list.size)) { list.take(3).forEachIndexed { i, r -> if (i == 0) First(r) else Runner(r, i + 1) } }
                }
            }
            itemsIndexed(list.drop(3), { i, _ -> "$type-$i" }) { i, r ->
                Tile(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Text("${i + 4}", Modifier.widthIn(min = 26.dp), style = Type.head)
                        Avatar(imageUrl(r.str("avatar_url")), r.author(), 40.dp, plus = r.flag("is_premium"))
                        Text(r.author(), Modifier.weight(1f), style = Type.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(r.str("score_label"), style = Type.small, color = c.mute, maxLines = 1)
                    }
                }
            }
        }
    }
}
@Composable
private fun First(r: JSONObject) = BrandTile(Ribbon.Cobalt) {
    Column(Modifier.fillMaxSize().padding(14.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("1", Modifier.snug(76.sp), style = Type.figure.copy(fontSize = 76.sp)); Avatar(imageUrl(r.str("avatar_url")), r.author(), 54.dp) }
        Spacer(Modifier.weight(1f))
        Text(r.author(), style = Type.item.copy(fontSize = 24.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(r.str("score_label"), Modifier.padding(top = 6.dp), style = Type.small, color = Color.White.copy(.88f), maxLines = 1)
    }
}
@Composable
private fun Runner(r: JSONObject, rank: Int) = Tile {
    Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Text("$rank", style = Type.title, color = c.link)
        Avatar(imageUrl(r.str("avatar_url")), r.author(), 38.dp, plus = r.flag("is_premium"))
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(r.author(), style = Type.item, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(r.str("score_label"), style = Type.small, color = c.mute, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun PartyScreen() {
    val core = Manify.core; val gate = LocalGate.current; val nav = LocalNav.current; val context = LocalContext.current
    val signed by core.session.signed.collectAsState(); val me = whoAmI()
    val history by core.store.history.collectAsState(); val next by core.store.next.collectAsState()
    val own = remember(history, next) { continuing(history, next).take(3) }
    val page = load("watch-parties", 10_000); val rooms = page.body?.rows().orEmpty().distinctBy { it.str("party_code") }
    var code by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun join(raw: String) {
        val id = raw.trim().uppercase().removePrefix("KP-")
        when {
            !Regex("[A-Z0-9]{6}").matches(id) -> core.say("Kode ruang terdiri dari 6 huruf atau angka.")
            !signed -> { core.say("Masuk dulu untuk bergabung."); core.session.login(context) }
            !busy -> {
                busy = true
                core.act("watch-parties/KP-$id/join", JSONObject(), failed = { busy = false }) { r ->
                    busy = false
                    val p = r.optJSONObject("party") ?: return@act
                    gate.start(Watch.of(p).copy(party = "KP-$id"))
                }
            }
        }
    }
    /** Opens a room around an episode and starts it as the host. */
    fun open(w: Watch) {
        if (busy) return
        busy = true; val item = core.resume(w)
        core.act("watch-parties", item.toJson().put("position_ms", item.seconds * 1000L).put("duration_ms", item.length * 1000L), failed = { busy = false }) { r ->
            busy = false
            val id = r.str("party_code").ifEmpty { r.optJSONObject("party")?.str("party_code").orEmpty() }
            if (id.isNotEmpty()) gate.start(item.copy(party = id, host = true))
        }
    }
    Refreshable(page.busy && page.body != null, { core.refresh("watch-parties", 0) }) {
        LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(start = Edge, end = Edge, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(Gap)) {
            item("top") { Top("Nonton bareng") }
            item("join") {
                BrandTile(Ribbon.Cobalt, Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                        Text("Punya kode dari teman?", style = Type.head)
                        Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                            Field(code, { v -> code = v.uppercase().filter { it.isLetterOrDigit() || it == '-' }.take(9) }, "KP-7XK2QD", Modifier.weight(1f), ground = if (c.night) c.tray else Color.White, ime = ImeAction.Go, caps = KeyboardCapitalization.Characters) { join(code) }
                            Action("Gabung", color = Color.White, ink = c.deep, enabled = !busy) { join(code) }
                        }
                    }
                }
            }
            item("open") { Section("Buat ruang") }
            if (me.mayHost) {
                items(own, { "own${it.episode}" }) { w ->
                    StripTile(w.title, w.poster, Modifier.fillMaxWidth().height(100.dp), unit = "Buka ruang, episode ${number(w.number)}", progress = w.fraction) { open(w) }
                }
                item("other") { Quiet(if (own.isEmpty()) "Pilih anime" else "Pilih anime lain", Modifier.fillMaxWidth(), Icons.Search) { nav.tab("search") } }
                item("how") { Note("Di halaman nonton, ketuk Ajak nonton bareng untuk membuka ruang dari episode mana pun.", Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) }
            } else if (!signed) item("login") { Quiet("Masuk untuk membuat ruang", Modifier.fillMaxWidth(), Icons.Person) { if (!core.session.login(context)) core.say("Tidak ada browser untuk membuka halaman masuk.") } }
            else if (me.signed) item("plus") {
                Tile(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        Glyph(Icons.Star, 24.dp, tint = c.link)
                        Column { Text("Khusus Manify Plus", style = Type.strong); Note("Anggota Plus bisa membuka ruang sendiri. Bergabung ke ruang siapa pun tetap bebas.") }
                    }
                }
            }
            item("live") { Section("Ruang aktif") }
            when {
                page.body == null && page.error != null -> item { Trouble(page.error) { core.refresh("watch-parties", 0) } }
                page.body == null -> item { Waiting(Trays.rows) }
                rooms.isEmpty() -> item { Note("Belum ada ruang yang terbuka sekarang.") }
            }
            items(rooms, { it.str("party_code") }) { r ->
                val w = Watch.of(r)
                StripTile(w.title, w.poster, Modifier.fillMaxWidth().height(100.dp), unit = "Episode ${w.number}" + r.str("host_name").let { if (it.isEmpty()) "" else ", bersama $it" }) { join(r.str("party_code")) }
            }
        }
    }
}
