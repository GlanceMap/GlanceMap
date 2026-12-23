package com.glancemap.glancemapcompanionapp.diagnostics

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
import android.location.GnssStatus
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.glancemap.glancemapcompanionapp.MainActivityMobile
import com.glancemap.glancemapcompanionapp.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val TAG = "PhoneGnss"
private const val SECTION_KEY = "gnss_activity"
private const val CHANNEL_ID = "phone_gnss_capture"
private const val CAPTURE_NOTIFICATION_ID = 7_341
private const val WINDOW_MS = 60_000L

/**
 * Logs how often the phone's GPS chip wakes while another user of it runs, such as the watch recording through
 * the phone's location. It never requests a location and holds no wake lock; it only listens to satellite
 * status, and as a foreground service keeps the battery samples of the same capture coming in the background.
 * It ends with the capture.
 */
class PhoneGnssCaptureService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var captureJob: Job? = null
    private var callback: GnssStatus.Callback? = null
    private var removeStopListener: (() -> Unit)? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        endCapture()
        val sessionId = PhoneDebugCapture.activeSessionId()
        if (sessionId == null || !showNotification()) {
            stopSelf()
        } else {
            beginCapture(sessionId)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        endCapture()
        scope.cancel()
        super.onDestroy()
    }

    private fun beginCapture(sessionId: Long) {
        val counter = PhoneGnssActivityCounter(SystemClock.elapsedRealtime())
        if (!register(counter)) {
            log("event=gnss_activity_unavailable reason=register_failed")
            stopSelf()
            return
        }
        log("event=gnss_activity_start sleep_after_ms=$PHONE_GNSS_SLEEP_AFTER_MS")
        removeStopListener =
            PhoneDebugCapture.addBeforeStopListener {
                if (PhoneDebugCapture.isStopping) logWindow(counter, sessionId)
            }
        captureJob =
            scope.launch {
                launch {
                    while (true) {
                        delay(WINDOW_MS)
                        logWindow(counter, sessionId)
                    }
                }
                PhoneDebugCapture.state.first { !it.active || it.sessionId != sessionId }
                stopSelf()
            }
    }

    private fun endCapture() {
        captureJob?.cancel()
        captureJob = null
        removeStopListener?.invoke()
        removeStopListener = null
        callback?.let { active ->
            runCatching { getSystemService(LocationManager::class.java)?.unregisterGnssStatusCallback(active) }
        }
        callback = null
    }

    @SuppressLint("MissingPermission") // Checked by start; a revoked permission fails the registration.
    private fun register(counter: PhoneGnssActivityCounter): Boolean {
        val statusCallback =
            object : GnssStatus.Callback() {
                override fun onStarted() = counter.onEngineStarted()

                override fun onStopped() = counter.onEngineStopped()

                override fun onSatelliteStatusChanged(status: GnssStatus) {
                    val used = (0 until status.satelliteCount).count(status::usedInFix)
                    counter.onStatus(SystemClock.elapsedRealtime(), used)
                }
            }
        val registered =
            runCatching {
                getSystemService(LocationManager::class.java)
                    ?.registerGnssStatusCallback(statusCallback, Handler(Looper.getMainLooper()))
            }.getOrNull() == true
        if (registered) callback = statusCallback
        return registered
    }

    private fun logWindow(
        counter: PhoneGnssActivityCounter,
        sessionId: Long,
    ) {
        val nowMs = SystemClock.elapsedRealtime()
        PhoneDebugCapture.log(TAG, counter.takeWindowLine(nowMs), expectedSessionId = sessionId)
        PhoneDebugCapture.updateSection(SECTION_KEY, counter.report(nowMs), expectedSessionId = sessionId)
    }

    private fun showNotification(): Boolean =
        runCatching {
            val type =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
            ServiceCompat.startForeground(this, CAPTURE_NOTIFICATION_ID, buildNotification(), type)
        }.onFailure { error ->
            log("event=gnss_activity_unavailable reason=foreground_refused exception=${captureErrorClass(error)}")
        }.isSuccess

    private fun buildNotification(): Notification {
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.debug_capture_gps_chip_channel),
                NotificationManager.IMPORTANCE_LOW,
            )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val open =
            PendingIntent.getActivity(
                this,
                CAPTURE_NOTIFICATION_ID,
                Intent(this, MainActivityMobile::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        return NotificationCompat
            .Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_companionapp_foreground)
            .setContentTitle(getString(R.string.debug_capture_gps_chip_notification_title))
            .setContentText(getString(R.string.debug_capture_gps_chip_notification_text))
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .build()
    }

    companion object {
        fun hasPermission(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED

        /** Call while the app is on screen, where Android allows a location service to start. */
        internal fun start(context: Context) {
            if (!hasPermission(context)) {
                log("event=gnss_activity_unavailable reason=no_fine_permission")
                return
            }
            runCatching { context.startService(Intent(context, PhoneGnssCaptureService::class.java)) }
                .onFailure { error ->
                    log("event=gnss_activity_unavailable reason=start_refused exception=${captureErrorClass(error)}")
                }
        }

        private fun log(message: String) {
            PhoneDebugCapture.log(TAG, message)
        }
    }
}
