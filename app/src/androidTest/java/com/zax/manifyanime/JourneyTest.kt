package com.zax.manifyanime

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.zax.manifyanime.data.Core
import com.zax.manifyanime.data.Watch
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Walks through the app the way a person would, on a real Android build, and photographs every stop. */
@RunWith(AndroidJUnit4::class)
class JourneyTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val tools = InstrumentationRegistry.getInstrumentation()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val part = InstrumentationRegistry.getArguments().getString("part", "")
    private lateinit var fake: FakeTransport
    private lateinit var activity: ActivityScenario<MainActivity>
    private val frieren = "Sousou no Frieren"

    @Before fun reset() {
        listOf("manify-native", "manify-session").forEach { context.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() }
        shell("settings put system screen_off_timeout 1800000")
    }
    @After fun close() { if (::activity.isInitialized) activity.close() }

    private fun shell(command: String) = android.os.ParcelFileDescriptor.AutoCloseInputStream(tools.uiAutomation.executeShellCommand(command)).use { it.readBytes().decodeToString() }

    private fun start(signed: Boolean, theme: String, library: Boolean = true) {
        fake = FakeTransport(tools.context)
        tools.runOnMainSync {
            Manify.core = Core(context, fake).apply {
                if (signed) session.remember("test")
                store.setTheme(theme); store.migrated = true
            }
        }
        rule.waitForIdle(); SystemClock.sleep(300)
        if (library) tools.runOnMainSync {
            val s = Manify.core.store; val now = System.currentTimeMillis()
            val poster = "https://api-anime.zax.biz.id/keiplay/v1/storage/posters/"
            s.open(Manify.core.session.account)
            s.record(Watch(249, "Bleach: Sennen Kessen-hen", poster + "bleach-sennen-kessen-hen-kEcy2xd.webp", "", 2_490_003, 3, 640, 1430, now - 90_000))
            s.record(Watch(824, "One Piece", poster + "one-piece-OreGjicNb0Fh.webp", "", 8_241_183, 1183, 410, 1420, now - 60_000))
            s.record(Watch(1971, frieren, poster + "sousou-no-frieren-zQFI1c5G.webp", "", 19_710_012, 12, 131, 596, now - 1000))
            s.mark((1..11).map { 19_710_000 + it }, true); s.mark((1101..1182).map { 8_240_000 + it }, true)
            s.toggleSaved(com.zax.manifyanime.data.Anime(1054, "Jujutsu Kaisen", poster + "jujutsu-kaisen-IGN77ur7.webp"))
            s.toggleSaved(com.zax.manifyanime.data.Anime(1199, "Kimi no Na wa.", poster + "kimi-no-na-wa.webp"))
            s.toggleSaved(com.zax.manifyanime.data.Anime(1, "Judul tanpa poster", "https://example.com/tidak-ada.jpg"))
            s.toggleSaved(com.zax.manifyanime.data.Anime(1971, frieren, poster + "sousou-no-frieren-zQFI1c5G.webp"))
        }
        activity = ActivityScenario.launch(Intent(context, MainActivity::class.java))
        until { rule.onAllNodesWithText("Baru rilis").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun until(seconds: Long = 15, condition: () -> Boolean) = rule.waitUntil(seconds * 1000) { condition() }
    private fun shows(text: String, part: Boolean = true) = rule.onAllNodesWithText(text, substring = part).fetchSemanticsNodes().isNotEmpty()
    private fun see(text: String) = until { shows(text) }
    private fun tap(text: String, part: Boolean = false, at: Int = 0) { until { rule.onAllNodesWithText(text, substring = part).fetchSemanticsNodes().size > at }; rule.onAllNodesWithText(text, substring = part)[at].performClick(); rule.waitForIdle() }
    private fun press(label: String) { until { rule.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty() }; rule.onAllNodesWithContentDescription(label)[0].performClick(); rule.waitForIdle() }
    private fun back() { shell("input keyevent 4"); SystemClock.sleep(700); rule.waitForIdle() }
    private fun tab(name: String) {
        val it = (hasText(name) or hasContentDescription(name)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)
        until { rule.onAllNodes(it).fetchSemanticsNodes().isNotEmpty() }; rule.onAllNodes(it).onFirst().performClick(); rule.waitForIdle(); SystemClock.sleep(400)
    }
    /** Moves the page by a share of the screen height. */
    private fun scroll(share: Double, times: Int = 1) {
        val m = context.resources.displayMetrics; val x = m.widthPixels / 2; val from = (m.heightPixels * .72).toInt()
        repeat(times) { shell("input swipe $x $from $x ${(from - m.heightPixels * share).toInt()} 420"); SystemClock.sleep(650) }
    }
    private fun shot(name: String, settle: Long = 1100) {
        rule.waitForIdle(); SystemClock.sleep(settle)
        val picture = tools.uiAutomation.takeScreenshot() ?: return
        File(context.getExternalFilesDir(null), "shots").apply { mkdirs() }.let { File(it, "$name.jpg") }.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 84, it) }
    }
    /** True when the strip beside a line of text changes between photographs taken moments apart. */
    private fun moves(text: String): Boolean {
        val box = rule.onNodeWithText(text, substring = true).fetchSemanticsNode().boundsInWindow
        fun look(): IntArray {
            val p = tools.uiAutomation.takeScreenshot().copy(Bitmap.Config.ARGB_8888, false)
            val w = p.width * 3 / 10; val h = 44; val y = (box.bottom.toInt() + 6).coerceIn(0, p.height - h)
            return IntArray(w * h).also { p.getPixels(it, 0, w, p.width * 3 / 10, y, w, h) }
        }
        val first = look()
        return (1..5).any { SystemClock.sleep(260); val next = look(); first.indices.count { first[it] != next[it] } > first.size / 12 }
    }
    private fun time(): Float = rule.onNodeWithContentDescription("Posisi video").fetchSemanticsNode().config.getOrNull(SemanticsProperties.ProgressBarRangeInfo)?.current ?: -1f
    private fun controls() { if (rule.onAllNodesWithContentDescription("Posisi video").fetchSemanticsNodes().isEmpty()) { rule.onNodeWithContentDescription("Video").performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() } }
    private fun playing() = until(40) { controls(); rule.onAllNodesWithContentDescription("Jeda").fetchSemanticsNodes().isNotEmpty() }

    @Test fun member() {
        assumeTrue(part == "member" || part.isEmpty())
        start(signed = true, theme = "light")
        see("Lanjut episode 12"); shot("01-home", 4000)
        scroll(.55); shot("02-home-new", 2500); scroll(.6, 2); shot("03-home-popular", 2500); scroll(.6, 2); shot("04-home-people", 2500)

        tab("Jadwal"); see("Hari ini"); shot("05-schedule", 2500)
        // Coming back to a tab finds it where it was left
        tab("Beranda"); see("Tamat, siap maraton")
        tab("Jelajah"); see("Judul anime"); shot("06-search", 2500)
        rule.onNodeWithContentDescription("Judul anime").performTextInput("piece"); until { shows("One Piece") && !shows("Kimetsu") }; shot("07-search-typed", 1800)
        activity.onActivity { a -> a.currentFocus?.clearFocus() }; shell("input keyevent 111"); SystemClock.sleep(500)
        rule.onAllNodesWithText("One Piece").onLast().performClick(); see("Lanjut episode 1.183"); shot("08-detail-long", 2500)
        scroll(.55); shot("09-detail-episodes", 1500)
        until { rule.onAllNodesWithContentDescription("Episode 1180").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Episode 1183").performTouchInput { longClick() }; see("sampai sini"); shot("10-episode-sheet"); back(); see("Lanjut episode 1.183")
        tab("Koleksi"); see("Disimpan 4"); shot("11-library", 2500); tap("Riwayat 3"); shot("12-history", 1500)
        tab("Profil"); see("2.760 EXP"); shot("13-profile", 1800)
        tap("Obrolan"); see("camilan"); shot("14-chat", 2500); back()
        tap("Peringkat", at = 0); see("Arga"); shot("15-ranks"); back()
        tap("Nonton bareng"); see("KP-7XK2QD".take(3)); shot("16-party", 1800); back()
        rule.onAllNodesWithText("Raka")[0].performClick(); see("raka@example.com"); shot("17-edit"); back()

        // Resume an episode. The first source is dead, so this also proves the fallback.
        tab("Beranda"); shell("input swipe 500 600 500 2000 200"); shell("input swipe 500 600 500 2000 200"); shell("input swipe 500 600 500 2000 200"); SystemClock.sleep(900)
        tap("Lanjut episode 12"); playing(); shot("18-player", 1500)
        val from = time(); assertTrue("resumed near the saved minute, was $from", from in 125_000f..180_000f)
        SystemClock.sleep(3000); controls(); assertTrue("time moves", time() > from)
        press("Maju 10 detik"); controls(); assertTrue("skip works", time() > from + 9_000)
        scroll(.4); see("Animasinya makin rapi"); shot("19-player-comments", 2500)
        assertTrue("a Plus banner moves", moves("Animasinya makin rapi"))
        assertFalse("no banner without Plus", moves("Lagu penutupnya"))
        tools.runOnMainSync { Manify.core.store.setMotion(false) }; SystemClock.sleep(1500)
        assertFalse("the banner stands still when switched off", moves("Animasinya makin rapi"))
        tools.runOnMainSync { Manify.core.store.setMotion(true) }
        shell("input swipe 500 1500 500 2100 300")
        controls(); press("Layar penuh"); SystemClock.sleep(1500); playing(); shot("20-fullscreen", 1500)
        activity.onActivity { assertEquals(android.content.res.Configuration.ORIENTATION_LANDSCAPE, it.resources.configuration.orientation) }
        controls(); press("Kualitas"); see("360p"); shot("21-quality"); tap("360p"); playing()
        back(); SystemClock.sleep(1500)
        activity.onActivity { assertEquals(android.content.res.Configuration.ORIENTATION_PORTRAIT, it.resources.configuration.orientation) }

        // Finish the episode: it counts down to the next one by itself
        controls(); rule.onNodeWithContentDescription("Posisi video").performSemanticsAction(SemanticsActions.SetProgress) { it(594_500f) }
        until(30) { shows("Episode 12 selesai") }; shot("22-ending", 300)
        until(20) { fake.posted.any { it.first == "streams" && it.second.getInt("episode_id") == 19_710_013 } }
        see("Episode 13"); assertTrue("finished episode is marked", 19_710_012 in Manify.core.store.watched.value)
        assertTrue("progress reached the account", fake.posted.any { it.first == "user/history" && it.second.getInt("episode_id") == 19_710_012 && it.second.getInt("progress_seconds") > 590 })
        playing(); back(); shot("23-home-after", 1500)
    }

    @Test fun guest() {
        assumeTrue(part == "guest" || part.isEmpty())
        start(signed = false, theme = "dark", library = false)
        shot("30-dark-home", 4000)
        tap("One Piece"); see("Mulai episode 1"); shot("31-dark-detail", 2500)
        tap("Mulai episode 1"); see("4 kunci tamu"); shot("32-guest-key")
        assertTrue("asking spends nothing", fake.posted.none { it.first == "streams" })
        tap("Batal"); see("Mulai episode 1"); assertTrue(fake.posted.none { it.first == "streams" })
        tap("Mulai episode 1"); tap("Pakai 1 kunci"); playing(); shot("33-dark-player", 1500)
        assertEquals(1, fake.posted.count { it.first == "streams" })
        back(); see("Lanjut episode 1"); back(); see("Baru rilis")
        scroll(.6); shot("34-dark-home-new", 2500); scroll(.6, 4); shot("35-dark-home-people", 2500)
        tab("Jadwal"); see("Hari ini"); shot("36-dark-schedule", 2500)
        tab("Profil"); see("Masuk dengan Google"); shot("37-dark-visitor"); scroll(.5); shot("38-dark-settings")
        tab("Koleksi"); see("Riwayat 1"); tap("Disimpan 0"); see("Rak masih kosong"); shot("39-dark-empty")
        // The whole catalogue is offered at random, and genres lead somewhere
        tab("Beranda"); repeat(4) { shell("input swipe 500 600 500 2000 200") }; SystemClock.sleep(900)
        tap("Acak"); until { rule.onAllNodesWithContentDescription("Kembali").fetchSemanticsNodes().isNotEmpty() }; see("skor"); shot("40-dark-random", 2500)
    }

    /** Small phone, large text, tablet: nothing may be cut off or crash. */
    @Test fun sizes() {
        assumeTrue(part == "sizes" || part.isEmpty())
        fun stops(tag: String) {
            rule.waitForIdle(); SystemClock.sleep(800); shot("$tag-1home", 3000); scroll(.6, 2); shot("$tag-2home", 1800)
            tab("Jadwal"); shot("$tag-3schedule", 1500); tab("Beranda"); repeat(4) { shell("input swipe 300 350 300 1150 200") }; SystemClock.sleep(900)
            tap("Lanjut episode 12"); playing(); shot("$tag-5player", 1500); back()
            tab("Koleksi"); tap(frieren); see("Lanjut episode 12"); shot("$tag-4detail", 2000); tab("Profil"); shot("$tag-6profile"); tab("Beranda")
        }
        try {
            shell("wm size 720x1280"); shell("wm density 320"); SystemClock.sleep(1500)
            start(signed = true, theme = "light"); stops("50-small")
            shell("settings put system font_scale 1.3"); SystemClock.sleep(1500); activity.recreate(); see("Beranda"); stops("60-bigtext")
            shell("settings put system font_scale 1.0"); shell("wm size 1600x2560"); shell("wm density 320"); SystemClock.sleep(1500); activity.recreate(); see("Beranda"); stops("70-tablet")
        } finally { shell("settings put system font_scale 1.0"); shell("wm size reset"); shell("wm density reset") }
    }
}
