package com.glancemap.glancemapwearos.core.service.diagnostics

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.GnssStatus
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.Executor

internal enum class GpsChipTestPhase {
    IDLE,
    WARMUP,
    PROBE,
    BATCHING,
    DONE,
    FAILED,
}

internal enum class GpsChipTestFailure(
    val telemetryValue: String,
) {
    GPS_IN_USE("gps_in_use"),
    NO_PERMISSION("no_fine_permission"),
    GPS_UNAVAILABLE("gps_unavailable"),
    POOR_SKY("poor_sky"),
    INCONCLUSIVE("inconclusive"),
    CANCELLED("cancelled"),
}

internal data class GpsChipTestSavedResult(
    val sleepRange: GpsChipSleepRange,
    val batching: GpsChipBatchingVerdict,
    val testedAtEpochMs: Long,
)

internal data class GpsChipTestState(
    val phase: GpsChipTestPhase = GpsChipTestPhase.IDLE,
    val probeIntervalMs: Long? = null,
    val failure: GpsChipTestFailure? = null,
    val lastResult: GpsChipTestSavedResult? = null,
)

/**
 * Diagnostics-only GPS chip test, run from Debugging settings while nothing else uses GPS.
 * It requests watch GPS at a few intervals to find where the chip starts sleeping between
 * fixes, repeats the first sleeping interval while allowing closer fixes (to tell whether Android
 * or the chip delays delivery), then checks whether 1 s fixes can be batched. The result is only stored and logged;
 * recording, guidance and navigation intervals do not read it.
 */
internal object GpsChipSleepTest {
    private const val TAG = "GpsChipTest"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(GpsChipTestState())
    private var job: Job? = null

    val state: StateFlow<GpsChipTestState> = _state.asStateFlow()

    @Volatile
    var gpsSessionActive = false
        private set

    val running: Boolean
        get() = job?.isActive == true

    /**
     * Set by the activity from recording and guidance state. A session starting mid-test stops
     * the test and the screen-off batching check, so the session's own GPS request is never mixed in.
     */
    fun setGpsSessionActive(active: Boolean) {
        gpsSessionActive = active
        if (active) {
            cancel()
            GpsBatchingCheck.cancel()
        }
    }

    fun loadSavedResult(context: Context) {
        if (_state.value.lastResult != null) return
        _state.value = _state.value.copy(lastResult = GpsChipTestResultStore.read(context.applicationContext))
    }

    /** Must be called on the main thread. */
    fun start(context: Context): Boolean {
        if (running) return false
        val appContext = context.applicationContext
        val manager = appContext.getSystemService(LocationManager::class.java)
        val failure =
            when {
                gpsSessionActive || GpsBatchingCheck.running -> GpsChipTestFailure.GPS_IN_USE
                !hasFineLocationPermission(appContext) -> GpsChipTestFailure.NO_PERMISSION
                manager == null || !isGpsProviderEnabled(manager) -> GpsChipTestFailure.GPS_UNAVAILABLE
                else -> null
            }
        if (failure != null) {
            publish(GpsChipTestPhase.FAILED, failure = failure)
        } else {
            job = scope.launch { run(appContext, checkNotNull(manager)) }
        }
        return failure == null
    }

    fun cancel() {
        job?.cancel()
    }

    private suspend fun run(
        context: Context,
        manager: LocationManager,
    ) {
        val session = GpsChipTestSession(manager)
        try {
            DebugTelemetry.log(
                TAG,
                "event=test_start manufacturer=${Build.MANUFACTURER} model=${Build.MODEL} sdk=${Build.VERSION.SDK_INT}",
            )
            val failure =
                when {
                    !session.open() -> GpsChipTestFailure.GPS_UNAVAILABLE
                    !warmUp(session) -> GpsChipTestFailure.POOR_SKY
                    else -> null
                }
            val range = if (failure == null) probeSleepRange(session) else null
            when {
                failure != null -> publish(GpsChipTestPhase.FAILED, failure = failure)
                range == null -> publish(GpsChipTestPhase.FAILED, failure = GpsChipTestFailure.INCONCLUSIVE)
                else -> finish(context, range, checkBatching(session))
            }
        } catch (cancelled: CancellationException) {
            publish(GpsChipTestPhase.FAILED, failure = GpsChipTestFailure.CANCELLED)
            throw cancelled
        } finally {
            session.close()
        }
    }

    private fun finish(
        context: Context,
        range: GpsChipSleepRange,
        batching: GpsChipBatchingResult,
    ) {
        val saved =
            GpsChipTestSavedResult(
                sleepRange = range,
                batching = batching.verdict,
                testedAtEpochMs = System.currentTimeMillis(),
            )
        GpsChipTestResultStore.write(context, saved)
        DebugTelemetry.log(
            TAG,
            "event=test_result awakeUpToMs=${range.awakeUpToMs ?: "na"} " +
                "sleepsFromMs=${range.sleepsFromMs ?: "na"} sleepFixSpacingMs=${range.sleepFixSpacingMs ?: "na"} " +
                "weakSignal=${range.weakSignal} batching=${batching.verdict.telemetryValue}",
        )
        _state.value = GpsChipTestState(phase = GpsChipTestPhase.DONE, lastResult = saved)
    }

    private suspend fun warmUp(session: GpsChipTestSession): Boolean {
        publish(GpsChipTestPhase.WARMUP, probeIntervalMs = WARMUP_INTERVAL_MS)
        session.request(intervalMs = WARMUP_INTERVAL_MS)
        val startedAt = SystemClock.elapsedRealtime()
        var good = false
        while (!good && SystemClock.elapsedRealtime() - startedAt < WARMUP_TIMEOUT_MS) {
            delay(WARMUP_POLL_MS)
            good = gpsChipWarmupGood(fixCount = session.fixAtMs.size, statusUsed = session.statusUsed)
        }
        DebugTelemetry.log(
            TAG,
            "event=warmup_result good=$good durationMs=${SystemClock.elapsedRealtime() - startedAt} " +
                "fixes=${session.fixAtMs.size} lastUsed=${session.statusUsed.lastOrNull() ?: "na"}",
        )
        return good
    }

    private suspend fun probeSleepRange(session: GpsChipTestSession): GpsChipSleepRange? {
        val results = mutableListOf<GpsChipProbeResult>()
        var interval = nextGpsChipProbeIntervalMs(results)
        while (interval != null) {
            publish(GpsChipTestPhase.PROBE, probeIntervalMs = interval)
            DebugTelemetry.log(TAG, "event=probe_start intervalMs=$interval")
            val result = session.probe(intervalMs = interval)
            DebugTelemetry.log(TAG, gpsChipProbeLine(result) + " engineStops=${session.engineStops}")
            results += result
            interval = nextGpsChipProbeIntervalMs(results)
        }
        val range = gpsChipSleepRange(results)
        // Diagnostics only: if fixes arrive closer together once Android may deliver them every
        // second, the stretched spacing came from delivery rules rather than the chip's schedule.
        range?.sleepsFromMs?.let { sleepsFrom ->
            publish(GpsChipTestPhase.PROBE, probeIntervalMs = sleepsFrom)
            DebugTelemetry.log(TAG, "event=probe_start intervalMs=$sleepsFrom variant=min_update_1s")
            val result = session.probe(intervalMs = sleepsFrom, minUpdateIntervalMs = WARMUP_INTERVAL_MS)
            DebugTelemetry.log(
                TAG,
                gpsChipProbeLine(result) + " engineStops=${session.engineStops} variant=min_update_1s",
            )
        }
        return range
    }

    private suspend fun checkBatching(session: GpsChipTestSession): GpsChipBatchingResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return GpsChipBatchingResult(GpsChipBatchingVerdict.UNSUPPORTED_API, 0, 0, 0)
                .also { DebugTelemetry.log(TAG, gpsChipBatchingLine(it)) }
        }
        publish(GpsChipTestPhase.BATCHING, probeIntervalMs = WARMUP_INTERVAL_MS)
        session.request(intervalMs = WARMUP_INTERVAL_MS, maxUpdateDelayMs = BATCHING_MAX_DELAY_MS)
        session.clear()
        delay(BATCHING_DURATION_MS)
        return classifyGpsChipBatching(session.batchSizes.toList())
            .also { DebugTelemetry.log(TAG, gpsChipBatchingLine(it)) }
    }

    /** Moves to [phase]; FAILED carries [failure] and logs it, other phases clear any failure. */
    private fun publish(
        phase: GpsChipTestPhase,
        probeIntervalMs: Long? = null,
        failure: GpsChipTestFailure? = null,
    ) {
        if (failure != null) DebugTelemetry.log(TAG, "event=test_failed reason=${failure.telemetryValue}")
        _state.value = _state.value.copy(phase = phase, probeIntervalMs = probeIntervalMs, failure = failure)
    }
}

internal fun hasFineLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

internal fun isGpsProviderEnabled(manager: LocationManager): Boolean {
    val enabled = runCatching { manager.isProviderEnabled(LocationManager.GPS_PROVIDER) }
    return enabled.getOrDefault(false)
}

/** Last good result on this watch; a failed or stopped test never overwrites it. */
private object GpsChipTestResultStore {
    private const val PREFS = "gps_chip_test"
    private const val KEY_AWAKE_UP_TO_MS = "awake_up_to_ms"
    private const val KEY_SLEEPS_FROM_MS = "sleeps_from_ms"
    private const val KEY_SLEEP_FIX_SPACING_MS = "sleep_fix_spacing_ms"
    private const val KEY_WEAK_SIGNAL = "weak_signal"
    private const val KEY_BATCHING = "batching"
    private const val KEY_TESTED_AT = "tested_at_epoch_ms"
    private const val NO_VALUE = -1L

    fun read(context: Context): GpsChipTestSavedResult? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val testedAt = prefs.getLong(KEY_TESTED_AT, NO_VALUE)
        if (testedAt == NO_VALUE) return null
        val batching =
            GpsChipBatchingVerdict.entries.firstOrNull { it.telemetryValue == prefs.getString(KEY_BATCHING, null) }
                ?: GpsChipBatchingVerdict.UNKNOWN
        return GpsChipTestSavedResult(
            sleepRange =
                GpsChipSleepRange(
                    awakeUpToMs = prefs.getLong(KEY_AWAKE_UP_TO_MS, NO_VALUE).takeIf { it != NO_VALUE },
                    sleepsFromMs = prefs.getLong(KEY_SLEEPS_FROM_MS, NO_VALUE).takeIf { it != NO_VALUE },
                    sleepFixSpacingMs = prefs.getLong(KEY_SLEEP_FIX_SPACING_MS, NO_VALUE).takeIf { it != NO_VALUE },
                    weakSignal = prefs.getBoolean(KEY_WEAK_SIGNAL, false),
                ),
            batching = batching,
            testedAtEpochMs = testedAt,
        )
    }

    fun write(
        context: Context,
        saved: GpsChipTestSavedResult,
    ) {
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_AWAKE_UP_TO_MS, saved.sleepRange.awakeUpToMs ?: NO_VALUE)
            .putLong(KEY_SLEEPS_FROM_MS, saved.sleepRange.sleepsFromMs ?: NO_VALUE)
            .putLong(KEY_SLEEP_FIX_SPACING_MS, saved.sleepRange.sleepFixSpacingMs ?: NO_VALUE)
            .putBoolean(KEY_WEAK_SIGNAL, saved.sleepRange.weakSignal)
            .putString(KEY_BATCHING, saved.batching.telemetryValue)
            .putLong(KEY_TESTED_AT, saved.testedAtEpochMs)
            .apply()
    }
}

/** Owns the test's own GPS request and status callback; everything runs on the main thread. */
private class GpsChipTestSession(
    private val manager: LocationManager,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executor { handler.post(it) }
    val statusAtMs = ArrayList<Long>()
    val statusUsed = ArrayList<Int>()
    val fixAtMs = ArrayList<Long>()
    private val firstFixTtffMs = ArrayList<Long>()
    val batchSizes = ArrayList<Int>()
    var engineStops = 0
        private set
    private var requested = false

    private val listener =
        object : LocationListenerCompat {
            override fun onLocationChanged(location: Location) = onFixes(listOf(location))

            override fun onLocationChanged(locations: MutableList<Location>) {
                if (locations.isNotEmpty()) onFixes(locations)
            }
        }

    private val statusCallback =
        object : GnssStatus.Callback() {
            override fun onFirstFix(ttffMillis: Int) {
                firstFixTtffMs += ttffMillis.coerceAtLeast(0).toLong()
            }

            override fun onStopped() {
                engineStops += 1
            }

            override fun onSatelliteStatusChanged(status: GnssStatus) {
                statusAtMs += SystemClock.elapsedRealtime()
                statusUsed += (0 until status.satelliteCount).count(status::usedInFix)
            }
        }

    @SuppressLint("MissingPermission") // Checked by GpsChipSleepTest.start.
    fun open(): Boolean {
        val registered = runCatching { manager.registerGnssStatusCallback(statusCallback, handler) }
        return registered.getOrDefault(false)
    }

    @SuppressLint("MissingPermission") // Checked by GpsChipSleepTest.start.
    fun request(
        intervalMs: Long,
        maxUpdateDelayMs: Long = 0L,
        minUpdateIntervalMs: Long? = null,
    ) {
        val builder =
            LocationRequestCompat
                .Builder(intervalMs)
                .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY)
                .setMinUpdateDistanceMeters(0f)
                .setMaxUpdateDelayMillis(maxUpdateDelayMs)
        minUpdateIntervalMs?.let(builder::setMinUpdateIntervalMillis)
        val request = builder.build()
        LocationManagerCompat.requestLocationUpdates(manager, LocationManager.GPS_PROVIDER, request, executor, listener)
        requested = true
    }

    /**
     * Requests [intervalMs], watches one probe window and classifies what the chip did. A sleeping
     * chip is watched longer, until enough fixes arrive to measure their spacing.
     */
    suspend fun probe(
        intervalMs: Long,
        minUpdateIntervalMs: Long? = null,
    ): GpsChipProbeResult {
        request(intervalMs = intervalMs, minUpdateIntervalMs = minUpdateIntervalMs)
        val windowStart = clear()
        delay(gpsChipProbeDurationMs(intervalMs))
        var result = classifyGpsChipProbe(observation(intervalMs, windowStart))
        while (result.wantsMoreFixes && SystemClock.elapsedRealtime() - windowStart < GPS_CHIP_SLEEP_PROBE_MAX_MS) {
            delay(PROBE_EXTEND_POLL_MS)
            result = classifyGpsChipProbe(observation(intervalMs, windowStart))
        }
        return result
    }

    /** Starts a new observation window and returns its start time. */
    fun clear(): Long {
        statusAtMs.clear()
        statusUsed.clear()
        fixAtMs.clear()
        firstFixTtffMs.clear()
        batchSizes.clear()
        engineStops = 0
        return SystemClock.elapsedRealtime()
    }

    fun observation(
        intervalMs: Long,
        windowStartMs: Long,
    ): GpsChipProbeObservation =
        GpsChipProbeObservation(
            intervalMs = intervalMs,
            windowStartMs = windowStartMs,
            windowEndMs = SystemClock.elapsedRealtime(),
            statusAtMs = statusAtMs.toList(),
            statusUsed = statusUsed.toList(),
            fixAtMs = fixAtMs.toList(),
            firstFixTtffMs = firstFixTtffMs.toList(),
        )

    @SuppressLint("MissingPermission") // Cleanup must also run after permission revocation; failures are ignored.
    fun close() {
        if (requested) runCatching { LocationManagerCompat.removeUpdates(manager, listener) }
        runCatching { manager.unregisterGnssStatusCallback(statusCallback) }
    }

    private fun onFixes(locations: List<Location>) {
        batchSizes += locations.size
        locations.forEach { fixAtMs += it.elapsedRealtimeNanos / NANOS_PER_MS }
    }
}

private const val WARMUP_INTERVAL_MS = 1_000L
private const val WARMUP_TIMEOUT_MS = 60_000L
private const val WARMUP_POLL_MS = 1_000L
private const val BATCHING_MAX_DELAY_MS = 30_000L
private const val BATCHING_DURATION_MS = 40_000L
private const val PROBE_EXTEND_POLL_MS = 1_000L
private const val NANOS_PER_MS = 1_000_000L
