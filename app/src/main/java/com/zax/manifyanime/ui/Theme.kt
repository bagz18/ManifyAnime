package com.zax.manifyanime.ui

import android.util.DisplayMetrics
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.zax.manifyanime.R

/** Brand colours are sampled from the logo: cobalt shadow, azure ribbon, sky highlight, icy edge. */
@Immutable
data class Palette(
    val night: Boolean,
    val tray: Color, val tile: Color, val ink: Color, val mute: Color, val link: Color,
    val done: Color, val onDone: Color, val coral: Color,
    val cobalt: Color = Color(0xFF0537C1),
    val azure: Color = Color(0xFF0F62F0),
    val sky: Color = Color(0xFF41BBFB),
    val deep: Color = Color(0xFF06122B),
)

internal val Day = Palette(
    night = false, tray = Color.White, tile = Color(0xFFEDF3FF), ink = Color(0xFF0A1430), mute = Color(0xFF51607F), link = Color(0xFF0B55D9),
    done = Color(0xFFCDE0FF), onDone = Color(0xFF0537C1), coral = Color(0xFFD12B3C),
)
internal val Night = Palette(
    night = true, tray = Color(0xFF070B14), tile = Color(0xFF151D2E), ink = Color(0xFFEEF3FF), mute = Color(0xFF9DABC8), link = Color(0xFF84BEFF),
    done = Color(0xFF17315F), onDone = Color(0xFFB4D3FF), coral = Color(0xFFFF8088),
)
val LocalPalette = staticCompositionLocalOf { Day }
val c: Palette
    @Composable get() = LocalPalette.current

@OptIn(ExperimentalTextApi::class)
private fun face(file: Int, weight: Int) = Font(file, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
private val Sofia = FontFamily(face(R.font.sofia, 450), face(R.font.sofia, 650))
private val Tall = FontFamily(face(R.font.sofia_condensed, 750), face(R.font.sofia_condensed, 850))
private val snug = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/** Reading text is Sofia Sans. Names and numbers use its extra condensed cut, so long titles fit small compartments. */
object Type {
    val body = TextStyle(fontFamily = Sofia, fontWeight = FontWeight(450), fontSize = 16.sp, lineHeight = 1.42.em)
    val note = body.copy(fontSize = 14.sp, lineHeight = 1.34.em)
    val strong = body.copy(fontWeight = FontWeight(650), lineHeight = 1.22.em)
    val small = strong.copy(fontSize = 13.sp)
    private fun tall(size: Int, line: Double, weight: Int) =
        TextStyle(fontFamily = Tall, fontWeight = FontWeight(weight), fontSize = size.sp, lineHeight = line.em, lineHeightStyle = snug)
    val item = tall(20, 1.02, 750)
    val head = tall(27, .98, 850)
    val title = tall(38, .93, 850)
    val figure = tall(64, .86, 850)
}

/** How much smaller or larger than drawn everything appears. */
val LocalFit = staticCompositionLocalOf { 1f }

/**
 * Screens are drawn for a phone 430 dp across. A narrower one shows the same picture a little smaller, instead of fewer and larger pieces.
 * Measured from the panel itself and the density its maker chose, so whoever enlarges the display in the phone's settings still gets what they asked for.
 */
fun fit(side: Int, density: Int): Float = if (side <= 0 || density <= 0) .93f else (side * 160f / density / 430f).coerceIn(.84f, 1f)
/** The person's own wish on top of that. */
fun wish(size: String): Float = when (size) { "small" -> .9f; "large" -> 1.13f; else -> 1f }

/** Dialogs and sheets open in a window of their own, which starts again from the phone's density. */
@Composable
fun Fitted(content: @Composable () -> Unit) {
    val d = LocalDensity.current; val fit = LocalFit.current
    CompositionLocalProvider(LocalDensity provides remember(d, fit) { Density(d.density * fit, d.fontScale) }, content = content)
}

@Composable
fun ManifyTheme(mode: String, size: String = "", content: @Composable () -> Unit) {
    val view = LocalView.current; val config = LocalConfiguration.current
    val own = remember(config) { view.display?.mode.let { fit(minOf(it?.physicalWidth ?: 0, it?.physicalHeight ?: 0), DisplayMetrics.DENSITY_DEVICE_STABLE) } }
    val night = when (mode) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val p = if (night) Night else Day
    val scheme = (if (night) darkColorScheme() else lightColorScheme()).copy(
        primary = if (night) p.sky else p.azure, onPrimary = if (night) p.deep else Color.White,
        background = p.tray, onBackground = p.ink, surface = p.tray, onSurface = p.ink, onSurfaceVariant = p.mute,
        surfaceContainerLow = if (night) p.tile else p.tray, surfaceContainer = p.tile, surfaceContainerHigh = p.tile, surfaceContainerHighest = p.tile,
    )
    MaterialTheme(scheme) {
        CompositionLocalProvider(LocalPalette provides p, LocalContentColor provides p.ink, LocalTextStyle provides Type.body, LocalFit provides own * wish(size)) { Fitted(content) }
    }
}

/** The logo's folded ribbon, crossing a compartment from corner to corner. Reserved for the app's own tiles. */
enum class Ribbon(val lit: Color, val face: Color, val shade: Color, val ink: Color) {
    Sky(Color(0xFFBDEBFF), Color(0xFF41BBFB), Color(0xFF1C9BF2), Color(0xFF06122B)),
    Azure(Color(0xFF2E7BFA), Color(0xFF0F62F0), Color(0xFF0644CC), Color.White),
    Cobalt(Color(0xFF1A57E6), Color(0xFF0537C1), Color(0xFF03268F), Color.White),
}

fun Modifier.ribbon(r: Ribbon) = drawWithCache {
    val w = size.width; val h = size.height
    val lit = Path().apply {
        moveTo(0f, 0f); lineTo(w * .80f, 0f)
        cubicTo(w * .54f, h * .05f, w * .37f, h * .21f, w * .25f, h * .42f)
        cubicTo(w * .16f, h * .58f, w * .08f, h * .69f, 0f, h * .75f); close()
    }
    val shade = Path().apply {
        moveTo(w, h); lineTo(w * .14f, h)
        cubicTo(w * .42f, h * .95f, w * .59f, h * .80f, w * .71f, h * .61f)
        cubicTo(w * .80f, h * .46f, w * .90f, h * .37f, w, h * .33f); close()
    }
    val litFill = Brush.linearGradient(listOf(r.lit, r.face), Offset(0f, h * .15f), Offset(w * .72f, h * .30f))
    val shadeFill = Brush.linearGradient(listOf(r.face, r.shade), Offset(w * .30f, h * .72f), Offset(w, h * .92f))
    onDrawBehind { drawRect(r.face); drawPath(shade, shadeFill); drawPath(lit, litFill) }
}
