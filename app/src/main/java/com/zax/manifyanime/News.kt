package com.zax.manifyanime

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import com.zax.manifyanime.data.Arrival
import com.zax.manifyanime.data.Core
import com.zax.manifyanime.data.arrivals
import com.zax.manifyanime.data.marked
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** Looks every few hours whether the anime someone follows have a new episode. Android chooses the moment, so that it costs next to no battery. */
class NewsJob : JobService() {
    private var work: Job? = null
    override fun onStartJob(params: JobParameters): Boolean {
        work = Manify.core.scope.launch {
            val again = try { News.look(applicationContext, Manify.core); false } catch (e: CancellationException) { throw e } catch (_: Exception) { true }
            jobFinished(params, again)
        }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean { work?.cancel(); return true }
}

object News {
    private const val JOB = 71
    private const val CHANNEL = "episodes"
    private const val GROUP = "new-episodes"
    const val ANIME = "anime"
    private val every = TimeUnit.HOURS.toMillis(4)

    /** Keeps one look scheduled while it is wanted, and none otherwise. */
    fun plan(context: Context, wanted: Boolean) {
        val jobs = context.getSystemService(JobScheduler::class.java)
        if (!wanted) { jobs.cancel(JOB); return }
        if (jobs.getPendingJob(JOB)?.intervalMillis == every) return
        runCatching {
            jobs.schedule(JobInfo.Builder(JOB, ComponentName(context, NewsJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(every).setPersisted(true).build())
        }
    }

    /** Whether Android lets the app say anything at all. */
    fun allowed(context: Context) = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    /** From Android 13 on a person has to agree first. */
    fun mustAsk(context: Context) = Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    /** Takes note of where newly followed anime stand, so that the next episode is news and the present one is not. */
    suspend fun learn(core: Core) {
        val fresh = core.store.follows().filter { it !in core.store.marks() }
        if (fresh.isNotEmpty()) core.store.mark(marked(core.store.marks(), ask(core, fresh)))
    }
    suspend fun look(context: Context, core: Core) {
        if (!core.store.news.value) return
        val now = ask(core, core.store.follows()); val known = core.store.marks()
        val news = arrivals(known, now, core.store.watched.value + core.store.history.value.map { it.episode })
        core.store.mark(marked(known, now))
        if (news.isNotEmpty() && allowed(context)) tell(context, news)
    }
    private suspend fun ask(core: Core, ids: List<Int>) = if (ids.isEmpty()) emptyList() else Arrival.list(core.net.call("manify/news?ids=" + ids.joinToString(",")))

    @SuppressLint("NotificationPermission", "MissingPermission") // asked by look(), and Android drops it silently otherwise
    private suspend fun tell(context: Context, news: List<Arrival>) {
        val desk = context.getSystemService(NotificationManager::class.java)
        desk.createNotificationChannel(NotificationChannel(CHANNEL, "Episode baru", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Kabar episode baru dari anime yang kamu simpan atau tonton" })
        fun base() = Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.notice).setColor(0xFF0F62F0.toInt()).setGroup(GROUP).setAutoCancel(true)
        for (a in news.take(6)) {
            val w = a.watch
            desk.notify(GROUP, w.anime, base().setContentTitle(w.title).setContentText("Episode ${w.number} sudah bisa ditonton").setLargeIcon(poster(context, w.poster)).setContentIntent(open(context, w.anime)).build())
        }
        if (news.size > 1) {
            val lines = Notification.InboxStyle().also { s -> news.take(6).forEach { s.addLine("${it.watch.title}, episode ${it.watch.number}") } }
            desk.notify(GROUP, 0, base().setContentTitle("${news.size} anime punya episode baru").setContentText(news.take(3).joinToString(", ") { it.watch.title }).setStyle(lines).setGroupSummary(true).setContentIntent(open(context, 0)).build())
        }
    }
    private fun open(context: Context, anime: Int) = PendingIntent.getActivity(
        context, anime, Intent(context, MainActivity::class.java).putExtra(ANIME, anime).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    /** The upper square of the poster, where the faces are. */
    private suspend fun poster(context: Context, url: String): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val whole = (SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(url).size(256, 384).build()) as SuccessResult).image.toBitmap()
            val side = minOf(whole.width, whole.height); Bitmap.createBitmap(whole, 0, 0, side, side)
        }.getOrNull()
    }
}
