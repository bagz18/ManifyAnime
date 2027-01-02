package com.zax.manifyanime.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zax.manifyanime.Manify
import com.zax.manifyanime.data.*
import kotlinx.coroutines.launch
import org.json.JSONObject

const val INBOX = "messages/conversations"

/** How many messages are waiting, for the badge. Nothing for guests. */
@Composable
fun waiting(): Int {
    val signed by Manify.core.session.signed.collectAsState()
    return if (!signed) 0 else load(INBOX, 20_000).read { b -> b.rows("conversations").sumOf { it.optInt("unread_count") } } ?: 0
}

@Composable
fun Badge(count: Int, modifier: Modifier = Modifier) {
    if (count <= 0) return
    val grown = remember { Animatable(.3f) }
    LaunchedEffect(count) { grown.snapTo(.5f); grown.animateTo(1f, spring(.4f, 420f)) }
    Box(modifier.graphicsLayer { scaleX = grown.value; scaleY = grown.value }.clip(CircleShape).background(c.coral).defaultMinSize(24.dp, 24.dp).padding(horizontal = 7.dp), Alignment.Center) {
        Text(if (count > 99) "99+" else "$count", style = Type.small.copy(fontSize = 12.sp), color = if (c.night) c.deep else Color.White, maxLines = 1)
    }
}

/** Someone answered or called this person elsewhere. The line brings that news too. */
private fun told(e: JSONObject) { if (e.str("type") == "user_notification" && e.str("title").isNotEmpty()) Manify.core.say(e.str("title")) }

/** Private conversations, the latest first. */
@Composable
fun InboxScreen() {
    val core = Manify.core; val nav = LocalNav.current; val context = LocalContext.current
    val signed by core.session.signed.collectAsState()
    if (!signed) { Column(Modifier.fillMaxSize().padding(horizontal = Edge)) { Top("Pesan"); Blank("Masuk dulu", "Dengan akun, kamu bisa berkirim pesan pribadi dengan siapa pun di Manify.", "Masuk dengan Google", Icons.Person) { core.session.login(context) } }; return }
    val page = load(INBOX, 3_000)
    val list = remember(page.body) { page.body?.rows("conversations").orEmpty().map { Conversation.of(it) }.filter { it.who.id > 0 }.sortedByDescending { it.at } }
    // The server sends private messages down any open line of their reader
    val room = remember { Room(core, "inbox") }
    Listen(room, { core.refresh(INBOX, 0) }) { if (it.str("type") == "new_dm") core.refresh(INBOX, 0) else told(it) }
    Refreshable(page.busy && page.body != null, { core.refresh(INBOX, 0) }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = Edge, end = Edge, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(Gap)) {
            item("top") { Top("Pesan") { IconAction(Icons.Befriend, "Teman", color = c.tile) { nav.open("friends") } } }
            if (page.body == null) item("wait") { if (page.error != null) Trouble(page.error) { core.refresh(INBOX, 0) } else Waiting(Trays.rows) }
            items(list, { it.who.id }) { t ->
                val p = t.who; val loud = t.unread > 0
                Tile(Modifier.animateItem().fillMaxWidth(), if (loud) c.done else c.tile, label = "Buka pesan ${p.name}", onClick = { nav.open("direct", p.toJson().toString()) }) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
                        Avatar(p.avatar, p.name, 50.dp, plus = p.plus)
                        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(p.name, Modifier.weight(1f, false), style = Type.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (p.id == Person.DESK) Tag("Bantuan", color = c.cobalt, ink = Color.White) else if (p.plus) Tag("Plus")
                            }
                            Text(t.last.ifEmpty { if (p.id == Person.DESK) "Tanya apa saja soal Manify" else "Mulai percakapan" }, style = Type.note, color = if (loud) c.ink else c.mute, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) { if (t.at > 0) Text(ago(t.at), style = Type.small.copy(fontSize = 12.sp), color = c.mute); Badge(t.unread) }
                    }
                }
            }
        }
    }
}

/** A private conversation with one person. */
@Composable
fun DirectScreen(arg: String) {
    val core = Manify.core; val nav = LocalNav.current; val cards = LocalCards.current; val me = whoAmI(); val self by core.me.collectAsState()
    val p = remember(arg) { Person.of(runCatching { JSONObject(arg) }.getOrDefault(JSONObject())) }
    val route = "messages/direct?user_id=${p.id}"; val page = load(route, 0)
    val lines = remember(p.id) { Lines() }; val room = remember(p.id, me.id) { Room(core, roomOf(me.id, p.id)) }
    LaunchedEffect(page.body) { page.body?.let { b -> lines.take(b.rows("messages").map { Remark.direct(it) }.filter { it.id > 0 }) } }
    val presence = if (p.id == Person.DESK) null else load("users/${p.id}/presence", 15_000).body?.optJSONObject("data")
    if (me.signed) Listen(room, { core.refresh(route, 0); core.refresh("users/${p.id}/presence", 10_000) }) { e ->
        told(e)
        val m = e.takeIf { it.str("type") == "new_dm" }?.optJSONObject("data")?.let { Remark.direct(it) }
        // The line carries every private message, also those of other conversations
        if (m != null && m.id > 0 && e.optJSONObject("data")?.let { roomOf(it.optInt("sender_id"), it.optInt("receiver_id")) } == room.name) {
            room.spoke(m.by); lines.add(m, me.id)
            if (m.by != me.id) core.refresh(route, 0) // having it on screen is reading it
        }
    }
    DisposableEffect(Unit) { onDispose { core.refresh(INBOX, 0) } }
    val state = rememberLazyListState(); val scope = rememberCoroutineScope()
    var held by remember { mutableStateOf<Remark?>(null) }; var wrong by remember { mutableStateOf<Remark?>(null) }; var older by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = Edge)) {
        Row(Modifier.fillMaxWidth().windowInsetsPadding(topEdge).padding(top = 10.dp, bottom = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            IconAction(Icons.Back, "Kembali", color = c.tile) { nav.back() }
            Row(Modifier.weight(1f).press("Lihat profil ${p.name}", enabled = p.id != Person.DESK) { cards.show(p.id) }.padding(vertical = 3.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
                Box { Avatar(p.avatar, p.name, 46.dp, plus = p.plus); if (presence?.flag("online") == true) Here(c.tray, 17.dp) }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(p.name, Modifier.semantics { heading() }, style = Type.item.copy(fontSize = 22.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val last = time(presence?.opt("last_seen_at"))
                    Note(if (room.typists.isNotEmpty()) "Sedang mengetik" else if (p.id == Person.DESK) "Biasanya dibalas di hari yang sama" else if (presence?.flag("online") == true) "Online" else if (last > 0) "Terakhir aktif ${ago(last).replaceFirstChar { it.lowercase() }}" else "Pesan pribadi")
                }
            }
        }
        val rows = page.body?.rows("messages").orEmpty()
        Talked(
            lines.list, lines, room, me.id, state, Modifier.weight(1f), { held = it }, null, seen = true,
            earlier = if (older == 0 && rows.size >= 100 || older >= 100) ({
                Quiet("Pesan sebelumnya", Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    val first = lines.list.lastOrNull()?.id ?: return@Quiet
                    core.act("$route&before=$first") { r -> val more = r.rows("messages").map { Remark.direct(it) }; older = maxOf(1, more.size); lines.earlier(more) }
                }
            }) else null,
        ) {
            if (page.error != null) Trouble(page.error) { core.refresh(route, 0) } else if (page.body == null) Waiting(Trays.rows)
            else Blank("Mulai percakapan", if (p.id == Person.DESK) "Tim Manify membaca pesan di sini." else "Hanya kamu dan ${p.name} yang bisa membacanya di aplikasi.")
        }
        var tray by remember { mutableStateOf(false) }
        fun speak(text: String, done: (Boolean) -> Unit) {
            val temp = lines.send(Remark(0, me.id, self?.str("name").orEmpty().ifEmpty { "Kamu" }, text = text, at = System.currentTimeMillis())); scope.launch { state.animateScrollToItem(0) }
            core.act("messages/direct", json("receiver_id" to p.id, "text" to text), failed = { lines.sent(temp, null); done(false) }) { r -> lines.sent(temp, r.optJSONObject("data")?.let { Remark.direct(it) }); done(true) }
        }
        if (p.id in core.blocked) Quiet("Buka blokir untuk mengirim pesan", Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp), Icons.Block) { core.block(p.id, p.name, false) }
        else Composer(
            "Tulis pesan", Modifier.padding(top = 6.dp, bottom = 10.dp), quick = true, typed = room::typed,
            extra = { IconAction(Icons.Sticker, "Stiker", color = c.tile, ink = c.link, size = 54.dp) { tray = true } }, send = ::speak,
        )
        if (tray) Stickers({ tray = false }) { id -> tray = false; speak(stickerCode(id)) {} }
    }
    held?.let { m ->
        Ask(m.name, brief(m.text), { held = null }) {
            Mine(m.text) { held = null }
            if (m.by != me.id && p.id != Person.DESK) Quiet("Laporkan", Modifier.fillMaxWidth(), Icons.Flag, inset) { held = null; wrong = m }
        }
    }
    wrong?.let { m -> Report("Laporkan pesan ${m.name}", "Isi pesan ini ikut dikirim supaya tim Manify bisa meninjaunya. Pesan lainnya tidak.", { wrong = null }) { why, failed -> complain("messages/direct/${m.id}", why, failed) { wrong = null } } }
}
