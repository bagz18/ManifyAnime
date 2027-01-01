package com.zax.manifyanime.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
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

/** A change made here, shown until an answer that is newer than [settled] includes it. No remark means it was taken down. */
private class Edit(val now: Remark?, val settled: Long = Long.MAX_VALUE)

@Composable
fun ChatScreen() {
    val core = Manify.core; val context = LocalContext.current; val me = whoAmI()
    val signed by core.session.signed.collectAsState()
    val page = load(CHAT, 4_000)
    val edits = remember { mutableStateMapOf<Long, Edit>() }
    val server = remember(page.body) { page.body?.rows("messages").orEmpty().map { Remark.of(it) }.filter { it.id > 0 }.distinctBy { it.id }.asReversed() }
    val list = server.mapNotNull { m -> val e = edits[m.id]?.takeIf { it.settled >= page.at }; if (e == null) m else e.now }
    var held by remember { mutableStateOf<Remark?>(null) }
    var doomed by remember { mutableStateOf<Remark?>(null) }
    var answering by remember { mutableStateOf<Remark?>(null) }

    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) { owner.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { delay(5_000); core.refresh(CHAT, 0) } } }
    val state = rememberLazyListState()
    // New messages scroll in only for someone who is already reading the newest.
    LaunchedEffect(list.firstOrNull()?.id) { if (state.firstVisibleItemIndex <= 1) state.animateScrollToItem(0) }

    fun change(m: Remark, now: Remark?, route: String, method: String, emoji: String? = null) {
        edits[m.id] = Edit(now)
        core.act(route, emoji?.let { json("emoji" to it) }, method, failed = { edits.remove(m.id) }) { r ->
            edits[m.id] = Edit(now?.counted(r), System.currentTimeMillis()); core.refresh(CHAT, 0)
        }
    }
    fun feel(m: Remark, emoji: String) { if (signed) change(m, m.toggle(emoji), "chat/messages/${m.id}/react", "POST", emoji) else core.say("Masuk dulu untuk memberi reaksi.") }

    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = Edge)) {
        Top("Obrolan") { val online = page.body?.optInt("online_count") ?: 0; if (online > 0) Note("$online online") }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state, PaddingValues(vertical = 10.dp), reverseLayout = true) {
            itemsIndexed(list, { _, m -> m.id }) { i, m ->
                Bubble(m, m.by == me.id, first = list.getOrNull(i + 1).let { it == null || it.by != m.by || it.system }, last = list.getOrNull(i - 1).let { it == null || it.by != m.by || it.system }, { held = m }) { feel(m, it) }
            }
            if (list.isEmpty()) item {
                if (page.error != null) Trouble(page.error) { core.refresh(CHAT, 0) }
                else if (page.body == null) Waiting(Trays.rows) else Blank("Masih sepi", "Jadilah yang pertama menyapa.")
            }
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
        Composer(if (answering != null) "Tulis balasan" else "Tulis pesan", Modifier.padding(top = 6.dp, bottom = 10.dp), eager = answering != null) { text, done ->
            val body = json("room" to "global", "text" to text); answering?.let { body.put("reply_to_id", it.id) }
            core.act("chat/messages", body, failed = { done(false) }) { done(true); answering = null; core.refresh(CHAT, 0) }
        }
    }

    held?.let { m ->
        val close = { held = null }
        Ask(m.name, brief(m.text), close) {
            if (signed) Feelings(m.mine, inset, Modifier.fillMaxWidth().height(58.dp)) { close(); feel(m, it) }
            Quiet("Balas", Modifier.fillMaxWidth(), Icons.Reply, inset) { close(); if (signed) answering = m else core.say("Masuk dulu untuk membalas.") }
            if (said(m.text) is Said.Words) Quiet("Salin teks", Modifier.fillMaxWidth(), Icons.Copy, inset) { close(); copy(context, m.text) }
            if (me.mayRemove(m)) Quiet("Hapus pesan", Modifier.fillMaxWidth(), Icons.Trash, inset) { close(); doomed = m }
        }
    }
    doomed?.let { m -> Remove("Hapus pesan ini?", { doomed = null }) { change(m, null, "chat/messages/${m.id}", "DELETE") } }
}

/** Messages by the same person sit together: the name on top of the first, the picture beside the last. */
@Composable
private fun Bubble(m: Remark, mine: Boolean, first: Boolean, last: Boolean, hold: () -> Unit, feel: (String) -> Unit) {
    val what = remember(m.text) { said(m.text) }
    if (m.system || what is Said.Event) {
        val told = if (m.system || what !is Said.Event) brief(m.text) else "${m.name} ${what.text.replaceFirstChar { it.lowercase() }}"
        Note(told, Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 20.dp).wrapContentWidth(), TextAlign.Center); return
    }
    val haptic = LocalHapticFeedback.current; val open by rememberUpdatedState(hold)
    val grip = Modifier.pointerInput(m.id) { detectTapGestures(onLongPress = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); open() }) }.semantics { onLongClick("Pilihan pesan") { open(); true } }
    val side = if (mine) Alignment.End else Alignment.Start
    Row(Modifier.fillMaxWidth().padding(top = if (first) 12.dp else 3.dp), if (mine) Arrangement.End else Arrangement.Start, Alignment.Bottom) {
        if (!mine) { if (last) Avatar(m.avatar, m.name, 32.dp, plus = m.plus) else Spacer(Modifier.width(32.dp)); Spacer(Modifier.width(8.dp)) }
        Column(Modifier.fillMaxWidth(.84f).wrapContentWidth(side), horizontalAlignment = side) {
            val time = @Composable { ink: Color -> if (last) Text(ago(m.at), style = Type.small.copy(fontSize = 12.sp), color = ink) }
            if (what is Said.Words) {
                val back = m.banner; val light = mine || back != null // white text on azure or on a banner
                val shape = RoundedCornerShape(20.dp, 20.dp, if (mine && last) 6.dp else 20.dp, if (!mine && last) 6.dp else 20.dp)
                Box(Modifier.clip(shape).background(if (back != null) c.deep else if (mine) c.azure else c.tile).then(grip)) {
                    if (back != null) Banner(back)
                    Column(Modifier.widthIn(min = if (back != null) 190.dp else 0.dp).padding(horizontal = 14.dp, vertical = if (back != null) 13.dp else 10.dp), Arrangement.spacedBy(3.dp)) {
                        if (first && !mine) Name(m, if (light) Color.White else c.link)
                        if (m.quote.isNotEmpty()) Text(
                            "${m.parentName}: ${brief(m.quote)}", Modifier.clip(RoundedCornerShape(10.dp)).background(if (light) Color.White.copy(.16f) else c.done).padding(horizontal = 10.dp, vertical = 6.dp),
                            style = Type.note, color = if (light) Color.White else c.onDone, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        Text(what.text, color = if (light) Color.White else c.ink)
                        time(if (light) Color.White.copy(.85f) else c.mute)
                    }
                }
            } else Column(grip, Arrangement.spacedBy(4.dp), side) {
                // Stickers stand on their own, without a bubble
                if (first && !mine) Name(m, c.link)
                if (what is Said.Sticker) AsyncImage(what.url, "Stiker", imageLoader = loaderFor(mayMove(true)), modifier = Modifier.size(136.dp), contentScale = ContentScale.Fit)
                if (what is Said.Cheer) Row(Modifier.clip(Round).background(c.done).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    Text(what.emoji, fontSize = 30.sp); Text(what.shout, style = Type.item, color = c.onDone)
                }
                time(c.mute)
            }
            if (m.count > 0) Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(4.dp)) {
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
