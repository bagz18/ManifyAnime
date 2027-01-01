package com.zax.manifyanime.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.zax.manifyanime.Manify
import com.zax.manifyanime.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

private fun JSONObject.author() = str("display_name").ifEmpty { str("username") }.ifEmpty { "Anggota" }
private fun JSONObject.words() = str("text").ifEmpty { str("content") }.ifEmpty { "Lampiran" }

@Composable
private fun Name(m: JSONObject, color: Color) = Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(m.author(), Modifier.weight(1f, false), style = Type.strong.copy(fontSize = 14.sp), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (m.flag("is_premium")) Tag("Plus")
}

/** Writes one line, or offers to sign in. */
@Composable
private fun Composer(hint: String, modifier: Modifier = Modifier, extra: @Composable RowScope.() -> Unit = {}, send: (String, (Boolean) -> Unit) -> Unit) {
    val core = Manify.core; val context = LocalContext.current; val focus = LocalFocusManager.current
    val signed by core.session.signed.collectAsState()
    if (!signed) { Quiet("Masuk untuk ikut ngobrol", modifier.fillMaxWidth(), Icons.Person) { core.session.login(context) }; return }
    var text by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val submit = {
        val clean = text.trim()
        if (clean.isNotEmpty() && !busy) { busy = true; send(clean) { ok -> busy = false; if (ok) { text = ""; focus.clearFocus() } } }
    }
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(Gap), Alignment.Bottom) {
        Field(text, { text = it.take(1000) }, hint, Modifier.weight(1f), lines = 4, ime = ImeAction.Default, caps = KeyboardCapitalization.Sentences)
        extra()
        val ready = text.isNotBlank() && !busy
        IconAction(Icons.Send, "Kirim", color = if (ready) c.azure else c.tile, ink = if (ready) Color.White else c.mute, size = 54.dp, glyph = 22.dp, onClick = submit)
    }
}

@Composable
fun ChatScreen() {
    val core = Manify.core
    val signed by core.session.signed.collectAsState()
    val me = if (signed) load("auth/me", 300_000).body?.optJSONObject("data")?.optInt("id") ?: -1 else -1
    val page = load(CHAT, 4_000)
    val list = remember(page.body) { page.body?.rows("messages").orEmpty().distinctBy { it.optInt("id") }.asReversed() }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) { owner.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { delay(5_000); core.refresh(CHAT, 0) } } }
    val state = rememberLazyListState()
    // New messages scroll in only for someone who is already reading the newest.
    LaunchedEffect(list.firstOrNull()?.optInt("id")) { if (state.firstVisibleItemIndex <= 1) state.animateScrollToItem(0) }

    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = Edge)) {
        Top("Obrolan") { val online = page.body?.optInt("online_count") ?: 0; if (online > 0) Note("$online online") }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state, PaddingValues(vertical = 10.dp), reverseLayout = true) {
            itemsIndexed(list, { _, m -> m.optInt("id") }) { i, m ->
                Bubble(m, m.optInt("user_id") == me, first = list.getOrNull(i + 1)?.optInt("user_id") != m.optInt("user_id"), last = list.getOrNull(i - 1)?.optInt("user_id") != m.optInt("user_id"))
            }
            if (list.isEmpty()) item {
                if (page.error != null) Trouble(page.error) { core.refresh(CHAT, 0) }
                else if (page.body == null) Waiting(Trays.rows) else Blank("Masih sepi", "Jadilah yang pertama menyapa.")
            }
        }
        Composer("Tulis pesan", Modifier.padding(top = 6.dp, bottom = 10.dp)) { text, done ->
            core.act("chat/messages", json("room" to "global", "text" to text), failed = { done(false) }) { done(true); core.refresh(CHAT, 0) }
        }
    }
}

/** Messages by the same person sit together: the name on top of the first, the picture beside the last. */
@Composable
private fun Bubble(m: JSONObject, mine: Boolean, first: Boolean, last: Boolean) {
    if (m.flag("is_system")) { Note(m.words(), Modifier.fillMaxWidth().padding(vertical = 10.dp).wrapContentWidth()); return }
    Row(Modifier.fillMaxWidth().padding(top = if (first) 12.dp else 3.dp), if (mine) Arrangement.End else Arrangement.Start, Alignment.Bottom) {
        if (!mine) { if (last) Avatar(imageUrl(m.str("avatar_url")), m.author(), 34.dp) else Spacer(Modifier.width(34.dp)); Spacer(Modifier.width(8.dp)) }
        val shape = RoundedCornerShape(20.dp, 20.dp, if (mine && last) 6.dp else 20.dp, if (!mine && last) 6.dp else 20.dp)
        val back = remember(m) { Backdrop.of(m) }
        val light = mine || back != null // white text on azure or on a banner
        Box(Modifier.fillMaxWidth(.82f).wrapContentWidth(if (mine) Alignment.End else Alignment.Start).clip(shape).background(if (back != null) c.deep else if (mine) c.azure else c.tile)) {
            if (back != null) Banner(back)
            Column(Modifier.widthIn(min = if (back != null) 190.dp else 0.dp).padding(horizontal = 14.dp, vertical = if (back != null) 13.dp else 10.dp), Arrangement.spacedBy(3.dp)) {
                if (first && !mine) Name(m, if (light) Color.White else c.link)
                val quoted = m.str("reply_to_text")
                if (quoted.isNotEmpty()) Text("${m.str("reply_to_username")}: $quoted", Modifier.clip(RoundedCornerShape(10.dp)).background(if (light) Color.White.copy(.16f) else c.done).padding(horizontal = 10.dp, vertical = 6.dp), style = Type.note, color = if (light) Color.White else c.onDone, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(m.words(), color = if (light) Color.White else c.ink)
                if (last) Text(ago(time(m.opt("created_at"))), style = Type.small.copy(fontSize = 12.sp), color = if (light) Color.White.copy(.85f) else c.mute)
            }
        }
    }
}

/** Comments of one episode. */
@Stable
class Talk(val path: String, val episode: Int) {
    var list by mutableStateOf<List<JSONObject>?>(null); private set
    var more by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var busy by mutableStateOf(false); private set
    private var page = 0
    /** A fresh look was asked for while another request was on its way, for example right after posting. */
    private var again = false
    /** Runs outside the screen, so scrolling the list away cannot lose the answer. */
    fun load(fresh: Boolean) {
        if (busy) { again = again || fresh; return }
        busy = true; error = null
        Manify.core.scope.launch {
            try {
                val at = if (fresh) 1 else page + 1
                val rows = Manify.core.net.call("$path?episode=$episode&page=$at").rows()
                list = ((if (fresh) emptyList() else list.orEmpty()) + rows).distinctBy { it.optInt("id") }
                page = at; more = rows.size >= 30
            } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.told() } finally { busy = false }
            if (again) { again = false; load(true) }
        }
    }
    fun like(m: JSONObject) {
        val id = m.optInt("id"); val was = list
        list = list?.map { if (it.optInt("id") != id) it else JSONObject(it.toString()).apply { val on = !flag("liked_by_me"); put("liked_by_me", on); put("likes", (optInt("likes") + if (on) 1 else -1).coerceAtLeast(0)) } }
        Manify.core.act("$path/$id/like", JSONObject(), failed = { list = was }) { }
    }
}
@Composable
fun rememberTalk(path: String, episode: Int): Talk {
    val talk = remember(path, episode) { Talk(path, episode) }
    LaunchedEffect(talk) { talk.load(true) }
    return talk
}

fun LazyListScope.talkItems(t: Talk, title: String, hint: String) {
    item("talk-head") {
        val core = Manify.core; var spoiler by remember { mutableStateOf(false) }
        Column(Modifier.padding(bottom = Gap)) {
            Section(title)
            Composer(hint, extra = {
                Box(Modifier.heightIn(min = 54.dp).press { spoiler = !spoiler }.background(if (spoiler) c.done else c.tile).padding(horizontal = 14.dp).heightIn(min = 54.dp).semantics { toggleableState = if (spoiler) ToggleableState.On else ToggleableState.Off }, Alignment.Center) {
                    Text("Spoiler", style = Type.small, color = if (spoiler) c.onDone else c.mute)
                }
            }) { text, done ->
                core.act(t.path, json("episode_number" to t.episode, "content" to text, "is_spoiler" to spoiler), failed = { done(false) }) { done(true); spoiler = false; t.load(true) }
            }
        }
    }
    val list = t.list
    items(list.orEmpty(), { "talk-${it.optInt("id")}" }) { m -> Remark(m, t) }
    item("talk-tail") {
        val error = t.error
        when {
            error != null -> Trouble(error) { t.load(list == null) }
            list == null -> Waiting(Trays.links)
            list.isEmpty() -> Note("Belum ada komentar untuk episode ini.", Modifier.padding(vertical = 14.dp))
            t.more -> Quiet(if (t.busy) "Memuat" else "Komentar lainnya", Modifier.fillMaxWidth()) { t.load(false) }
        }
    }
}

@Composable
private fun Remark(m: JSONObject, t: Talk) {
    val core = Manify.core; val signed by core.session.signed.collectAsState()
    var open by remember { mutableStateOf(!m.flag("is_spoiler")) }
    val back = remember(m) { Backdrop.of(m) }
    val quiet = if (back != null) Color.White.copy(.85f) else c.mute; val loud = if (back != null) Color.White else c.coral
    Tile(Modifier.fillMaxWidth().padding(bottom = Gap), if (back != null) c.deep else c.tile, if (back != null) Color.White else c.ink) {
        if (back != null) Banner(back)
        Column(Modifier.heightIn(min = if (back != null) 124.dp else 0.dp).padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 14.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Avatar(imageUrl(m.str("avatar_url")), m.author(), 36.dp)
                Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
                    Name(m, if (back != null) Color.White else c.link)
                    Text(ago(time(m.opt("created_at"))), style = Type.small, color = quiet)
                }
                val on = m.flag("liked_by_me"); val likes = m.optInt("likes")
                Row(
                    Modifier.press(if (on) "Batal suka" else "Suka") { if (signed) t.like(m) else core.say("Masuk dulu untuk menyukai komentar.") }.heightIn(min = 48.dp).padding(horizontal = 12.dp).semantics { contentDescription = "$likes suka" },
                    Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
                ) {
                    if (likes > 0) Text("$likes", style = Type.small, color = if (on) loud else quiet)
                    Glyph(if (on) Icons.HeartFull else Icons.Heart, 20.dp, tint = if (on) loud else quiet)
                }
            }
            if (open) Text(m.words(), Modifier.padding(top = 6.dp, end = 8.dp))
            else Text("Ada spoiler. Ketuk untuk membaca.", Modifier.padding(top = 6.dp).press { open = true }.background(c.done).padding(horizontal = 14.dp, vertical = 12.dp), style = Type.strong, color = c.onDone)
        }
    }
}

@Composable
fun RanksScreen() {
    val core = Manify.core
    var type by rememberSaveable { mutableStateOf("level") }
    val route = "leaderboard?type=$type"; val page = load(route, 300_000)
    val list = page.body?.rows().orEmpty()
    Refreshable(page.busy && page.body != null, { core.refresh(route, 0) }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = Edge, end = Edge, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(Gap)) {
            item("top") { Top("Peringkat") }
            item("kind") { Choices(listOf("level" to "Level", "donor" to "Donatur"), type) { type = it } }
            if (type == "donor") item("why") { Note("Dihitung dari berapa kali membeli Manify Plus.", Modifier.padding(start = 4.dp, top = 4.dp)) }
            when {
                page.body == null && page.error != null -> item { Trouble(page.error) { core.refresh(route, 0) } }
                page.body == null -> item { Waiting(Trays.ranks) }
                list.isEmpty() -> item { Note("Belum ada peringkat.", Modifier.padding(vertical = 20.dp)) }
                else -> item("first") {
                    Bento(Trays.ranks.take(list.size)) { list.take(3).forEachIndexed { i, r -> if (i == 0) First(r) else Runner(r, i + 1) } }
                }
            }
            itemsIndexed(list.drop(3), { i, _ -> "$type-$i" }) { i, r ->
                Tile(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Text("${i + 4}", Modifier.widthIn(min = 26.dp), style = Type.head)
                        Avatar(imageUrl(r.str("avatar_url")), r.author(), 40.dp)
                        Text(r.author(), Modifier.weight(1f), style = Type.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(r.str("score_label"), style = Type.small, color = c.mute, maxLines = 1)
                    }
                }
            }
        }
    }
}
@Composable
private fun First(r: JSONObject) = BrandTile(Ribbon.Cobalt) {
    Column(Modifier.fillMaxSize().padding(14.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("1", Modifier.snug(76.sp), style = Type.figure.copy(fontSize = 76.sp)); Avatar(imageUrl(r.str("avatar_url")), r.author(), 54.dp) }
        Spacer(Modifier.weight(1f))
        Text(r.author(), style = Type.item.copy(fontSize = 24.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(r.str("score_label"), Modifier.padding(top = 6.dp), style = Type.small, color = Color.White.copy(.88f), maxLines = 1)
    }
}
@Composable
private fun Runner(r: JSONObject, rank: Int) = Tile {
    Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Text("$rank", style = Type.title, color = c.link)
        Avatar(imageUrl(r.str("avatar_url")), r.author(), 38.dp)
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(r.author(), style = Type.item, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(r.str("score_label"), style = Type.small, color = c.mute, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun PartyScreen() {
    val core = Manify.core; val nav = LocalNav.current; val context = LocalContext.current
    val signed by core.session.signed.collectAsState()
    val page = load("watch-parties", 10_000); val rooms = page.body?.rows().orEmpty().distinctBy { it.str("party_code") }
    var code by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun join(raw: String) {
        val id = raw.trim().uppercase().removePrefix("KP-")
        when {
            !Regex("[A-Z0-9]{6}").matches(id) -> core.say("Kode ruang terdiri dari 6 huruf atau angka.")
            !signed -> { core.say("Masuk dulu untuk bergabung."); core.session.login(context) }
            !busy -> {
                busy = true
                core.act("watch-parties/KP-$id/join", JSONObject(), failed = { busy = false }) { r ->
                    busy = false
                    val p = r.optJSONObject("party") ?: return@act
                    nav.open("watch", Watch.of(p).copy(party = "KP-$id").toJson().toString())
                }
            }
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
            item("how") { Note("Mau buka ruang sendiri? Putar satu episode, lalu ketuk Ajak nonton bareng. Fitur ini untuk anggota Manify Plus.", Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) }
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
