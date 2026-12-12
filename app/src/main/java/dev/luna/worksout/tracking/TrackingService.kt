package dev.luna.worksout.tracking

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
import dev.luna.worksout.MainActivity
import dev.luna.worksout.R
import dev.luna.worksout.ui.activityIconBitmap
import dev.luna.worksout.ui.formatDistance
import dev.luna.worksout.ui.formatDuration
import dev.luna.worksout.ui.typeLabel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Keeps the process alive while a workout is recording and mirrors the live
 * numbers into a notification. All recording logic lives in [Tracker].
 */
class TrackingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watcher: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(Tracker.state.value),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            } else {
                0
            },
        )
        // Location updates can stall if the CPU sleeps between fixes. The lock
        // is held only for the lifetime of the recording service.
        val power = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "luna:recording").apply {
            setReferenceCounted(false)
            acquire(6 * 60 * 60 * 1000L)
        }
        watcher = scope.launch {
            Tracker.state.collect { state ->
                if (state.status == Tracker.Status.IDLE) {
                    stopSelf()
                } else {
                    val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                    manager.notify(NOTIFICATION_ID, buildNotification(state))
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> {
                when (Tracker.state.value.status) {
                    Tracker.Status.RECORDING -> Tracker.pause()
                    Tracker.Status.PAUSED -> Tracker.resume(this)
                    Tracker.Status.IDLE -> stopSelf()
                }
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        watcher?.cancel()
        scope.cancel()
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        super.onDestroy()
    }

    private fun buildNotification(state: Tracker.State): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val paused = state.status == Tracker.Status.PAUSED
        val title = when (state.status) {
            Tracker.Status.PAUSED -> "Workout paused"
            else -> "Recording ${typeLabel(state.type)}"
        }
        val text = if (state.status == Tracker.Status.IDLE) {
            "Ready"
        } else {
            "${formatDistance(state.distanceM)} · ${formatDuration(state.elapsedMs)}"
        }
        val toggle = PendingIntent.getService(
            this,
            1,
            Intent(this, TrackingService::class.java).setAction(ACTION_TOGGLE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_route)
            .setLargeIcon(activityIconBitmap(this, state.type, state.gender, 96, background = true))
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .addAction(
                if (paused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
                if (paused) "Resume" else "Pause",
                toggle,
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun createChannel() {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.recording_channel),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = getString(R.string.recording_channel_description)
                    setShowBadge(false)
                },
            )
        }
    }

    companion object {
        const val ACTION_TOGGLE = "dev.luna.worksout.action.TOGGLE"
        private const val CHANNEL_ID = "recording"
        private const val NOTIFICATION_ID = 41
    }
}
