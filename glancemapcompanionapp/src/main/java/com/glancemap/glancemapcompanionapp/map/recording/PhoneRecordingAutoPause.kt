package com.glancemap.glancemapcompanionapp.map.recording

import android.location.Location
import android.os.SystemClock
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.recording.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.reflect.KMutableProperty0

/** What [PhoneRecordingAutoPause] uses from the recording service: its own scope, lock, gates and state. */
internal data class PhoneRecordingAutoPauseHost(
    val scope: CoroutineScope,
    val lock: Mutex,
    val sessionLifecycle: RecordingSessionLifecycle,
    val fixQualityGate: RecordingFixQualityGate,
    val movementGate: RecordingMovementConfidenceGate,
    val callbackGapTracker: RecordingCallbackGapTracker,
    val settings: () -> PhoneRecordingSettings,
    val profile: () -> PhoneActivityProfile,
    val effectiveIntervalMillis: () -> Long,
    val activeGeneration: () -> Long,
    val autoPauseStartedAtElapsedRealtimeMillis: KMutableProperty0<Long?>,
    val lastSensorStepCount: KMutableProperty0<Int?>,
    val lastAcceptedElapsedRealtimeMillis: KMutableProperty0<Long?>,
    val canMonitorAutoResume: (RecordingSessionLifecycleState) -> Boolean,
    val flushTrackTail: (PhoneRecordingUiState) -> PhoneRecordingUiState,
    val publish: (PhoneRecordingUiState) -> Unit,
    val updateNotification: () -> Unit,
    val startLocationUpdates: () -> Unit,
    val scheduleAutoPauseCadenceChange: () -> Unit,
    val clearAutoPauseCadence: () -> Unit,
    val persistDraftNow: suspend () -> Unit,
    val persistDraftSoon: () -> Unit,
    /** Feeds a buffered fix back through recording after a step-confirmed resume. */
    val replayLocation: suspend (Location, generation: Long, intervalMillis: Long, receivedElapsedMillis: Long) -> Unit,
    val log: (String) -> Unit,
)

/**
 * Decides when a recording pauses and resumes by itself: stop windows from GPS fixes, bike stillness when GPS goes
 * quiet, movement windows and step evidence for resuming, and the replay of fixes buffered while paused. The
 * service calls it under its location lock and keeps the auto-pause GPS cadence and the session draft.
 */
internal class PhoneRecordingAutoPause(
    private val host: PhoneRecordingAutoPauseHost,
) {
    val autoResumeRecovery = RecordingAutoResumeRecoveryBuffer<BufferedPhoneRecordingLocation>()
    val stationaryWindow = RecordingGpsConfirmationWindow()
    private val stillnessEvidence = PhoneStillnessEvidence()
    private val stopEvidence = PhoneAutoPauseStopEvidence()
    private var stillnessCheckJob: Job? = null
    val movingWindow = RecordingGpsConfirmationWindow()
    val stepResumeEvidence = RecordingStepResumeEvidence()
    var stationaryAnchor: GeoPoint? = null
    var lastStepMotionElapsedMillis = Long.MIN_VALUE

    private var autoPauseStartedAtElapsedRealtimeMillis by host.autoPauseStartedAtElapsedRealtimeMillis
    private var lastSensorStepCount by host.lastSensorStepCount
    private var lastAcceptedElapsedRealtimeMillis by host.lastAcceptedElapsedRealtimeMillis
    private val serviceScope get() = host.scope
    private val locationLock get() = host.lock
    private val sessionLifecycle get() = host.sessionLifecycle
    private val fixQualityGate get() = host.fixQualityGate
    private val movementGate get() = host.movementGate
    private val callbackGapTracker get() = host.callbackGapTracker
    private val settings get() = host.settings()
    private val profile get() = host.profile()
    private val effectiveIntervalMillis get() = host.effectiveIntervalMillis()
    private val activeLocationGeneration get() = host.activeGeneration()
    private val canMonitorAutoResume get() = host.canMonitorAutoResume
    private val flushTrackTail get() = host.flushTrackTail
    private val publish get() = host.publish
    private val updateNotification get() = host.updateNotification
    private val startLocationUpdates get() = host.startLocationUpdates
    private val scheduleAutoPauseCadenceChange get() = host.scheduleAutoPauseCadenceChange
    private val clearAutoPauseCadence get() = host.clearAutoPauseCadence
    private val persistDraftNow get() = host.persistDraftNow
    private val persistDraftSoon get() = host.persistDraftSoon
    private val replayLocation get() = host.replayLocation
    private val logEvent get() = host.log

    @Suppress("ReturnCount")
    suspend fun shouldAutoPause(
        current: PhoneRecordingUiState,
        point: RecordingPoint,
        elapsedMillis: Long,
    ): Boolean {
        if (!current.session.acceptsFixes ||
            settings.autoPauseMode(profile) == RecordingSettings.RECORDING_AUTO_PAUSE_OFF
        ) {
            return false
        }
        val started = current.session.startedAtMillis ?: return false
        if (System.currentTimeMillis() - started < AUTO_PAUSE_GRACE_MILLIS || current.points.size < 2) return false
        val bike = profile == PhoneActivityProfile.BIKE
        val check = stopCheck(point, current.points.last(), elapsedMillis, bike)
        if (!check.stationary) {
            stationaryWindow.observe(elapsedMillis, false, effectiveIntervalMillis)
            stationaryAnchor = null
            stopEvidence.observe(elapsedMillis, check, stopWindowMillis = null)?.let(logEvent)
            if (bike) {
                bikeStillnessLine(check, stillnessEvidence.stillSinceElapsedMillis != null, ::clearStillnessEvidence)
                    ?.let(logEvent)
            }
            return false
        }
        stationaryAnchor = stationaryAnchor ?: point.location
        if (bike && stillnessEvidence.observeStill(elapsedMillis)) {
            logEvent("auto_pause_still_started ${check.motion()}")
            scheduleStillnessCheck()
        }
        val windowMillis = stationaryWindow.observe(elapsedMillis, true, effectiveIntervalMillis)
        val stationaryDurationMillis = windowMillis?.takeIf { it >= requiredStopMillis(bike) }
        val confirming = stationaryDurationMillis != null
        stopEvidence.observe(elapsedMillis, check, windowMillis, confirming)?.let(logEvent)
        if (stationaryDurationMillis != null) {
            applyAutoPause(current, stationaryDurationMillis, elapsedMillis, reason = "window")
            return true
        }
        // Sparse still fixes keep restarting the window; the evidence still confirms the stop.
        val stillDurationMillis = stillnessEvidence.confirmedDurationAt(elapsedMillis)?.takeIf { bike } ?: return false
        applyAutoPause(current, stillDurationMillis, elapsedMillis, reason = "stillness")
        return true
    }

    /**
     * Classifies one fix for the stop window, in the order the checks have always run: fresh hike steps, accuracy,
     * then distance to the last saved point and to the stop anchor, then speed. A gap in the window drops the anchor.
     */
    @Suppress("ReturnCount")
    private fun stopCheck(
        point: RecordingPoint,
        previous: RecordingPoint,
        elapsedMillis: Long,
        bike: Boolean,
    ): PhoneAutoPauseStopCheck {
        if (!bike && elapsedMillis - lastStepMotionElapsedMillis in 0L..15_000L) {
            return PhoneAutoPauseStopCheck(PhoneAutoPauseStopReason.FRESH_STEPS)
        }
        val accuracy =
            point.accuracyMeters?.takeIf { it.isFinite() && it >= 0f }
                ?: return PhoneAutoPauseStopCheck(PhoneAutoPauseStopReason.NO_ACCURACY)
        if (accuracy > (if (bike) BIKE_AUTO_PAUSE_MAX_ACCURACY else HIKE_AUTO_PAUSE_MAX_ACCURACY)) {
            return PhoneAutoPauseStopCheck(PhoneAutoPauseStopReason.POOR_ACCURACY, accuracyMeters = accuracy)
        }
        val distance = recordingHaversineMeters(previous.location, point.location)
        val radius =
            max(
                if (bike) BIKE_STATIONARY_RADIUS else HIKE_STATIONARY_RADIUS,
                accuracy.toDouble() * AUTO_PAUSE_RADIUS_FACTOR,
            )
        if (stationaryWindow.crossesGap(elapsedMillis, effectiveIntervalMillis)) {
            stationaryAnchor = null
            if (bike && stillnessEvidence.stillSinceElapsedMillis != null) logEvent("auto_pause_window_gap_restart")
        }
        // Bikes use no stop anchor.
        val anchorDistance =
            if (bike) 0.0 else recordingHaversineMeters(stationaryAnchor ?: point.location, point.location)
        return PhoneAutoPauseStopCheck(
            reason =
                phoneAutoPauseStopReason(
                    distanceMeters = distance,
                    anchorDistanceMeters = anchorDistance,
                    radiusMeters = radius,
                    speedMps = point.speedMps,
                    stopSpeedMps = if (bike) BIKE_STOP_SPEED else HIKE_STOP_SPEED,
                ),
            accuracyMeters = accuracy,
            distanceMeters = distance,
            anchorDistanceMeters = anchorDistance,
            radiusMeters = radius,
            speedMps = point.speedMps,
        )
    }

    /**
     * Applies an auto-pause setting changed during the recording: stop and movement evidence start over. Turning it
     * off while auto-paused resumes at once, since GPS no longer watches for movement then. A manual pause stays
     * paused: GPS starts watching for movement when auto-pause turns on and stops, unless guidance needs it, when it
     * turns off.
     */
    fun onModeChanged(current: PhoneRecordingUiState) {
        stationaryWindow.reset()
        stationaryAnchor = null
        stopEvidence.reset()
        clearStillnessEvidence()
        movingWindow.reset()
        autoResumeRecovery.clear()
        val enabled = settings.autoPauseMode(profile) != RecordingSettings.RECORDING_AUTO_PAUSE_OFF
        if (current.session.autoPaused) {
            if (!enabled) autoResumeRecording(current, movingDurationMillis = 0L)
        } else if (current.session.phase == RecordingSessionPhase.PAUSED) {
            clearAutoPauseCadence()
            startLocationUpdates()
            if (enabled) scheduleAutoPauseCadenceChange()
        }
    }

    suspend fun applyAutoPause(
        current: PhoneRecordingUiState,
        stationaryDurationMillis: Long,
        elapsedMillis: Long,
        reason: String,
    ) {
        clearStillnessEvidence()
        val wallNow = System.currentTimeMillis()
        val effectivePauseStart =
            effectiveRecordingAutoPauseStartMillis(
                startedAtMillis = current.session.startedAtMillis,
                confirmationMillis = wallNow,
                stationaryDurationMillis = stationaryDurationMillis,
            )
        val state = sessionLifecycle.pause(effectivePauseStart, automatic = true)
        autoPauseStartedAtElapsedRealtimeMillis = elapsedMillis
        val finalized = flushTrackTail(current.copy(session = state))
        publish(finalized.copy(session = state, message = PhoneRecordingMessage.PAUSED))
        updateNotification()
        startLocationUpdates()
        scheduleAutoPauseCadenceChange()
        persistDraftNow()
        logEvent(
            "session_auto_paused generation=${state.generation} reason=$reason stationary_ms=$stationaryDurationMillis",
        )
    }

    /** Confirms a bike stop when GPS goes quiet after still fixes, since no callback would arrive to do it. */
    fun scheduleStillnessCheck() {
        stillnessCheckJob?.cancel()
        val deadline = stillnessEvidence.deadlineElapsedMillis() ?: return
        val generation = sessionLifecycle.state.generation
        stillnessCheckJob =
            serviceScope.launch {
                delay((deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
                locationLock.withLock {
                    // Detach first so pausing does not cancel this job before the draft is saved.
                    if (stillnessCheckJob == coroutineContext[Job]) stillnessCheckJob = null
                    val current = PhoneRecordingSessionStore.state.value
                    val eligible =
                        current.session.generation == generation &&
                            current.session.acceptsFixes &&
                            profile == PhoneActivityProfile.BIKE &&
                            settings.autoPauseMode(profile) != RecordingSettings.RECORDING_AUTO_PAUSE_OFF
                    val now = SystemClock.elapsedRealtime()
                    val duration = stillnessEvidence.confirmedDurationAt(now)
                    if (eligible && duration != null) applyAutoPause(current, duration, now, reason = "silence")
                }
            }
    }

    fun clearStillnessEvidence(): Boolean {
        stillnessCheckJob?.cancel()
        stillnessCheckJob = null
        return stillnessEvidence.clear()
    }

    @Suppress("CyclomaticComplexMethod", "ReturnCount")
    fun tryAutoResume(
        current: PhoneRecordingUiState,
        point: RecordingPoint,
        elapsedMillis: Long,
    ): Boolean {
        if (settings.autoPauseMode(profile) == RecordingSettings.RECORDING_AUTO_PAUSE_OFF &&
            current.session.autoPaused
        ) {
            autoResumeRecording(current, movingDurationMillis = 0L)
            return true
        }
        val previous = current.points.lastOrNull() ?: return false
        val bike = profile == PhoneActivityProfile.BIKE
        val accuracy =
            point.accuracyMeters?.takeIf { it.isFinite() && it >= 0f } ?: run {
                movingWindow.observe(elapsedMillis, false, effectiveIntervalMillis)
                return false
            }
        if (accuracy > (if (bike) BIKE_AUTO_PAUSE_MAX_ACCURACY else HIKE_AUTO_PAUSE_MAX_ACCURACY)) {
            movingWindow.observe(elapsedMillis, false, effectiveIntervalMillis)
            return false
        }
        val moving = isAutoResumeMoving(point, previous)
        if (!moving) {
            movingWindow.observe(elapsedMillis, false, effectiveIntervalMillis)
            return false
        }
        val movingDurationMillis = movingWindow.observe(elapsedMillis, true, effectiveIntervalMillis) ?: return false
        if (movingDurationMillis < if (bike) BIKE_AUTO_RESUME_DURATION else HIKE_AUTO_RESUME_DURATION) {
            return false
        }
        autoResumeRecording(current, movingDurationMillis)
        movingWindow.reset()
        return true
    }

    @Suppress("ReturnCount")
    fun isAutoResumeMoving(
        point: RecordingPoint,
        previous: RecordingPoint,
    ): Boolean {
        val bike = profile == PhoneActivityProfile.BIKE
        val accuracy = point.accuracyMeters?.takeIf { it.isFinite() && it >= 0f } ?: return false
        if (accuracy > if (bike) BIKE_AUTO_PAUSE_MAX_ACCURACY else HIKE_AUTO_PAUSE_MAX_ACCURACY) return false
        return (point.speedMps ?: 0f) >= (if (bike) BIKE_RESUME_SPEED else HIKE_RESUME_SPEED) ||
            recordingHaversineMeters(previous.location, point.location) >=
            max(
                if (bike) BIKE_RESUME_DISTANCE else HIKE_RESUME_DISTANCE,
                accuracy.toDouble() * AUTO_PAUSE_RESUME_RADIUS_FACTOR,
            )
    }

    fun autoResumeRecording(
        current: PhoneRecordingUiState,
        movingDurationMillis: Long,
        confirmationMillis: Long = System.currentTimeMillis(),
    ) {
        val nowMillis = confirmationMillis
        val addedPausedMillis =
            recordingAutoPauseAddedMillisAtResume(
                pausedAtMillis = current.session.pausedAtMillis,
                confirmationMillis = nowMillis,
                movingDurationMillis = movingDurationMillis,
            )
        val resumeAtMillis = (current.session.pausedAtMillis ?: nowMillis) + addedPausedMillis
        val state = sessionLifecycle.resume(resumeAtMillis, automatic = true)
        lastSensorStepCount = null
        clearAutoPauseCadence()
        fixQualityGate.reset()
        movementGate.reset()
        lastAcceptedElapsedRealtimeMillis = null
        callbackGapTracker.reset()
        clearStillnessEvidence()
        publish(current.copy(session = state, message = PhoneRecordingMessage.RECORDING))
        startLocationUpdates()
        updateNotification()
        persistDraftSoon()
        logEvent("session_auto_resumed generation=${state.generation}")
    }

    suspend fun processAutoResumeStep(
        value: Float,
        measured: Long,
        arrived: Long,
        advanced: Boolean,
    ) {
        if (advanced && measured > lastStepMotionElapsedMillis && arrived - measured in 0L..15_000L) {
            lastStepMotionElapsedMillis = measured
        }
        val current = PhoneRecordingSessionStore.state.value
        val eligible =
            current.session.autoPaused && canMonitorAutoResume(current.session) && profile != PhoneActivityProfile.BIKE
        val duration =
            stepResumeEvidence.observe(value, measured, arrived, eligible, HIKE_AUTO_RESUME_DURATION) ?: return
        val restart = autoResumeRecovery.recover(profile.storageValue, measured - duration, measured)
        val interval = effectiveIntervalMillis
        val confirmation = System.currentTimeMillis() - (SystemClock.elapsedRealtime() - measured).coerceAtLeast(0L)
        autoResumeRecording(current, duration, confirmation)
        stepResumeEvidence.reset()
        lastStepMotionElapsedMillis = Long.MIN_VALUE
        movingWindow.reset()
        autoResumeRecovery.clear()
        restart.forEach { fix ->
            replayLocation(fix.value.location, activeLocationGeneration, interval, fix.value.receivedElapsedMillis)
        }
    }

    private companion object {
        fun requiredStopMillis(bike: Boolean) = if (bike) BIKE_AUTO_PAUSE_DURATION else HIKE_AUTO_PAUSE_DURATION

        const val AUTO_PAUSE_GRACE_MILLIS = RecordingSettings.AUTO_PAUSE_START_GRACE_MS
        const val HIKE_AUTO_PAUSE_DURATION = RecordingSettings.AUTO_PAUSE_HIKE_STOP_DURATION_MS
        const val BIKE_AUTO_PAUSE_DURATION = RecordingSettings.AUTO_PAUSE_BIKE_STOP_DURATION_MS
        const val HIKE_AUTO_RESUME_DURATION = RecordingSettings.AUTO_PAUSE_HIKE_RESUME_DURATION_MS
        const val BIKE_AUTO_RESUME_DURATION = RecordingSettings.AUTO_PAUSE_BIKE_RESUME_DURATION_MS
        const val HIKE_STOP_SPEED = RecordingSettings.AUTO_PAUSE_HIKE_STOP_SPEED_MPS
        const val BIKE_STOP_SPEED = RecordingSettings.AUTO_PAUSE_BIKE_STOP_SPEED_MPS
        const val HIKE_RESUME_SPEED = RecordingSettings.AUTO_PAUSE_HIKE_RESUME_SPEED_MPS
        const val BIKE_RESUME_SPEED = RecordingSettings.AUTO_PAUSE_BIKE_RESUME_SPEED_MPS
        const val HIKE_AUTO_PAUSE_MAX_ACCURACY = RecordingSettings.AUTO_PAUSE_HIKE_MAX_ACCURACY_M
        const val BIKE_AUTO_PAUSE_MAX_ACCURACY = RecordingSettings.AUTO_PAUSE_BIKE_MAX_ACCURACY_M
        val HIKE_STATIONARY_RADIUS = RecordingSettings.AUTO_PAUSE_HIKE_STATIONARY_RADIUS_M.toDouble()
        val BIKE_STATIONARY_RADIUS = RecordingSettings.AUTO_PAUSE_BIKE_STATIONARY_RADIUS_M.toDouble()
        val HIKE_RESUME_DISTANCE = RecordingSettings.AUTO_PAUSE_HIKE_RESUME_DISTANCE_M.toDouble()
        val BIKE_RESUME_DISTANCE = RecordingSettings.AUTO_PAUSE_BIKE_RESUME_DISTANCE_M.toDouble()
        const val AUTO_PAUSE_RADIUS_FACTOR = RecordingSettings.AUTO_PAUSE_ACCURACY_RADIUS_FACTOR
        const val AUTO_PAUSE_RESUME_RADIUS_FACTOR = RecordingSettings.AUTO_PAUSE_ACCURACY_RESUME_FACTOR
    }
}

/**
 * The bike stillness log line for a fix that does not count toward a stop. A fix too inaccurate to show movement
 * keeps the stillness evidence; one that shows movement clears it.
 */
private fun bikeStillnessLine(
    check: PhoneAutoPauseStopCheck,
    stillActive: Boolean,
    clearStillness: () -> Boolean,
): String? =
    when (check.reason) {
        PhoneAutoPauseStopReason.NO_ACCURACY -> null
        PhoneAutoPauseStopReason.POOR_ACCURACY ->
            if (stillActive) {
                "auto_pause_fix_ignored reason=accuracy accuracy_m=${check.accuracyMeters?.formatDiagnostic()}"
            } else {
                null
            }
        else -> if (clearStillness()) "auto_pause_still_cleared reason=moving ${check.motion()}" else null
    }

private fun Float.formatDiagnostic(): String = String.format(Locale.US, "%.1f", toDouble())
