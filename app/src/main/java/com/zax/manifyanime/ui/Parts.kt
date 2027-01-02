package com.zax.manifyanime.ui

import android.os.Build
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import com.zax.manifyanime.Manify
import com.zax.manifyanime.data.Backdrop
import com.zax.manifyanime.data.Load
import com.zax.manifyanime.data.OFFLINE
import com.zax.manifyanime.data.avatarUrl
import org.json.JSONObject

@Composable
fun Section(title: String, modifier: Modifier = Modifier, link: String = "", action: () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = 28.dp, bottom = 6.dp).heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, style = Type.head)
        if (link.isNotEmpty()) Text(link, Modifier.offset(x = 12.dp).press(action = action).padding(horizontal = 12.dp, vertical = 14.dp), style = Type.strong, color = c.link)
    }
}

@Composable
fun Glyph(icon: ImageVector, size: Dp = 24.dp, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) = Icon(icon, null, modifier.size(size), tint)

@Composable
fun Action(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, color: Color = c.azure, ink: Color = Color.White, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        modifier.graphicsLayer { alpha = if (enabled) 1f else .5f }.press(enabled = enabled, action = onClick).background(color).heightIn(min = 54.dp).padding(horizontal = 20.dp, vertical = 10.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp), ink); Spacer(Modifier.width(10.dp)) }
        Text(text, style = Type.strong, color = ink, textAlign = TextAlign.Center)
    }
}
@Composable
fun Quiet(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, color: Color = c.tile, onClick: () -> Unit) = Action(text, modifier, icon, color, c.ink, onClick = onClick)

@Composable
fun IconAction(icon: ImageVector, label: String, modifier: Modifier = Modifier, color: Color = Color.Transparent, ink: Color = LocalContentColor.current, size: Dp = 48.dp, glyph: Dp = 24.dp, enabled: Boolean = true, onClick: () -> Unit) {
    Box(modifier.size(size).press(enabled = enabled, action = onClick).background(color).semantics { contentDescription = label }, Alignment.Center) {
        Icon(icon, null, Modifier.size(glyph), if (enabled) ink else ink.copy(alpha = .35f))
    }
}

/** Mutually exclusive choices sharing one compartment. */
@Composable
fun Choices(options: List<Pair<String, String>>, chosen: String, modifier: Modifier = Modifier, ground: Color = c.tile, pick: (String) -> Unit) {
    Row(modifier.fillMaxWidth().clip(Round).background(ground).padding(4.dp), Arrangement.spacedBy(4.dp)) {
        options.forEach { (id, text) ->
            val on = id == chosen
            val fill by animateColorAsState(if (on) c.azure else c.azure.copy(alpha = 0f), tween(160), label = "choice")
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).press { pick(id) }.background(fill).heightIn(min = 46.dp).padding(horizontal = 4.dp)
                    .semantics { role = Role.Tab; selected = on }, Alignment.Center,
            ) { Text(text, style = Type.strong, color = if (on) Color.White else c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
fun Field(
    value: String, change: (String) -> Unit, hint: String, modifier: Modifier = Modifier, icon: ImageVector? = null, lines: Int = 1, ground: Color = c.tile,
    ime: ImeAction = ImeAction.Done, keyboard: KeyboardType = KeyboardType.Text, caps: KeyboardCapitalization = KeyboardCapitalization.None, submit: () -> Unit = {},
) {
    BasicTextField(
        value, change, modifier.semantics { contentDescription = hint }, textStyle = Type.body.copy(color = c.ink), singleLine = lines == 1, maxLines = lines,
        cursorBrush = SolidColor(c.link), keyboardOptions = KeyboardOptions(capitalization = caps, keyboardType = keyboard, imeAction = ime),
        keyboardActions = KeyboardActions(onAny = { submit() }),
        decorationBox = { inner -> Around(value.isEmpty(), hint, icon, ground, { change("") }, inner) },
    )
}
/** The same field for whoever has to know where the cursor stands. */
@Composable
fun Field(value: TextFieldValue, change: (TextFieldValue) -> Unit, hint: String, modifier: Modifier = Modifier, lines: Int = 1, ground: Color = c.tile, caps: KeyboardCapitalization = KeyboardCapitalization.None) = BasicTextField(
    value, change, modifier.semantics { contentDescription = hint }, textStyle = Type.body.copy(color = c.ink), singleLine = lines == 1, maxLines = lines,
    cursorBrush = SolidColor(c.link), keyboardOptions = KeyboardOptions(capitalization = caps, imeAction = ImeAction.Default), decorationBox = { inner -> Around(value.text.isEmpty(), hint, null, ground, {}, inner) },
)
@Composable
private fun Around(empty: Boolean, hint: String, icon: ImageVector?, ground: Color, clear: () -> Unit, inner: @Composable () -> Unit) =
    Row(Modifier.fillMaxWidth().clip(Round).background(ground).heightIn(min = 54.dp).padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, Modifier.size(22.dp), c.mute); Spacer(Modifier.width(11.dp)) }
        Box(Modifier.weight(1f).padding(end = 8.dp)) { if (empty) Text(hint, color = c.mute, maxLines = 1, overflow = TextOverflow.Ellipsis); inner() }
        if (icon != null && !empty) IconAction(Icons.Close, "Hapus tulisan", size = 42.dp, glyph = 17.dp, onClick = clear)
    }

/** Pictures move only for Plus members, and never for someone who switched that off here or on the phone. */
@Composable
fun mayMove(plus: Boolean): Boolean {
    val context = LocalContext.current
    val wanted by Manify.core.store.motion.collectAsState()
    val calm = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    return plus && wanted && !calm
}
@Composable
fun loaderFor(moving: Boolean): ImageLoader {
    val context = LocalContext.current
    return if (moving) (context.applicationContext as Manify).moving else SingletonImageLoader.get(context)
}

@Composable
fun Avatar(url: String, name: String, size: Dp, modifier: Modifier = Modifier, plus: Boolean = false) {
    val moving = mayMove(plus)
    // Android 8 cannot play moving WebP, so it asks for the larger GIF.
    val address = remember(url, moving, size) { avatarUrl(url, if (!moving) "k" else if (Build.VERSION.SDK_INT >= 28) "rwa" else "rg", if (size > 60.dp) 256 else 160) }
    Box(modifier.size(size).clip(CircleShape).background(c.done), Alignment.Center) {
        Text(name.trim().take(1).uppercase(), style = if (size > 60.dp) Type.title else Type.item, color = c.onDone)
        if (address.isNotEmpty()) AsyncImage(address, null, imageLoader = loaderFor(moving), modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop)
    }
}

/** Empty compartments in the shape of what is coming. */
@Composable
fun Waiting(cells: List<Cell>, modifier: Modifier = Modifier) {
    val beat = rememberInfiniteTransition(label = "wait").animateFloat(.5f, 1f, infiniteRepeatable(tween(760), RepeatMode.Reverse), label = "beat")
    Bento(cells, modifier.graphicsLayer { alpha = beat.value }.semantics { contentDescription = "Memuat" }) { cells.forEach { _ -> Box(Modifier.clip(Round).background(c.tile)) } }
}

@Composable
fun Note(text: String, modifier: Modifier = Modifier, align: TextAlign? = null) = Text(text, modifier, style = Type.note, color = c.mute, textAlign = align)

@Composable
fun Trouble(text: String, modifier: Modifier = Modifier, retry: () -> Unit) {
    Tile(modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, Modifier.weight(1f), style = Type.note)
            Text("Coba lagi", Modifier.press(action = retry).padding(14.dp), style = Type.strong, color = c.link)
        }
    }
}

/** Shown when a page has nothing to show at all. Says what happens next and where to go meanwhile. */
@Composable
fun Unreachable(error: String, retry: () -> Unit) {
    val nav = LocalNav.current; val store = Manify.core.store
    val saved by store.saved.collectAsState(); val history by store.history.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(Gap)) {
        BrandTile(Ribbon.Cobalt, Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                Glyph(Icons.Offline, 34.dp)
                Text(if (error == OFFLINE) "Belum tersambung" else "Belum bisa dibuka", Modifier.padding(top = 34.dp), style = Type.title)
                Text(if (error == OFFLINE) "Periksa internetmu. Halaman ini terisi sendiri begitu tersambung lagi." else error, Modifier.padding(top = 10.dp, bottom = 18.dp))
                Action("Coba sekarang", Modifier.fillMaxWidth(), Icons.Replay, Color.White, c.deep, onClick = retry)
            }
        }
        Bento(Trays.links) {
            Tile(onClick = { nav.tab("library") }) { Corner(Icons.Shelf, "${saved.size} anime disimpan") }
            Tile(onClick = { nav.tab("library") }) { Corner(Icons.Replay, "${history.size} episode di riwayat") }
        }
    }
}

@Composable
fun Blank(title: String, text: String, action: String = "", icon: ImageVector? = null, go: () -> Unit = {}) {
    Tile(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Text(title, style = Type.title)
            Text(text, Modifier.padding(top = 10.dp), color = c.mute)
            if (action.isNotEmpty()) Action(action, Modifier.padding(top = 18.dp), icon, onClick = go)
        }
    }
}

@Composable
fun Tag(text: String, modifier: Modifier = Modifier, color: Color = c.sky, ink: Color = c.deep) =
    Text(text, modifier.clip(RoundedCornerShape(7.dp)).background(color).padding(horizontal = 7.dp, vertical = 2.dp), color = ink, style = Type.small.copy(fontSize = 12.sp), maxLines = 1)

/** A Plus member's banner. The shade keeps white text readable whatever the picture does. */
@Composable
fun BoxScope.Banner(b: Backdrop) {
    AsyncImage(
        b.url, null, imageLoader = loaderFor(mayMove(true)),
        modifier = Modifier.matchParentSize(), alignment = BiasAlignment(b.x, b.y), contentScale = ContentScale.Crop,
    )
    Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(c.deep.copy(alpha = .76f), c.deep.copy(alpha = .60f)))))
}

/** Ground for buttons inside a dialog, which itself lies on a tile at night. */
val inset: Color
    @Composable get() = if (c.night) c.done else c.tile

/** True while the app is only a floating video. Dialogs and sheets are windows of their own and would cover it. */
val LocalAlone = staticCompositionLocalOf { false }

@Composable
fun Ask(title: String, text: String, close: () -> Unit, actions: @Composable ColumnScope.() -> Unit) {
    if (!LocalAlone.current) Dialog(close) {
        Fitted {
            Column(
                Modifier.fillMaxWidth().widthIn(max = 420.dp).clip(RoundedCornerShape(28.dp)).background(if (c.night) c.tile else c.tray).verticalScroll(rememberScrollState()).padding(20.dp),
                Arrangement.spacedBy(8.dp),
            ) {
                Text(title, Modifier.semantics { heading() }, style = Type.head.copy(fontSize = Type.head.fontSize * 1.1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (text.isNotEmpty()) Text(text, Modifier.padding(top = 4.dp, bottom = 12.dp), color = c.mute, maxLines = 6, overflow = TextOverflow.Ellipsis)
                actions()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Refreshable(busy: Boolean, refresh: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(busy) { if (!busy) pulled = false }
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = pulled && busy, onRefresh = { pulled = true; refresh() }, modifier = Modifier.fillMaxSize(), state = state, content = content,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = state, isRefreshing = pulled && busy, modifier = Modifier.align(Alignment.TopCenter).windowInsetsPadding(topEdge), containerColor = c.tile, color = c.link,
            )
        },
    )
}

/** Subscribes to a shared response and refreshes it when the screen opens or the app comes back. */
@Composable
fun load(route: String, maxAge: Long = 90_000, keep: Boolean = false): Load {
    val core = Manify.core
    val signed by core.session.signed.collectAsState()
    val wakes by core.wakes.collectAsState()
    val flow = remember(route) { core.page(route) }
    LaunchedEffect(route, signed, wakes) { core.refresh(route, maxAge, keep) }
    return flow.collectAsState().value
}
@Composable
fun <T> Load.read(parse: (JSONObject) -> T): T? = remember(body) { body?.let(parse) }
