package io.github.jxr1j.retroplayer.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.jxr1j.retroplayer.App
import io.github.jxr1j.retroplayer.MainActivity
import io.github.jxr1j.retroplayer.R
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Hält die App wach, bis alle Downloads fertig sind, auch bei gesperrtem Bildschirm. Die Arbeit selbst machen [Downloads]. */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val wakeLock by lazy { getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "yuamp:download") }
    private var watcher: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ServiceCompat.startForeground(this, NOTIFICATION, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        if (!wakeLock.isHeld) wakeLock.acquire(1.hours.inWholeMilliseconds)
        watcher?.cancel()
        watcher = scope.launch {
            (application as App).downloads.all.first { all -> all.values.none { it.state.active } }
            // Mit der Nummer: Kam inzwischen ein neuer Auftrag, läuft der Dienst weiter.
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    /** Android 15 erlaubt höchstens sechs Stunden am Tag. */
    override fun onTimeout(startId: Int, fgsType: Int) = stopSelf()

    override fun onDestroy() {
        scope.cancel()
        if (wakeLock.isHeld) wakeLock.release()
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(getString(R.string.app_name)).setContentText("Musik wird heruntergeladen").setContentIntent(open).setOngoing(true).build()
    }

    companion object {
        private const val CHANNEL = "downloads"
        private const val NOTIFICATION = 2002

        fun start(context: Context) = try {
            ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
        } catch (e: IllegalStateException) {
            // Android lässt den Dienst gerade nicht zu. Der Download läuft trotzdem, solange die App offen ist.
            Log.w("DownloadService", "Kein Dienst", e)
        }
    }
}
