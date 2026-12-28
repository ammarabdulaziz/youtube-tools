package app.yttools.android

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import app.yttools.core.JobStatus
import kotlinx.coroutines.*

/** Keeps the app running while the queue has work, and shows its progress in the notification shade. */
class DownloadService : Service() {
    private val scope = MainScope()
    private var lock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val fresh = lock == null
        startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        if (fresh) {
            lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "yttools:queue").apply { acquire(6 * 60 * 60 * 1000L) }
            scope.launch {
                while ((application as ToolsApp).model.activeCount > 0) { getSystemService(NotificationManager::class.java).notify(1, notification()); delay(1000) }
                stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    /** Android 15 ends this service type after six hours a day. Downloads continue while the app is open. */
    override fun onTimeout(startId: Int, fgsType: Int) { stopSelf() }

    private fun notification(): Notification {
        val jobs = (application as ToolsApp).model.jobs.filter { it.active }
        val running = jobs.firstOrNull { it.status == JobStatus.RUNNING }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_stat).setColor(0xFFE66E6E.toInt()).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open)
            .setContentTitle(running?.spec?.title ?: "Getting ready")
            .setContentText(listOfNotNull(running?.stage, running?.speed?.ifEmpty { null }, "${jobs.size - 1} more".takeIf { jobs.size > 1 }).joinToString("  ·  "))
            .setProgress(100, ((running?.progress ?: 0f) * 100).toInt(), running == null).build()
    }

    override fun onDestroy() { scope.cancel(); lock?.takeIf { it.isHeld }?.release(); lock = null; super.onDestroy() }

    companion object {
        private const val CHANNEL = "downloads"
        fun start(c: Context) {
            c.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW))
            // Android refuses this when the app is in the background; the download itself still runs.
            runCatching { c.startForegroundService(Intent(c, DownloadService::class.java)) }
        }
    }
}
