package com.glancemap.glancemapwearos.core.service.diagnostics

import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class GpsBatchingCheckPhase {
    IDLE,
    WARMUP,
    WAITING_SCREEN_OFF,
    SCREEN_OFF,
    DONE,
    FAILED,
}

internal enum class GpsBatchingCheckFailure(
    val telemetryValue: String,
) {
    GPS_IN_USE("gps_in_use"),
    NO_PERMISSION("no_fine_permission"),
    GPS_UNAVAILABLE("gps_unavailable"),
    UNSUPPORTED_API("unsupported_api"),
    POOR_SKY("poor_sky"),
    SCREEN_STAYED_ON("screen_stayed_on"),
    SCREEN_ON_EARLY("screen_on_early"),
    CANCELLED("cancelled"),
}

internal data class GpsBatchingCheckSavedResult(
    val verdict: GpsScreenOffBatchingVerdict,
    val maxBatchSize: Int,
    val testedAtEpochMs: Long,
)

internal data class GpsBatchingCheckState(
    val phase: GpsBatchingCheckPhase = GpsBatchingCheckPhase.IDLE,
    val failure: GpsBatchingCheckFailure? = null,
    val lastResult: GpsBatchingCheckSavedResult? = null,
)

/**
 * Diagnostics-only screen-off batching check, started from Debugging settings while nothing else
 * uses GPS. [GpsBatchingCheckService] asks watch GPS for 1 s fixes that may be held for up to a
 * minute, waits for the screen to go off, and reads whether fixes then arrive together. The
 * result is only stored and logged; recording, guidance and navigation do not read it.
 */
internal object GpsBatchingCheck {
    private val _state = MutableStateFlow(GpsBatchingCheckState())
    val state: StateFlow<GpsBatchingCheckState> = _state.asStateFlow()

    /** Set by the running service; stopping it ends the check. */
    @Volatile
    private var stopRunning: (() -> Unit)? = null

    val running: Boolean
        get() = stopRunning != null

    fun loadSavedResult(context: Context) {
        if (_state.value.lastResult != null) return
        _state.value = _state.value.copy(lastResult = GpsBatchingCheckResultStore.read(context.applicationContext))
    }

    /** Must be called on the main thread. */
    fun start(context: Context): Boolean {
        if (running) return false
        val appContext = context.applicationContext
        val manager = appContext.getSystemService(LocationManager::class.java)
        val failure =
            when {
                GpsChipSleepTest.gpsSessionActive || GpsChipSleepTest.running -> GpsBatchingCheckFailure.GPS_IN_USE
                Build.VERSION.SDK_INT < Build.VERSION_CODES.S -> GpsBatchingCheckFailure.UNSUPPORTED_API
                !hasFineLocationPermission(appContext) -> GpsBatchingCheckFailure.NO_PERMISSION
                manager == null || !isGpsProviderEnabled(manager) -> GpsBatchingCheckFailure.GPS_UNAVAILABLE
                else -> null
            }
        if (failure != null) {
            fail(failure)
        } else {
            publish(GpsBatchingCheckPhase.WARMUP)
            ContextCompat.startForegroundService(appContext, Intent(appContext, GpsBatchingCheckService::class.java))
        }
        return failure == null
    }

    fun cancel() {
        stopRunning?.invoke()
    }

    internal fun attach(stop: (() -> Unit)?) {
        stopRunning = stop
    }

    internal fun publish(phase: GpsBatchingCheckPhase) {
        _state.value = _state.value.copy(phase = phase, failure = null)
    }

    internal fun fail(failure: GpsBatchingCheckFailure) {
        DebugTelemetry.log(GPS_BATCHING_CHECK_TAG, "event=check_failed reason=${failure.telemetryValue}")
        _state.value = _state.value.copy(phase = GpsBatchingCheckPhase.FAILED, failure = failure)
    }

    internal fun finish(
        context: Context,
        result: GpsScreenOffBatchingResult,
    ) {
        val saved =
            GpsBatchingCheckSavedResult(
                verdict = result.verdict,
                maxBatchSize = result.maxBatchSize,
                testedAtEpochMs = System.currentTimeMillis(),
            )
        GpsBatchingCheckResultStore.write(context, saved)
        DebugTelemetry.log(GPS_BATCHING_CHECK_TAG, gpsScreenOffBatchingLine(result))
        _state.value = GpsBatchingCheckState(phase = GpsBatchingCheckPhase.DONE, lastResult = saved)
    }
}

internal const val GPS_BATCHING_CHECK_TAG = "GpsBatchingCheck"

/** Last good result on this watch; a failed or stopped check never overwrites it. */
private object GpsBatchingCheckResultStore {
    private const val PREFS = "gps_batching_check"
    private const val KEY_VERDICT = "verdict"
    private const val KEY_MAX_BATCH = "max_batch_size"
    private const val KEY_TESTED_AT = "tested_at_epoch_ms"
    private const val NO_VALUE = -1L

    fun read(context: Context): GpsBatchingCheckSavedResult? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val testedAt = prefs.getLong(KEY_TESTED_AT, NO_VALUE)
        val verdict =
            GpsScreenOffBatchingVerdict.entries.firstOrNull { it.telemetryValue == prefs.getString(KEY_VERDICT, null) }
        return if (testedAt == NO_VALUE || verdict == null) {
            null
        } else {
            GpsBatchingCheckSavedResult(verdict, prefs.getInt(KEY_MAX_BATCH, 0), testedAt)
        }
    }

    fun write(
        context: Context,
        saved: GpsBatchingCheckSavedResult,
    ) {
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_VERDICT, saved.verdict.telemetryValue)
            .putInt(KEY_MAX_BATCH, saved.maxBatchSize)
            .putLong(KEY_TESTED_AT, saved.testedAtEpochMs)
            .apply()
    }
}
