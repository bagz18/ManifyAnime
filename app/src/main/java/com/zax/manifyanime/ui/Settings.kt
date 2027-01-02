package com.zax.manifyanime.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.SingletonImageLoader
import com.zax.manifyanime.Manify
import com.zax.manifyanime.R
import com.zax.manifyanime.data.Fetch
import com.zax.manifyanime.data.STARTS
import com.zax.manifyanime.data.USUAL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything a person can decide about the app, on one page. */
@Composable
fun SettingsScreen() {
    val core = Manify.core; val store = core.store; val nav = LocalNav.current; val context = LocalContext.current
    val signed by core.session.signed.collectAsState()
    val theme by store.theme.collectAsState(); val size by store.size.collectAsState()
    val auto by store.autoplay.collectAsState(); val motion by store.motion.collectAsState()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = Edge, end = Edge, bottom = 28.dp)) {
        Top("Pengaturan")
        Begin()
        Setting("Lanjut otomatis", "Langsung putar episode berikutnya", auto) { store.setAutoplay(!auto) }
        val (told, flip) = rememberNewsSwitch()
        Setting("Kabar episode baru", "Untuk anime yang kamu simpan atau tonton", told, flip)

        Section("Tampilan")
        Bento(Trays.trio) {
            Look("Ikut ponsel", Day, Night, theme == "system") { store.setTheme("system") }
            Look("Terang", Day, Day, theme == "light") { store.setTheme("light") }
            Look("Gelap", Night, Night, theme == "dark") { store.setTheme("dark") }
        }
        Bento(Trays.middle, Modifier.padding(top = Gap)) {
            listOf(Triple("small", "Kecil", 24.sp), Triple("", "Pas di layar", 32.sp), Triple("large", "Besar", 42.sp)).forEach { (id, name, letters) ->
                Option(id == size, { store.setSize(id) }) {
                    Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 6.dp, bottom = 12.dp), Arrangement.Bottom) { Text("Aa", style = Type.head.copy(fontSize = letters), maxLines = 1); OneLine(name) }
                }
            }
        }
        Setting("Gambar bergerak", "Banner dan avatar anggota Plus", motion) { store.setMotion(!motion) }

        Section("Penyimpanan")
        Downloads()
        Posters()

        Section("Akun")
        var sure by remember { mutableStateOf(false) }
        if (signed) Bento(Trays.account) {
            Tile(onClick = { nav.open("edit") }) { Corner(Icons.Pencil, "Edit profil") }
            Tile(onClick = { sure = true }) { Corner(Icons.Exit, "Keluar dari akun") }
            Tile(onClick = { nav.open("blocked") }) { Corner(Icons.Block, if (core.blocked.isEmpty()) "Orang yang diblokir" else "${core.blocked.size} orang diblokir") }
        } else Action("Masuk dengan Google", Modifier.fillMaxWidth(), Icons.Person) { if (!core.session.login(context)) core.say("Tidak ada browser untuk membuka halaman masuk.") }
        if (sure) Ask("Keluar dari akun?", "Koleksi tetap ada di ponsel ini. Riwayat akun muncul lagi setelah kamu masuk.", { sure = false }) {
            Action("Keluar", Modifier.fillMaxWidth(), color = c.coral, ink = if (c.night) c.deep else Color.White) { sure = false; core.logout() }
            Quiet("Batal", Modifier.fillMaxWidth(), color = if (c.night) c.done else c.tile) { sure = false }
        }
        Section("Aplikasi")
        VersionTile()
        Image(painterResource(R.drawable.logo), null, Modifier.padding(top = 26.dp).height(26.dp).aspectRatio(432f / 304f))
    }
}

/** The quality a video starts with. The choice is also written large, so it can be read at a glance. */
@Composable
private fun Begin() {
    val store = Manify.core.store; val asked by store.start.collectAsState()
    val lines = asked.filter { it.isDigit() }.toIntOrNull() ?: USUAL
    Bento(Trays.choice) {
        BrandTile(Ribbon.Azure) {
            val big = if (lines > 999) 74.sp else 92.sp
            Column(Modifier.fillMaxSize().padding(14.dp)) {
                Text("Kualitas awal video", style = Type.small)
                Text("$lines", Modifier.padding(top = 11.dp).weight(1f).snug(big), style = Type.figure.copy(fontSize = big), maxLines = 1)
                Text(if (lines < 480) "Paling hemat kuota" else if (lines == 480) "Mulai cepat, hemat kuota" else if (lines < 1080) "Lebih tajam, kuota lebih banyak" else "Paling tajam, kuota paling banyak", style = Type.small)
            }
        }
        STARTS.forEach { (n, name) ->
            Option(n == lines, { store.quality = "${n}p" }) {
                Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) { OneLine("${n}p", style = Type.head); OneLine(name, color = LocalContentColor.current.copy(alpha = .78f)) }
            }
        }
    }
    Note("Kalau sebuah episode tidak punya kualitas ini, dipakai yang terdekat. Pilihanmu saat menonton ikut tersimpan di sini.", Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 6.dp))
}

/** One of several, of which exactly one is filled in. */
@Composable
private fun Option(on: Boolean, pick: () -> Unit, content: @Composable BoxScope.() -> Unit) =
    Tile(Modifier.semantics(mergeDescendants = true) { role = Role.RadioButton; selected = on }, if (on) c.azure else c.tile, if (on) Color.White else c.ink, onClick = pick, content = content)

/** A small picture of the app in the colours it would get. With two of them, the second begins along a fold like the logo's. */
@Composable
private fun Look(name: String, first: Palette, second: Palette, on: Boolean, pick: () -> Unit) {
    val ring = if (c.night) c.sky else c.azure
    Box(
        Modifier.semantics(mergeDescendants = true) { role = Role.RadioButton; selected = on }.press(action = pick).drawWithCache {
            val w = size.width; val h = size.height; val side = 24.dp.toPx(); val gap = 3.dp.toPx(); val edge = 13.dp.toPx(); val round = CornerRadius(6.dp.toPx())
            val fold = Path().apply { moveTo(w * .66f, 0f); lineTo(w, 0f); lineTo(w, h); lineTo(w * .36f, h); cubicTo(w * .52f, h * .84f, w * .50f, h * .18f, w * .66f, 0f); close() }
            val half = Size(side, (side - gap) / 2)
            onDrawBehind {
                fun page(p: Palette, x: Float) {
                    drawRoundRect(p.azure, Offset(x, edge), Size(side, side), round)
                    drawRoundRect(p.done, Offset(x + side + gap, edge), half, round); drawRoundRect(p.done, Offset(x + side + gap, edge + half.height + gap), half, round)
                }
                drawRect(first.tile); page(first, edge)
                if (second != first) { drawPath(fold, second.tile); page(second, w - edge - side * 2 - gap) }
            }
        }.then(if (on) Modifier.border(3.dp, ring, Round) else Modifier),
    ) { OneLine(name, Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 6.dp, bottom = 12.dp), color = first.ink) }
}

@Composable
private fun Setting(title: String, note: String, on: Boolean, flip: () -> Unit) {
    Tile(Modifier.padding(top = Gap).fillMaxWidth().semantics(mergeDescendants = true) { role = Role.Switch; toggleableState = if (on) ToggleableState.On else ToggleableState.Off }, onClick = flip) {
        Row(Modifier.padding(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) { Text(title, style = Type.strong); Note(note) }
            Switch(on, null, colors = SwitchDefaults.colors(checkedTrackColor = c.azure, checkedThumbColor = Color.White, uncheckedTrackColor = c.done, uncheckedThumbColor = c.mute, uncheckedBorderColor = c.done))
        }
    }
}

/** Something that takes up room on the phone, and what can be done about it. */
@Composable
private fun Stored(title: String, note: String, act: String, modifier: Modifier = Modifier, go: () -> Unit) {
    Tile(modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(title, style = Type.strong); Note(note) }
            Text(act, Modifier.press(action = go).padding(14.dp), style = Type.strong, color = c.link)
        }
    }
}

@Composable
private fun Downloads() {
    val shelf = Manify.core.shelf; val nav = LocalNav.current
    val kept by shelf.items.collectAsState(); val states by shelf.states.collectAsState()
    FollowShelf()
    val bytes = states.values.filter { it.state == Fetch.State.Ready }.sumOf { it.total.coerceAtLeast(0) }
    val much = if (kept.isEmpty()) "Belum ada" else "${kept.size} episode" + if (bytes > 0) ", ${weight(bytes)}" else ""
    Stored("Unduhan", "$much. Foldernya Download/ManifyAnime", "Buka") { nav.open("library", "kept") }
}

@Composable
private fun Posters() {
    val context = LocalContext.current; val scope = rememberCoroutineScope()
    var size by remember { mutableLongStateOf(-1) }
    suspend fun measure() { size = withContext(Dispatchers.IO) { runCatching { SingletonImageLoader.get(context).diskCache?.size ?: 0 }.getOrDefault(0) } }
    LaunchedEffect(Unit) { measure() }
    Stored("Poster tersimpan", if (size < 0) "Menghitung" else if (size < 1_000_000) "Kurang dari 1 MB" else "${size / 1_000_000} MB, paling banyak 80 MB", "Hapus", Modifier.padding(top = Gap)) {
        scope.launch { withContext(Dispatchers.IO) { runCatching { SingletonImageLoader.get(context).diskCache?.clear() } }; measure() }
    }
}
