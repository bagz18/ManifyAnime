package com.zax.manifyanime.ui

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.AsyncImage
import com.zax.manifyanime.Manify
import com.zax.manifyanime.data.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

/** A change made here, shown until an answer that is newer than [settled] includes it. No remark means it was taken down. */
private class Edit(val now: Remark?, val settled: Long = Long.MAX_VALUE)

/** While the page is in front: holds the line open, and asks again now and then. Often when there is no line, seldom when there is one. */
@Composable
fun Listen(room: Room, ask: () -> Unit, hear: (JSONObject) -> Unit) {
    val owner = LocalLifecycleOwner.current; val signed by Manify.core.session.signed.collectAsState()
    val listener by rememberUpdatedState(hear); val look by rememberUpdatedState(ask)
    LaunchedEffect(owner, room, signed) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            launch { room.live { listener(it) } }
            while (true) { repeat(6) { delay(5_000); if (!room.linked) look() }; look() }
        }
    }
}

@Composable
fun ChatScreen() {
    val core = Manify.core; val me = whoAmI()
    val signed by core.session.signed.collectAsState(); val self by core.me.collectAsState()
    val page = load(CHAT, 4_000)
    val room = remember { Room(core, "global") }; val lines = remember { Lines() }
    val edits = remember { mutableStateMapOf<Long, Edit>() }
    var online by remember { mutableIntStateOf(0) }
    LaunchedEffect(page.body) {
        val body = page.body ?: return@LaunchedEffect
        online = body.optInt("online_count"); lines.take(body.rows("messages").map { Remark.of(it) }.filter { it.id > 0 })
    }
    val out = core.blocked
    val list = lines.list.mapNotNull { m -> val e = edits[m.id]?.takeIf { it.settled >= page.at }; if (e == null) m else e.now }.filter { it.by !in out }
    val around = remember(list, me.id) { list.filter { it.by > 0 && it.by != me.id && !it.system }.distinctBy { it.by } }
    var held by remember { mutableStateOf<Remark?>(null) }
    var doomed by remember { mutableStateOf<Remark?>(null) }
    var answering by remember { mutableStateOf<Remark?>(null) }
    var wrong by remember { mutableStateOf<Remark?>(null) }; var tray by remember { mutableStateOf(false) }

    Listen(room, { core.refresh(CHAT, 0) }) { e ->
        when (e.str("type")) {
            "new_message" -> e.optJSONObject("data")?.let { Remark.of(it) }?.takeIf { it.id > 0 }?.let { room.spoke(it.by); lines.add(it, me.id) }
            "delete_message" -> lines.drop(e.optLong("message_id"))
            "reaction_update" -> { val id = e.optLong("message_id"); val own = edits.remove(id)?.now?.mine; lines.change(id) { it.counted(e).copy(mine = own ?: it.mine) } }
            "online_count" -> if (e.str("room") == room.name) online = e.optInt("count")
        }
    }
    fun change(m: Remark, now: Remark?, route: String, method: String, emoji: String? = null) {
        edits[m.id] = Edit(now)
        core.act(route, emoji?.let { json("emoji" to it) }, method, failed = { edits.remove(m.id) }) { r ->
            edits[m.id] = Edit(now?.counted(r), System.currentTimeMillis()); core.refresh(CHAT, 0)
        }
    }
    fun feel(m: Remark, emoji: String) { if (signed) change(m, m.toggle(emoji), "chat/messages/${m.id}/react", "POST", emoji) else core.say("Masuk dulu untuk memberi reaksi.") }

    val state = rememberLazyListState(); val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = Edge)) {
        Top("Obrolan") { if (online > 0) Note("$online online") }
        Talked(list, lines, room, me.id, state, Modifier.weight(1f), { held = it }, { m, e -> feel(m, e) }, handle = me.handle) {
            if (page.error != null) Trouble(page.error) { core.refresh(CHAT, 0) }
            else if (page.body == null) Waiting(Trays.rows) else Blank("Masih sepi", "Jadilah yang pertama menyapa.")
        }
        answering?.let { to ->
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(Round).background(c.done).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Glyph(Icons.Reply, 18.dp, tint = c.onDone)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 9.dp), Arrangement.spacedBy(2.dp)) {
                    Text("Membalas ${to.name}", style = Type.small, color = c.onDone, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(brief(to.text), style = Type.note, color = c.onDone, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconAction(Icons.Close, "Batal membalas", ink = c.onDone, size = 44.dp, glyph = 16.dp) { answering = null }
            }
        }
        fun speak(text: String, done: (Boolean) -> Unit) {
            val to = answering; answering = null
            val body = json("room" to "global", "text" to text); to?.let { body.put("reply_to_id", it.id) }
            val own = Remark(0, me.id, self?.str("name").orEmpty().ifEmpty { "Kamu" }, text = text, at = System.currentTimeMillis(), plus = me.plus, parentName = to?.name.orEmpty(), quote = to?.text.orEmpty(), banner = self?.let { Backdrop.of(it) })
            val temp = lines.send(own); scope.launch { state.animateScrollToItem(0) }
            core.act("chat/messages", body, failed = { lines.sent(temp, null); answering = to; done(false) }) { r ->
                lines.sent(temp, r.optJSONObject("message")?.let { Remark.of(it) }); done(true); core.refresh(CHAT, 0)
            }
        }
        Composer(
            if (answering != null) "Tulis balasan" else "Tulis pesan", Modifier.padding(top = 6.dp, bottom = 10.dp), eager = answering != null, quick = true, typed = room::typed, people = around,
            extra = { IconAction(Icons.Sticker, "Stiker", color = c.tile, ink = c.link, size = 54.dp) { tray = true } }, send = ::speak,
        )
        if (tray) Stickers({ tray = false }) { id -> tray = false; speak(stickerCode(id)) {} }
    }

    held?.let { m ->
        val close = { held = null }; val cards = LocalCards.current
        Ask(m.name, brief(m.text), close) {
            if (signed) Feelings(m.mine, inset, Modifier.fillMaxWidth().height(58.dp)) { close(); feel(m, it) }
            Quiet("Balas", Modifier.fillMaxWidth(), Icons.Reply, inset) { close(); if (signed) answering = m else core.say("Masuk dulu untuk membalas.") }
            Mine(m.text, close)
            if (m.by > 0 && m.by != me.id) Quiet("Lihat profil", Modifier.fillMaxWidth(), Icons.Person, inset) { close(); cards.show(m.by) }
            if (m.by > 0 && m.by != me.id) Quiet("Laporkan", Modifier.fillMaxWidth(), Icons.Flag, inset) { close(); if (signed) wrong = m else core.say("Masuk dulu untuk melaporkan.") }
            if (me.mayRemove(m)) Quiet("Hapus pesan", Modifier.fillMaxWidth(), Icons.Trash, inset) { close(); doomed = m }
        }
    }
    wrong?.let { m -> Report("Laporkan pesan ${m.name}", "Hanya tim Manify yang membaca laporanmu.", { wrong = null }) { why, failed -> complain("chat/messages/${m.id}", why, failed) { wrong = null } } }
    doomed?.let { m -> Remove("Hapus pesan ini?", { doomed = null }) { change(m, null, "chat/messages/${m.id}", "DELETE") } }
}

/** What anyone may take from a line: its words, or its sticker. */
@Composable
fun Mine(text: String, close: () -> Unit) {
    val context = LocalContext.current; val store = Manify.core.store
    when (val s = said(text)) {
        is Said.Words -> Quiet("Salin teks", Modifier.fillMaxWidth(), Icons.Copy, inset) { close(); copy(context, text) }
        is Said.Sticker -> if (s.id !in store.stickers.collectAsState().value) Quiet("Simpan stiker", Modifier.fillMaxWidth(), Icons.Sticker, inset) { close(); store.keepSticker(s.id); Manify.core.say("Stiker disimpan") }
        else -> {}
    }
}

/** A conversation, the newest line at the bottom and whoever is writing beneath it. New lines push the others up. */
@Composable
fun Talked(
    list: List<Remark>, lines: Lines, room: Room, me: Int, state: LazyListState, modifier: Modifier, hold: (Remark) -> Unit, feel: ((Remark, String) -> Unit)?,
    seen: Boolean = false, handle: String = "", earlier: (@Composable () -> Unit)? = null, empty: @Composable () -> Unit,
) {
    LazyColumn(modifier.fillMaxWidth(), state, PaddingValues(vertical = 10.dp), reverseLayout = true) {
        // Always there, so that the list rests on it and new lines appear above instead of below the edge
        item("writing") { Writing(room, Modifier.fillMaxWidth().heightIn(min = 2.dp)) }
        itemsIndexed(list, { _, m -> lines.key(m) }) { i, m ->
            Bubble(
                m, m.by == me, first = list.getOrNull(i + 1).let { it == null || it.by != m.by || it.system }, last = list.getOrNull(i - 1).let { it == null || it.by != m.by || it.system },
                fresh = lines.fresh(m), shown = { lines.shown(m) }, seen = seen && i == 0, handle = handle, { hold(m) }, feel?.let { f -> { e: String -> f(m, e) } },
            )
        }
        if (earlier != null) item("earlier") { earlier() }
        if (list.isEmpty()) item("empty") { empty() }
    }
}

/** Messages by the same person sit together: the name on top of the first, the picture beside the last. */
@Composable
private fun LazyItemScope.Bubble(m: Remark, mine: Boolean, first: Boolean, last: Boolean, fresh: Boolean, shown: () -> Unit, seen: Boolean, handle: String, hold: () -> Unit, feel: ((String) -> Unit)?) {
    val what = remember(m.text) { said(m.text) }; val cards = LocalCards.current
    val slide = Modifier.animateItem(null, spring(.82f, 380f), tween(130))
    if (m.system || what is Said.Event) {
        val told = if (m.system || what !is Said.Event) brief(m.text) else "${m.name} ${what.text.replaceFirstChar { it.lowercase() }}"
        Note(told, slide.fillMaxWidth().padding(vertical = 10.dp, horizontal = 20.dp).wrapContentWidth(), TextAlign.Center); return
    }
    val haptic = LocalHapticFeedback.current; val open by rememberUpdatedState(hold)
    val going = m.id < 0 // not with the server yet
    val grip = if (going) Modifier else Modifier.pointerInput(m.id) { detectTapGestures(onLongPress = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); open() }) }.semantics { onLongClick("Pilihan pesan") { open(); true } }
    val side = if (mine) Alignment.End else Alignment.Start
    Row(slide.pop(fresh, mine, shown).fillMaxWidth().padding(top = if (first) 12.dp else 3.dp), if (mine) Arrangement.End else Arrangement.Start, Alignment.Bottom) {
        if (!mine) { if (last) Face(m.by, m.avatar, m.name, 32.dp, m.plus) else Spacer(Modifier.width(32.dp)); Spacer(Modifier.width(8.dp)) }
        Column(Modifier.fillMaxWidth(.84f).wrapContentWidth(side), horizontalAlignment = side) {
            val time = @Composable { ink: Color -> if (last) Text(if (going) "Mengirim" else ago(m.at) + if (seen && mine) if (m.read) ", dibaca" else ", terkirim" else "", style = Type.small.copy(fontSize = 12.sp), color = ink) }
            val name = Modifier.clip(RoundedCornerShape(8.dp)).pointerInput(m.by) { detectTapGestures { cards.show(m.by) } }
            if (what is Said.Words) {
                val back = m.banner; val light = mine || back != null // white text on azure or on a banner
                val shape = RoundedCornerShape(20.dp, 20.dp, if (mine && last) 6.dp else 20.dp, if (!mine && last) 6.dp else 20.dp)
                Box(Modifier.graphicsLayer { alpha = if (going) .72f else 1f }.clip(shape).background(if (back != null) c.deep else if (mine) c.azure else c.tile).then(grip)) {
                    if (back != null) Banner(back)
                    Column(Modifier.widthIn(min = if (back != null) 190.dp else 0.dp).padding(horizontal = 14.dp, vertical = if (back != null) 13.dp else 10.dp), Arrangement.spacedBy(3.dp)) {
                        if (first && !mine && feel != null) Box(name) { Name(m, if (light) Color.White else c.link) }
                        if (m.quote.isNotEmpty()) Text(
                            "${m.parentName}: ${brief(m.quote)}", Modifier.clip(RoundedCornerShape(10.dp)).background(if (light) Color.White.copy(.16f) else c.done).padding(horizontal = 10.dp, vertical = 6.dp),
                            style = Type.note, color = if (light) Color.White else c.onDone, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        val strong = if (light) Color.White else c.link; val self = if (light) Color.White.copy(.28f) else c.done
                        val told = remember(what.text, handle, strong, self) {
                            buildAnnotatedString {
                                append(what.text)
                                calls(what.text).forEach { (at, name) -> addStyle(SpanStyle(strong, fontWeight = FontWeight(700), background = if (name.equals(handle, true)) self else Color.Transparent), at.first, at.last + 1) }
                            }
                        }
                        Text(told, color = if (light) Color.White else c.ink)
                        time(if (light) Color.White.copy(.85f) else c.mute)
                    }
                }
            } else Column(grip, Arrangement.spacedBy(4.dp), side) {
                // Stickers stand on their own, without a bubble
                if (first && !mine && feel != null) Box(name) { Name(m, c.link) }
                if (what is Said.Sticker) AsyncImage(what.url, "Stiker", imageLoader = loaderFor(mayMove(true)), modifier = Modifier.size(136.dp), contentScale = ContentScale.Fit)
                if (what is Said.Cheer) Row(Modifier.clip(Round).background(c.done).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    Text(what.emoji, fontSize = 30.sp); Text(what.shout, style = Type.item, color = c.onDone)
                }
                if (what is Said.Invite) { val join = rememberJoin(); StripTile(what.title, what.poster, Modifier.fillMaxWidth().height(104.dp), unit = "Gabung nonton bareng") { join(what.code) } }
                time(c.mute)
            }
            if (m.count > 0 && feel != null) Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(4.dp)) {
                m.favourites.take(5).forEach { e ->
                    val on = e in m.mine
                    Row(Modifier.press("Reaksi ${nameOf(e)}") { feel(e) }.background(if (on) c.done else c.tile).padding(horizontal = 9.dp, vertical = 5.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                        Text(e, fontSize = 13.sp); Text("${m.tally[e]}", style = Type.small.copy(fontSize = 12.sp), color = if (on) c.onDone else c.mute)
                    }
                }
            }
        }
    }
}
