package com.zax.manifyanime.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.zax.manifyanime.Manify
import com.zax.manifyanime.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/** Reads a chosen picture, as long as it is no larger than the server takes. Nothing when it is, or cannot be read. */
private suspend fun Context.picture(from: Uri, most: Int): Pair<ByteArray, String>? = withContext(Dispatchers.IO) {
    runCatching {
        contentResolver.openInputStream(from)?.use { input ->
            val out = ByteArrayOutputStream(); val part = ByteArray(64 * 1024)
            while (true) { val n = input.read(part); if (n < 0) break; out.write(part, 0, n); if (out.size() > most) return@use null }
            out.toByteArray() to (contentResolver.getType(from) ?: "image/*")
        }
    }.getOrNull()
}

/**
 * Lets someone choose one picture with the phone's own picker, which needs no permission, and sends it.
 * [busy] is true from the choice until the server has answered.
 */
class Sender(val busy: Boolean, val choose: () -> Unit)
@Composable
fun rememberSender(route: String, field: String, megabytes: Int, told: (String) -> Unit = { Manify.core.say(it) }, done: (JSONObject) -> Unit): Sender {
    val core = Manify.core; val context = LocalContext.current; val finish by rememberUpdatedState(done); val tell by rememberUpdatedState(told)
    var busy by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) core.scope.launch {
            busy = true
            try {
                val (bytes, type) = context.picture(uri, megabytes * 1024 * 1024) ?: throw Told("Gambarnya tidak bisa dibuka, atau lebih besar dari $megabytes MB.")
                finish(core.net.upload(route, bytes, type, field))
            } catch (e: CancellationException) { throw e } catch (e: Exception) { tell(e.told()) } finally { busy = false }
        }
    }
    return Sender(busy) { if (!busy) runCatching { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }.onFailure { tell("Tidak ada aplikasi untuk memilih gambar.") } }
}

/** The kept stickers. A tap sends one, holding it takes it out, and the first compartment makes a new one from a picture. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Stickers(close: () -> Unit, send: (String) -> Unit) {
    val store = Manify.core.store; val kept by store.stickers.collectAsState()
    var doomed by remember { mutableStateOf<String?>(null) }
    // Said in the sheet itself, because it covers the app's usual notices
    var news by remember { mutableStateOf("") }
    val sender = rememberSender("chat/stickers", "", 8, { news = it }) { r -> val id = r.str("hash"); if (id.length == 64) { store.keepSticker(id); news = "Stiker siap. Ketuk untuk mengirim." } }
    if (!LocalAlone.current) ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(), shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp), containerColor = if (c.night) c.tile else c.tray, contentColor = c.ink) {
        Fitted {
            Column(Modifier.padding(horizontal = Edge)) {
                Text("Stiker", Modifier.padding(start = 6.dp, bottom = 4.dp).semantics { heading() }, style = Type.head)
                Note(news.ifEmpty { null } ?: if (sender.busy) "Sebentar, gambarnya sedang dijadikan stiker." else if (kept.isEmpty()) "Buat dari foto atau GIF, atau tahan stiker di obrolan untuk menyimpannya." else "Ketuk untuk mengirim, tahan untuk membuang.", Modifier.padding(start = 6.dp, bottom = 14.dp))
                LazyVerticalGrid(GridCells.Adaptive(82.dp), Modifier.heightIn(min = 190.dp, max = 400.dp), contentPadding = PaddingValues(bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(Gap), verticalArrangement = Arrangement.spacedBy(Gap)) {
                    item("new") {
                        BrandTile(Ribbon.Azure, Modifier.aspectRatio(1f), "Buat stiker", { news = ""; sender.choose() }) {
                            Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) { Glyph(Icons.Picture, 26.dp); OneLine(if (sender.busy) "Membuat" else "Buat", Modifier.padding(top = 6.dp)) }
                        }
                    }
                    items(kept, { it }) { id ->
                        var gone by remember { mutableStateOf(false) }
                        Box(
                            Modifier.animateItem().aspectRatio(1f).press("Kirim", hold = { doomed = id }, holdLabel = "Buang stiker") { if (gone) doomed = id else { store.keepSticker(id); send(id) } }.background(inset).semantics { contentDescription = if (gone) "Stiker sudah tidak ada" else "Kirim stiker" }, Alignment.Center,
                        ) { if (gone) Glyph(Icons.Trash, 24.dp, tint = c.mute) else AsyncImage(stickerUrl(id), null, imageLoader = loaderFor(mayMove(true)), modifier = Modifier.fillMaxSize().padding(7.dp), contentScale = ContentScale.Fit, onError = { gone = true }) }
                    }
                }
            }
        }
    }
    doomed?.let { id ->
        Ask("Buang stiker ini?", "Hilang dari daftarmu saja. Yang sudah terkirim tetap tampil.", { doomed = null }) {
            Action("Buang", Modifier.fillMaxWidth(), Icons.Trash, c.coral, if (c.night) c.deep else Color.White) { store.dropSticker(id); doomed = null }
            Quiet("Batal", Modifier.fillMaxWidth(), color = inset) { doomed = null }
        }
    }
}

/** The banner behind a Plus member's own words, and how to change it. */
@Composable
fun BannerTile(u: JSONObject) {
    val core = Manify.core; val back = Backdrop.of(u); var sure by remember { mutableStateOf(false) }
    fun fresh(r: JSONObject) { r.optJSONObject("data")?.let { core.page("auth/me").value = Load(JSONObject(r.toString()), System.currentTimeMillis()); core.me.value = it }; core.refresh("auth/me", 0) }
    val sender = rememberSender("auth/banner/upload", "file", 10) { fresh(it); core.say("Banner dipasang") }
    Tile(Modifier.fillMaxWidth().padding(top = Gap), if (back != null) c.deep else c.tile, if (back != null) Color.White else c.ink) {
        if (back != null) Banner(back)
        Column(Modifier.heightIn(min = 124.dp).padding(16.dp), Arrangement.spacedBy(6.dp)) {
            Text(if (back != null) "Banner komentarmu" else "Pasang banner komentar", style = Type.item)
            Text(if (back != null) "Terlihat oleh semua orang di komentar dan obrolan." else "Foto atau GIF di belakang tulisanmu, terlihat oleh semua orang. Gambar lebar paling pas.", style = Type.note)
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(Gap)) {
                Action(if (sender.busy) "Mengirim" else if (back != null) "Ganti" else "Pilih gambar", Modifier, Icons.Picture, if (back != null) Color.White else c.azure, if (back != null) c.deep else Color.White, !sender.busy, sender.choose)
                if (back != null) Action("Hapus", Modifier, color = Color.White.copy(.22f)) { sure = true }
            }
        }
    }
    if (sure) Ask("Hapus banner?", "Komentar dan obrolanmu kembali tanpa gambar.", { sure = false }) {
        Action("Hapus", Modifier.fillMaxWidth(), Icons.Trash, c.coral, if (c.night) c.deep else Color.White) { sure = false; core.act("auth/banner", null, "DELETE") { fresh(it); core.say("Banner dihapus") } }
        Quiet("Batal", Modifier.fillMaxWidth(), color = inset) { sure = false }
    }
}
