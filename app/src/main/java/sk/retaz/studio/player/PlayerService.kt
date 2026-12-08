package sk.retaz.studio.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import sk.retaz.studio.MainActivity
import sk.retaz.studio.R
import sk.retaz.studio.ble.ConnState
import sk.retaz.studio.ble.FairyManager
import sk.retaz.studio.data.Prefs
import java.time.LocalTime

/** Keeps the app alive while effects, clocks or the playlist run (screen may be off). */
class PlayerService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null
    private var updates: Job? = null
    private var scheduler: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            Player.stop()
            FairyManager.disconnect()
            stopSelf()
            return START_NOT_STICKY
        }
        createChannel()
        try {
            ServiceCompat.startForeground(
                this, NOTIF_ID, buildNotification("Spúšťam…"),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0,
            )
        } catch (e: Exception) {
            stopSelf(); return START_NOT_STICKY
        }
        if (Prefs.keepAwake.value && wakeLock == null) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Retaz:player").apply {
                setReferenceCounted(false); acquire()
            }
        }
        if (intent == null) Player.resume(this)
        FairyManager.startWatching()
        updates?.cancel()
        updates = FairyManager.scope.launch {
            combine(Player.current, FairyManager.state, FairyManager.waiting, Player.status) { item, st, w, s ->
                when {
                    s != null -> s
                    st == ConnState.CONNECTED -> item?.title?.let { "Svieti: $it" } ?: "Pripojené k reťazi"
                    st == ConnState.CONNECTING -> "Pripájam sa k reťazi…"
                    w -> "Čakám na reťaz – pripojím sa sám"
                    else -> "Reťaz odpojená"
                }
            }.collect { text ->
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                try { nm.notify(NOTIF_ID, buildNotification(text)) } catch (_: SecurityException) {}
            }
        }
        startScheduler()
        return START_STICKY
    }

    /** Switches the light on/off at the configured times. */
    private fun startScheduler() {
        if (scheduler?.isActive == true) return
        scheduler = FairyManager.scope.launch {
            var lastMinute = -1
            while (true) {
                val s = Prefs.schedule.value
                val now = LocalTime.now().let { it.hour * 60 + it.minute }
                if (s.enabled && now != lastMinute) {
                    lastMinute = now
                    if (now == s.onMinute) {
                        FairyManager.ensureConnected()
                        FairyManager.setPower(true)
                        Prefs.lastShow.value?.let { Player.play(it) }
                    } else if (now == s.offMinute) {
                        Player.stop()
                        FairyManager.ensureConnected()
                        FairyManager.setPower(false)
                    }
                }
                delay(20_000)
            }
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Svetelná reťaz", NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun buildNotification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, PlayerService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Svetelná reťaz")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, "Ukončiť", stop)
            .build()
    }

    override fun onDestroy() {
        updates?.cancel()
        scheduler?.cancel()
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "player"
        private const val NOTIF_ID = 42
        const val ACTION_STOP = "sk.retaz.studio.STOP"

        fun start(context: Context) {
            val i = Intent(context, PlayerService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(i) else context.startService(i)
            }
        }
    }
}
