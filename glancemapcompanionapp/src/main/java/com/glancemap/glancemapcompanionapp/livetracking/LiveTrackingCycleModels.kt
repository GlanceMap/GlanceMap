package com.glancemap.glancemapcompanionapp.livetracking

import android.location.Location
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CompletableDeferred

internal fun canContinueLiveTrackingSend(
    isPaused: Boolean,
    isStopping: Boolean,
    stop: Boolean,
    isPauseRequested: Boolean = false,
): Boolean = stop || (!isPaused && !isStopping && !isPauseRequested)

internal fun liveTrackingRefinementLocationRequest(): LocationRequest =
    LocationRequest
        .Builder(Priority.PRIORITY_HIGH_ACCURACY, BURST_UPDATE_INTERVAL_MS)
        .setMinUpdateIntervalMillis(BURST_UPDATE_INTERVAL_MS)
        .setMaxUpdateDelayMillis(0L)
        .setMaxUpdateAgeMillis(BURST_MAX_UPDATE_AGE_MS)
        .setMaxUpdates(MAX_ACCURACY_EXTRA_FIXES)
        .setDurationMillis(ACQUISITION_WINDOW_MS)
        .build()

internal data class LiveTrackingPreparedScheduledCycle(
    val id: Long,
    val intervalMillis: Long,
    val initialDecision: LiveTrackingLocationQualityDecision?,
    val initialCandidates: List<LiveTrackingCandidate<Location>>,
    val acquisition: LiveTrackingActiveAcquisition?,
    val confirmationBudget: LiveTrackingCycleConfirmationBudget,
    val allObservationsRejected: Boolean,
)

internal data class LiveTrackingTransmissionResult(
    val outcome: String,
    val selection: LiveTrackingCandidateSelection<Location>?,
)

internal data class LiveTrackingAcquisitionRequest(
    val generation: LiveTrackingGeneration,
    val cycleId: Long,
    val intervalMillis: Long,
    val reason: LiveTrackingAcquisitionReason,
    val initialFix: LiveTrackingLocationFix,
    val initialDecision: LiveTrackingLocationQualityDecision,
    val initialCandidates: List<LiveTrackingCandidate<Location>>,
    val trigger: String?,
    val confirmationBudget: LiveTrackingCycleConfirmationBudget,
    val rescueCooldownPending: Boolean,
)

internal data class LiveTrackingActiveAcquisition(
    override val generation: LiveTrackingGeneration,
    val cycle: LiveTrackingAcquisitionCycle<Location>,
    val initialFix: LiveTrackingLocationFix,
    val initialDecision: LiveTrackingLocationQualityDecision,
    var trigger: String?,
    val startedElapsedRealtimeMillis: Long,
    val callback: LocationCallback,
    override val ownership: LiveTrackingAcquisitionOwnership = LiveTrackingAcquisitionOwnership(),
    val completion: CompletableDeferred<String> = CompletableDeferred(),
    val registrationResult: CompletableDeferred<Boolean> = CompletableDeferred(),
    @Volatile var cleanupTimedOut: Boolean = false,
    @Volatile var cleanupFailed: Boolean = false,
    var rescueWasRequested: Boolean = false,
    var rescueSkippedCooldown: Boolean = false,
    var outcome: String? = null,
    var cancellation: String? = null,
    var timedOut: Boolean = false,
    var registrationFailed: Boolean = false,
    var durationMillis: Long = 0L,
    val confirmationBudget: LiveTrackingCycleConfirmationBudget,
    var rescueCooldownPending: Boolean = false,
) : GenerationOwnedLiveTrackingAcquisition {
    fun hasRetried(): Boolean = cycle.hasRetried(timedOut)

    fun bestAccuracyMeters(): Float? = cycle.bestAccuracyMeters(initialDecision.accuracyMeters)
}
