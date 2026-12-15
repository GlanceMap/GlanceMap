package com.glancemap.glancemapcompanionapp.map.guidance

import android.location.Location
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import com.glancemap.glancemapcompanionapp.map.location.*
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.guidance.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What [PhoneGuidanceFixProcessor] uses from the recording service: its own scope and location lock, never copies. */
internal data class PhoneGuidanceFixHost(
    val scope: CoroutineScope,
    val lock: Mutex,
    val feedbackPreferences: () -> PhoneGuidanceFeedbackPreferences,
    val cues: PhoneGuidanceFeedbackOutput,
    val feedback: PhoneGuidanceFeedback,
    val activeGeneration: () -> Long,
    val screenIsOn: () -> Boolean,
    /** Shows the fix on the map, as the recording state's latest location. */
    val publishLatestLocation: (PhoneMapLocation) -> Unit,
    val configureLocationUpdates: () -> Unit,
    val log: (String) -> Unit,
)

/**
 * Turns each fresh GPS fix into phone guidance: start and reverse decisions, route progress and off-route
 * confirmation, the     private fun guidanceEtaProjection(
 route: PhoneGuidanceRouteDraft,
 session: TrailGuidanceSession,
 ): TrailGuidanceEtaProjection? {
 val key = GuidanceEtaProjectionKey(session.trackId, session.reversed, session.trackPoints, route.etaConfig)
 if (key != guidanceEtaProjectionKey) {
 guidanceEtaProjectionKey = key
 guidanceEtaProjection =
 buildTrailGuidanceEtaProjection(
 session.trackPoints,
 session.cumulativeDistancesMeters,
 route.etaConfig,
 )
 }
 return guidanceEtaProjection
 }, turn voice and haptic alerts, and the GPS interval guidance asks for next. Runs under the
 * service's location lock, before the fix reaches recording.
 */
internal class PhoneGuidanceFixProcessor(
    private val guidanceRuntime: PhoneGuidanceRuntime,
    private val host: PhoneGuidanceFixHost,
) {
    private var guidanceRoute by guidanceRuntime::guidanceRoute
    private var guidanceSession by guidanceRuntime::guidanceSession
    private var guidanceProgress by guidanceRuntime::guidanceProgress
    private var guidanceOffRoute by guidanceRuntime::guidanceOffRoute
    private var guidanceAlertTracker by guidanceRuntime::guidanceAlertTracker
    private var guidanceLastFixElapsedRealtimeMillis by guidanceRuntime::guidanceLastFixElapsedRealtimeMillis
    private var guidanceRequestedIntervalMillis by guidanceRuntime::guidanceRequestedIntervalMillis
    private var guidanceCadenceJob by guidanceRuntime::guidanceCadenceJob
    private var guidanceVoiceAlertedInstructionKey by guidanceRuntime::guidanceVoiceAlertedInstructionKey
    private var guidanceVoiceFailureLoggedInstructionKey by guidanceRuntime::guidanceVoiceFailureLoggedInstructionKey
    private var guidanceEtaProjectionKey by guidanceRuntime::guidanceEtaProjectionKey
    private var guidanceEtaProjection by guidanceRuntime::guidanceEtaProjection
    private val serviceScope get() = host.scope
    private val locationLock get() = host.lock
    private val guidanceFeedbackPreferences get() = host.feedbackPreferences()
    private val guidanceCues get() = host.cues
    private val guidanceFeedback get() = host.feedback
    private val vibrator get() = guidanceCues.vibrator
    private val activeLocationGeneration get() = host.activeGeneration()
    private val screenIsOn get() = host.screenIsOn()
    private val publishLatestLocation get() = host.publishLatestLocation
    private val configureLocationUpdates get() = host.configureLocationUpdates
    private val logEvent get() = host.log

    @Suppress(
        "CyclomaticComplexMethod",
        "LongMethod",
        "ReturnCount",
    ) // Keeps the existing branch order, early exits unchanged.
    fun processGuidanceLocation(
        location: Location,
        generation: Long,
        deliveryIntervalMillis: Long,
    ) {
        if (generation != activeLocationGeneration) return
        val route = guidanceRoute ?: return
        val current = PhoneGuidanceSessionStore.state.value
        if (current.session == null || current.paused || current.guidance?.mode == TrailGuidanceMode.FINISHED) return
        val elapsedMillis = location.elapsedRealtimeNanos / NANOS_PER_MILLISECOND
        if (elapsedMillis <= 0L || location.latitude !in -90.0..90.0 || location.longitude !in -180.0..180.0) return
        if (!isPhoneGuidanceFixFresh(elapsedMillis, SystemClock.elapsedRealtime(), deliveryIntervalMillis)) return
        val previousFixElapsedMillis = guidanceLastFixElapsedRealtimeMillis
        if (previousFixElapsedMillis?.let { elapsedMillis <= it } == true) return
        guidanceLastFixElapsedRealtimeMillis = elapsedMillis
        guidanceRuntime.scheduleGuidanceLocationExpiry(generation, deliveryIntervalMillis)
        val measuredDeliveryIntervalMillis =
            previousFixElapsedMillis?.let { elapsedMillis - it } ?: deliveryIntervalMillis
        val fix =
            PhoneMapLocation(
                latitude = location.latitude,
                longitude = location.longitude,
                accuracyMeters = location.accuracy.takeIf { location.hasAccuracy() && it.isFinite() && it >= 0f },
                fixElapsedRealtimeMillis = elapsedMillis,
                altitudeMeters = location.altitude.takeIf { location.hasAltitude() && it.isFinite() },
                speedMetersPerSecond = location.speed.takeIf { location.hasSpeed() && it.isFinite() && it >= 0f },
                bearingDegrees = location.bearing.takeIf { location.hasBearing() && it.isFinite() },
                speedAccuracyMetersPerSecond =
                    location.speedAccuracyMetersPerSecond.takeIf {
                        location.hasSpeedAccuracy() &&
                            it.isFinite() &&
                            it >= 0f
                    },
                bearingAccuracyDegrees =
                    location.bearingAccuracyDegrees.takeIf {
                        location.hasBearingAccuracy() &&
                            it.isFinite() &&
                            it >= 0f
                    },
            )
        publishLatestLocation(fix)

        var session = guidanceSession ?: buildPhoneGuidanceSession(route, guidanceProgress)
        val point = GeoPoint(location.latitude, location.longitude)
        val feedbackSettings = guidanceFeedbackPreferences.load()
        val guidanceTuning =
            TrailGuidanceTuning(offRouteDistanceMeters = feedbackSettings.offRouteThresholdMeters.toDouble())
        if (!session.startReached && isGuidanceStartReached(session, point, guidanceTuning)) {
            guidanceProgress = guidanceProgress.copy(startReached = true)
            session = session.copy(startReached = true)
            guidanceSession = session
        }
        val startDecision =
            evaluateTrailGuidanceStartDecision(
                session = session,
                location = point,
                locationAccuracyMeters = fix.accuracyMeters,
                hasFreshLocationFix = true,
                previousStableMidRouteSampleCount = guidanceProgress.stableMidRouteSampleCount,
                routeStartBehavior = feedbackSettings.routeStartBehavior,
                reverseSuggestionMode = feedbackSettings.reverseSuggestionMode,
                tuning = guidanceTuning,
            )
        if (startDecision.markNearestPointStartReached) {
            guidanceProgress = guidanceProgress.copy(startReached = true)
            session = session.copy(startReached = true)
            guidanceSession = session
        }
        val computed =
            computeTrailGuidanceState(
                session = session,
                currentLocation = point,
                tuning = guidanceTuning,
                previousDistanceFromStartMeters = guidanceProgress.distanceFromStartMeters,
            )
        val confirmation =
            updateGuidanceOffRouteConfirmation(
                previous = guidanceOffRoute,
                distanceToRouteMeters = computed.distanceToRouteMeters,
                thresholdMeters = guidanceTuning.offRouteDistanceMeters,
                allowOffRouteEntry = true,
            )
        guidanceOffRoute = confirmation
        val etaProjection = guidanceEtaProjection(route, session)
        val eta =
            if (computed.mode == TrailGuidanceMode.FOLLOW_ROUTE) {
                etaProjection?.remainingSecondsAtDistance(
                    session.cumulativeDistancesMeters,
                    computed.distanceFromStartMeters,
                )
            } else {
                null
            }
        val guidance =
            computed.copy(
                offRoute = confirmation.offRoute,
                estimatedRemainingSeconds = eta,
                currentAltitudeMeters = fix.altitudeMeters,
                alertSessionKey = "${session.trackId}:${session.reversed}",
                alertGpsDeliveryIntervalMs = deliveryIntervalMillis,
            )
        val feedbackEvent =
            phoneGuidanceFeedbackEvent(current.guidance, guidance, feedbackSettings.offRouteAlertsEnabled)
        guidanceProgress =
            guidanceProgress.copy(
                distanceFromStartMeters = guidance.distanceFromStartMeters ?: guidanceProgress.distanceFromStartMeters,
                stableMidRouteSampleCount = startDecision.stableMidRouteSampleCount,
                offRoute = confirmation.offRoute,
                outsideSampleCount = confirmation.outsideSampleCount,
                recoverySampleCount = confirmation.recoverySampleCount,
            )
        val pendingDecision =
            startDecision.decision
                ?.takeUnless { decision ->
                    guidanceProgress.dismissedDecisionKey == "${session.trackId}:${session.reversed}:$decision"
                }?.let { decision ->
                    if (decision == TrailGuidanceStartDecision.REVERSE_ROUTE) {
                        PhoneGuidanceDecision.REVERSE_ROUTE
                    } else {
                        PhoneGuidanceDecision.START_HERE
                    }
                }
        if (pendingDecision != null && pendingDecision != current.pendingDecision) {
            logEvent("event=guidance_start_decision decision=${pendingDecision.name.lowercase()} source=automatic")
        }
        val sampleInterval = measuredDeliveryIntervalMillis.takeIf { it > 0L } ?: deliveryIntervalMillis
        val voiceInstruction = guidance.nextInstruction
        val voiceInstructionKey =
            phoneGuidanceVoiceInstructionKey(
                guidance = guidance,
                paused = current.paused,
                voiceEnabled = feedbackSettings.voiceEnabled,
                speedMps = location.speed.takeIf { location.hasSpeed() && it.isFinite() && it > 0f },
                activityProfile = route.activityProfile,
                turnAlertsMode = feedbackSettings.turnAlertsMode,
            )
        if (voiceInstruction != null &&
            voiceInstructionKey != null &&
            voiceInstructionKey != guidanceVoiceAlertedInstructionKey
        ) {
            val speakResult = guidanceCues.speakGuidanceTurn(voiceInstruction.command)
            if (speakResult == TextToSpeech.SUCCESS) {
                guidanceVoiceAlertedInstructionKey = voiceInstructionKey
                guidanceVoiceFailureLoggedInstructionKey = null
                logEvent("event=guidance_alert outcome=delivered reason=turn_distance channel=voice")
            } else if (guidanceVoiceFailureLoggedInstructionKey != voiceInstructionKey) {
                guidanceVoiceFailureLoggedInstructionKey = voiceInstructionKey
                val reason = if (speakResult == null) "tts_unavailable" else "tts_rejected"
                logEvent("event=guidance_alert outcome=suppressed reason=$reason channel=voice retry=eligible")
            }
        }
        val alertEvents =
            guidanceAlertTracker.update(
                TrailGuidanceAlertSample(
                    routeKey = session.trackId + if (session.reversed) ":reverse" else ":forward",
                    active = !current.paused && guidance.mode == TrailGuidanceMode.FOLLOW_ROUTE,
                    mode = guidance.mode,
                    offRoute = confirmation.offRoute,
                    instruction = guidance.nextInstruction,
                    distanceToInstructionMeters = guidance.distanceToInstructionMeters,
                    distanceFromStartMeters = guidance.distanceFromStartMeters,
                    speedMps = location.speed.takeIf { location.hasSpeed() && it.isFinite() && it > 0f },
                    activityProfile = route.activityProfile,
                    gpsDeliveryIntervalMs = sampleInterval.coerceAtLeast(1L),
                    hapticsEnabled = feedbackSettings.hapticsEnabled,
                    turnAlertsMode = feedbackSettings.turnAlertsMode,
                    fixTimestampMs = elapsedMillis,
                ),
            )
        alertEvents.forEach { event ->
            val reason = event.reason ?: event.trigger?.telemetryValue ?: event.outcome.telemetryValue
            when {
                event.outcome != TrailGuidanceAlertOutcome.FIRED ->
                    logEvent("event=guidance_alert outcome=suppressed channel=haptics reason=$reason")
                !shouldAlertForTurn(feedbackSettings.turnAlertsMode, event.instruction.command) ->
                    logEvent("event=guidance_alert outcome=suppressed channel=haptics reason=turn_mode")
                event.instructionKey == guidanceProgress.lastAlertInstructionKey ->
                    logEvent("event=guidance_alert outcome=suppressed channel=haptics reason=already_delivered")
                else -> {
                    if (feedbackSettings.hapticsEnabled) guidanceCues.vibrateForGuidanceTurn()
                    guidanceProgress = guidanceProgress.copy(lastAlertInstructionKey = event.instructionKey)
                    val hapticsAvailable = vibrator?.hasVibrator() == true
                    val outcome = if (hapticsAvailable) "delivered" else "suppressed"
                    val deliveryReason = if (hapticsAvailable) reason else "haptics_unavailable"
                    logEvent(
                        "event=guidance_alert outcome=$outcome reason=$deliveryReason " +
                            "channel=haptics",
                    )
                }
            }
        }
        val message =
            when {
                guidance.mode == TrailGuidanceMode.FINISHED -> PhoneGuidanceMessage.FINISHED
                current.paused -> PhoneGuidanceMessage.PAUSED
                else -> PhoneGuidanceMessage.ACTIVE
            }
        guidanceRuntime.publishGuidance(
            current.copy(
                session = session,
                guidance = guidance,
                paused = false,
                pendingDecision = pendingDecision,
                message = message,
            ),
        )
        guidanceFeedback.handleGuidanceFeedback(feedbackEvent)
        if (guidance.mode == TrailGuidanceMode.FOLLOW_ROUTE &&
            guidance.offRoute &&
            feedbackSettings.offRouteAlertsEnabled
        ) {
            guidanceFeedback.startOffRouteFeedback()
        }
        guidanceRuntime.persistGuidanceProgress(force = false)
        val nextInterval =
            phoneGuidanceGpsIntervalMs(feedbackSettings, screenIsOn) { screenOn ->
                resolveTrailGuidanceGpsIntervalMs(
                    screenOn = screenOn,
                    state = guidance,
                    currentSpeedMps = location.speed.takeIf { location.hasSpeed() },
                    activityProfile = route.activityProfile,
                )
            }
        if (nextInterval != guidanceRequestedIntervalMillis) {
            guidanceRequestedIntervalMillis = nextInterval
            guidanceCadenceJob?.cancel()
            guidanceCadenceJob =
                serviceScope.launch {
                    delay(GUIDANCE_CADENCE_RECONFIGURE_DELAY_MS)
                    locationLock.withLock { configureLocationUpdates() }
                }
        }
        if (guidance.mode == TrailGuidanceMode.FINISHED) configureLocationUpdates()
    }

    private fun guidanceEtaProjection(
        route: PhoneGuidanceRouteDraft,
        session: TrailGuidanceSession,
    ): TrailGuidanceEtaProjection? {
        val key = GuidanceEtaProjectionKey(session.trackId, session.reversed, session.trackPoints, route.etaConfig)
        if (key != guidanceEtaProjectionKey) {
            guidanceEtaProjectionKey = key
            guidanceEtaProjection =
                buildTrailGuidanceEtaProjection(
                    session.trackPoints,
                    session.cumulativeDistancesMeters,
                    route.etaConfig,
                )
        }
        return guidanceEtaProjection
    }

    private companion object {
        const val GUIDANCE_CADENCE_RECONFIGURE_DELAY_MS = 250L
        const val NANOS_PER_MILLISECOND = 1_000_000L
    }
}
