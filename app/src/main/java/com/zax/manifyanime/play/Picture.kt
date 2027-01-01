package com.zax.manifyanime.play

import android.graphics.Color
import android.graphics.Rect
import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.zax.manifyanime.MainActivity
import com.zax.manifyanime.R
import kotlin.math.roundToInt

/** Tells the activity where the picture is, for when it turns into a floating window. */
@Composable
fun Modifier.reports(p: Playback, activity: MainActivity): Modifier {
    var space by remember { mutableStateOf(Rect()) }
    LaunchedEffect(space, p.shape) { activity.picture(space, p.shape) }
    return onGloballyPositioned { val r = it.boundsInWindow(); space = Rect(r.left.roundToInt(), r.top.roundToInt(), r.right.roundToInt(), r.bottom.roundToInt()) }
}

/**
 * What is playing. While the quality changes two pictures of the same moment lie on top of each other and the new one comes through.
 * The first uses the phone's cheapest way to show video. Those that follow, and all of them when [soft], can fade and be clipped.
 */
@OptIn(UnstableApi::class)
@Composable
fun Picture(p: Playback, modifier: Modifier = Modifier, zoom: Boolean = false, soft: Boolean = false) {
    Box(modifier) {
        p.layers.forEachIndexed { i, layer ->
            key(layer.player) {
                val plain = remember { i == 0 && !soft }
                AndroidView(
                    factory = { context ->
                        val view = if (plain) PlayerView(context).apply { useController = false; setShutterBackgroundColor(Color.BLACK); setEnableComposeSurfaceSyncWorkaround(true) }
                        else LayoutInflater.from(context).inflate(R.layout.soft_player, null) as PlayerView
                        view.apply { player = layer.player }
                    },
                    modifier = Modifier.fillMaxSize(), onRelease = { it.player = null },
                    update = { it.alpha = layer.alpha; it.resizeMode = if (zoom) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT },
                )
            }
        }
    }
}
