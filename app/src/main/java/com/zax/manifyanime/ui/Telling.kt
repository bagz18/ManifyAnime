package com.zax.manifyanime.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zax.manifyanime.BuildConfig
import com.zax.manifyanime.Manify
import com.zax.manifyanime.News
import com.zax.manifyanime.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

private const val VERSION = "manify/version"

/** The newer version, if there is one. Asked for a few times a day at most. */
@Composable
fun newer(): Release? = load(VERSION, 3 * 3_600_000L).read { Release.of(it) }?.takeIf { it.code > BuildConfig.VERSION_CODE }

/** The browser fetches the file and hands it to Android, so the app needs no right to install anything. */
private fun fetch(context: Context, r: Release) { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(r.url))) }.onFailure { Manify.core.say("Tidak ada browser untuk mengunduhnya.") } }

/** On top of the home page, until it is installed or put off. */
@Composable
fun Update() {
    val store = Manify.core.store; val context = LocalContext.current; val r = newer() ?: return
    val passed by store.passed.collectAsState(); if (passed >= r.code) return
    BrandTile(Ribbon.Cobalt, Modifier.fillMaxWidth().padding(bottom = Gap)) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Text("Versi ${r.name} sudah ada", Modifier.semantics { heading() }, style = Type.head)
            if (r.notes.isNotEmpty()) Text(r.notes, style = Type.note, maxLines = 5, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(Gap)) {
                Action(if (r.size > 0) "Unduh, ${weight(r.size)}" else "Unduh", icon = Icons.Down, color = Color.White, ink = c.deep) { fetch(context, r) }
                Action("Nanti", color = Color.White.copy(.20f)) { store.pass(r.code) }
            }
        }
    }
}

/** What is installed, and what there is. */
@Composable
fun VersionTile() {
    val core = Manify.core; val context = LocalContext.current; val page = load(VERSION, 60_000); val r = newer()
    Tile(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Manify Anime ${BuildConfig.VERSION_NAME}", style = Type.strong)
                Note(if (r != null) "Versi ${r.name} sudah ada" else if (page.busy) "Memeriksa" else if (page.error != null) "Belum bisa memeriksa versi baru" else "Sudah yang terbaru")
            }
            Text(if (r != null) "Unduh" else "Periksa", Modifier.press { if (r != null) fetch(context, r) else core.refresh(VERSION, 0) }.padding(14.dp), style = Type.strong, color = c.link)
        }
    }
}

/** Switches the news on or off. Switching it on also settles it with Android, which has the last word. */
@Composable
fun rememberNewsSwitch(): Pair<Boolean, () -> Unit> {
    val core = Manify.core; val store = core.store; val context = LocalContext.current
    val wanted by store.news.collectAsState(); val wakes by core.wakes.collectAsState()
    var allowed by remember(wakes) { mutableStateOf(News.allowed(context)) }
    // Starts from today, not from wherever things stood when it was switched off
    fun on() { store.mark(emptyMap()); store.setNews(true); News.plan(context, true); core.scope.launch { try { News.learn(core) } catch (e: CancellationException) { throw e } catch (_: Exception) { } } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes ->
        allowed = yes && News.allowed(context); store.toldOfNews = true
        if (allowed) on() else runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
    }
    val flip = {
        if (wanted && allowed) { store.setNews(false); News.plan(context, false) }
        else if (Build.VERSION.SDK_INT >= 33 && News.mustAsk(context)) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        else if (!allowed) { runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }; on() }
        else on()
    }
    return (wanted && allowed) to flip
}

/** Keeps the marks up to date, and explains the phone's question once, at the moment it makes sense: when someone saves an anime. */
@Composable
fun Following() {
    val core = Manify.core; val store = core.store; val context = LocalContext.current; var asking by remember { mutableStateOf(false) }
    val saved by store.saved.collectAsState()
    LaunchedEffect(saved.size) { try { News.learn(core) } catch (e: CancellationException) { throw e } catch (_: Exception) { } }
    LaunchedEffect(Unit) {
        var had = store.saved.value.size
        store.saved.drop(1).collect { now -> if (now.size > had && store.news.value && !store.toldOfNews && News.mustAsk(context)) asking = true; had = now.size }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes -> if (yes) core.say("Kamu akan dikabari kalau ada episode baru") }
    if (asking) Ask("Kabari kalau ada episode baru?", "Hanya untuk anime yang kamu simpan atau tonton. Bisa dimatikan kapan saja di Pengaturan.", { asking = false; store.toldOfNews = true }) {
        Action("Kabari aku", Modifier.fillMaxWidth(), Icons.Bell) { asking = false; store.toldOfNews = true; if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
        Quiet("Tidak usah", Modifier.fillMaxWidth(), color = inset) { asking = false; store.toldOfNews = true }
    }
}

const val COMPLAINTS = "devcp/chat-reports"
const val REMARK_COMPLAINTS = "devcp/reports"

/** For the team only: what people reported in the chat, in private messages and under episodes. The server checks the role again. */
@Composable
fun ReportsScreen() {
    val core = Manify.core; val cards = LocalCards.current
    val lines = load(COMPLAINTS, 5_000); val remarks = load(REMARK_COMPLAINTS, 5_000)
    val list = remember(lines.body, remarks.body) {
        (lines.body?.rows().orEmpty().map { Complaint.chat(it) } + remarks.body?.rows("comment_reports").orEmpty().map { Complaint.comment(it) }.filter { it.there }).sortedByDescending { it.at }
    }
    fun fresh() { core.refresh(COMPLAINTS, 0); core.refresh(REMARK_COMPLAINTS, 0) }
    var doomed by remember { mutableStateOf<Complaint?>(null) }
    fun settle(r: Complaint, remove: Boolean) = core.act(r.route, json("action" to if (remove) r.remove else "dismiss")) { core.say(if (remove) "Pesan dihapus" else "Laporan ditutup"); fresh() }
    Refreshable((lines.busy || remarks.busy) && lines.body != null, ::fresh) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = Edge, end = Edge, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(Gap)) {
            item("top") { Top("Laporan") }
            val error = lines.error ?: remarks.error
            if (error != null) item("error") { Trouble(error) { fresh() } }
            else if (lines.body == null || remarks.body == null) item("wait") { Waiting(Trays.rows) }
            else if (list.isEmpty()) item("none") { Blank("Tidak ada laporan", "Laporan dari komentar, obrolan, dan pesan pribadi muncul di sini.") }
            items(list, { it.kind + it.id }) { r ->
                Tile(Modifier.animateItem().fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Tag(when (r.kind) { "chat" -> "Obrolan"; "direct" -> "Pesan pribadi"; else -> "Komentar" })
                            Text(r.author, Modifier.weight(1f).then(if (r.authorId > 0) Modifier.press("Lihat profil") { cards.show(r.authorId) } else Modifier), style = Type.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Note(ago(r.at))
                        }
                        Text(brief(r.text), maxLines = 8, overflow = TextOverflow.Ellipsis)
                        Note("${r.reason}. Dilaporkan oleh ${r.by}." + if (r.there) "" else " Pesannya sudah dihapus.")
                        Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(Gap)) {
                            if (r.there) Action("Hapus pesan", Modifier.weight(1f), Icons.Trash, c.coral, if (c.night) c.deep else Color.White) { doomed = r }
                            Quiet("Tutup", Modifier.weight(1f), color = if (c.night) c.done else c.tray) { settle(r, false) }
                        }
                    }
                }
            }
        }
    }
    doomed?.let { r -> Remove("Hapus pesan ${r.author}?", { doomed = null }) { settle(r, true) } }
}
