package com.zax.manifyanime.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zax.manifyanime.Manify
import com.zax.manifyanime.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Megabytes as people read them: 175 MB, 1,2 GB. */
fun weight(bytes: Long): String = if (bytes >= 1_000_000_000) "%.1f GB".format(Indonesia, bytes / 1e9) else "${(bytes / 1_000_000).coerceAtLeast(1)} MB"

/** Walks someone through saving an episode: which quality, whether a source for it answers, and where the file goes. */
@Stable
class Keeper(private val core: Core) {
    var asking by mutableStateOf<Watch?>(null); private set
    var removing by mutableStateOf<Watch?>(null)
    var streams by mutableStateOf<List<Stream>?>(null); private set
    var error by mutableStateOf(""); private set
    /** The quality whose sources are being tried. */
    var trying by mutableStateOf(""); private set
    private var job: Job? = null

    private fun keepable(all: List<Stream>) = all.filter { it.whole && it.url.startsWith("https://") }
    /** [known] sources save a request when the episode is already playing. */
    fun ask(w: Watch, known: List<Stream> = emptyList()) {
        job?.cancel()
        asking = w; error = ""; trying = ""; streams = keepable(known).ifEmpty { null }
        if (streams == null) job = core.scope.launch {
            try { streams = keepable(core.net.streams(w.anime, w.episode)) } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.told() }
        }
    }
    fun close() { job?.cancel(); asking = null }
    fun take(quality: String) {
        val w = asking ?: return
        if (trying.isNotEmpty()) return
        trying = quality; error = ""
        job = core.scope.launch {
            try {
                suspend fun first(all: List<Stream>): Stream? { for (s in all) if (s.quality == quality && s.answers()) return s; return null }
                // Addresses expire, so a refusal is followed by one look at fresh ones.
                val s = first(streams.orEmpty()) ?: first(keepable(core.net.streams(w.anime, w.episode)).also { if (it.isNotEmpty()) streams = it })
                if (s == null) error = "Sumber $quality sedang tidak memberi berkasnya. Coba kualitas lain."
                else runCatching { core.shelf.add(w, s) }
                    .onSuccess { asking = null; core.say("Mengunduh episode ${number(w.number)}. Lihat di Koleksi.") }
                    .onFailure { error = "Ponsel menolak menyimpan ke folder Download." }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.told() } finally { trying = "" }
        }
    }
}
val LocalKeeper = staticCompositionLocalOf<Keeper> { error("Keeper missing") }

/** Keeps progress fresh for as long as something on screen shows it. */
@Composable
fun FollowShelf() {
    val shelf = Manify.core.shelf; val items by shelf.items.collectAsState(); val wakes by Manify.core.wakes.collectAsState()
    LaunchedEffect(items, wakes) {
        while (items.isNotEmpty()) {
            shelf.look()
            if (shelf.states.value.values.none { it.state == Fetch.State.Running || it.state == Fetch.State.Waiting }) break
            delay(900)
        }
    }
}

@Composable
fun KeepDialogs(k: Keeper) {
    val core = Manify.core; val context = LocalContext.current
    k.removing?.let { w ->
        val ready = core.shelf.states.collectAsState().value[w.episode]?.state == Fetch.State.Ready; val close = { k.removing = null }
        Ask(if (ready) "Hapus unduhan ini?" else "Batalkan unduhan ini?", "${w.title}, episode ${number(w.number)}." + if (ready) " Berkasnya ikut terhapus dari folder Download." else "", close) {
            Action(if (ready) "Hapus" else "Batalkan unduhan", Modifier.fillMaxWidth(), Icons.Trash, c.coral, if (c.night) c.deep else Color.White) { close(); core.shelf.remove(w.episode) }
            Quiet(if (ready) "Simpan saja" else "Lanjutkan", Modifier.fillMaxWidth(), color = inset) { close() }
        }
    }
    val w = k.asking ?: return
    var wish by remember { mutableStateOf("") }
    // Only phones before Android 10 ask for this.
    val permit = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) k.take(wish) else core.say("Izinkan penyimpanan dulu supaya episodenya bisa disimpan.") }
    val room = remember(w) { runCatching { StatFs(Environment.getExternalStorageDirectory().path).availableBytes }.getOrDefault(0L) }
    Ask("Unduh episode ${number(w.number)}", "Masuk ke Download/${keepFolder(w.title)}." + if (room > 0) " Sisa ruang ponsel ${weight(room)}." else "", k::close) {
        val list = k.streams
        if (list == null && k.error.isEmpty()) Row(Modifier.padding(vertical = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(22.dp), c.link, 3.dp); Text("Mencari berkas videonya") }
        if (list != null && list.isEmpty()) Text("Episode ini hanya tersedia sebagai potongan siaran, jadi belum bisa disimpan sebagai satu berkas.", Modifier.padding(vertical = 6.dp))
        qualities(list.orEmpty()).forEach { q ->
            val size = list.orEmpty().first { it.quality == q }.size
            Row(
                Modifier.fillMaxWidth().press("Unduh $q", enabled = k.trying.isEmpty()) {
                    wish = q
                    if (Build.VERSION.SDK_INT < 29 && context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) permit.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) else k.take(q)
                }.background(inset).heightIn(min = 54.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(q, Modifier.weight(1f), style = Type.strong)
                if (k.trying == q) CircularProgressIndicator(Modifier.size(20.dp), c.link, 2.5.dp) else if (size > 0) Note(weight(size * 1_000_000L))
            }
        }
        if (k.error.isNotEmpty()) Text(k.error, Modifier.padding(vertical = 6.dp), color = c.coral)
        Text("Batal", Modifier.fillMaxWidth().press(action = k::close).padding(14.dp), style = Type.strong, color = c.mute, textAlign = TextAlign.Center)
    }
}

/** In words, for a row in the collection. */
fun told(f: Fetch?): String = when (f?.state) {
    null -> "Memeriksa"
    Fetch.State.Ready -> weight(f.total.coerceAtLeast(f.done))
    Fetch.State.Running -> if (f.total > 0) "${(f.share * 100).toInt()}% dari ${weight(f.total)}" else "Mulai mengunduh"
    Fetch.State.Waiting -> "Menunggu koneksi"
    Fetch.State.Failed -> if (f.fault == android.app.DownloadManager.ERROR_INSUFFICIENT_SPACE) "Ruang ponsel habis" else "Gagal, ketuk untuk mengulang (kode ${f.fault})"
}

/** The player's compartment for saving what is on. */
@Composable
fun KeepTile(w: Watch, known: List<Stream>) {
    val shelf = Manify.core.shelf; val keeper = LocalKeeper.current; val gate = LocalGate.current
    val items by shelf.items.collectAsState(); val states by shelf.states.collectAsState()
    FollowShelf()
    val f = states[w.episode]; val kept = items.any { it.watch.episode == w.episode }
    when {
        !kept -> Tile(label = "Unduh episode ini", onClick = { gate.ask(w) { keeper.ask(w, known) } }) { Corner(Icons.Down, "Unduh") }
        f?.state == Fetch.State.Ready -> Tile(Modifier.semantics { contentDescription = "Sudah diunduh" }, c.done, c.onDone, "Hapus unduhan", { keeper.removing = w }) { Corner(Icons.Check, "Terunduh") }
        f?.state == Fetch.State.Failed -> Tile(label = "Unduh ulang", onClick = { gate.ask(w) { keeper.ask(w) } }) { Corner(Icons.Replay, "Gagal") }
        else -> Tile(label = "Batalkan unduhan", onClick = { keeper.removing = w }) { Figure("${((f?.share ?: 0f) * 100).toInt()}%", if (f?.state == Fetch.State.Waiting) "menunggu" else "diunduh") }
    }
}
