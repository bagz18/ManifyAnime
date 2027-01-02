package com.zax.manifyanime.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zax.manifyanime.MainActivity
import com.zax.manifyanime.Manify
import com.zax.manifyanime.data.Anime
import com.zax.manifyanime.data.Core
import com.zax.manifyanime.data.Watch
import com.zax.manifyanime.data.span
import com.zax.manifyanime.data.words
import com.zax.manifyanime.play.LocalTheater
import com.zax.manifyanime.play.PlayerScreen
import com.zax.manifyanime.play.Screening
import com.zax.manifyanime.play.Theater
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class Route(val name: String, val arg: String = "", val key: Int = 0, val hero: String = "") { val id get() = "$name:$key" }

class Nav(start: List<Route>) {
    val stack = mutableStateListOf<Route>().apply { addAll(start) }
    val top get() = stack.last()
    private var next = (start.maxOfOrNull { it.key } ?: 0) + 1
    /** The one poster allowed to travel between two screens. */
    var hero by mutableStateOf("")

    fun open(name: String, arg: String = "", hero: String = "") {
        if (top.name == name && top.arg == arg) return
        // There is one video at a time, so there is one page for it.
        if (name == "watch") { stack.removeAll { it.name == "watch" }; if (stack.isEmpty()) stack.add(Route("home")) }
        stack.add(Route(name, arg, next++, hero))
    }
    fun back(): Boolean {
        if (stack.size > 1) { stack.removeAt(stack.lastIndex); return true }
        if (top.name != "home") { tab("home"); return true }
        return false
    }
    fun tab(name: String) { hero = ""; stack.clear(); stack.add(Route(name)) }

    companion object {
        val Saver = listSaver<Nav, String>(
            save = { nav -> nav.stack.toList().takeLast(8).flatMap { listOf(it.name, it.arg, it.key.toString()) } },
            restore = { flat -> Nav(flat.chunked(3).map { (n, a, k) -> Route(n, a, k.toInt()) }) },
        )
    }
}
val LocalNav = staticCompositionLocalOf<Nav> { error("Nav missing") }
val LocalGate = staticCompositionLocalOf<Gate> { error("Gate missing") }

@OptIn(ExperimentalSharedTransitionApi::class)
private val LocalShared = staticCompositionLocalOf<SharedTransitionScope?> { null }
private val LocalStage = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/** Lets this element fly to the element with the same key on the next screen. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.hero(key: String): Modifier {
    val shared = LocalShared.current; val stage = LocalStage.current
    if (key.isEmpty() || shared == null || stage == null || LocalNav.current.hero != key) return this
    // Rounded only while it flies; at rest the tile around it does the rounding.
    return with(shared) { this@hero.sharedElement(rememberSharedContentState(key), stage).then(if (isTransitionActive) Modifier.clip(Round) else Modifier) }
}

/** Opens an anime page and sends the tapped poster along. */
@Composable
fun rememberOpen(from: String): (Anime) -> Unit {
    val nav = LocalNav.current; val scope = rememberCoroutineScope()
    return { anime ->
        val key = "$from-${anime.id}"
        Manify.core.seeds[anime.id] = anime
        nav.hero = key
        // The poster must be laid out as a traveller once before the screens change.
        scope.launch { withFrameNanos { }; withFrameNanos { }; nav.open("anime", anime.id.toString(), key) }
    }
}

/** Starts an episode. Guests are asked before a key is spent. */
class Gate(private val nav: Nav, private val core: Core, private val theater: Theater) {
    var asking by mutableStateOf<Watch?>(null); private set
    private var then: (Watch) -> Unit = {}
    fun play(item: Watch) = ask(item) { start(it) }
    fun start(item: Watch) { theater.show(item); nav.open("watch", item.toJson().toString()) }
    fun ask(item: Watch, go: (Watch) -> Unit) {
        val running = theater.now?.item
        if (running != null && running.episode == item.episode && running.party.isEmpty()) { go(running); return }
        val ready = core.resume(item)
        if (core.session.signed.value || core.shelf.has(item.episode) || core.store.history.value.any { it.episode == item.episode }) go(ready)
        else { then = go; asking = ready }
    }
    fun answer(yes: Boolean) { val item = asking; asking = null; if (yes && item != null) then(item) }
    fun login(context: Context) { asking = null; if (!core.session.login(context)) core.say("Tidak ada browser untuk membuka halaman masuk.") }
}

private val tabs = listOf(
    Triple("home", "Beranda", Icons.Box), Triple("search", "Jelajah", Icons.Search), Triple("schedule", "Jadwal", Icons.Calendar),
    Triple("library", "Koleksi", Icons.Shelf), Triple("profile", "Profil", Icons.Person),
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalSharedTransitionApi::class)
@Composable
fun App(activity: MainActivity) {
    val nav = rememberSaveable(saver = Nav.Saver) { Nav(listOf(Route("home"))) }
    val scope = rememberCoroutineScope()
    val theater = remember { Theater(activity.applicationContext, Manify.core, scope) }
    DisposableEffect(theater) { onDispose { theater.close() } }
    // A closed video takes its page with it, so going back does not start it again.
    LaunchedEffect(theater.now == null) { if (theater.now == null && nav.top.name != "watch") nav.stack.removeAll { it.name == "watch" } }
    val gate = remember(nav) { Gate(nav, Manify.core, theater) }
    val keeper = remember { Keeper(Manify.core) }; val cards = remember { Cards() }
    val screens = rememberSaveableStateHolder()
    val route = nav.top
    BackHandler(nav.stack.size > 1 || route.name != "home") { nav.back() }

    // A notification was tapped: its anime opens on top of whatever was there.
    val wanted by Manify.core.wanted.collectAsState()
    LaunchedEffect(wanted) { if (wanted > 0) { nav.open("anime", "$wanted"); Manify.core.wanted.value = 0 } }

    val seen = remember { mutableSetOf<String>() }
    LaunchedEffect(route) {
        // Forget scroll positions of screens that have left the stack.
        val live = nav.stack.map { it.id }.toSet()
        seen.filter { it !in live && !it.endsWith(":0") }.forEach { screens.removeState(it); seen.remove(it) }
        seen += live
        // Once the screen has settled, its own poster is the one that may travel back.
        delay(520); if (route.hero.isNotEmpty()) nav.hero = route.hero
    }
    CompositionLocalProvider(LocalNav provides nav, LocalGate provides gate, LocalTheater provides theater, LocalKeeper provides keeper, LocalCards provides cards, LocalAlone provides (activity.floating.value || activity.leaving.value)) {
        Box(Modifier.fillMaxSize().background(c.tray)) {
            // Sideways, the camera cut-out and navigation buttons sit beside the content.
            Column(if (route.name == "watch") Modifier.fillMaxSize() else Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                SharedTransitionLayout(Modifier.weight(1f).fillMaxWidth()) {
                    CompositionLocalProvider(LocalShared provides this) {
                        AnimatedContent(
                            route, Modifier.fillMaxSize(), contentKey = { it.id }, label = "screen",
                            transitionSpec = { fadeIn(tween(200, 40)) togetherWith fadeOut(tween(110)) },
                        ) { at ->
                            CompositionLocalProvider(LocalStage provides this) { screens.SaveableStateProvider(at.id) { Show(at, activity) } }
                        }
                    }
                }
                if (route.name != "watch" && !WindowInsets.isImeVisible) Bar(nav)
            }
            // Keeps the clock and battery readable while content scrolls beneath them.
            if (route.name != "watch") Box(Modifier.fillMaxWidth().windowInsetsTopHeight(topEdge).background(c.tray))
            Screening(theater, activity)
            Notices(Modifier.align(Alignment.BottomCenter))
        }
        gate.asking?.let { GuestAsk(it, gate) }
        KeepDialogs(keeper)
        Following()
        if (cards.shown > 0) PersonCard(cards.shown, cards::close)
    }
}

@Composable
private fun Show(at: Route, activity: MainActivity) {
    when (at.name) {
        "home" -> HomeScreen()
        "search" -> SearchScreen(at.arg)
        "schedule" -> ScheduleScreen()
        "library" -> LibraryScreen(at.arg)
        "profile" -> ProfileScreen()
        "settings" -> SettingsScreen()
        "blocked" -> BlockedScreen()
        "reports" -> ReportsScreen()
        "edit" -> EditScreen()
        "anime" -> DetailScreen(at.arg.toIntOrNull() ?: 0, at.hero)
        "chat" -> ChatScreen()
        "ranks" -> RanksScreen()
        "party" -> PartyScreen()
        "friends" -> FriendsScreen()
        "inbox" -> InboxScreen()
        "direct" -> DirectScreen(at.arg)
        "watch" -> PlayerScreen(at.arg, activity)
    }
}

@Composable
private fun Bar(nav: Nav) {
    val here = nav.stack.first().name
    Row(
        Modifier.fillMaxWidth().background(c.tray).navigationBarsPadding().padding(start = Edge, end = Edge, top = 8.dp, bottom = 8.dp).height(56.dp),
        Arrangement.spacedBy(6.dp),
    ) {
        tabs.forEach { (id, label, icon) ->
            val on = here == id
            val fill by animateColorAsState(if (on) c.azure else c.tile, tween(180), label = "tab")
            val ink by animateColorAsState(if (on) Color.White else c.mute, tween(180), label = "tab ink")
            val share by animateFloatAsState(if (on) 2.15f else 1f, tween(220), label = "tab width")
            Row(
                Modifier.weight(share).fillMaxHeight().press(label) { if (!on || nav.stack.size > 1) nav.tab(id) }.background(fill).padding(horizontal = 6.dp)
                    .semantics(mergeDescendants = true) { role = Role.Tab; selected = on }, Arrangement.Center, Alignment.CenterVertically,
            ) {
                Icon(icon, if (on) null else label, Modifier.size(23.dp), ink)
                AnimatedVisibility(on, enter = fadeIn(tween(160, 80)), exit = fadeOut(tween(40))) {
                    OneLine(label, Modifier.padding(start = 8.dp), Type.strong, ink)
                }
            }
        }
    }
}

@Composable
private fun Notices(modifier: Modifier) {
    var text by remember { mutableStateOf("") }
    var turn by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { Manify.core.notices.collect { text = it; turn++ } }
    LaunchedEffect(turn) { if (turn > 0) { delay(3400); turn = 0 } }
    AnimatedVisibility(turn > 0, modifier, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }) {
        Text(
            text, Modifier.navigationBarsPadding().imePadding().padding(start = Edge, end = Edge, bottom = 84.dp).clip(Round)
                .background(if (c.night) c.ink else c.deep).padding(horizontal = 20.dp, vertical = 15.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = Type.strong, color = if (c.night) c.deep else Color.White,
        )
    }
}

@Composable
private fun GuestAsk(item: Watch, gate: Gate) {
    val context = LocalContext.current
    val page = load("guest/keys", 0); val keys = page.body?.optJSONObject("data")
    val left = keys?.optInt("remaining_keys", -1) ?: -1; val wait = keys?.optInt("cooldown_seconds") ?: 0
    // Already opened with an earlier key: nothing to ask.
    val opened = keys?.words("unlocked_episodes")?.contains("${item.anime}:${item.episode}") == true
    LaunchedEffect(opened) { if (opened) gate.answer(true) }
    // A quick answer avoids a flash of the question; a slow one must not make the tap feel dead.
    var early by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(350); early = false }
    if (opened || early && keys == null && page.error == null) return
    Ask(
        "Tonton episode ${item.number}?", when {
            left == 0 -> "Kunci tamu habis" + (if (wait > 0) ", terisi lagi dalam ${span(wait)}. " else ". ") + "Dengan akun, semua episode terbuka tanpa kunci."
            left > 0 -> "Kamu punya $left kunci tamu, dan episode baru memakai satu. Episode yang sudah dibuka bisa diputar lagi tanpa kunci."
            else -> "Episode baru memakai satu kunci tamu. Episode yang sudah dibuka bisa diputar lagi tanpa kunci."
        }, { gate.answer(false) },
    ) {
        Action("Pakai 1 kunci", Modifier.fillMaxWidth(), Icons.Key, enabled = left != 0) { gate.answer(true) }
        Quiet("Masuk, tonton tanpa kunci", Modifier.fillMaxWidth(), Icons.Person, if (c.night) c.done else c.tile) { gate.login(context) }
        Text("Batal", Modifier.fillMaxWidth().press { gate.answer(false) }.padding(14.dp), style = Type.strong, color = c.mute, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** Header for screens opened from another screen. */
@Composable
fun Top(title: String, modifier: Modifier = Modifier, action: @Composable RowScope.() -> Unit = {}) {
    val nav = LocalNav.current
    Row(modifier.fillMaxWidth().windowInsetsPadding(topEdge).padding(top = 10.dp, bottom = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        IconAction(Icons.Back, "Kembali", color = c.tile) { nav.back() }
        Text(title, Modifier.weight(1f).semantics { heading() }, style = Type.head, maxLines = 1, overflow = TextOverflow.Ellipsis)
        action()
    }
}
