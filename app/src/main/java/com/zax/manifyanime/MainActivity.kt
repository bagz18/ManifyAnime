package com.zax.manifyanime

import android.annotation.SuppressLint
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import com.zax.manifyanime.ui.App
import com.zax.manifyanime.ui.ManifyTheme
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

class MainActivity : ComponentActivity() {
    /** True while the app is shrunk to a floating video. */
    val floating = mutableStateOf(false)
    /** True from the moment someone leaves with a video running until they are back. Panels and dialogs step aside at once, so only the picture comes along. */
    val leaving = mutableStateOf(false)
    /** Set by the player while a video is running, so leaving the app shrinks it instead of stopping it. */
    var canFloat = false
        set(value) {
            if (field == value) return
            field = value
            describe()
        }
    /** Where the picture is on screen, so the floating window grows out of it. */
    var frame: Rect? = null
        set(value) {
            if (field == value || floating.value) return
            field = value; describe()
        }
    private fun describe() { if (Build.VERSION.SDK_INT >= 31) runCatching { setPictureInPictureParams(shape().setAutoEnterEnabled(canFloat).build()) } }
    private fun shape() = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).setSourceRectHint(frame)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val core = Manify.core
        setContent {
            val theme by core.store.theme.collectAsState(); val size by core.store.size.collectAsState()
            val night = theme == "dark" || theme == "system" && isSystemInDarkTheme()
            LaunchedEffect(night) {
                val bars = if (night) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(bars, bars)
            }
            ManifyTheme(theme, size) { App(this) }
        }
        if (savedInstanceState == null) core.callback(intent.data)
        importWebVersion()
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        Manify.core.callback(intent.data)
    }
    override fun onStart() { super.onStart(); Manify.core.awake() }

    fun float() { if (canFloat) { leaving.value = true; if (runCatching { enterPictureInPictureMode(shape().build()) }.getOrDefault(false) != true) leaving.value = false } }
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (canFloat) leaving.value = true
        // Newer phones shrink the app by themselves. Full screen is helped along, because the home screen has to turn first.
        if (Build.VERSION.SDK_INT < 31 || resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) float()
    }
    override fun onResume() { super.onResume(); leaving.value = false }
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        floating.value = isInPictureInPictureMode
    }

    /** Version 0.1 was a web page. Reads its saved list once, with the network blocked, then never again. */
    @SuppressLint("SetJavaScriptEnabled")
    private fun importWebVersion() {
        val store = Manify.core.store
        if (store.migrated) return
        val info = packageManager.getPackageInfo(packageName, 0)
        if (info.firstInstallTime == info.lastUpdateTime) { store.migrated = true; return }
        runCatching {
            val old = WebView(this)
            old.settings.apply { javaScriptEnabled = true; domStorageEnabled = true; blockNetworkLoads = true; allowContentAccess = false; allowFileAccess = false }
            old.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    view.evaluateJavascript("JSON.stringify([localStorage.bookmarks,localStorage.watched,localStorage.night])") { raw ->
                        runCatching {
                            val a = JSONArray(JSONTokener(raw).nextValue().toString())
                            fun part(i: Int) = if (a.isNull(i)) null else JSONObject(a.getString(i))
                            store.import(part(0), part(1), if (a.isNull(2)) null else a.getString(2) == "true")
                        }
                        old.destroy()
                    }
                }
            }
            old.loadDataWithBaseURL("https://appassets.androidplatform.net/index.html", "<html></html>", "text/html", "UTF-8", null)
        }
    }
}
