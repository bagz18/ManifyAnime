package com.zax.manifyanime

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.zax.manifyanime.data.Core
import com.zax.manifyanime.data.Watch
import com.zax.manifyanime.play.Phase
import com.zax.manifyanime.play.Playback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

/** Changing the quality, seen from inside the player: the clock must run on as if nothing happened. */
@RunWith(AndroidJUnit4::class)
class RelayTest {
    private val tools = InstrumentationRegistry.getInstrumentation()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun <T> main(block: () -> T): T { var r: Result<T>? = null; tools.runOnMainSync { r = runCatching(block) }; return r!!.getOrThrow() }
    private lateinit var p: Playback
    private fun state() = main { p.player.let { "${p.phase}, ${p.quality}, turning '${p.turning}', playing ${p.playing}, wants ${it.playWhenReady}, state ${it.playbackState}, held back ${it.playbackSuppressionReason}, at ${it.currentPosition}, error ${it.playerError}" } }
    private fun until(what: String, limit: Long, done: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + limit
        while (!main(done)) { if (SystemClock.elapsedRealtime() > end) fail("$what took longer than $limit ms: ${state()}"); Thread.sleep(40) }
    }

    @Test fun theQualityChangesWithoutABreak() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("part", "") in listOf("member", "relay", ""))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val core = main { Core(context, FakeTransport(tools.context)).apply { store.quality = "360p"; store.migrated = true }.also { Manify.core = it } }
        // Since Android 15 only an app that is on screen may make a sound
        val activity = ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java))
        main { p = Playback(context, core, scope, Watch(1971, "Uji", "", "", 19_710_012, 12, 60, 596)) }
        try {
            until("starting", 40_000) { p.phase == Phase.Ready && p.playing && p.player.currentPosition > 1_500 }
            assertEquals("360p", main { p.quality })
            for (q in listOf("720p", "360p", "720p")) {
                val before = main { p.player }; main { p.choose(q) }
                val t0 = SystemClock.elapsedRealtime(); val from = main { p.player.currentPosition }
                var stops = 0; var worst = 0L; var done = 0L; var looks = 0
                while (done == 0L || SystemClock.elapsedRealtime() - done < 1800) {
                    val now = SystemClock.elapsedRealtime(); assertTrue("$q never came", now - t0 < 45_000)
                    val (at, runs) = main { p.player.currentPosition to p.playing }
                    looks++; if (!runs) stops++
                    worst = maxOf(worst, abs(at - from - (now - t0)))
                    if (done == 0L && main { p.quality == q && p.turning.isEmpty() }) done = now
                    Thread.sleep(30)
                }
                Log.i("Relay", "$q after ${done - t0} ms, $looks looks, $stops stops, furthest from the clock $worst ms")
                assertEquals("it never stands still on the way to $q", 0, stops); assertTrue("no jump on the way to $q: $worst ms", worst < 350)
                assertTrue("another player took over", before !== main { p.player }); assertEquals("one picture is left", 1, main { p.layers.size })
            }
            // While paused the same frame simply turns sharper
            main { p.pause() }; Thread.sleep(400); val still = main { p.player.currentPosition }
            main { p.choose("360p") }; until("changing while paused", 30_000) { p.quality == "360p" && p.turning.isEmpty() }
            assertTrue("the moment stays", abs(main { p.player.currentPosition } - still) < 120); assertTrue("and stays paused", main { !p.player.playWhenReady })
            main { p.play() }; until("carrying on", 8_000) { p.playing }
        } finally { main { p.release() }; activity.close() }
    }
}
