package com.zax.manifyanime

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.media.MediaMetadataRetriever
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
import com.zax.manifyanime.data.json
import kotlinx.coroutines.launch
import org.json.JSONObject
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
        listOf("manify-native", "manify-session", "manify-downloads").forEach { context.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() }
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
    /** Leaves the player for good, window included. */
    private fun leave() { back(); press("Tutup video"); pause(300) }
    /** The nearest thing with these words below a given line, for lists where every entry has the same buttons. */
    private fun under(line: String, text: String): UiObject2 {
        val top = see(line).visibleBounds.centerY()
        return phone.findObjects(By.text(text)).filter { it.visibleBounds.centerY() > top }.minByOrNull { it.visibleBounds.centerY() } ?: lost("no $text under $line")
    }
    /** The nearest control with this label above a given line. */
    private fun over(line: String, name: String): UiObject2 {
        val top = see(line).visibleBounds.centerY()
        return phone.findObjects(By.desc(name)).filter { it.visibleBounds.centerY() < top }.maxByOrNull { it.visibleBounds.centerY() } ?: lost("no $name over $line")
    }
    private fun touch(action: Int, down: Long, x: Int, y: Int) {
        val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x.toFloat(), y.toFloat(), 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
        tools.uiAutomation.injectInputEvent(event, true); event.recycle()
    }
    /** Holds a finger on something, slides it to a feeling that appears, and lets go there. */
    private fun holdTo(from: Rect, feeling: String, picture: String) {
        val down = SystemClock.uptimeMillis(); val x = from.centerX(); val y = from.centerY()
        touch(MotionEvent.ACTION_DOWN, down, x, y); pause(1000)
        val goal = label(feeling).visibleBounds
        for (i in 1..8) { touch(MotionEvent.ACTION_MOVE, down, x + (goal.centerX() - x) * i / 8, y + (goal.centerY() - y) * i / 8); pause(25) }
        pause(500); shot(picture, 0); touch(MotionEvent.ACTION_UP, down, goal.centerX(), goal.centerY()); pause(700)
    }
    /** Whether anything inside this part of the screen changes within a few moments. */
    private fun stirs(box: Rect): Boolean {
        fun look(): IntArray {
            val p = tools.uiAutomation.takeScreenshot().copy(Bitmap.Config.ARGB_8888, false)
            val l = box.left.coerceIn(0, p.width - 2); val t = box.top.coerceIn(0, p.height - 2); val w = box.width().coerceIn(1, p.width - l); val h = box.height().coerceIn(1, p.height - t)
            return IntArray(w * h).also { p.getPixels(it, 0, w, l, t, w, h) }
        }
        val first = look()
        return (1..8).any { pause(300); val next = look(); first.indices.count { first[it] != next[it] } > first.size / 25 }
    }
    /** The middle of the picture beside a name. */
    private fun face(name: String): Rect { val n = see(name).visibleBounds; val side = phone.displayWidth / 22; val x = n.left - phone.displayWidth / 14; val y = n.bottom; return Rect(x - side / 2, y - side / 2, x + side / 2, y + side / 2) }
    private fun swipe(share: Double, steps: Int = 80) { val x = phone.displayWidth / 2; val y = (phone.displayHeight * if (share > 0) .74 else .34).toInt(); phone.swipe(x, y, x, (y - phone.displayHeight * share).toInt(), steps); pause(550) }
    /** Slowly down the page, then back up, so nothing is flung past. */
    private fun scrollTo(text: String) {
        for (share in List(18) { .36 } + List(18) { -.36 }) { if (phone.hasObject(By.textContains(text)) || nodes().any { it.text?.contains(text) == true }) return; swipe(share, 90) }
        see(text, 1000)
    }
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
    /** Opens one of the player's lists. A press can fall into the moment in which the buttons hide, and then a person presses again. */
    private fun unfold(name: String, text: String) { repeat(4) { use(name); if (seek(By.textContains(text), 7_000) != null) return }; lost("$name does not open") }
    private fun playing() { val end = SystemClock.uptimeMillis() + 40_000; while (SystemClock.uptimeMillis() < end) { controls(); if (phone.hasObject(By.desc("Jeda"))) return; pause(400) }; lost("the video never started") }
    /** Everything on screen right now. Each node is refreshed, because the system hands out remembered copies. */
    private fun nodes(): List<AccessibilityNodeInfo> { val all = mutableListOf<AccessibilityNodeInfo>(); fun walk(n: AccessibilityNodeInfo?) { if (n == null) return; all += n; for (i in 0 until n.childCount) walk(n.getChild(i)) }; walk(tools.uiAutomation.rootInActiveWindow); return all.filter { it.refresh() } }
    /** Seconds shown at the left end of the timeline. */
    private fun time(): Int {
        val clock = Regex("(\\d+):(\\d\\d)")
        repeat(20) {
            controls()
            val shown = nodes().mapNotNull { n -> clock.matchEntire(n.text ?: "")?.let { m -> Rect().also(n::getBoundsInScreen).left to m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt() } }
            if (shown.isNotEmpty()) return shown.minBy { it.first }.second
            pause(200)
        }
        lost("no time on screen")
    }
    /** Taps the timeline just before its end, as a finger would, until the episode is over. A tap that comes too late only brings the buttons back. */
    private fun finish(what: String) {
        repeat(10) {
            controls()
            val line = try { phone.findObject(By.desc("Posisi video"))?.visibleBounds } catch (_: StaleObjectException) { null }
            if (line != null) { phone.click(line.right - maxOf(2, line.width() / 250), line.centerY()); if (seek(By.textContains(what), 9_000) != null) return }
            pause(200)
        }
        lost("the end never came")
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
    /** The last thing sent to an address. A tap takes a moment to become a request. */
    private fun sent(path: String, ok: (JSONObject) -> Boolean = { true }): JSONObject {
        val end = SystemClock.uptimeMillis() + 30_000 // the next episode counts down and loads first
        while (true) { fake.posted.lastOrNull { it.first == path && ok(it.second) }?.let { return it.second }; if (SystemClock.uptimeMillis() > end) lost("nothing was sent to $path"); pause(150) }
    }
    private fun orientation(): Int { var o = 0; activity.onActivity { o = it.resources.configuration.orientation }; return o }

    @Test fun member() {
        assumeTrue(part == "member" || part.isEmpty())
        start(signed = true, theme = "light")
        shot("01-home", 3500); swipe(.55); shot("02-home-new", 2200); scrollTo("Paling ditonton"); swipe(.4); shot("03-home-popular", 2200)
        scrollTo("Tamat, siap maraton"); swipe(.3); shot("04-home-people", 2200)
        tab("Jadwal"); see("Hari ini"); see("Segera"); shot("05-schedule", 2200); touch { see("Musim baru contoh") }; see("Belum ada di Manify")
        tab("Beranda"); see("Tamat, siap maraton", 3000) // a tab is found where it was left

        tab("Jelajah"); see("judul"); shot("06-search", 2200)
        type("piece"); shot("07-search-typed", 2500); assertTrue("results replace the genre wall", phone.wait(Until.gone(By.text("Award Winning")), 5000)); see("One Piece")
        tap("One Piece"); see("Lanjut episode 1.183"); shot("08-detail-long", 2200)
        swipe(.6); shot("09-detail-episodes"); swipe(.3); label("Episode 1183").longClick(); see("sampai sini"); shot("10-episode-sheet"); back(); label("Episode 1183")

        tab("Koleksi"); see("Disimpan 4"); shot("11-library", 2200); tap("Riwayat 3"); shot("12-history", 1200)
        tab("Profil"); see("2.760 EXP"); shot("13-profile", 1500); settings()
        tap("Obrolan"); see("camilan"); shot("14-chat", 2200); back()
        tap("Peringkat"); see("Arga"); shot("15-ranks"); back()
        tap("Nonton bareng"); see("Ruang aktif"); shot("16-party", 1500); back()
        tap("Raka"); see("raka@example.com"); shot("17-edit"); back()

        // Resume an episode. The first source is dead, so this also proves the fallback.
        tab("Beranda"); repeat(9) { swipe(-.5) }
        tap("Lanjut episode 12"); playing(); see("480p"); shot("18-player", 600)
        val from = time(); assertTrue("resumed near 2:11, was $from s", from in 128..175)
        pause(3000); val later = time(); assertTrue("time moves: $from then $later", later > from)
        use("Maju 10 detik"); assertTrue("ten seconds forward", time() >= later + 9)
        scrollTo("Mirip dengan ini"); swipe(.2); shot("19a-player-similar", 2200); assertTrue("something similar is offered", Manify.core.page("anime/1971").value.body!!.getJSONObject("data").getJSONArray("similar_anime").length() > 0)
        scrollTo("Animasinya makin rapi"); swipe(.1); shot("19-player-comments", 2000)
        assertTrue("a Plus banner moves", moves("Animasinya makin rapi")); assertFalse("no banner without Plus", moves("Lagu penutupnya"))
        tools.runOnMainSync { Manify.core.store.setMotion(false) }; pause(1500)
        assertFalse("the banner stands still when switched off", moves("Animasinya makin rapi"))
        tools.runOnMainSync { Manify.core.store.setMotion(true) }

        use("Layar penuh"); pause(1800); playing(); shot("20-fullscreen", 300)
        assertEquals(Configuration.ORIENTATION_LANDSCAPE, orientation())
        unfold("Kualitas", "360p"); shot("21-quality", 500); tap("360p"); pause(800); playing()
        back(); pause(1800); assertEquals(Configuration.ORIENTATION_PORTRAIT, orientation())

        // Finish the episode: it counts down and moves on by itself
        playing(); finish("Episode 12 selesai"); shot("22-ending", 0)
        see("Episode 13", 25_000); playing()
        assertTrue("the next episode was requested", fake.posted.any { it.first == "streams" && it.second.getInt("episode_id") == 19_710_013 })
        assertTrue("the finished one is marked", 19_710_012 in Manify.core.store.watched.value)
        assertTrue("and its progress reached the account", fake.posted.any { it.first == "user/history" && it.second.getInt("episode_id") == 19_710_012 && it.second.getInt("progress_seconds") > 590 })
        pause(2500); back(); see("Lanjut episode 13"); shot("23-home-after", 1200)
    }

    /** Every choice takes hold at once, and the page shows what is chosen. */
    private fun settings() {
        val store = Manify.core.store
        tap("Pengaturan"); see("Kualitas awal"); see("Mulai cepat"); shot("13b-settings", 1200); assertEquals("nobody has chosen yet", "", store.quality)
        tap("720p"); see("Lebih tajam"); assertEquals("720p", store.quality); tap("1080p"); see("Paling tajam"); shot("13c-settings-sharp"); tools.runOnMainSync { store.quality = "" }; see("Mulai cepat")
        tap("Gelap"); pause(900); assertEquals("dark", store.theme.value); shot("13d-settings-dark"); tap("Terang"); assertEquals("light", store.theme.value)
        tap("Besar"); pause(900); assertEquals("large", store.size.value); shot("13e-settings-large"); tap("Pas di layar"); assertEquals("", store.size.value)
        tap("Lanjut otomatis"); assertFalse(store.autoplay.value); tap("Lanjut otomatis"); assertTrue(store.autoplay.value)
        swipe(.6); see("Keluar dari akun"); shot("13f-settings-end"); tap("Buka"); see("Belum ada unduhan"); back(); see("Keluar dari akun"); back(); see("2.760 EXP")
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
        leave(); see("Lanjut episode 1")
        // An episode opened before never asks again, even when no trace of it is left on the phone
        tools.runOnMainSync { Manify.core.store.keep(emptyList()) }; see("Mulai episode 1"); tap("Mulai episode 1"); playing(); leave()
        fake.keys = 0; swipe(.5); press("Episode 3"); see("terisi lagi dalam 1 jam 30 menit"); shot("33c-no-keys"); tap("Batal"); back(); see("Nonton bareng")
        swipe(.6); shot("34-dark-home-new", 2000); scrollTo("Obrolan dan peringkat"); swipe(.35); shot("35-dark-home-people", 2000)
        tab("Jadwal"); see("Hari ini"); shot("36-dark-schedule", 2000)
        tab("Profil"); see("Masuk dengan Google"); shot("37-dark-visitor"); tap("Pengaturan"); see("Kualitas awal"); shot("38-dark-settings"); swipe(.6); shot("38b-dark-settings"); back(); see("unci tamu")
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
        fake.hostEpisode = 6; fake.host("playing", 2_000); see("Episode 6", 20_000); playing(); near("in the host's next episode")
        fake.host("ended"); see("Ruang sudah ditutup"); see("Ruang aktif")
    }

    /** Plus members open a room from its own page and lead it. Others are told who can. */
    @Test fun hosting() {
        assumeTrue(part == "party" || part.isEmpty())
        start(signed = true, theme = "light"); fake.host("playing", 0)
        tap("Nonton bareng"); see("Buat ruang"); see("Buka ruang"); shot("84-party-open", 1500)
        touch { phone.findObjects(By.text("Buka ruang")).minBy { it.visibleBounds.centerY() } }; see("Mulai dari mana"); see("Episode 12"); shot("84b-party-where", 700); tap("Dari awal, episode 1"); playing(); see("Tutup ruang"); shot("85-party-host", 900)
        val asked = sent("watch-parties"); assertEquals("a room begins at the beginning", 19_710_001, asked.getInt("episode_id")); assertEquals(0, asked.getInt("position_ms"))
        fun told(episode: Int, action: String) = sent("watch-parties/KP-AB34CD/sync") { it.optString("action") == action && it.optInt("episode_id") == episode }
        told(19_710_001, "play")
        // The host goes on to another episode by hand, and the room opens it with them
        swipe(.25); press("Episode 2"); told(19_710_002, "pause"); playing(); told(19_710_002, "play"); swipe(-.25); see("Berikutnya"); shot("86-party-next", 900)
        // At the end it goes on by itself, and nobody is sent ahead meanwhile
        finish("Episode 2 selesai"); told(19_710_002, "pause"); see("Episode 3", 25_000); told(19_710_003, "play"); see("Tutup ruang")
        tap("Tutup ruang"); see("Ajak nonton bareng")
    }

    /** Comments and chat: answers, feelings, taking down and reporting. */
    @Test fun talk() {
        assumeTrue(part == "talk" || part.isEmpty())
        start(signed = true, theme = "light")
        tap("Lanjut episode 12"); playing(); scrollTo("Animasinya makin rapi"); swipe(.2); shot("70-comments", 2200)
        assertTrue("the picture of a Plus member moves", stirs(face("Sekar")))
        scrollTo("Lihat 2 balasan lainnya"); tap("Lihat 2 balasan lainnya"); scrollTo("sutradaranya"); see("Studio yang sama"); see("@sekar"); see("sutradaranya"); shot("71-thread", 900)

        scrollTo("Lagu penutupnya"); swipe(.18); assertFalse("the same picture stays still for anyone else", stirs(face("Arga")))
        under("Lagu penutupnya", "Suka").click(); pause(700); assertEquals("👍", sent("anime/1971/comments/3/react").getString("emoji"))
        holdTo(under("Lagu penutupnya", "Suka").visibleBounds, "Ngakak", "72-feelings"); assertEquals("😂", sent("anime/1971/comments/3/react").getString("emoji"))
        under("Lagu penutupnya", "Ngakak"); shot("73-felt", 500)

        under("Lagu penutupnya", "Balas").click(); label("Batal membalas"); pause(900); shell("input text Sepakat"); pause(700); shot("74-answering", 300)
        phone.findObjects(By.desc("Kirim")).maxBy { it.visibleBounds.centerY() }.click(); see("Sepakat"); assertEquals(3, sent("anime/1971/comments").getInt("parent_id"))
        if ("mInputShown=true" in shell("dumpsys input_method")) back()
        over("Sepakat", "Pilihan untuk komentar Raka").click(); tap("Hapus komentar"); shot("75-remove", 500); tap("Hapus")
        assertTrue("it is gone", phone.wait(Until.gone(By.textContains("Sepakat")), 8000)); assertEquals(1, fake.removed.size)

        over("Lagu penutupnya", "Pilihan untuk komentar Arga").click(); shot("76-options", 500); tap("Laporkan"); tap("Spam atau promosi"); shot("77-report", 500); tap("Kirim laporan"); see("Laporan terkirim")
        assertEquals("Spam atau promosi", sent("anime/1971/comments/3/report").getString("reason"))

        leave(); tab("Profil"); tap("Obrolan"); see("camilan"); shot("78-chat", 3000); see("Membagikan giveaway Plus"); assertFalse("no code is read out", phone.hasObject(By.textContains("STICKER")))
        see("kirim kodenya").longClick(); shot("79-chat-options", 600); press("Cinta"); pause(900); assertEquals("❤️", sent("chat/messages/2/react").getString("emoji"))
        see("bikin diam").longClick(); tap("Balas"); see("Membalas Nara"); pause(700); shell("input text Oke"); pause(500); shot("79b-chat-answer", 300); press("Kirim"); pause(900)
        assertEquals(4, sent("chat/messages").getInt("reply_to_id"))
        // An @ offers the people of the conversation, and a name becomes more than a word
        tap("Tulis pesan"); pause(600); shell("input text @se"); see("@sekar"); shot("79c-calling", 500); tap("@sekar"); shell("input text ikut"); pause(500); press("Kirim"); see("@sekar ikut"); assertEquals("@sekar ikut", sent("chat/messages") { "@" in it.getString("text") }.getString("text")); shot("79d-called", 700)
        if ("mInputShown=true" in shell("dumpsys input_method")) back()
        phone.findObjects(By.textContains("bawa camilan")).maxBy { it.visibleBounds.centerY() }.longClick(); tap("Hapus pesan"); tap("Hapus"); pause(900); assertTrue("chat/messages/3" in fake.removed)
        // A sticker is kept from the chat and sent from the tray
        label("Stiker", 20_000); phone.findObjects(By.desc("Stiker")).minBy { it.visibleBounds.centerY() }.longClick(); shot("79e-sticker-options", 600); tap("Simpan stiker"); assertEquals(listOf(FakeTransport.STICKER), Manify.core.store.stickers.value)
        phone.findObjects(By.desc("Stiker")).maxBy { it.visibleBounds.centerY() }.click(); see("Ketuk untuk mengirim"); shot("79f-sticker-tray", 1800)
        press("Kirim stiker"); assertEquals("[STICKER_U:${FakeTransport.STICKER}]", sent("chat/messages") { "STICKER" in it.getString("text") }.getString("text")); shot("79g-sticker-sent", 1500)
        // The uppermost is Nara's own line, below it an answer quotes her
        see("bikin diam"); phone.findObjects(By.textContains("bikin diam")).minBy { it.visibleBounds.centerY() }.longClick(); tap("Laporkan"); tap("Spam atau promosi"); tap("Kirim laporan"); see("Laporan terkirim"); assertEquals("Spam atau promosi", sent("chat/messages/4/report").getString("reason"))
    }

    /** Friends, cards, private messages and the ranks, with everything in them that moves. */
    @Test fun social() {
        assumeTrue(part == "social" || part.isEmpty())
        start(signed = true, theme = "light")
        fun until(what: String, ok: () -> Boolean) { val end = SystemClock.uptimeMillis() + 10_000; while (!ok()) { if (SystemClock.uptimeMillis() > end) lost(what); pause(150) } }
        fun hideKeyboard() { if ("mInputShown=true" in shell("dumpsys input_method")) back() }
        tab("Profil"); see("2.760 EXP"); see("Teman, 1 permintaan"); see("2 pesan baru"); shot("90-profile", 1500)

        tap("Teman, 1 permintaan"); see("Ingin berteman"); see("Akrab, 210 poin"); shot("91-friends", 1800)
        press("Terima Sekar"); see("3 teman"); assertTrue(fake.posted.any { it.first == "friends/2/accept" }); shot("91b-friends-more", 1200)

        tap("Arga"); see("Kirim pesan"); see("3 hari nobar, 12 anime yang sama"); shot("92-card", 1600); tap("Kirim pesan")
        see("jangan spoiler"); see("Gabung nonton bareng"); assertFalse("no code is read out", phone.hasObject(By.textContains("WATCH_PARTY"))); until("the line is open") { fake.listening("dm:1_5") }; shot("93-direct", 1500)
        fake.types("dm:1_5", 1); label("Arga sedang mengetik"); shot("94-writing", 500)
        fake.letters += fake.letter(50, 1, 5, "Aku siapkan camilan dulu", java.time.Instant.now().toString()); fake.arrive("dm:1_5", json("type" to "new_dm", "data" to fake.letters.last())); shot("94b-pop", 0); shot("94c-popped", 500)
        see("siapkan camilan"); assertTrue("saying it ends the writing", phone.wait(Until.gone(By.desc("Arga sedang mengetik")), 3000))
        tap("Tulis pesan"); pause(700); shell("input text Siap"); pause(700); assertTrue("the other side hears about it", fake.told.any { it.optString("type") == "typing" && it.optBoolean("on") && it.optString("room") == "dm:1_5" })
        press("Kirim"); shot("95-going", 0); see("Siap"); see("terkirim"); assertEquals(1, sent("messages/direct").getInt("receiver_id")); assertEquals(1, phone.findObjects(By.text("Siap")).size); shot("95b-sent", 600)
        hideKeyboard(); back(); see("3 teman"); back(); see("2.760 EXP"); assertTrue("read is read", phone.wait(Until.gone(By.textContains("pesan baru")), 8000)); tap("Pesan"); see("Admin Manify"); see("Siap"); shot("96-inbox", 1200); back()

        tap("Peringkat"); shot("97-ranks-a", 60); shot("97-ranks-b", 0); shot("97-ranks-c", 0); see("Level 15"); shot("97-ranks-d", 1500)
        tap("Donatur"); shot("98-donors", 2200); tap("Dimas"); see("Batalkan permintaan"); shot("98b-card", 1200); tap("Batalkan permintaan"); see("Tambah teman"); assertTrue("friends/3" in fake.removed); back(); back()

        tap("Obrolan"); see("camilan"); until("the line is open") { fake.listening("global") }
        fake.types("global", 2); fake.types("global", 4); label("Sekar dan Nara sedang mengetik"); shot("99a-chat-writing", 600)
        // Nara says something and is done, Sekar writes on
        fake.types("global", 2); fake.types("global", 4); fake.arrive("global", json("type" to "new_message", "data" to fake.says(60, 4, "Jam delapan malam, ya"))); label("Sekar sedang mengetik"); see("Jam delapan malam"); shot("99b-chat-pop", 300)
        // Looked up afresh, because the system likes to hand out what it remembers
        // (the same pages at night follow below)
        until("nobody writes for ever") { nodes().none { it.contentDescription?.toString() == "Sekar sedang mengetik" } }; shot("99c-chat-quiet", 300)

        tools.runOnMainSync { Manify.core.store.setTheme("dark") }; fake.types("global", 2); fake.types("global", 4); shot("99d-night-chat", 900); back()
        shot("99e-night-profile", 900); tap("Peringkat"); see("Level 15"); shot("99f-night-ranks", 2200); tap("Arga"); see("Kirim pesan"); shot("99g-night-card", 1500); tap("Kirim pesan"); see("Siap"); shot("99h-night-direct", 1500); back(); back()
        tap("Teman"); see("3 teman"); shot("99i-night-friends", 1500)
        // Someone is shut out: no friend any more, nothing of theirs on screen, and it can be undone
        tools.runOnMainSync { Manify.core.store.setTheme("light") }; tap("Nara"); tap("Blokir"); see("tidak diberi tahu"); shot("99j-block", 700); phone.findObjects(By.text("Blokir")).maxBy { it.visibleBounds.centerY() }.click()
        see("2 teman"); sent("users/4/block"); back(); tap("Obrolan"); see("kirim kodenya"); assertFalse("their words are gone", phone.hasObject(By.textContains("bikin diam"))); shot("99k-chat-without", 900); back()
        tap("Pengaturan"); scrollTo("1 orang diblokir"); shot("99l-settings", 700); tap("1 orang diblokir"); see("Nara"); shot("99m-blocked", 700); tap("Buka blokir"); see("Tidak ada yang diblokir"); back(); back()
    }

    /** The video comes along: in a window on other pages, and floating outside the app, always as a picture and nothing else. Then it is kept on the phone. */
    @Test fun window() {
        assumeTrue(part == "window" || part.isEmpty())
        start(signed = true, theme = "light")
        fun frame(): Rect = (phone.wait(Until.findObject(By.descStartsWith("Video $frieren")), 8000) ?: lost("no window")).visibleBounds
        fun texts(n: AccessibilityNodeInfo?): List<String> = if (n == null) emptyList() else listOfNotNull(n.text?.toString()) + (0 until n.childCount).flatMap { texts(n.getChild(it)) }
        fun outside(what: String, picture: String) {
            phone.pressHome()
            // A slow emulator takes its time to turn the home screen upright
            fun window() = tools.uiAutomation.windows.firstOrNull { it.isInPictureInPictureMode }
            // The app's own account of where it floats, for when the list of windows leaves it out
            fun pinned(): Rect? { var r: Rect? = null; activity.onActivity { a -> if (a.floating.value) { val at = IntArray(2); val v = a.window.decorView; v.getLocationOnScreen(at); r = Rect(at[0], at[1], at[0] + v.width, at[1] + v.height) } }; return r }
            val end = SystemClock.uptimeMillis() + 15_000; while (window() == null && SystemClock.uptimeMillis() < end) pause(500)
            pause(3000)
            val there = window(); val stands = if (there == null) pinned() else null
            if (stands != null) { shot(picture, 200); assertTrue("$what: the picture runs", stirs(stands)); shell("am start -n com.zax.manifyanime/.MainActivity"); pause(2600); return }
            val w = there ?: lost("$what: nothing floats; ${activity.state}, " + shell("dumpsys activity activities").lines().filter { "manifyanime" in it && ("Hist" in it || "Task{" in it) }.joinToString { it.trim().take(120) })
            val box = Rect().also(w::getBoundsInScreen); shot(picture, 200)
            assertTrue("$what: the picture runs", stirs(box))
            val words = texts(w.root); assertTrue("$what: only the picture comes along, not $words", words.isEmpty())
            shell("am start -n com.zax.manifyanime/.MainActivity"); pause(2600)
        }
        tap("Lanjut episode 12"); playing(); shot("60-player-poster", 1500)
        back(); shot("61-window-home", 1200); assertTrue("it plays on at home", stirs(frame()))
        tab("Jadwal"); see("Hari ini"); val box = frame(); assertTrue("and on the next page", stirs(box)); shot("62-window-schedule", 300)
        phone.drag(box.centerX(), box.centerY(), phone.displayWidth / 4, phone.displayHeight / 4, 40); pause(1200); assertTrue("it can be moved", frame().centerY() < box.centerY() - box.height()); shot("63-window-moved", 200)
        phone.findObject(By.descStartsWith("Video $frieren")).click(); playing(); see("Berikutnya")
        outside("from its page", "64-float-page"); playing()

        unfold("Kualitas", "360p"); assertEquals("each quality once", 1, phone.findObjects(By.text("360p")).size); shot("65-qualities", 500)
        outside("with the list open", "66-float-list"); see("360p"); back(); playing()
        use("Layar penuh"); pause(1800); unfold("Kualitas", "360p"); outside("with the side panel open", "67-float-panel"); back(); back(); pause(1500); playing()
        back(); frame(); outside("from another page", "68-float-home"); frame(); press("Tutup video"); assertTrue("closed", phone.wait(Until.gone(By.desc("Tutup video")), 4000))

        tab("Beranda"); tap("Lanjut episode 12"); playing(); tap("Unduh"); see("Unduh episode 12"); assertEquals(1, phone.findObjects(By.text("360p")).size); shot("69-download", 700); tap("240p")
        // The notice is brief, the tile stays
        if (phone.wait(Until.hasObject(By.text("diunduh")), 15_000) != true && !phone.hasObject(By.text("Terunduh")) && !phone.hasObject(By.textContains("Mengunduh"))) lost("no download began")
        // However slow the network is, as long as it moves
        var share = ""; var moved = SystemClock.uptimeMillis()
        while (!phone.hasObject(By.text("Terunduh"))) {
            val now = try { phone.findObject(By.textEndsWith("%"))?.text.orEmpty() } catch (_: StaleObjectException) { share }
            if (now != share) { share = now; moved = SystemClock.uptimeMillis() }
            if (SystemClock.uptimeMillis() - moved > 90_000) lost("the download stands still at $share")
            pause(1000)
        }
        shot("69b-kept", 500)
        val files = shell("find /sdcard/Download/ManifyAnime -type f"); assertTrue("saved as asked: $files", "Download/ManifyAnime/$frieren/Episode 12 ¤ Manify Anime.mp4" in files)
        fake.offline = true; val asked = fake.posted.count { it.first == "streams" }
        leave(); tools.runOnMainSync { Manify.core.store.run { record(history.value.first { it.episode == 19_710_012 }.copy(seconds = 20, length = 300, updated = System.currentTimeMillis())) } } // within the shorter film
        tab("Koleksi"); tap("Unduhan 1"); see("Episode 12, "); shot("69c-collection", 900); tap(frieren); playing(); assertEquals("nothing was asked of the server", asked, fake.posted.count { it.first == "streams" })
        leave(); press("Hapus unduhan $frieren episode 12"); tap("Hapus"); see("Belum ada unduhan"); pause(1500); assertFalse("the file is gone too", "Episode 12" in shell("find /sdcard/Download/ManifyAnime -type f"))
    }

    /** News of a new episode and of a new version, and what only the team sees. */
    @Test fun telling() {
        assumeTrue(part == "telling" || part.isEmpty())
        fun desk() = shell("dumpsys notification --noredact")
        start(signed = true, theme = "light")
        fun look() { var done = false; Manify.core.scope.launch { News.look(context, Manify.core); done = true }; val end = SystemClock.uptimeMillis() + 15_000; while (!done && SystemClock.uptimeMillis() < end) pause(150); assertTrue("it looked", done) }
        look(); assertFalse("what was there all along is no news", "sudah bisa ditonton" in desk())
        fake.newest[1971] = 29; look(); pause(1500); assertTrue("a new one is", "Episode 29 sudah bisa ditonton" in desk())
        phone.openNotification(); see("Episode 29 sudah bisa ditonton"); shot("10a-news", 1500); tap("Episode 29 sudah bisa ditonton"); see("skor"); see("Lanjut episode 12"); shot("10b-from-news", 1500)
        look(); tab("Profil"); tap("Pengaturan"); scrollTo("Kabar episode baru"); shot("10c-settings", 700); tap("Kabar episode baru"); assertFalse(Manify.core.store.news.value); tap("Kabar episode baru"); assertTrue(Manify.core.store.news.value)
        scrollTo("Sudah yang terbaru")
        fake.release = json("version_code" to 999, "version_name" to "9.9.9", "notes" to "Contoh catatan untuk tes.", "download_url" to "https://api-anime.zax.biz.id/keiplay/v1/storage/manify/Manify-Anime-9.9.9.apk", "size_bytes" to 3_300_000)
        tap("Periksa"); see("Versi 9.9.9 sudah ada"); shot("10d-version", 700); back()
        tab("Beranda"); repeat(6) { swipe(-.5) }; see("Versi 9.9.9 sudah ada"); shot("10e-update", 1500); tap("Nanti"); assertTrue("put off", phone.wait(Until.gone(By.textContains("Versi 9.9.9")), 5000))
        fake.role = "developer"; tools.runOnMainSync { Manify.core.refresh("auth/me", 0) }; tab("Profil"); scrollTo("2 laporan menunggu"); shot("10f-staff", 700); tap("2 laporan menunggu"); see("Beli pulsa"); see("Ternyata dia selamat"); shot("10g-reports", 1200)
        under("Beli pulsa", "Hapus pesan").click(); tap("Hapus"); assertEquals("delete", sent("devcp/chat-reports/1").getString("action"))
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
            tab("Beranda"); repeat(5) { swipe(-.5) }; tap("Lanjut episode 12"); playing(); shot("$tag-5player", 1000); back(); shot("$tag-7window", 900); press("Tutup video")
            tab("Koleksi"); tap(frieren); see("skor"); shot("$tag-4detail", 1800); tab("Profil"); repeat(3) { swipe(-.5) }; shot("$tag-6profile", 1200); tap("Pengaturan"); shot("$tag-8settings", 1200); swipe(.6); shot("$tag-9settings"); back()
            scrollTo("Peringkat"); tap("Peringkat"); see("Level 31"); shot("$tag-aranks", 2200); tap("Arga"); see("Kirim pesan"); shot("$tag-bcard", 1500); back(); back(); scrollTo("Teman, 1 permintaan"); tap("Teman, 1 permintaan"); see("Ingin berteman"); shot("$tag-cfriends", 1500); tab("Beranda")
        }
        try {
            shell("wm size 720x1280"); shell("wm density 320"); pause(2000)
            start(signed = true, theme = "light"); stops("50-small")
            shell("settings put system font_scale 1.3"); pause(2500); stops("60-bigtext")
            shell("settings put system font_scale 1.0"); shell("wm size 1600x2560"); shell("wm density 320"); pause(3000); stops("70-tablet")
        } finally { shell("settings put system font_scale 1.0"); shell("wm size reset"); shell("wm density reset") }
    }
}
