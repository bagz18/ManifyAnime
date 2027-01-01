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
/** Joins a watch party by its code and starts watching with the others. */
@Composable
fun rememberJoin(): (String) -> Unit {
    val core = Manify.core; val gate = LocalGate.current; val context = LocalContext.current
    var busy by remember { mutableStateOf(false) }
    return { raw ->
        val id = raw.trim().uppercase().removePrefix("KP-")
        when {
            !Regex("[A-Z0-9]{6}").matches(id) -> core.say("Kode ruang terdiri dari 6 huruf atau angka.")
            !core.session.signed.value -> { core.say("Masuk dulu untuk bergabung."); core.session.login(context) }
            !busy -> {
                busy = true
                core.act("watch-parties/KP-$id/join", JSONObject(), failed = { busy = false }) { r ->
                    busy = false
                    r.optJSONObject("party")?.let { gate.start(Watch.of(it).copy(party = "KP-$id")) }
                }
            }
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
    var busy by remember { mutableStateOf(false) }; val join = rememberJoin()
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
