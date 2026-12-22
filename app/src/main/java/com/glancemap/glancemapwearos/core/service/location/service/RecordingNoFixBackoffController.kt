package com.glancemap.glancemapwearos.core.service.location.service

import android.os.SystemClock
import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
import com.glancemap.glancemapwearos.core.service.location.config.TELEMETRY_TAG
import com.glancemap.glancemapwearos.core.service.location.model.LocationScreenState
import com.glancemap.glancemapwearos.core.service.location.model.isInteractive
import com.glancemap.glancemapwearos.core.service.location.policy.LocationSourceMode
import com.glancemap.glancemapwearos.core.service.location.policy.NavigationRuntimeDemandReason
import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal data class RecordingNoFixConditions(
    val runtimeReason: String,
    val screenState: LocationScreenState,
    val sourceMode: LocationSourceMode,
)

internal fun isRecordingRuntimeReason(reason: String): Boolean =
    reason == NavigationRuntimeDemandReason.RECORDING ||
        reason == NavigationRuntimeDemandReason.RECORDING_AUTO_PAUSED ||
        reason == NavigationRuntimeDemandReason.RECORDING_GUIDANCE

/** Owns the no-fix clock of the running recording and decides when its GPS request slows down. */
internal class RecordingNoFixBackoffController(
    private val scope: CoroutineScope,
    private val conditions: () -> RecordingNoFixConditions,
    private val lastAcceptedFixAtElapsedMs: () -> Long,
    private val requestLocationUpdate: () -> Unit,
    private val elapsedRealtimeMs: () -> Long = SystemClock::elapsedRealtime,
) {
    @Volatile var enabled: Boolean = SettingsRepository.DEFAULT_RECORDING_NO_FIX_BACKOFF_ENABLED

    /** When the current no-fix clock started: recording start, a source change or a fix. */
    @Volatile private var clockStartElapsedMs: Long = 0L

    @Volatile private var clockSource: LocationSourceMode? = null

    @Volatile private var applied: Boolean = false

    private var checkJob: Job? = null

    fun onRuntimeReasonChanged(
        previousReason: String,
        currentReason: String,
    ) {
        if (!isRecordingRuntimeReason(currentReason)) {
            checkJob?.cancel()
            checkJob = null
            clockStartElapsedMs = 0L
            clockSource = null
            applied = false
        } else if (!isRecordingRuntimeReason(previousReason)) {
            clockStartElapsedMs = elapsedRealtimeMs()
            clockSource = conditions().sourceMode
            scheduleCheck()
        }
    }

    /**
     * A fix ends any back-off at once and restarts the no-fix clock. The clock moves before the
     * request refresh runs on another thread, because the callers record the last accepted fix
     * time only after this returns.
     */
    fun onFixAccepted() {
        if (clockStartElapsedMs <= 0L) return
        clockStartElapsedMs = elapsedRealtimeMs()
        if (applied) requestLocationUpdate()
        scheduleCheck()
    }

    /** The recording interval to request now, slowed while the back-off applies. */
    fun requestIntervalMs(intervalMs: Long): Long = recordingIntervalWithNoFixBackoffMs(intervalMs, isActive())

    /**
     * Whether this request should use the back-off; logs when that changes. A source change (for
     * example Auto falling back to watch GPS) restarts the clock so the new source gets a full
     * search first.
     */
    private fun isActive(): Boolean {
        val (reason, screen, source) = conditions()
        if (clockStartElapsedMs > 0L && source != clockSource) {
            clockSource = source
            clockStartElapsedMs = elapsedRealtimeMs()
            scheduleCheck()
        }
        val nowElapsedMs = elapsedRealtimeMs()
        val active =
            isRecordingNoFixBackoffActive(
                RecordingNoFixBackoffInput(
                    enabled = enabled,
                    recordingWithoutGuidance =
                        reason == NavigationRuntimeDemandReason.RECORDING ||
                            reason == NavigationRuntimeDemandReason.RECORDING_AUTO_PAUSED,
                    screenInteractive = screen.isInteractive,
                    watchGpsSource = source == LocationSourceMode.WATCH_GPS,
                    nowElapsedMs = nowElapsedMs,
                    noFixSinceElapsedMs = noFixSinceElapsedMs(),
                ),
            )
        if (active != applied) {
            applied = active
            DebugTelemetry.log(
                TELEMETRY_TAG,
                "event=recording_no_fix_backoff active=$active " +
                    "noFixMs=${nowElapsedMs - noFixSinceElapsedMs()} source=${source.telemetryValue} " +
                    "screenState=${screen.name}",
            )
        }
        return active
    }

    /** Wakes the request logic once the no-fix period has run out; fixes push the deadline on. */
    @Synchronized
    private fun scheduleCheck() {
        if (checkJob?.isActive == true) return
        checkJob =
            scope.launch {
                while (clockStartElapsedMs > 0L) {
                    val remainingMs =
                        noFixSinceElapsedMs() + RECORDING_NO_FIX_BACKOFF_AFTER_MS - elapsedRealtimeMs()
                    if (remainingMs <= 0L) {
                        requestLocationUpdate()
                        break
                    }
                    delay(remainingMs)
                }
            }
    }

    private fun noFixSinceElapsedMs(): Long = maxOf(clockStartElapsedMs, lastAcceptedFixAtElapsedMs())
}
