package com.zax.manifyanime.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.SingletonImageLoader
import com.zax.manifyanime.BuildConfig
import com.zax.manifyanime.Manify
import com.zax.manifyanime.R
import com.zax.manifyanime.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun ProfileScreen() {
    val core = Manify.core; val nav = LocalNav.current; val context = LocalContext.current
    val signed by core.session.signed.collectAsState()
    val theme by core.store.theme.collectAsState(); val auto by core.store.autoplay.collectAsState(); val motion by core.store.motion.collectAsState(); val size by core.store.size.collectAsState()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).windowInsetsPadding(topEdge).padding(start = Edge, end = Edge, top = 16.dp, bottom = 24.dp)) {
        Text("Profil", Modifier.padding(bottom = 16.dp).semantics { heading() }, style = Type.title)
        if (signed) Member() else Visitor()

        Section("Komunitas")
        Bento(Trays.trio) {
            BrandTile(Ribbon.Cobalt, onClick = { nav.open("party") }) { Corner(Icons.People, "Nonton bareng") }
            Tile(onClick = { nav.open("chat") }) { Corner(Icons.Chat, "Obrolan") }
            Tile(onClick = { nav.open("ranks") }) { Corner(Icons.Trophy, "Peringkat") }
        }
        Section("Tampilan")
        Choices(listOf("system" to "Sistem", "light" to "Terang", "dark" to "Gelap"), theme) { core.store.setTheme(it) }
        Text("Ukuran tampilan", Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp), style = Type.small, color = c.mute)
        Choices(listOf("small" to "Kecil", "" to "Pas", "large" to "Besar"), size) { core.store.setSize(it) }
        Setting("Gambar bergerak", "Banner dan avatar anggota Plus", motion, Modifier.padding(top = Gap)) { core.store.setMotion(!motion) }
        Section("Pemutaran")
        Setting("Lanjut otomatis", "Langsung putar episode berikutnya", auto) { core.store.setAutoplay(!auto) }
        Section("Penyimpanan")
        Posters()
        if (signed) {
            Spacer(Modifier.height(28.dp))
            var sure by remember { mutableStateOf(false) }
            Quiet("Keluar dari akun", Modifier.fillMaxWidth(), Icons.Exit) { sure = true }
            if (sure) Ask("Keluar dari akun?", "Koleksi tetap ada di ponsel ini. Riwayat akun muncul lagi setelah kamu masuk.", { sure = false }) {
                Action("Keluar", Modifier.fillMaxWidth(), color = c.coral, ink = if (c.night) c.deep else Color.White) { sure = false; core.logout() }
                Quiet("Batal", Modifier.fillMaxWidth(), color = if (c.night) c.done else c.tile) { sure = false }
            }
        }
        Row(Modifier.padding(top = 30.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Image(painterResource(R.drawable.logo), null, Modifier.height(26.dp).aspectRatio(432f / 304f)); Note("Manify Anime ${BuildConfig.VERSION_NAME}")
        }
    }
}

@Composable
private fun Setting(title: String, note: String, on: Boolean, modifier: Modifier = Modifier, flip: () -> Unit) {
    Tile(modifier.fillMaxWidth().semantics(mergeDescendants = true) { role = Role.Switch; toggleableState = if (on) ToggleableState.On else ToggleableState.Off }, onClick = flip) {
        Row(Modifier.padding(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) { Text(title, style = Type.strong); Note(note) }
            Switch(on, null, colors = SwitchDefaults.colors(checkedTrackColor = c.azure, checkedThumbColor = Color.White, uncheckedTrackColor = c.done, uncheckedThumbColor = c.mute, uncheckedBorderColor = c.done))
        }
    }
}

@Composable
private fun Visitor() {
    val core = Manify.core; val context = LocalContext.current
    val quota = load("guest/keys", 20_000).body?.optJSONObject("data")
    val keys = quota?.optInt("remaining_keys", -1) ?: -1; val wait = quota?.optInt("cooldown_seconds") ?: 0
    BrandTile(Ribbon.Azure, Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Text("Bawa tontonanmu ke mana saja", style = Type.title)
            Text("Dengan akun Google, progres tersimpan, semua episode terbuka tanpa kunci, dan kamu bisa ikut ngobrol.", Modifier.padding(top = 12.dp, bottom = 18.dp))
            Action("Masuk dengan Google", Modifier.fillMaxWidth(), Icons.Person, Color.White, c.deep) { if (!core.session.login(context)) core.say("Tidak ada browser untuk membuka halaman masuk.") }
        }
    }
    if (keys >= 0) Tile(Modifier.fillMaxWidth().padding(top = Gap)) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Glyph(Icons.Key, 26.dp, tint = c.link)
            Column { Text(if (keys > 0) "$keys kunci tamu tersisa" else "Kunci tamu habis", style = Type.strong); Note(if (keys == 0 && wait > 0) "Terisi lagi dalam ${span(wait)}" else "Satu kunci membuka satu episode baru") }
        }
    }
}

@Composable
private fun Member() {
    val core = Manify.core; val nav = LocalNav.current
    val page = load("auth/me", 60_000); val u = page.body?.optJSONObject("data")
    if (u == null) { if (page.error != null) Trouble(page.error) { core.refresh("auth/me", 0) } else Waiting(Trays.profile); return }
    LaunchedEffect(u) { core.me.value = u }
    val minutes = u.optInt("total_minutes_watched")
    Bento(Trays.profile) {
        BrandTile(Ribbon.Azure) {
            Column(Modifier.fillMaxSize().padding(14.dp)) {
                Text(if (u.flag("is_premium")) "Level, Manify Plus" else "Level", style = Type.small)
                Text("${u.optInt("level")}", Modifier.padding(top = 11.dp).weight(1f).snug(92.sp), style = Type.figure.copy(fontSize = 92.sp), maxLines = 1)
                Text("${number(u.optInt("exp"))} EXP", style = Type.small)
            }
        }
        Tile(label = "Edit profil", onClick = { nav.open("edit") }) {
            Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Avatar(imageUrl(u.str("avatar_url")), u.str("name").ifEmpty { u.str("username") }, 48.dp, plus = u.flag("is_premium"))
                Column(Modifier.weight(1f), Arrangement.spacedBy(5.dp)) {
                    Text(u.str("name").ifEmpty { u.str("username") }, style = Type.item, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("@${u.str("username")}", style = Type.small, color = c.mute, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Glyph(Icons.Pencil, 18.dp, tint = c.mute)
            }
        }
        Tile { Figure(number(u.optInt("total_anime_watched")), "anime") }
        Tile { Figure(if (minutes >= 60) number(minutes / 60) else "$minutes", if (minutes >= 60) "jam" else "menit") }
    }
    Backdrop.of(u)?.let { back ->
        Tile(Modifier.fillMaxWidth().padding(top = Gap), c.deep, Color.White) {
            Banner(back)
            Column(Modifier.heightIn(min = 124.dp).padding(16.dp), Arrangement.spacedBy(6.dp)) { Text("Latar komentarmu", style = Type.item); Text("Terlihat oleh semua orang di komentar dan obrolan.", style = Type.note) }
        }
    }
    if (u.str("role") in listOf("admin", "developer")) PlusLedger()
}

/** Staff only: records a paid Plus purchase after a second look. The server checks the role again. */
@Composable
private fun PlusLedger() {
    val core = Manify.core
    var buyer by rememberSaveable { mutableStateOf("") }; var ref by rememberSaveable { mutableStateOf("") }
    var sure by remember { mutableStateOf(false) }
    Section("Admin Manify Plus")
    Column(verticalArrangement = Arrangement.spacedBy(Gap)) {
        Field(buyer, { v -> buyer = v.filter { it.isDigit() }.take(9) }, "ID pembeli", Modifier.fillMaxWidth(), keyboard = KeyboardType.Number)
        Field(ref, { ref = it.take(80) }, "Referensi transaksi terverifikasi", Modifier.fillMaxWidth())
        Quiet("Catat pembelian Plus", Modifier.fillMaxWidth(), Icons.Check) { if ((buyer.toIntOrNull() ?: 0) <= 0 || ref.trim().length < 4) core.say("Lengkapi ID dan referensi transaksi.") else sure = true }
    }
    if (sure) Ask("Catat pembelian ini?", "Satu pembelian Plus yang sudah dibayar untuk ID $buyer dengan referensi ${ref.trim()}.", { sure = false }) {
        Action("Catat", Modifier.fillMaxWidth()) {
            sure = false
            core.act("devcp/plus-purchases", json("user_id" to buyer.toInt(), "reference" to ref.trim())) { core.say("Pembelian dicatat"); ref = "" }
        }
        Quiet("Batal", Modifier.fillMaxWidth(), color = if (c.night) c.done else c.tile) { sure = false }
    }
}

@Composable
private fun Posters() {
    val context = LocalContext.current; val scope = rememberCoroutineScope()
    var size by remember { mutableLongStateOf(-1) }
    suspend fun measure() { size = withContext(Dispatchers.IO) { runCatching { SingletonImageLoader.get(context).diskCache?.size ?: 0 }.getOrDefault(0) } }
    LaunchedEffect(Unit) { measure() }
    Tile(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("Poster tersimpan", style = Type.strong); Note(if (size < 0) "Menghitung" else if (size < 1_000_000) "Kurang dari 1 MB" else "${size / 1_000_000} MB, paling banyak 80 MB") }
            Text("Hapus", Modifier.press { scope.launch { withContext(Dispatchers.IO) { runCatching { SingletonImageLoader.get(context).diskCache?.clear() } }; measure() } }.padding(14.dp), style = Type.strong, color = c.link)
        }
    }
}

@Composable
fun EditScreen() {
    val core = Manify.core; val nav = LocalNav.current; val context = LocalContext.current
    val u = load("auth/me", 300_000).body?.optJSONObject("data")
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = Edge)) {
        Top("Edit profil")
        if (u == null) { Waiting(Trays.rows); return@Column }
        var name by rememberSaveable { mutableStateOf(u.str("name")) }
        var handle by rememberSaveable { mutableStateOf(u.str("username")) }
        var birthday by rememberSaveable { mutableStateOf(u.str("birthday").take(10)) }
        var busy by remember { mutableStateOf(false) }
        Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Avatar(imageUrl(u.str("avatar_url")), name.ifEmpty { handle }, 76.dp, plus = u.flag("is_premium"))
            Column { Text(u.str("email"), style = Type.strong, maxLines = 1, overflow = TextOverflow.Ellipsis); Note("Email dari Google, tidak bisa diubah") }
        }
        Label("Nama tampilan"); Field(name, { name = it.take(64) }, "Nama tampilan", Modifier.fillMaxWidth(), caps = KeyboardCapitalization.Words)
        Label("Nama pengguna"); Field(handle, { v -> handle = v.removePrefix("@").take(32) }, "Nama pengguna", Modifier.fillMaxWidth())
        Label("Tanggal lahir")
        val date = runCatching { LocalDate.parse(birthday) }.getOrNull()
        Quiet(date?.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Indonesia)) ?: "Pilih tanggal", Modifier.fillMaxWidth(), Icons.Calendar) {
            val d = date ?: LocalDate.now().minusYears(18)
            DatePickerDialog(context, { _, y, m, day -> birthday = LocalDate.of(y, m + 1, day).toString() }, d.year, d.monthValue - 1, d.dayOfMonth).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
        }
        Action(if (busy) "Menyimpan" else "Simpan", Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 24.dp), enabled = !busy) {
            val n = name.trim(); val h = handle.trim()
            if (n.isEmpty() || h.length < 2) core.say("Nama tidak boleh kosong, dan nama pengguna minimal 2 huruf.")
            else {
                busy = true
                core.act("auth/profile", json("name" to n, "username" to h, "birthday" to birthday), "PATCH", { busy = false }) { r ->
                    busy = false
                    r.optJSONObject("data")?.let { core.page("auth/me").value = Load(JSONObject(r.toString()), System.currentTimeMillis()); core.me.value = it }
                    core.refresh("auth/me", 0); core.say("Profil diperbarui"); nav.back()
                }
            }
        }
    }
}
@Composable
private fun Label(text: String) = Text(text, Modifier.padding(start = 6.dp, top = 18.dp, bottom = 8.dp), style = Type.small, color = c.mute)
