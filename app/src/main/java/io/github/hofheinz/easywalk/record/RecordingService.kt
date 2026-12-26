package io.github.hofheinz.easywalk.record

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.hofheinz.easywalk.EasyWalkApp
import io.github.hofheinz.easywalk.MainActivity
import io.github.hofheinz.easywalk.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Records the walk from the phone's GPS. It runs as a foreground service with a visible notification, so
 * Android keeps it going while the screen is off and the phone is in a pocket.
 */
class RecordingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val fixes = Channel<Location>(Channel.UNLIMITED)
    private var wakeLock: PowerManager.WakeLock? = null
    private var running = false

    // Written out in full: on older Android versions these methods have no default implementation.
    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            fixes.trySend(location)
        }

        override fun onProviderEnabled(provider: String) = Unit

        override fun onProviderDisabled(provider: String) = Unit

        @Deprecated("Only called before Android 10")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (running) return START_STICKY
        createChannels()
        try {
            ServiceCompat.startForeground(
                this, NOTIFICATION_RECORDING, recordingNotification(System.currentTimeMillis()),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
            startGps()
        } catch (_: RuntimeException) {
            // Android refuses this when it restarts the service on its own, or when the permission was taken
            // away. The walk so far is stored, and recording carries on when the app is opened again.
            stopSelf()
            return START_NOT_STICKY
        }
        running = true
        scope.launch { record() }
        return START_STICKY
    }

    @SuppressLint("MissingPermission", "WakelockTimeout")
    private fun startGps() {
        getSystemService(LocationManager::class.java)
            .requestLocationUpdates(LocationManager.GPS_PROVIDER, FIX_INTERVAL_MS, 0f, listener, mainLooper)
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "easywalk:recording")
            .apply { acquire() }
    }

    private suspend fun record() {
        val recorder = (application as EasyWalkApp).recorder
        recorder.startOrResume(System.currentTimeMillis())
        recorder.recording.value?.let { notify(NOTIFICATION_RECORDING, recordingNotification(it.startedAt)) }
        scope.launch {
            for (fix in fixes) recorder.onFix(fix.time, fix.latitude, fix.longitude, if (fix.hasAccuracy()) fix.accuracy else 50f)
        }
        scope.launch {
            // Finishing happens in the app or below. Either way the service ends with the recording.
            recorder.recording.collect { if (it == null) stopSelf() }
        }
        var asked = false
        while (scope.isActive) {
            delay(CHECK_INTERVAL_MS)
            val walk = recorder.recording.value ?: break
            val still = System.currentTimeMillis() - walk.lastMovedAt
            if (still > AUTO_FINISH_MS) {
                recorder.finish(System.currentTimeMillis())
                (application as EasyWalkApp).fillMissingHeights()
                notify(NOTIFICATION_HINT, hint(R.string.notification_auto_finished_title, R.string.notification_auto_finished_text))
            } else if (still > ASK_MS && !asked) {
                asked = true
                notify(NOTIFICATION_HINT, hint(R.string.notification_still_walking_title, R.string.notification_still_walking_text))
            } else if (still < ASK_MS && asked) {
                asked = false
                getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_HINT)
            }
        }
    }

    override fun onDestroy() {
        getSystemService(LocationManager::class.java).removeUpdates(listener)
        wakeLock?.release()
        scope.cancel()
        super.onDestroy()
    }

    private fun createChannels() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_RECORDING, getString(R.string.channel_recording), NotificationManager.IMPORTANCE_LOW),
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_HINT, getString(R.string.channel_hints), NotificationManager.IMPORTANCE_HIGH),
        )
    }

    private fun openApp() = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE,
    )

    private fun recordingNotification(startedAt: Long): Notification =
        NotificationCompat.Builder(this, CHANNEL_RECORDING)
            .setSmallIcon(R.drawable.ic_walk)
            .setContentTitle(getString(R.string.recording_title))
            .setContentText(getString(R.string.notification_recording_text))
            .setWhen(startedAt)
            .setUsesChronometer(true)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openApp())
            .build()

    private fun hint(title: Int, text: Int): Notification =
        NotificationCompat.Builder(this, CHANNEL_HINT)
            .setSmallIcon(R.drawable.ic_walk)
            .setContentTitle(getString(title))
            .setContentText(getString(text))
            .setAutoCancel(true)
            .setContentIntent(openApp())
            .build()

    /** If notifications are switched off this shows nothing. Recording works all the same. */
    private fun notify(id: Int, notification: Notification) =
        getSystemService(NotificationManager::class.java).notify(id, notification)

    companion object {
        private const val CHANNEL_RECORDING = "recording"
        private const val CHANNEL_HINT = "hints"
        private const val NOTIFICATION_RECORDING = 1
        private const val NOTIFICATION_HINT = 2
        private const val FIX_INTERVAL_MS = 2_000L
        private const val CHECK_INTERVAL_MS = 30_000L
        private const val ASK_MS = 20 * 60_000L
        private const val AUTO_FINISH_MS = 60 * 60_000L

        fun start(context: Context) =
            ContextCompat.startForegroundService(context, Intent(context, RecordingService::class.java))

        fun hasGpsPermission(context: Context) =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
}
