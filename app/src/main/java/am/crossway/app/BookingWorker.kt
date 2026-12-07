package am.crossway.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import com.google.androidbrowserhelper.trusted.LauncherActivity
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

/** About every 15 minutes (Android decides the exact moment): any new booking request → a notification. */
class BookingWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val c = applicationContext
        val rt = Prefs.token(c); if (rt.isEmpty()) return Result.success()
        val since = Prefs.lastSeen(c).ifEmpty { nowIso().also { Prefs.setLast(c, it) } }
        return try {
            val id = Api.idToken(rt)
            val list = Api.newBookings(id, since)
            if (list.isNotEmpty()) {
                val cur = Api.currency()
                list.forEach { notify(c, it, cur) }
                Prefs.setLast(c, list.maxOf { it.createdAt })
            }
            Result.success()
        } catch (e: Api.Expired) {
            expired(c); Prefs.clear(c); cancel(c); Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val CH = "bookings"
        /** the same shape as the site writes (2026-12-07T17:05:09.123Z), so text comparison = time comparison */
        fun nowIso(): String = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(java.time.ZoneOffset.UTC).format(Instant.now())
        private const val WORK = "cw-bookings"

        fun start(c: Context) {
            val req = PeriodicWorkRequestBuilder<BookingWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(c).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, req)
        }
        fun checkNow(c: Context) = WorkManager.getInstance(c).enqueue(OneTimeWorkRequestBuilder<BookingWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
        fun cancel(c: Context) = WorkManager.getInstance(c).cancelUniqueWork(WORK)

        fun channel(c: Context) {
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CH, "Новые брони", NotificationManager.IMPORTANCE_HIGH)
                .apply { description = "Заявка с сайта crossway.am" })
        }

        private fun openAdmin(c: Context, code: Int): PendingIntent {
            val i = Intent(c, LauncherActivity::class.java).apply {
                data = Uri.parse("https://crossway.am/?app=1#admin"); flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            return PendingIntent.getActivity(c, code, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

        private fun allowed(c: Context) = android.os.Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        private fun d(iso: String): String = try {
            LocalDate.parse(iso.take(10)).format(DateTimeFormatter.ofPattern("d MMM", Locale("ru")))
        } catch (e: Exception) { iso }

        private fun money(v: Double, cur: String): String {
            val s = String.format(Locale("ru"), "%,d", Math.round(v)).replace(' ', ' ')
            return if (cur == "$") "$$s" else "$s $cur"
        }

        fun notify(c: Context, b: Api.Booking, cur: String) {
            channel(c); if (!allowed(c)) return
            val title = (if (b.onRequest) "Заявка «под запрос»: " else "Новая бронь: ") + b.name.ifEmpty { "без имени" }
            val text = listOf("${d(b.from)} – ${d(b.to)}", b.car, if (b.total > 0) money(b.total, cur) else "")
                .filter { it.isNotBlank() }.joinToString(" · ")
            val n = NotificationCompat.Builder(c, CH)
                .setSmallIcon(R.drawable.ic_stat_cw).setColor(0xFF1E5EFF.toInt())
                .setContentTitle(title).setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setAutoCancel(true).setContentIntent(openAdmin(c, b.id.hashCode()))
                .build()
            try { NotificationManagerCompat.from(c).notify(b.id.hashCode(), n) } catch (e: SecurityException) {}
        }

        private fun expired(c: Context) {
            channel(c); if (!allowed(c)) return
            val n = NotificationCompat.Builder(c, CH)
                .setSmallIcon(R.drawable.ic_stat_cw).setColor(0xFF1E5EFF.toInt())
                .setContentTitle("Уведомления о бронях выключены")
                .setContentText("Вход устарел. Откройте CrossWay → Ещё → «Уведомления на телефоне».")
                .setAutoCancel(true).setContentIntent(openAdmin(c, 1)).build()
            try { NotificationManagerCompat.from(c).notify(1, n) } catch (e: SecurityException) {}
        }
    }
}
