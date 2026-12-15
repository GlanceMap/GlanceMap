package com.glancemap.glancemapcompanionapp.map.recording

import android.annotation.SuppressLint
import android.location.GnssStatus
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.glancemap.glancemapcompanionapp.map.layers.summary

/**
 * Diagnostics-only view of the phone's GNSS engine while the recording or guidance service holds
 * a fused-location request. Fused location may answer from Wi-Fi or cell positions and stop the
 * GNSS chip between sparse requests; these events show when the engine starts, stops and how long
 * its status stream stays silent. It is registered only while diagnostics capture is active, and
 * no recording or guidance decision reads it.
 */
internal class PhoneRecordingGnssMonitor(
    private val locationManager: () -> LocationManager?,
    private val hasFinePermission: () -> Boolean,
    private val captureActive: () -> Boolean,
    private val log: (String) -> Unit,
    private val nowElapsedMs: () -> Long = SystemClock::elapsedRealtime,
) {
    private val throttle = PhoneGnssStatusLogThrottle()
    private var callback: GnssStatus.Callback? = null
    private var locationActive = false
    private var statusSamples = 0

    @Synchronized
    fun onLocationUpdatesChanged(active: Boolean) {
        locationActive = active
        reconcile()
    }

    @Synchronized
    fun onCaptureChanged() {
        reconcile()
    }

    @Synchronized
    fun stop(reason: String) {
        locationActive = false
        unregister(reason)
    }

    private fun reconcile() {
        when {
            !locationActive -> unregister("location_inactive")
            !captureActive() -> unregister("capture_inactive")
            !hasFinePermission() -> unregister("no_fine_permission")
            callback == null -> register()
        }
    }

    @SuppressLint("MissingPermission")
    private fun register() {
        val manager = locationManager() ?: return log("event=gnss_collector_inactive reason=no_location_manager")
        val statusCallback =
            object : GnssStatus.Callback() {
                override fun onStarted() = log("event=gnss_engine_started")

                override fun onStopped() = log("event=gnss_engine_stopped")

                override fun onFirstFix(ttffMillis: Int) {
                    log("event=gnss_first_fix ttffMs=${ttffMillis.coerceAtLeast(0)}")
                }

                override fun onSatelliteStatusChanged(status: GnssStatus) = onStatus(status)
            }
        val registered =
            runCatching { manager.registerGnssStatusCallback(statusCallback, Handler(Looper.getMainLooper())) }
                .getOrDefault(false)
        if (!registered) return log("event=gnss_collector_register_failed")
        callback = statusCallback
        statusSamples = 0
        throttle.reset()
        log("event=gnss_collector_registered")
    }

    private fun unregister(reason: String) {
        val statusCallback = callback ?: return
        runCatching { locationManager()?.unregisterGnssStatusCallback(statusCallback) }
        callback = null
        throttle.reset()
        log("event=gnss_collector_unregistered reason=$reason status_samples=$statusSamples")
    }

    @Synchronized
    private fun onStatus(status: GnssStatus) {
        if (callback == null) return
        statusSamples += 1
        val decision = throttle.onStatus(nowElapsedMs())
        if (!decision.log) return
        log(phoneGnssStatusLine(summarizePhoneGnssStatus(status), decision.silenceMs))
    }
}

internal data class PhoneGnssStatusSummary(
    val visible: Int,
    val used: Int,
    val usedCn0AvgDbHz: Float?,
)

internal data class PhoneGnssStatusLogDecision(
    val log: Boolean,
    val silenceMs: Long? = null,
)

/**
 * Limits status lines to one per [minLogIntervalMs] so a long capture stays within the phone
 * diagnostics buffer, but always logs the first report after a silence of [silenceThresholdMs]:
 * those resumptions are what show the GNSS engine sleeping between sparse fixes.
 */
internal class PhoneGnssStatusLogThrottle(
    private val minLogIntervalMs: Long = PHONE_GNSS_STATUS_LOG_INTERVAL_MS,
    private val silenceThresholdMs: Long = PHONE_GNSS_STATUS_SILENCE_MS,
) {
    private var lastStatusAtMs: Long? = null
    private var lastLoggedAtMs: Long? = null

    fun reset() {
        lastStatusAtMs = null
        lastLoggedAtMs = null
    }

    fun onStatus(nowMs: Long): PhoneGnssStatusLogDecision {
        val silenceMs = lastStatusAtMs?.let { nowMs - it }?.takeIf { it >= silenceThresholdMs }
        val logged = lastLoggedAtMs
        lastStatusAtMs = nowMs
        val log = silenceMs != null || logged == null || nowMs - logged >= minLogIntervalMs
        if (log) lastLoggedAtMs = nowMs
        return PhoneGnssStatusLogDecision(log = log, silenceMs = silenceMs)
    }
}

internal fun phoneGnssStatusLine(
    summary: PhoneGnssStatusSummary,
    silenceMs: Long?,
): String {
    val cn0 = summary.usedCn0AvgDbHz?.let { String.format(java.util.Locale.US, "%.1f", it) } ?: "na"
    return "event=gnss_status visible=${summary.visible} used=${summary.used} used_cn0_avg=$cn0" +
        " silence_before_ms=${silenceMs ?: "na"}"
}

private fun summarizePhoneGnssStatus(status: GnssStatus): PhoneGnssStatusSummary {
    var used = 0
    var cn0Sum = 0f
    var cn0Count = 0
    for (index in 0 until status.satelliteCount) {
        if (!status.usedInFix(index)) continue
        used += 1
        val cn0 = status.getCn0DbHz(index)
        if (cn0.isFinite() && cn0 > 0f) {
            cn0Sum += cn0
            cn0Count += 1
        }
    }
    return PhoneGnssStatusSummary(
        visible = status.satelliteCount,
        used = used,
        usedCn0AvgDbHz = if (cn0Count > 0) cn0Sum / cn0Count else null,
    )
}

private const val PHONE_GNSS_STATUS_LOG_INTERVAL_MS = 5_000L
private const val PHONE_GNSS_STATUS_SILENCE_MS = 5_000L
