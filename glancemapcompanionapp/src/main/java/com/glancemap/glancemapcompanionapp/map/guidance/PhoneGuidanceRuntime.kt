package com.glancemap.glancemapcompanionapp.map.guidance

import android.os.SystemClock
import com.glancemap.trailcore.guidance.TrailGuidanceAlertTracker
import com.glancemap.trailcore.guidance.TrailGuidanceEtaConfig
import com.glancemap.trailcore.guidance.TrailGuidanceEtaProjection
import com.glancemap.trailcore.guidance.TrailGuidanceMode
import com.glancemap.trailcore.guidance.TrailGuidanceOffRouteConfirmationState
import com.glancemap.trailcore.guidance.TrailGuidanceState
import com.glancemap.trailcore.guidance.TrailGuidanceTuning
import com.glancemap.trailcore.guidance.resolveTrailGuidanceGpsIntervalMs
import com.glancemap.trailcore.profile.TrailPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What [PhoneGuidanceRuntime] uses from the recording service: its own scope and location lock, never copies. */
internal data class PhoneGuidanceRuntimeHost(
    val scope: CoroutineScope,
    val lock: Mutex,
    val draftStore: () -> PhoneGuidanceDraftStore,
    val feedbackPreferences: () -> PhoneGuidanceFeedbackPreferences,
    val activeGeneration: () -> Long,
    val screenIsOn: () -> Boolean,
    /** Stops the repeating off-route alert and any guidance speech. */
    val stopFeedback: () -> Unit,
    val updateNotificationIfActive: () -> Unit,
    val log: (String) -> Unit,
)

/**
 * Phone guidance's state inside the recording service: the route and session being followed, saved progress,
 * off-route confirmation, the last fix time and the GPS interval guidance asks for. It publishes the guidance UI
 * state, marks guidance as waiting when fixes stop arriving and saves progress.
 */
internal class PhoneGuidanceRuntime(
    private val host: PhoneGuidanceRuntimeHost,
) {
    var guidanceRoute: PhoneGuidanceRouteDraft? = null
    var guidanceSession: com.glancemap.trailcore.guidance.TrailGuidanceSession? = null
    var guidanceProgress = PhoneGuidanceProgressDraft()
    var savedGuidanceProgress: PhoneGuidanceProgressDraft? = null
    var guidanceProgressSavedAtMillis = 0L
    var guidanceOffRoute = TrailGuidanceOffRouteConfirmationState()
    var guidanceAlertTracker = TrailGuidanceAlertTracker()
    var guidanceLastFixElapsedRealtimeMillis: Long? = null
    var guidanceLocationExpiryJob: Job? = null
    var guidanceRequestedIntervalMillis = Long.MAX_VALUE
    var guidanceCadenceJob: Job? = null
    var guidanceEtaProjectionKey: GuidanceEtaProjectionKey? = null
    var guidanceEtaProjection: TrailGuidanceEtaProjection? = null
    var guidanceVoiceAlertedInstructionKey: String? = null
    var guidanceVoiceFailureLoggedInstructionKey: String? = null

    private val serviceScope get() = host.scope
    private val locationLock get() = host.lock
    private val guidanceDraftStore get() = host.draftStore()
    private val guidanceFeedbackPreferences get() = host.feedbackPreferences()
    private val activeLocationGeneration get() = host.activeGeneration()
    private val screenIsOn get() = host.screenIsOn()
    private val stopFeedback get() = host.stopFeedback
    private val updateNotificationIfActive get() = host.updateNotificationIfActive
    private val logEvent get() = host.log

    val guidanceTuning: TrailGuidanceTuning
        get() =
            TrailGuidanceTuning(
                offRouteDistanceMeters = guidanceFeedbackPreferences.load().offRouteThresholdMeters.toDouble(),
            )

    fun publishGuidance(state: PhoneGuidanceUiState) {
        PhoneGuidanceSessionStore.publish(state)
        updateNotificationIfActive()
    }

    fun scheduleGuidanceLocationExpiry(
        generation: Long,
        deliveryIntervalMillis: Long,
    ) {
        guidanceLocationExpiryJob?.cancel()
        val current = PhoneGuidanceSessionStore.state.value
        if (current.session == null || current.paused || current.guidance?.mode == TrailGuidanceMode.FINISHED) return
        val referenceMillis = guidanceLastFixElapsedRealtimeMillis ?: SystemClock.elapsedRealtime()
        guidanceLocationExpiryJob =
            schedulePhoneGuidanceLocationExpiry(
                scope = serviceScope,
                referenceElapsedRealtimeMillis = referenceMillis,
                deliveryIntervalMillis = deliveryIntervalMillis,
                nowElapsedRealtimeMillis = SystemClock::elapsedRealtime,
            ) {
                locationLock.withLock {
                    if (generation == activeLocationGeneration &&
                        phoneGuidanceLocationFreshness(
                            guidanceLastFixElapsedRealtimeMillis ?: referenceMillis,
                            SystemClock.elapsedRealtime(),
                            deliveryIntervalMillis,
                        ) == PhoneGuidanceLocationFreshness.LOST
                    ) {
                        publishGuidanceLocationUnavailable(PhoneGuidanceMessage.GPS_UNAVAILABLE)
                    }
                }
            }
    }

    fun publishGuidanceLocationUnavailable(message: PhoneGuidanceMessage) {
        val currentGuidance = PhoneGuidanceSessionStore.state.value
        val waitingGuidance = currentGuidance.withLocationUnavailable(message)
        if (waitingGuidance != currentGuidance) {
            stopFeedback()
            publishGuidance(waitingGuidance)
            logEvent("event=guidance_location_unavailable reason=${message.name.lowercase()}")
        }
    }

    fun publishGuidanceFailure(message: PhoneGuidanceMessage) {
        PhoneGuidanceSessionStore.publish(PhoneGuidanceUiState(message = message))
        updateNotificationIfActive()
    }

    fun persistGuidanceProgress(force: Boolean = true) {
        val now = SystemClock.elapsedRealtime()
        if (!force &&
            !shouldCheckpointGuidanceProgress(
                saved = savedGuidanceProgress,
                current = guidanceProgress,
                elapsedSinceSaveMillis = now - guidanceProgressSavedAtMillis,
            )
        ) {
            return
        }
        val saved =
            persistGuidanceProgressSafely(
                write = { guidanceDraftStore.saveProgress(guidanceProgress) },
                onFailure = { logGuidancePersistenceFailure("save_progress") },
            )
        if (saved) {
            savedGuidanceProgress = guidanceProgress
            guidanceProgressSavedAtMillis = now
        }
    }

    fun logGuidancePersistenceFailure(operation: String) {
        logEvent("event=guidance_persistence_failed operation=$operation")
    }

    fun updateGuidanceGpsInterval(
        state: TrailGuidanceState,
        speedMps: Float?,
    ) {
        val route = guidanceRoute ?: return
        guidanceRequestedIntervalMillis =
            phoneGuidanceGpsIntervalMs(guidanceFeedbackPreferences.load(), screenIsOn) { screenOn ->
                resolveTrailGuidanceGpsIntervalMs(
                    screenOn = screenOn,
                    state = state,
                    currentSpeedMps = speedMps,
                    activityProfile = route.activityProfile,
                )
            }
    }
}

/** What a guidance ETA projection was built from; a new route, direction or ETA setting rebuilds it. */
internal data class GuidanceEtaProjectionKey(
    val trackId: String,
    val reversed: Boolean,
    val trackPoints: List<TrailPoint>,
    val etaConfig: TrailGuidanceEtaConfig,
)
