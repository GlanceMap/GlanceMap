package com.glancemap.glancemapwearos.core.service.diagnostics

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import com.glancemap.glancemapwearos.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.Executor

/**
 * Foreground location service for [GpsBatchingCheck]. It owns its own watch GPS request (1 s fixes,
 * held for up to [MAX_UPDATE_DELAY_MS]) so the check keeps running with the screen off, and holds no
 * wake lock, so the processor may sleep as it would during a screen-off recording. It never touches
 * LocationService's requests.
 */
class GpsBatchingCheckService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executor { handler.post(it) }
    private val deliveries = ArrayList<GpsBatchingDelivery>()
    private var warmupFixes = 0
    private var warmedUp = false
    private var screenOffAtMs: Long? = null
    private var started = false
    private var stopped = false
    private var job: Job? = null

    private val listener =
        object : LocationListenerCompat {
            override fun onLocationChanged(location: Location) = onFixes(listOf(location))

            override fun onLocationChanged(locations: MutableList<Location>) {
                if (locations.isNotEmpty()) onFixes(locations)
            }
        }

    private val screenReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) {
                val offAt = screenOffAtMs
                when {
                    intent.action == Intent.ACTION_SCREEN_OFF && warmedUp && offAt == null -> beginScreenOff()
                    intent.action != Intent.ACTION_SCREEN_ON || offAt == null -> Unit
                    SystemClock.elapsedRealtime() - offAt >= SCREEN_OFF_DURATION_MS -> finishCheck()
                    else -> end(GpsBatchingCheckFailure.SCREEN_ON_EARLY)
                }
            }
        }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (!started) {
            started = true
            begin()
        }
        return START_NOT_STICKY
    }

    private fun begin() {
        val manager = getSystemService(LocationManager::class.java)
        if (manager == null || !startLocationForeground(this)) {
            end(GpsBatchingCheckFailure.GPS_UNAVAILABLE)
            return
        }
        GpsBatchingCheck.attach { end(GpsBatchingCheckFailure.CANCELLED) }
        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        DebugTelemetry.log(
            GPS_BATCHING_CHECK_TAG,
            "event=check_start manufacturer=${Build.MANUFACTURER} model=${Build.MODEL} sdk=${Build.VERSION.SDK_INT} " +
                "maxUpdateDelayMs=$MAX_UPDATE_DELAY_MS",
        )
        if (requestBatchedGps(manager, executor, listener)) {
            job = scope.launch { run() }
        } else {
            end(GpsBatchingCheckFailure.GPS_UNAVAILABLE)
        }
    }

    override fun onDestroy() {
        end(GpsBatchingCheckFailure.CANCELLED)
        scope.cancel()
        super.onDestroy()
    }

    /** Warm-up, then the screen-off window. Timers here pause while the processor sleeps. */
    private suspend fun run() {
        val warmupStartedAt = SystemClock.elapsedRealtime()
        while (!gpsBatchingWarmupGood(warmupFixes)) {
            if (SystemClock.elapsedRealtime() - warmupStartedAt > WARMUP_TIMEOUT_MS) {
                end(GpsBatchingCheckFailure.POOR_SKY)
                return
            }
            delay(TICK_MS)
        }
        warmedUp = true
        DebugTelemetry.log(
            GPS_BATCHING_CHECK_TAG,
            "event=warmup_result durationMs=${SystemClock.elapsedRealtime() - warmupStartedAt} fixes=$warmupFixes",
        )
        val waitStartedAt = SystemClock.elapsedRealtime()
        if (getSystemService(PowerManager::class.java)?.isInteractive == false) {
            beginScreenOff()
        } else {
            GpsBatchingCheck.publish(GpsBatchingCheckPhase.WAITING_SCREEN_OFF)
            vibrateCheck(this, PROMPT_PATTERN_MS)
        }
        while (!stopped) {
            val offAt = screenOffAtMs
            val now = SystemClock.elapsedRealtime()
            when {
                offAt == null && now - waitStartedAt > SCREEN_OFF_WAIT_MS ->
                    end(GpsBatchingCheckFailure.SCREEN_STAYED_ON)
                offAt != null && now - offAt >= SCREEN_OFF_DURATION_MS -> finishCheck()
                else -> delay(TICK_MS)
            }
        }
    }

    private fun beginScreenOff() {
        screenOffAtMs = SystemClock.elapsedRealtime()
        GpsBatchingCheck.publish(GpsBatchingCheckPhase.SCREEN_OFF)
        DebugTelemetry.log(GPS_BATCHING_CHECK_TAG, "event=screen_off")
    }

    private fun onFixes(locations: List<Location>) {
        val offAt = screenOffAtMs
        if (offAt == null) {
            warmupFixes += locations.size
            return
        }
        val now = SystemClock.elapsedRealtime()
        val fixTimes = locations.map { it.elapsedRealtimeNanos / NANOS_PER_MS }
        deliveries += GpsBatchingDelivery(deliveredAtMs = now, fixAtMs = fixTimes)
        DebugTelemetry.log(
            GPS_BATCHING_CHECK_TAG,
            "event=delivery sinceScreenOffMs=${now - offAt} fixes=${locations.size} " +
                "oldestFixAgeMs=${now - fixTimes.min()}",
        )
        if (now - offAt >= SCREEN_OFF_DURATION_MS) finishCheck()
    }

    private fun finishCheck() {
        val offAt = screenOffAtMs ?: return
        if (stopped) return
        val result =
            classifyScreenOffBatching(
                screenOffAtMs = offAt,
                endAtMs = SystemClock.elapsedRealtime(),
                deliveries = deliveries.toList(),
            )
        GpsBatchingCheck.finish(this, result)
        vibrateCheck(this, DONE_PATTERN_MS)
        stopCheck()
    }

    private fun end(failure: GpsBatchingCheckFailure) {
        if (stopped) return
        GpsBatchingCheck.fail(failure)
        stopCheck()
    }

    @SuppressLint("MissingPermission") // Cleanup must also run after permission revocation; failures are ignored.
    private fun stopCheck() {
        stopped = true
        job?.cancel()
        getSystemService(LocationManager::class.java)?.let { manager ->
            runCatching { LocationManagerCompat.removeUpdates(manager, listener) }
        }
        runCatching { unregisterReceiver(screenReceiver) }
        GpsBatchingCheck.attach(null)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
}

/** Returns false when the request is refused, for example after the permission was revoked. */
@SuppressLint("MissingPermission") // Checked by GpsBatchingCheck.start; a revoked permission fails the check.
private fun requestBatchedGps(
    manager: LocationManager,
    executor: Executor,
    listener: LocationListenerCompat,
): Boolean {
    val request =
        LocationRequestCompat
            .Builder(FIX_INTERVAL_MS)
            .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY)
            .setMinUpdateDistanceMeters(0f)
            .setMaxUpdateDelayMillis(MAX_UPDATE_DELAY_MS)
            .build()
    val requested =
        runCatching {
            LocationManagerCompat.requestLocationUpdates(
                manager,
                LocationManager.GPS_PROVIDER,
                request,
                executor,
                listener,
            )
        }
    return requested.isSuccess
}

private fun startLocationForeground(service: Service): Boolean {
    val notificationManager = service.getSystemService(NotificationManager::class.java)
    val title = service.getString(R.string.settings_gps_batching_check)
    notificationManager?.createNotificationChannel(
        NotificationChannel(NOTIFICATION_CHANNEL_ID, title, NotificationManager.IMPORTANCE_LOW),
    )
    val notification: Notification =
        NotificationCompat
            .Builder(service, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(service.getString(R.string.settings_gps_batching_check_notification))
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .build()
    val started =
        runCatching {
            ServiceCompat.startForeground(
                service,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        }
    return started.isSuccess
}

private fun vibrateCheck(
    context: Context,
    pattern: LongArray,
) {
    val vibrator =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
    if (vibrator?.hasVibrator() == true) {
        runCatching { vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1)) }
    }
}

private const val FIX_INTERVAL_MS = 1_000L
private const val MAX_UPDATE_DELAY_MS = 60_000L
private const val WARMUP_TIMEOUT_MS = 60_000L
private const val SCREEN_OFF_WAIT_MS = 60_000L

/** Long enough for at least two full held batches at [MAX_UPDATE_DELAY_MS]. */
private const val SCREEN_OFF_DURATION_MS = 150_000L
private const val TICK_MS = 1_000L
private const val NANOS_PER_MS = 1_000_000L
private const val NOTIFICATION_ID = 7_431
private const val NOTIFICATION_CHANNEL_ID = "gps_batching_check"
private val PROMPT_PATTERN_MS = longArrayOf(0L, 120L)
private val DONE_PATTERN_MS = longArrayOf(0L, 300L, 150L, 300L)
