package com.zax.manifyanime

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.zax.manifyanime.data.Anime
import com.zax.manifyanime.data.Core
import com.zax.manifyanime.data.Watch
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Uses the app from the outside, by touching the screen, and photographs every stop. */
@RunWith(AndroidJUnit4::class)
class JourneyTest {
    private val tools = InstrumentationRegistry.getInstrumentation()
    private val phone = UiDevice.getInstance(tools)
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val part = InstrumentationRegistry.getArguments().getString("part", "")
    private lateinit var fake: FakeTransport
    private lateinit var activity: ActivityScenario<MainActivity>
    private val frieren = "Sousou no Frieren"

    @Before fun reset() {
        listOf("manify-native", "manify-session").forEach { context.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() }
        shell("settings put system screen_off_timeout 1800000")
        shell("settings put secure immersive_mode_confirmations confirmed") // Android's one-time full screen hint
        // A playing video never goes idle, so waiting for that would only cost time.
        Configurator.getInstance().setWaitForIdleTimeout(400).setWaitForSelectorTimeout(400)
    }
    @After fun close() { if (::activity.isInitialized) activity.close() }

    private fun shell(command: String) = ParcelFileDescriptor.AutoCloseInputStream(tools.uiAutomation.executeShellCommand(command)).use { it.readBytes().decodeToString() }
    private fun pause(ms: Long) = SystemClock.sleep(ms)

    private fun start(signed: Boolean, theme: String, library: Boolean = true) {
        fake = FakeTransport(tools.context)
        tools.runOnMainSync {
            Manify.core = Core(context, fake).apply { if (signed) session.remember("test"); store.setTheme(theme); store.migrated = true }
        }
        pause(300)
        if (library) tools.runOnMainSync {
            val s = Manify.core.store; val now = System.currentTimeMillis(); val poster = "https://api-anime.zax.biz.id/keiplay/v1/storage/posters/"
            s.open(Manify.core.session.account)
            s.record(Watch(249, "Bleach: Sennen Kessen-hen", poster + "bleach-sennen-kessen-hen-kEcy2xd.webp", "", 2_490_003, 3, 640, 1430, now - 90_000))
            s.record(Watch(824, "One Piece", poster + "one-piece-OreGjicNb0Fh.webp", "", 8_241_183, 1183, 410, 1420, now - 60_000))
            s.record(Watch(1971, frieren, poster + "sousou-no-frieren-zQFI1c5G.webp", "", 19_710_012, 12, 131, 596, now - 1000))
            s.mark((1..11).map { 19_710_000 + it }, true); s.mark((1101..1182).map { 8_240_000 + it }, true)
            s.toggleSaved(Anime(1054, "Jujutsu Kaisen", poster + "jujutsu-kaisen-IGN77ur7.webp")); s.toggleSaved(Anime(1199, "Kimi no Na wa.", poster + "kimi-no-na-wa.webp"))
            s.toggleSaved(Anime(1, "Judul tanpa poster", "https://example.com/tidak-ada.jpg")); s.toggleSaved(Anime(1971, frieren, poster + "sousou-no-frieren-zQFI1c5G.webp"))
        }
        activity = ActivityScenario.launch(Intent(context, MainActivity::class.java))
        settle(); see(if (library) "Lanjut episode 12" else "One Piece")
    }
    /** Closes the emulator's own complaint about its launcher, if a slow start brought one up. */
    private fun settle() { pause(1500); if (phone.hasObject(By.textContains("isn't responding"))) { phone.findObject(By.text("Close app"))?.click(); pause(800) } }

    // Finding and touching things
    private fun seek(by: BySelector, wait: Long): UiObject2? = phone.wait(Until.findObject(by), wait)
    private fun see(text: String, wait: Long = 15_000): UiObject2 = seek(By.textContains(text), wait) ?: lost("not on screen: $text")
    private fun label(text: String, wait: Long = 15_000): UiObject2 = seek(By.desc(text), wait) ?: lost("no such control: $text")
    private fun touch(find: () -> UiObject2) { repeat(3) { try { find().click(); pause(350); return } catch (_: StaleObjectException) { pause(200) } }; find().click() }
    private fun tap(text: String) = touch { seek(By.text(text), 15_000) ?: lost("not on screen: $text") }
    private fun press(name: String) = touch { label(name) }
    /** Types as a person would, then puts the keyboard away. */
    private fun type(text: String) {
        touch { seek(By.clazz("android.widget.EditText"), 8000) ?: lost("no text field") }
        shell("input text $text"); pause(700)
        if ("mInputShown=true" in shell("dumpsys input_method")) { phone.pressBack(); pause(500) }
    }
    private fun tab(name: String) { touch { phone.findObject(By.desc(name)) ?: seek(By.text(name), 15_000) ?: lost("no tab: $name") }; pause(500) }
    private fun back() { phone.pressBack(); pause(700) }
    private fun swipe(share: Double, steps: Int = 80) { val x = phone.displayWidth / 2; val y = (phone.displayHeight * if (share > 0) .74 else .34).toInt(); phone.swipe(x, y, x, (y - phone.displayHeight * share).toInt(), steps); pause(550) }
    /** Slowly down the page, then back up, so nothing is flung past. */
    private fun scrollTo(text: String) { for (share in List(18) { .36 } + List(18) { -.36 }) { if (phone.hasObject(By.textContains(text))) return; swipe(share, 150) }; see(text, 1000) }
    /** Keeps a picture of what was on screen when a step went wrong. */
    private fun lost(what: String): Nothing { shot("99-lost", 0); throw AssertionError(what) }

    private fun shot(name: String, settle: Long = 900) {
        pause(settle)
        val picture = tools.uiAutomation.takeScreenshot() ?: return
        File(context.filesDir, "shots").apply { mkdirs() }.let { File(it, "$name.jpg") }.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 84, it) }
    }

    /** Two quick taps. Sent as raw touches, because a slow emulator would otherwise turn them into two separate ones. */
    private fun twice(x: Int, y: Int) = repeat(2) {
        val down = SystemClock.uptimeMillis()
        for (action in intArrayOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val touch = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x.toFloat(), y.toFloat(), 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
            tools.uiAutomation.injectInputEvent(touch, false); touch.recycle(); pause(if (action == MotionEvent.ACTION_DOWN) 25 else 55)
        }
    }

    /** Lays moments from the recording side by side. */
    private fun strip(name: String) = runCatching {
        val file = File(context.getExternalFilesDir(null), "flight.mp4"); shell("cp /sdcard/flight.mp4 ${file.path}")
        val film = MediaMetadataRetriever().apply { setDataSource(file.path) }; val w = 160; val h = 356; val across = 12
        val sheet = Bitmap.createBitmap(w * across, h * 4, Bitmap.Config.ARGB_8888); val canvas = Canvas(sheet)
        repeat(across * 4) { i -> film.getScaledFrameAtTime(900_000L + i * 150_000L, MediaMetadataRetriever.OPTION_CLOSEST, w, h)?.let { canvas.drawBitmap(it, (i % across * w).toFloat(), (i / across * h).toFloat(), null) } }
        File(context.filesDir, "shots/$name.jpg").outputStream().use { sheet.compress(Bitmap.CompressFormat.JPEG, 86, it) }
    }

    // The player
    private fun controls() { if (!phone.hasObject(By.desc("Posisi video"))) try { val r = label("Video").visibleBounds; phone.click(r.left + r.width() / 2, r.top + r.height() / 5); pause(500) } catch (_: StaleObjectException) { } }
    /** Presses one of the player's buttons. They hide by themselves after a few seconds, so each try brings them back first, as a person would. */
    private fun use(name: String) {
        repeat(12) {
            controls()
            try { phone.findObject(By.desc(name))?.let { it.click(); pause(350); return } } catch (_: StaleObjectException) { }
            pause(250)
        }
        lost("no such control: $name")
    }
    private fun playing() { val end = SystemClock.uptimeMillis() + 40_000; while (SystemClock.uptimeMillis() < end) { controls(); if (phone.hasObject(By.desc("Jeda"))) return; pause(400) }; lost("the video never started") }
    /** Everything on screen right now. Each node is refreshed, because the system hands out remembered copies. */
    private fun nodes(): List<AccessibilityNodeInfo> { val all = mutableListOf<AccessibilityNodeInfo>(); fun walk(n: AccessibilityNodeInfo?) { if (n == null) return; all += n; for (i in 0 until n.childCount) walk(n.getChild(i)) }; walk(tools.uiAutomation.rootInActiveWindow); return all.filter { it.refresh() } }
    /** Seconds shown at the left end of the timeline. */
    private fun time(): Int {
        val clock = Regex("(\\d+):(\\d\\d)")
        repeat(8) {
            controls()
            val shown = nodes().mapNotNull { n -> clock.matchEntire(n.text ?: "")?.let { m -> Rect().also(n::getBoundsInScreen).left to m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt() } }
            if (shown.isNotEmpty()) return shown.minBy { it.first }.second
            pause(200)
        }
        lost("no time on screen")
    }
    private fun jumpTo(ms: Float) {
        val to = Bundle().apply { putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, ms) }
        repeat(12) {
            controls()
            if (nodes().firstOrNull { it.contentDescription == "Posisi video" }?.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id, to) == true) return
            pause(250)
        }
        lost("no timeline")
    }
    /** True when the picture just under a line of text changes from one moment to the next. */
    private fun moves(text: String): Boolean {
        val box = see(text).visibleBounds
        fun look(): IntArray {
            val p = tools.uiAutomation.takeScreenshot().copy(Bitmap.Config.ARGB_8888, false); val w = p.width * 3 / 10; val h = 40; val y = (box.bottom + 8).coerceIn(0, p.height - h)
            return IntArray(w * h).also { p.getPixels(it, 0, w, p.width * 3 / 10, y, w, h) }
        }
        val first = look()
        return (1..6).any { pause(250); val next = look(); first.indices.count { first[it] != next[it] } > first.size / 12 }
    }
    private fun orientation(): Int { var o = 0; activity.onActivity { o = it.resources.configuration.orientation }; return o }

    @Test fun member() {
        assumeTrue(part == "member" || part.isEmpty())
        start(signed = true, theme = "light")
        shot("01-home", 3500); swipe(.55); shot("02-home-new", 2200); scrollTo("Paling ditonton"); swipe(.4); shot("03-home-popular", 2200)
        scrollTo("Tamat, siap maraton"); swipe(.3); shot("04-home-people", 2200)
        tab("Jadwal"); see("Hari ini"); shot("05-schedule", 2200)
        tab("Beranda"); see("Tamat, siap maraton", 3000) // a tab is found where it was left

        tab("Jelajah"); see("judul"); shot("06-search", 2200)
        type("piece"); shot("07-search-typed", 2500); assertTrue("results replace the genre wall", phone.wait(Until.gone(By.text("Award Winning")), 5000)); see("One Piece")
        tap("One Piece"); see("Lanjut episode 1.183"); shot("08-detail-long", 2200)
        swipe(.6); shot("09-detail-episodes"); swipe(.3); label("Episode 1183").longClick(); see("sampai sini"); shot("10-episode-sheet"); back(); label("Episode 1183")

        tab("Koleksi"); see("Disimpan 4"); shot("11-library", 2200); tap("Riwayat 3"); shot("12-history", 1200)
        tab("Profil"); see("2.760 EXP"); shot("13-profile", 1500)
        tap("Obrolan"); see("camilan"); shot("14-chat", 2200); back()
        tap("Peringkat"); see("Arga"); shot("15-ranks"); back()
        tap("Nonton bareng"); see("Ruang aktif"); shot("16-party", 1500); back()
        tap("Raka"); see("raka@example.com"); shot("17-edit"); back()

        // Resume an episode. The first source is dead, so this also proves the fallback.
        tab("Beranda"); repeat(9) { swipe(-.5) }
        tap("Lanjut episode 12"); playing(); shot("18-player", 600)
        val from = time(); assertTrue("resumed near 2:11, was $from s", from in 128..175)
        pause(3000); val later = time(); assertTrue("time moves: $from then $later", later > from)
        use("Maju 10 detik"); assertTrue("ten seconds forward", time() >= later + 9)
        swipe(.35); see("Animasinya makin rapi"); shot("19-player-comments", 2000)
        assertTrue("a Plus banner moves", moves("Animasinya makin rapi")); assertFalse("no banner without Plus", moves("Lagu penutupnya"))
        tools.runOnMainSync { Manify.core.store.setMotion(false) }; pause(1500)
        assertFalse("the banner stands still when switched off", moves("Animasinya makin rapi"))
        tools.runOnMainSync { Manify.core.store.setMotion(true) }

        use("Layar penuh"); pause(1800); playing(); shot("20-fullscreen", 300)
        assertEquals(Configuration.ORIENTATION_LANDSCAPE, orientation())
        use("Kualitas"); see("360p"); shot("21-quality", 500); tap("360p"); pause(800); playing()
        back(); pause(1800); assertEquals(Configuration.ORIENTATION_PORTRAIT, orientation())

        // Finish the episode: it counts down and moves on by itself
        playing(); jumpTo(594_500f); see("Episode 12 selesai", 30_000); shot("22-ending", 200)
        see("Episode 13", 25_000); playing()
        assertTrue("the next episode was requested", fake.posted.any { it.first == "streams" && it.second.getInt("episode_id") == 19_710_013 })
        assertTrue("the finished one is marked", 19_710_012 in Manify.core.store.watched.value)
        assertTrue("and its progress reached the account", fake.posted.any { it.first == "user/history" && it.second.getInt("episode_id") == 19_710_012 && it.second.getInt("progress_seconds") > 590 })
        pause(2500); back(); see("Lanjut episode 13"); shot("23-home-after", 1200)
    }

    @Test fun guest() {
        assumeTrue(part == "guest" || part.isEmpty())
        start(signed = false, theme = "dark", library = false)
        shot("30-dark-home", 3500)
        // Filmed, to see the poster fly to the next page and back
        shell("settings put global animator_duration_scale 6")
        val film = tools.uiAutomation.executeShellCommand("screenrecord --time-limit 9 --size 432x960 /sdcard/flight.mp4")
        pause(900); tap("One Piece"); pause(3600); phone.pressBack(); pause(5600); film.close(); shell("settings put global animator_duration_scale 1"); strip("41-flight")

        tap("One Piece"); see("Mulai episode 1"); shot("31-dark-detail", 2000)
        tap("Mulai episode 1"); see("4 kunci tamu"); shot("32-guest-key"); assertTrue("asking spends nothing", fake.posted.none { it.first == "streams" })
        tap("Batal"); pause(500); assertTrue(fake.posted.none { it.first == "streams" })
        tap("Mulai episode 1"); tap("Pakai 1 kunci"); playing(); shot("33-dark-player", 2500); assertEquals(1, fake.posted.count { it.first == "streams" })
        // Twice on the right goes forward, twice on the left goes back
        val before = time(); val r = label("Video").visibleBounds
        twice(r.left + r.width() * 22 / 25, r.top + r.height() / 3); pause(120); shot("33b-double-tap", 0); pause(900); val after = time(); assertTrue("double tap moves forward: $before then $after", after >= before + 9)
        back(); see("Lanjut episode 1")
        // An episode opened before never asks again, even when no trace of it is left on the phone
        tools.runOnMainSync { Manify.core.store.keep(emptyList()) }; see("Mulai episode 1"); tap("Mulai episode 1"); playing(); back()
        fake.keys = 0; swipe(.5); press("Episode 3"); see("terisi lagi dalam 1 jam 30 menit"); shot("33c-no-keys"); tap("Batal"); back(); see("Nonton bareng")
        swipe(.6); shot("34-dark-home-new", 2000); scrollTo("Obrolan dan peringkat"); swipe(.35); shot("35-dark-home-people", 2000)
        tab("Jadwal"); see("Hari ini"); shot("36-dark-schedule", 2000)
        tab("Profil"); see("Masuk dengan Google"); shot("37-dark-visitor"); swipe(.6); shot("38-dark-settings")
        tab("Koleksi"); if (!phone.hasObject(By.textContains("Rak masih kosong"))) tap("Disimpan 0"); see("Rak masih kosong"); shot("39-dark-empty")
        tab("Beranda"); repeat(9) { swipe(-.5) }; tap("Acak"); see("skor"); shot("40-dark-random", 2000)
    }

    /** A guest in someone's room: the host leads, but never against the guest's own pause. */
    @Test fun party() {
        assumeTrue(part == "party" || part.isEmpty())
        start(signed = true, theme = "dark"); fake.host("playing", 300_000)
        tap("Nonton bareng"); see("Ruang aktif"); type("kp-7xk2qd"); see("KP-7XK2QD"); tap("Gabung")
        playing(); see("Ikuti host"); shot("80-party")
        // Reading the clock off the screen can take many seconds on a busy emulator, so the host's time is taken on both sides of it.
        fun near(what: String) {
            val end = SystemClock.uptimeMillis() + 30_000; var seen = ""
            while (SystemClock.uptimeMillis() < end) {
                val before = fake.hostAt() / 1000; val shown = time(); val after = fake.hostAt() / 1000
                if (shown in before - 4..after + 4) return
                seen = "guest at $shown, host from $before to $after"; pause(500)
            }
            lost("$what: $seen")
        }
        fun shows(control: String, what: String) { val end = SystemClock.uptimeMillis() + 14_000; while (SystemClock.uptimeMillis() < end) { controls(); if (phone.hasObject(By.desc(control))) return; pause(400) }; lost(what) }
        near("after joining")
        fake.host("paused"); shows("Putar", "the host paused, the guest did not")
        fake.host("playing", 480_000); shows("Jeda", "the host resumed, the guest did not"); near("after the host jumped")
        // Presses a control that hides by itself, and looks whether it took effect
        fun turn(from: String, to: String) { repeat(6) { controls(); if (phone.hasObject(By.desc(to))) return; try { phone.findObject(By.desc(from))?.click() } catch (_: StaleObjectException) { }; pause(700) }; lost("$from did nothing") }
        turn("Jeda", "Putar"); repeat(3) { pause(3000); controls(); if (!phone.hasObject(By.desc("Putar"))) lost("a guest's own pause did not hold") }
        turn("Putar", "Jeda"); near("after coming back"); shot("81-party-back")
        assertTrue("guests never steer the room", fake.posted.none { it.first.endsWith("/sync") })
        fake.host("ended"); see("Ruang sudah ditutup"); see("Ruang aktif")
    }

    /** No connection at first start: the app says so, and fills itself in once there is one. */
    @Test fun offline() {
        assumeTrue(part == "party" || part.isEmpty())
        context.filesDir.resolve("responses").deleteRecursively()
        fake = FakeTransport(tools.context).apply { offline = true }
        tools.runOnMainSync { Manify.core = Core(context, fake).apply { store.setTheme("light"); store.migrated = true } }
        activity = ActivityScenario.launch(Intent(context, MainActivity::class.java))
        see("Belum tersambung"); shot("82-offline"); tab("Jadwal"); see("Tidak tersambung"); tab("Beranda")
        fake.offline = false; tools.runOnMainSync { Manify.core.awake() }
        see("One Piece"); shot("83-online-again", 2500)
    }

    /** Small phone, large text, tablet: nothing may be cut off or crash. */
    @Test fun sizes() {
        assumeTrue(part == "sizes" || part.isEmpty())
        fun stops(tag: String) {
            shot("$tag-1home", 2500); swipe(.6); swipe(.4); shot("$tag-2home", 1800); tab("Jadwal"); shot("$tag-3schedule", 1500)
            tab("Beranda"); repeat(5) { swipe(-.5) }; tap("Lanjut episode 12"); playing(); shot("$tag-5player", 1000); back()
            tab("Koleksi"); tap(frieren); see("skor"); shot("$tag-4detail", 1800); tab("Profil"); shot("$tag-6profile", 1200); tab("Beranda")
        }
        try {
            shell("wm size 720x1280"); shell("wm density 320"); pause(2000)
            start(signed = true, theme = "light"); stops("50-small")
            shell("settings put system font_scale 1.3"); pause(2500); stops("60-bigtext")
            shell("settings put system font_scale 1.0"); shell("wm size 1600x2560"); shell("wm density 320"); pause(3000); stops("70-tablet")
        } finally { shell("settings put system font_scale 1.0"); shell("wm size reset"); shell("wm density reset") }
    }
}
