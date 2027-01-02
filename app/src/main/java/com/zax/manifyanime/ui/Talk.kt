package com.zax.manifyanime.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zax.manifyanime.Manify
import com.zax.manifyanime.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Who is signed in, so their own words can be taken down. */
@Composable
fun whoAmI(): Me {
    val signed by Manify.core.session.signed.collectAsState()
    if (!signed) return Me()
    val u = load("auth/me", 300_000).body?.optJSONObject("data")
    return remember(u) { if (u == null) Me() else Me(u.optInt("id"), u.str("role"), u.flag("is_premium"), u.str("username").substringBefore('#')) }
}

fun copy(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Manify", text))
    if (Build.VERSION.SDK_INT < 33) Manify.core.say("Disalin") // newer phones show that themselves
}

/** A name, and what stands behind it. */
@Composable
fun Name(m: Remark, color: Color) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(m.name, Modifier.weight(1f, false), style = Type.strong.copy(fontSize = 14.sp), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (m.staff) Tag("Admin", color = c.cobalt, ink = Color.White)
    if (m.plus) Tag("Plus")
}

/**
 * Writes one line, or offers to sign in. An [eager] one opens the keyboard at once and can be put away again.
 * A [quick] one is for conversations: the field is free again at once and the keyboard stays.
 * After an @ it offers the [people] of the conversation who can be called.
 */
@Composable
fun Composer(
    hint: String, modifier: Modifier = Modifier, eager: Boolean = false, cancel: (() -> Unit)? = null, quick: Boolean = false, typed: (String) -> Unit = {},
    people: List<Remark> = emptyList(), extra: @Composable RowScope.() -> Unit = {}, send: (String, (Boolean) -> Unit) -> Unit,
) {
    val core = Manify.core; val context = LocalContext.current; val focus = LocalFocusManager.current
    val signed by core.session.signed.collectAsState()
    if (!signed) { Quiet("Masuk untuk ikut ngobrol", modifier.fillMaxWidth(), Icons.Person) { core.session.login(context) }; return }
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    val text = field.text
    fun write(s: String) { field = TextFieldValue(s, TextRange(s.length)) }
    var busy by remember { mutableStateOf(false) }
    val asked = remember { FocusRequester() }
    LaunchedEffect(eager) { if (eager) runCatching { asked.requestFocus() } }
    val submit = {
        val clean = text.trim()
        if (clean.isNotEmpty() && !busy) {
            if (quick) { write(""); typed(""); send(clean) { ok -> if (!ok && field.text.isEmpty()) write(clean) } }
            else { busy = true; send(clean) { ok -> busy = false; if (ok) { write(""); focus.clearFocus() } } }
        }
    }
    val part = if (people.isEmpty() || !field.selection.collapsed) null else calling(text, field.selection.start)
    val offered = if (part == null) emptyList() else people.filter { callable(it.handle) && (it.handle.startsWith(part, true) || it.name.startsWith(part, true)) }.take(8)
    if (offered.isNotEmpty() && part != null) LazyRow(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(offered, { it.by }) { p ->
            Row(
                Modifier.press("Sebut ${p.name}") {
                    val at = field.selection.start; val head = text.take(at - part.length) + p.handle + " "
                    field = TextFieldValue((head + text.drop(at).trimStart()).take(1000), TextRange(head.length.coerceAtMost(1000))); typed(field.text)
                }.background(c.done).padding(start = 7.dp, end = 15.dp, top = 6.dp, bottom = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) { Avatar(p.avatar, p.name, 32.dp, plus = p.plus); Text("@${p.handle}", style = Type.strong, color = c.onDone, maxLines = 1) }
        }
    }
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(Gap), Alignment.Bottom) {
        Field(field, { now -> val s = now.text.take(1000); val moved = s != field.text; field = if (s.length == now.text.length) now else TextFieldValue(s, TextRange(s.length)); if (moved) typed(s) }, hint, Modifier.weight(1f).focusRequester(asked), lines = 4, caps = KeyboardCapitalization.Sentences)
        extra()
        if (cancel != null) IconAction(Icons.Close, "Batal membalas", color = c.tile, ink = c.mute, size = 54.dp, glyph = 18.dp, onClick = cancel)
        val ready = text.isNotBlank() && !busy
        IconAction(Icons.Send, "Kirim", color = if (ready) c.azure else c.tile, ink = if (ready) Color.White else c.mute, size = 54.dp, glyph = 22.dp, onClick = submit)
    }
}

/** Comments of one episode. */
@Stable
class Talk(val path: String, val episode: Int) {
    var list by mutableStateOf<List<Remark>?>(null); private set
    val threads by derivedStateOf { val out = core.blocked; threads(list.orEmpty().filter { it.by !in out }) }
    /** The comment being answered, and the threads that are spread out in full. */
    var answering by mutableStateOf<Remark?>(null)
    val spread = mutableStateListOf<Long>()
    var more by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var busy by mutableStateOf(false); private set
    private var page = 0
    /** A fresh look was asked for while another request was on its way. */
    private var again = false
    private val core get() = Manify.core

    /** Runs outside the screen, so scrolling the list away cannot lose the answer. */
    fun load(fresh: Boolean) {
        if (busy) { again = again || fresh; return }
        busy = true; error = null
        core.scope.launch {
            try {
                val at = if (fresh) 1 else page + 1
                val rows = core.net.call("$path?episode=$episode&page=$at").rows()
                list = ((if (fresh) emptyList() else list.orEmpty()) + rows.map { Remark.of(it) }).filter { it.id > 0 }.distinctBy { it.id }
                page = at; more = rows.size >= 30
            } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.told() } finally { busy = false }
            if (again) { again = false; load(true) }
        }
    }
    private fun put(m: Remark) { list = list?.map { if (it.id == m.id) m else it } }

    fun send(text: String, spoiler: Boolean, to: Remark?, done: (Boolean) -> Unit) {
        val body = json("episode_number" to episode, "content" to text, "is_spoiler" to spoiler)
        if (to != null) body.put("parent_id", to.id)
        core.act(path, body, failed = { done(false) }) { r ->
            val said = r.optJSONObject("data")?.let { Remark.of(it) }?.takeIf { it.id > 0 }
            if (said == null) load(true)
            else {
                list = listOf(said) + list.orEmpty()
                threads.firstOrNull { (_, answers) -> answers.any { it.id == said.id } }?.let { spread += it.first.id }
            }
            done(true)
        }
    }
    fun feel(m: Remark, emoji: String) {
        val felt = m.feel(emoji); put(felt)
        val undo = { put(m) }
        if (m.rich) core.act("$path/${m.id}/react", json("emoji" to emoji), failed = undo) { put(felt.counted(it)) }
        else core.act("$path/${m.id}/like", JSONObject(), failed = undo) { put(felt.counted(it)) }
    }
    fun remove(m: Remark) {
        val was = list
        list = list?.filter { it.id != m.id }
        if (answering?.id == m.id) answering = null
        core.act("$path/${m.id}", null, "DELETE", failed = { list = was }) { core.say("Komentar dihapus") }
    }
    fun report(m: Remark, reason: String, failed: () -> Unit, done: () -> Unit) =
        core.act("$path/${m.id}/report", json("reason" to reason), failed = failed) { core.say("Laporan terkirim. Terima kasih sudah memberi tahu."); done() }
}

@Composable
fun rememberTalk(path: String, episode: Int): Talk {
    val talk = remember(path, episode) { Talk(path, episode) }
    LaunchedEffect(talk) { talk.load(true) }
    return talk
}

fun LazyListScope.talkItems(t: Talk, title: String, hint: String) {
    item("talk-head") {
        var spoiler by remember { mutableStateOf(false) }
        Column(Modifier.padding(bottom = Gap)) {
            Section(title)
            Composer(hint, extra = {
                Box(Modifier.heightIn(min = 54.dp).press { spoiler = !spoiler }.background(if (spoiler) c.done else c.tile).padding(horizontal = 14.dp).heightIn(min = 54.dp).semantics { toggleableState = if (spoiler) ToggleableState.On else ToggleableState.Off }, Alignment.Center) {
                    Text("Spoiler", style = Type.small, color = if (spoiler) c.onDone else c.mute)
                }
            }) { text, done -> t.send(text, spoiler, null) { ok -> if (ok) spoiler = false; done(ok) } }
        }
    }
    for ((top, answers) in t.threads) {
        item("talk-${top.id}") { Comment(top, t, mention = top.parent > 0) }
        val open = answers.size <= 2 || top.id in t.spread
        items(if (open) answers else answers.take(1), { "talk-${it.id}" }) { Comment(it, t, answer = true, mention = it.parent != top.id) }
        if (answers.size > 2) item("talk-fold-${top.id}") {
            Text(
                if (open) "Sembunyikan balasan" else "Lihat ${answers.size - 1} balasan lainnya",
                Modifier.padding(start = 24.dp, bottom = Gap).press { if (open) t.spread -= top.id else t.spread += top.id }.padding(horizontal = 12.dp, vertical = 9.dp), style = Type.small, color = c.link,
            )
        }
        val to = t.answering
        if (to != null && (to.id == top.id || answers.any { it.id == to.id })) item("talk-answer-${to.id}") {
            Composer("Balas ${to.name}", Modifier.padding(start = 24.dp, bottom = Gap), eager = true, cancel = { t.answering = null }) { text, done ->
                t.send(text, false, to) { ok -> done(ok); if (ok) t.answering = null }
            }
        }
    }
    item("talk-tail") {
        val error = t.error; val list = t.list
        when {
            error != null -> Trouble(error) { t.load(list == null) }
            list == null -> Waiting(Trays.links)
            list.isEmpty() -> Note("Belum ada komentar untuk episode ini.", Modifier.padding(vertical = 14.dp))
            t.more -> Quiet(if (t.busy) "Memuat" else "Komentar lainnya", Modifier.fillMaxWidth()) { t.load(false) }
        }
    }
}

@Composable
private fun Comment(m: Remark, t: Talk, answer: Boolean = false, mention: Boolean = false) {
    val core = Manify.core; val context = LocalContext.current; val me = whoAmI(); val cards = LocalCards.current
    val signed by core.session.signed.collectAsState()
    var open by remember(m.id) { mutableStateOf(!m.spoiler) }
    var asking by remember { mutableStateOf("") }
    val light = m.banner != null // white on a banner
    val quiet = if (light) Color.White.copy(.85f) else c.mute; val link = if (light) Color.White else c.link
    fun member(what: String, go: () -> Unit) { if (signed) go() else core.say("Masuk dulu untuk $what.") }
    Tile(Modifier.fillMaxWidth().padding(start = if (answer) 24.dp else 0.dp, bottom = Gap), if (light) c.deep else c.tile, if (light) Color.White else c.ink) {
        if (m.banner != null) Banner(m.banner)
        Column(Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 3.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Face(m.by, m.avatar, m.name, if (answer) 30.dp else 36.dp, m.plus)
                Column(Modifier.weight(1f).pointerInput(m.by) { detectTapGestures { cards.show(m.by) } }, Arrangement.spacedBy(2.dp)) {
                    Name(m, link)
                    Text(ago(m.at), style = Type.small, color = quiet)
                }
                IconAction(Icons.More, "Pilihan untuk komentar ${m.name}", ink = quiet, size = 44.dp, glyph = 20.dp) { asking = "more" }
            }
            if (open) Text(
                buildAnnotatedString {
                    if (mention && m.parentName.isNotEmpty()) { withStyle(SpanStyle(link, fontWeight = FontWeight(650))) { append("@${m.parentName}") }; append(" ") }
                    append(m.text.replace("||", ""))
                }, Modifier.padding(top = 6.dp, end = 10.dp),
            )
            else Text("Ada spoiler. Ketuk untuk membaca.", Modifier.padding(top = 6.dp, end = 10.dp).press { open = true }.background(c.done).padding(horizontal = 14.dp, vertical = 12.dp), style = Type.strong, color = c.onDone)
            FeelBar(m, light, { member("memberi reaksi") { t.feel(m, it) } }) { member("membalas") { t.answering = m } }
        }
    }
    val close = { asking = "" }
    when (asking) {
        "more" -> Ask(m.name, if (open) brief(m.text) else "", close) {
            Quiet("Balas", Modifier.fillMaxWidth(), Icons.Reply, inset) { close(); member("membalas") { t.answering = m } }
            Quiet("Salin teks", Modifier.fillMaxWidth(), Icons.Copy, inset) { close(); copy(context, m.text.replace("||", "")) }
            if (me.mayRemove(m)) Quiet("Hapus komentar", Modifier.fillMaxWidth(), Icons.Trash, inset) { asking = "remove" }
            if (m.by != me.id) Quiet("Laporkan", Modifier.fillMaxWidth(), Icons.Flag, inset) { close(); member("melaporkan") { asking = "report" } }
        }
        "remove" -> Remove("Hapus komentar ini?", close) { t.remove(m) }
        "report" -> Report("Laporkan komentar ${m.name}", "Hanya tim Manify yang membaca laporanmu.", close) { why, failed -> t.report(m, why, failed, close) }
    }
}

/** Sends a report about one line of a conversation. */
fun complain(route: String, reason: String, failed: () -> Unit, done: () -> Unit) =
    Manify.core.act("$route/report", json("reason" to reason), failed = failed) { Manify.core.say("Laporan terkirim. Terima kasih sudah memberi tahu."); done() }

/** A last question before something is gone for everyone. */
@Composable
fun Remove(title: String, close: () -> Unit, go: () -> Unit) = Ask(title, "Hilang untuk semua orang dan tidak bisa dikembalikan.", close) {
    Action("Hapus", Modifier.fillMaxWidth(), Icons.Trash, c.coral, if (c.night) c.deep else Color.White) { close(); go() }
    Quiet("Batal", Modifier.fillMaxWidth(), color = inset) { close() }
}

private val reasons = listOf("Spam atau promosi", "Kata kasar atau ujaran kebencian", "Spoiler tanpa tanda", "Konten tidak pantas")

@Composable
fun Report(title: String, note: String, close: () -> Unit, send: (reason: String, failed: () -> Unit) -> Unit) {
    var why by rememberSaveable { mutableStateOf("") }; var more by rememberSaveable { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    Ask(title, note, close) {
        reasons.forEach { r ->
            val on = r == why
            Row(Modifier.fillMaxWidth().press { why = r }.background(if (on) c.azure else inset).heightIn(min = 50.dp).padding(horizontal = 18.dp).semantics { role = Role.RadioButton; selected = on }, verticalAlignment = Alignment.CenterVertically) {
                Text(r, Modifier.weight(1f).padding(vertical = 8.dp), style = Type.strong, color = if (on) Color.White else c.ink)
                if (on) Glyph(Icons.Check, 20.dp, tint = Color.White)
            }
        }
        Field(more, { more = it.take(200) }, "Catatan, kalau perlu", Modifier.fillMaxWidth(), ground = inset, lines = 3, caps = KeyboardCapitalization.Sentences)
        Action(if (busy) "Mengirim" else "Kirim laporan", Modifier.fillMaxWidth(), Icons.Flag, enabled = why.isNotEmpty() && !busy) {
            busy = true
            send(why + if (more.isBlank()) "" else ": ${more.trim()}") { busy = false }
        }
        Text("Batal", Modifier.fillMaxWidth().press(action = close).padding(14.dp), style = Type.strong, color = c.mute, textAlign = TextAlign.Center)
    }
}
