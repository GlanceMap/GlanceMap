package com.glancemap.glancemapcompanionapp.diagnostics

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingSessionStore
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingUiState
import com.glancemap.trailcore.recording.RecordingSessionPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

internal const val PHONE_BATTERY_TAG = "PhoneBattery"
internal const val PHONE_BATTERY_SAMPLE_INTERVAL_MS = 60_000L
private const val PREFS = "phone_battery_telemetry"
private const val KEY_BATTERY_ONLY = "battery_only"
private const val SECTION_KEY = "battery"
private const val TENTHS = 10.0
private const val MS_PER_HOUR = 3_600_000.0
private const val UAH_PER_MAH = 1_000.0

/**
 * Battery-only capture, like the watch's battery benchmark: while a capture runs in this mode the phone
 * samples its battery every [PHONE_BATTERY_SAMPLE_INTERVAL_MS] (and when recording starts, pauses or
 * stops), and the detailed telemetry that costs power itself (frame timing, compass trace) stays off.
 * Each `event=battery_sample` line carries the recording state, GPS profile and GPS interval so recording
 * settings can be compared; a `Battery` report section keeps the running drain summary. Samples need the
 * CPU awake, so they stretch while the phone sleeps; the summary uses the first and last sample, which
 * stays correct across the gaps.
 *
 * Any other capture gets the same reading as `event=phone_state`, without the drain summary: a hot phone or battery
 * saver slows every screen, so smoothness captures can only be compared with these known.
 */
internal object PhoneBatteryTelemetry {
    private val batteryOnlyFlow = MutableStateFlow(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var context: Context? = null
    private var summary: PhoneBatterySummary? = null
    private var summarySessionId: Long? = null
    private var sampledSessionId: Long? = null
    private var previousCpuMs = -1L

    val batteryOnly: StateFlow<Boolean> = batteryOnlyFlow.asStateFlow()

    fun isBatteryOnly(): Boolean = batteryOnlyFlow.value

    /** Restores the mode and samples while a capture runs; call once with the app context. */
    fun install(appContext: Context) {
        synchronized(this) {
            if (context != null) return
            context = appContext
        }
        batteryOnlyFlow.value = prefs(appContext).getBoolean(KEY_BATTERY_ONLY, false)
        PhoneGpsChipTracking.restore(appContext)
        scope.launch {
            combine(PhoneDebugCapture.state.map { it.active }, batteryOnlyFlow, ::Pair)
                .distinctUntilChanged()
                .collectLatest { (active, batteryOnly) ->
                    if (active) sampleWhileActive(appContext, batteryOnly)
                }
        }
        scope.launch {
            PhoneRecordingSessionStore.state
                .map { it.recordingToken() }
                .distinctUntilChanged()
                .collect { if (isSamplingBatteryOnly()) sample(appContext, reason = "rec_$it") }
        }
    }

    /** The mode applies to captures started afterwards; the dialog only offers it with no capture running. */
    fun setBatteryOnly(enabled: Boolean) {
        val appContext = context ?: return
        if (PhoneDebugCapture.isActive() || batteryOnlyFlow.value == enabled) return
        batteryOnlyFlow.value = enabled
        prefs(appContext).edit().putBoolean(KEY_BATTERY_ONLY, enabled).apply()
    }

    private fun isSamplingBatteryOnly(): Boolean = batteryOnlyFlow.value && PhoneDebugCapture.isActive()

    private suspend fun sampleWhileActive(
        appContext: Context,
        batteryOnly: Boolean,
    ) {
        if (batteryOnly) {
            PhoneDebugCapture.log(
                PHONE_BATTERY_TAG,
                "event=battery_mode_start interval_s=${PHONE_BATTERY_SAMPLE_INTERVAL_MS / 1_000}",
            )
            if (PhoneGpsChipTracking.enabled.value) PhoneGnssCaptureService.start(appContext)
        }
        // Periodic map checkpoints call the same listeners every 5 s; only the capture's stop adds a sample.
        val removeListener =
            PhoneDebugCapture.addBeforeStopListener {
                if (PhoneDebugCapture.isStopping) sample(appContext, reason = "stop")
            }
        try {
            sample(appContext, reason = "start")
            while (scope.isActive) {
                delay(PHONE_BATTERY_SAMPLE_INTERVAL_MS)
                sample(appContext, reason = "periodic")
            }
        } finally {
            removeListener()
        }
    }

    @Synchronized
    private fun sample(
        appContext: Context,
        reason: String,
    ) {
        val sessionId = PhoneDebugCapture.activeSessionId() ?: return
        val reading = readBattery(appContext)
        val batteryOnly = isBatteryOnly()
        val cpuMs = Process.getElapsedCpuTime()
        val cpuDeltaMs = previousCpuMs.takeIf { it >= 0L && sampledSessionId == sessionId }?.let { cpuMs - it }
        previousCpuMs = cpuMs
        sampledSessionId = sessionId
        PhoneDebugCapture.log(
            PHONE_BATTERY_TAG,
            phoneBatteryLine(batteryOnly, reason, reading, cpuDeltaMs, PhoneRecordingSessionStore.state.value),
            expectedSessionId = sessionId,
        )
        if (batteryOnly) updateSummary(sessionId, reading)
    }

    private fun updateSummary(
        sessionId: Long,
        reading: PhoneBatteryReading,
    ) {
        if (summarySessionId != sessionId) {
            summarySessionId = sessionId
            summary = PhoneBatterySummary()
        }
        val current = summary ?: return
        current.add(reading)
        PhoneDebugCapture.updateSection(SECTION_KEY, current.report(), expectedSessionId = sessionId)
    }

    private fun readBattery(appContext: Context): PhoneBatteryReading {
        val battery = appContext.getSystemService(BatteryManager::class.java)
        val power = appContext.getSystemService(PowerManager::class.java)
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val intent = runCatching { appContext.registerReceiver(null, filter) }.getOrNull()
        val temperature = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        return PhoneBatteryReading(
            elapsedMs = SystemClock.elapsedRealtime(),
            levelPct = if (level >= 0 && scale > 0) level * 100.0 / scale else null,
            plugged = (intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0,
            temperatureC = temperature?.takeIf { it != Int.MIN_VALUE }?.div(TENTHS),
            voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)?.takeIf { it > 0 },
            currentNowUa = battery?.property(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW),
            chargeCounterUah = battery?.property(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)?.takeIf { it > 0 },
            screenOn = power?.isInteractive,
            powerSave = power?.isPowerSaveMode,
            thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) power?.currentThermalStatus else null,
        )
    }

    private fun BatteryManager.property(id: Int): Int? = getIntProperty(id).takeIf { it != Int.MIN_VALUE && it != 0 }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

internal fun phoneBatteryLine(
    batteryOnly: Boolean,
    reason: String,
    reading: PhoneBatteryReading,
    cpuDeltaMs: Long?,
    recording: PhoneRecordingUiState,
): String =
    "event=${if (batteryOnly) "battery_sample" else "phone_state"} reason=$reason ${reading.describe()} " +
        "proc_cpu_delta_ms=${cpuDeltaMs ?: "na"} " +
        "rec=${recording.recordingToken()} gps_profile=${recording.settings.gpsUsageProfile} " +
        "gps_interval_s=${recording.locationIntervalMillis?.div(1_000) ?: "na"}"

private fun PhoneRecordingUiState.recordingToken(): String =
    when {
        !isActive -> "off"
        session.phase == RecordingSessionPhase.RECORDING -> "on"
        else -> session.phase.name.lowercase()
    }

/** One battery reading; null fields are values the phone does not report. */
internal data class PhoneBatteryReading(
    val elapsedMs: Long,
    val levelPct: Double?,
    val plugged: Boolean,
    val temperatureC: Double? = null,
    val voltageMv: Int? = null,
    val currentNowUa: Int? = null,
    val chargeCounterUah: Int? = null,
    val screenOn: Boolean? = null,
    val powerSave: Boolean? = null,
    val thermal: Int? = null,
) {
    fun describe(): String =
        "level=${levelPct?.roundToInt() ?: "na"} plugged=$plugged temp_c=${temperatureC ?: "na"} " +
            "volt_mv=${voltageMv ?: "na"} current_ua=${currentNowUa ?: "na"} " +
            "charge_uah=${chargeCounterUah ?: "na"} screen_on=${screenOn ?: "na"} " +
            "saver=${powerSave ?: "na"} thermal=${thermal ?: "na"}"
}

/** Drain from the first to the latest reading of one capture; charging time makes the result invalid. */
internal class PhoneBatterySummary {
    private var first: PhoneBatteryReading? = null
    private var last: PhoneBatteryReading? = null
    private var samples = 0
    private var pluggedSamples = 0
    private var screenOnSamples = 0

    fun add(reading: PhoneBatteryReading) {
        if (first == null) first = reading
        last = reading
        samples += 1
        if (reading.plugged) pluggedSamples += 1
        if (reading.screenOn == true) screenOnSamples += 1
    }

    fun report(): String {
        val start = first
        val end = last
        return if (start == null || end == null) "" else report(start, end)
    }

    private fun report(
        start: PhoneBatteryReading,
        end: PhoneBatteryReading,
    ): String {
        val hours = (end.elapsedMs - start.elapsedMs) / MS_PER_HOUR
        val levelDrop = if (start.levelPct != null && end.levelPct != null) start.levelPct - end.levelPct else null
        val mahUsed =
            if (start.chargeCounterUah != null && end.chargeCounterUah != null) {
                (start.chargeCounterUah - end.chargeCounterUah) / UAH_PER_MAH
            } else {
                null
            }
        return buildString {
            appendLine("Battery")
            appendLine("Samples: $samples (screen on $screenOnSamples, charging $pluggedSamples)")
            appendLine("Valid: ${pluggedSamples == 0}")
            appendLine("DurationMin: ${(hours * 60).roundToInt()}")
            appendLine("LevelPct: ${start.levelPct?.roundToInt() ?: "na"} -> ${end.levelPct?.roundToInt() ?: "na"}")
            appendLine("DropPctPerHour: ${perHour(levelDrop, hours)}")
            appendLine("UsedMah: ${mahUsed?.let { "%.1f".format(Locale.ROOT, it) } ?: "na"}")
            appendLine("AvgMa: ${perHour(mahUsed, hours)}")
        }.trimEnd()
    }

    private fun perHour(
        value: Double?,
        hours: Double,
    ): String = if (value == null || hours <= 0.0) "na" else "%.1f".format(Locale.ROOT, value / hours)
}
