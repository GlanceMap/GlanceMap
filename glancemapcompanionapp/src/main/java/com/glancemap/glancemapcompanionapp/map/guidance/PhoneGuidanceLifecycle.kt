package com.glancemap.glancemapcompanionapp.map.guidance

import android.app.Service
import android.content.Context
import android.content.ContextWrapper
import android.os.PowerManager
import com.glancemap.glancemapcompanionapp.map.location.*
import com.glancemap.glancemapcompanionapp.map.recording.PhoneMapLocationContext
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.recording.shouldStartRecordingWithGuidance
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.trailcore.guidance.*
import com.glancemap.trailcore.recording.RecordingSessionLifecycle
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.reflect.KMutableProperty0

/** What [PhoneGuidanceLifecycle] uses from the recording service: its own scope, lock and state, never copies. */
internal data class PhoneGuidanceLifecycleHost(
    val scope: CoroutineScope,
    val lock: Mutex,
    val draftStore: () -> PhoneGuidanceDraftStore,
    val sessionLifecycle: RecordingSessionLifecycle,
    val settingsPreferences: () -> PhoneRecordingSettingsPreferences,
    val screenIsOn: KMutableProperty0<Boolean>,
    /** Starts recording with guidance, or recovers it; runs under the location lock. */
    val startOrRecoverLocked: suspend () -> Unit,
    val registerScreenReceiver: () -> Unit,
    val startLocationUpdates: () -> Unit,
    val configureLocationUpdates: () -> Unit,
    val startForegroundNotification: () -> Boolean,
    val updateNotification: () -> Unit,
    val stopForeground: (Int) -> Unit,
    val stopSelf: () -> Unit,
    val log: (String) -> Unit,
)

/**
 * Starts, restores, pauses, resumes and stops phone guidance inside the recording service, and applies the
 * start-here and reverse-route decisions. Callers hold the service's location lock, except for
 * [dismissGuidanceDecision], which takes it itself.
 */
internal class PhoneGuidanceLifecycle(
    context: Context,
    private val guidanceRuntime: PhoneGuidanceRuntime,
    private val guidanceFeedback: PhoneGuidanceFeedback,
    private val host: PhoneGuidanceLifecycleHost,
) : ContextWrapper(context) {
    private var guidanceRoute by guidanceRuntime::guidanceRoute
    private var guidanceSession by guidanceRuntime::guidanceSession
    private var guidanceProgress by guidanceRuntime::guidanceProgress
    private var savedGuidanceProgress by guidanceRuntime::savedGuidanceProgress
    private var guidanceOffRoute by guidanceRuntime::guidanceOffRoute
    private var guidanceAlertTracker by guidanceRuntime::guidanceAlertTracker
    private var guidanceLastFixElapsedRealtimeMillis by guidanceRuntime::guidanceLastFixElapsedRealtimeMillis
    private var guidanceRequestedIntervalMillis by guidanceRuntime::guidanceRequestedIntervalMillis
    private var guidanceCadenceJob by guidanceRuntime::guidanceCadenceJob
    private var guidanceEtaProjectionKey by guidanceRuntime::guidanceEtaProjectionKey
    private var guidanceEtaProjection by guidanceRuntime::guidanceEtaProjection
    private var guidanceVoiceAlertedInstructionKey by guidanceRuntime::guidanceVoiceAlertedInstructionKey
    private var guidanceVoiceFailureLoggedInstructionKey by guidanceRuntime::guidanceVoiceFailureLoggedInstructionKey
    private var screenIsOn by host.screenIsOn
    private val serviceScope get() = host.scope
    private val locationLock get() = host.lock
    private val guidanceDraftStore get() = host.draftStore()
    private val sessionLifecycle get() = host.sessionLifecycle
    private val settingsPreferences get() = host.settingsPreferences()
    private val guidanceTuning get() = guidanceRuntime.guidanceTuning
    private val startOrRecoverLocked get() = host.startOrRecoverLocked
    private val registerScreenReceiver get() = host.registerScreenReceiver
    private val startLocationUpdates get() = host.startLocationUpdates
    private val configureLocationUpdates get() = host.configureLocationUpdates
    private val startForegroundNotification get() = host.startForegroundNotification
    private val updateNotification get() = host.updateNotification
    private val stopForeground get() = host.stopForeground
    private val stopSelf get() = host.stopSelf
    private val logEvent get() = host.log

    @Suppress(
        "InstanceOfCheckForException",
        "LongMethod",
        "ReturnCount",
        "TooGenericExceptionCaught",
    ) // Keeps the existing failure handling, branch order, early exits unchanged.
    suspend fun startGuidanceLocked() {
        if (guidanceRoute != null || PhoneGuidanceSessionStore.state.value.session != null) return
        val preparedRoute =
            try {
                withContext(Dispatchers.IO) { guidanceDraftStore.loadRoute() }
            } catch (failure: Exception) {
                if (failure !is CancellationException) guidanceRuntime.logGuidancePersistenceFailure("load_route")
                throw failure
            }
        if (preparedRoute == null || preparedRoute.points.size < 2) {
            guidanceRuntime.publishGuidanceFailure(PhoneGuidanceMessage.FAILED)
            if (!sessionLifecycle.state.isActive) {
                stopForeground(Service.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            return
        }
        val route = preparedRoute.copy(sessionActive = true)
        try {
            withContext(Dispatchers.IO) { guidanceDraftStore.saveRoute(route) }
        } catch (_: Exception) {
            guidanceRuntime.logGuidancePersistenceFailure("save_route")
            guidanceRuntime.publishGuidanceFailure(PhoneGuidanceMessage.FAILED)
            if (!sessionLifecycle.state.isActive) {
                stopForeground(Service.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            return
        }
        guidanceRoute = route
        guidanceProgress =
            try {
                withContext(Dispatchers.IO) { guidanceDraftStore.loadProgress() }
            } catch (failure: Exception) {
                if (failure !is CancellationException) guidanceRuntime.logGuidancePersistenceFailure("load_progress")
                throw failure
            }
        guidanceOffRoute =
            TrailGuidanceOffRouteConfirmationState(
                offRoute = guidanceProgress.offRoute,
                outsideSampleCount = guidanceProgress.outsideSampleCount,
                recoverySampleCount = guidanceProgress.recoverySampleCount,
            )
        guidanceSession = buildPhoneGuidanceSession(route, guidanceProgress)
        guidanceAlertTracker = TrailGuidanceAlertTracker()
        guidanceVoiceAlertedInstructionKey = null
        guidanceVoiceFailureLoggedInstructionKey = null
        guidanceLastFixElapsedRealtimeMillis = null
        screenIsOn = getSystemService(PowerManager::class.java)?.isInteractive == true
        val state = computeTrailGuidanceState(guidanceSession, null, guidanceTuning)
        guidanceRuntime.updateGuidanceGpsInterval(state, null)
        guidanceRuntime.publishGuidance(
            PhoneGuidanceUiState(
                session = guidanceSession,
                guidance = state,
                activityProfile = PhoneActivityProfile.fromStorageValue(route.activityProfile),
                paused = false,
                message = PhoneGuidanceMessage.ACTIVE,
            ),
        )
        registerScreenReceiver()
        startLocationUpdates()
        guidanceRuntime.persistGuidanceProgress()
        updateNotification()
        logEvent("event=guidance_started")
        if (shouldStartRecordingWithGuidance(settingsPreferences.load(), sessionLifecycle.state)) {
            startOrRecoverLocked()
        }
    }

    @Suppress(
        "InstanceOfCheckForException",
        "ReturnCount",
        "TooGenericExceptionCaught",
    ) // Keeps the existing failure handling, early exits unchanged.
    suspend fun restoreGuidanceLocked(startForegroundIfActive: Boolean): Boolean {
        if (guidanceRoute != null) return true
        val route =
            try {
                withContext(Dispatchers.IO) { guidanceDraftStore.loadRoute() }
            } catch (failure: Exception) {
                if (failure !is CancellationException) guidanceRuntime.logGuidancePersistenceFailure("load_route")
                throw failure
            } ?: return false
        if (!route.sessionActive || route.points.size < 2 || !PhoneMapLocationContext.hasPermission(this)) return false
        guidanceRoute = route
        guidanceProgress =
            try {
                withContext(Dispatchers.IO) { guidanceDraftStore.loadProgress() }
            } catch (failure: Exception) {
                if (failure !is CancellationException) guidanceRuntime.logGuidancePersistenceFailure("load_progress")
                throw failure
            }
        guidanceOffRoute =
            TrailGuidanceOffRouteConfirmationState(
                offRoute = guidanceProgress.offRoute,
                outsideSampleCount = guidanceProgress.outsideSampleCount,
                recoverySampleCount = guidanceProgress.recoverySampleCount,
            )
        guidanceSession = buildPhoneGuidanceSession(route, guidanceProgress)
        guidanceAlertTracker = TrailGuidanceAlertTracker()
        guidanceVoiceAlertedInstructionKey = null
        guidanceVoiceFailureLoggedInstructionKey = null
        guidanceLastFixElapsedRealtimeMillis = null
        val guidance = computeTrailGuidanceState(guidanceSession, null, guidanceTuning)
        screenIsOn = getSystemService(PowerManager::class.java)?.isInteractive == true
        guidanceRuntime.updateGuidanceGpsInterval(guidance, null)
        val state =
            PhoneGuidanceUiState(
                session = guidanceSession,
                guidance = guidance,
                activityProfile = PhoneActivityProfile.fromStorageValue(route.activityProfile),
                paused = guidanceProgress.paused,
                message = if (guidanceProgress.paused) PhoneGuidanceMessage.PAUSED else PhoneGuidanceMessage.ACTIVE,
            )
        guidanceRuntime.publishGuidance(state)
        if (startForegroundIfActive) startForegroundNotification()
        registerScreenReceiver()
        if (!guidanceProgress.paused) startLocationUpdates() else configureLocationUpdates()
        updateNotification()
        logEvent("event=guidance_recovered paused=${guidanceProgress.paused}")
        return true
    }

    fun pauseGuidanceLocked() {
        val current = PhoneGuidanceSessionStore.state.value
        if (current.session == null || current.paused) return
        guidanceProgress = guidanceProgress.copy(paused = true)
        guidanceFeedback.cancelRepeat()
        guidanceRuntime.persistGuidanceProgress()
        guidanceRuntime.publishGuidance(current.copy(paused = true, message = PhoneGuidanceMessage.PAUSED))
        configureLocationUpdates()
        updateNotification()
        logEvent("event=guidance_paused")
    }

    suspend fun resumeGuidanceLocked() {
        val current = PhoneGuidanceSessionStore.state.value
        if (current.session == null || !current.paused) return
        guidanceProgress = guidanceProgress.copy(paused = false)
        guidanceRuntime.persistGuidanceProgress()
        current.guidance?.let { guidanceRuntime.updateGuidanceGpsInterval(it, null) }
        guidanceRuntime.publishGuidance(current.copy(paused = false, message = PhoneGuidanceMessage.ACTIVE))
        if (current.guidance?.offRoute == true) guidanceFeedback.startOffRouteFeedback()
        startForegroundNotification()
        startLocationUpdates()
        updateNotification()
        logEvent("event=guidance_resumed")
    }

    @Suppress(
        "InstanceOfCheckForException",
        "TooGenericExceptionCaught",
    ) // Keeps the existing failure handling unchanged.
    suspend fun stopGuidanceLocked() {
        val wasActive = guidanceRoute != null || PhoneGuidanceSessionStore.state.value.session != null
        guidanceCadenceJob?.cancel()
        guidanceFeedback.cancelRepeat()
        guidanceRoute = null
        guidanceSession = null
        guidanceProgress = PhoneGuidanceProgressDraft()
        savedGuidanceProgress = null
        guidanceOffRoute = TrailGuidanceOffRouteConfirmationState()
        guidanceLastFixElapsedRealtimeMillis = null
        guidanceRequestedIntervalMillis = Long.MAX_VALUE
        guidanceAlertTracker = TrailGuidanceAlertTracker()
        guidanceVoiceAlertedInstructionKey = null
        guidanceVoiceFailureLoggedInstructionKey = null
        guidanceEtaProjectionKey = null
        guidanceEtaProjection = null
        try {
            withContext(Dispatchers.IO) { guidanceDraftStore.clear() }
        } catch (failure: Exception) {
            if (failure is CancellationException) throw failure
            guidanceRuntime.logGuidancePersistenceFailure("clear")
            throw failure
        }
        guidanceRuntime.publishGuidance(PhoneGuidanceUiState())
        configureLocationUpdates()
        if (!sessionLifecycle.state.isActive) stopSelf()
        if (wasActive) logEvent("event=guidance_stopped")
    }

    @Suppress("ReturnCount") // Keeps the existing early exits unchanged.
    fun acceptGuidanceDecision(decision: TrailGuidanceStartDecision) {
        val current = PhoneGuidanceSessionStore.state.value
        val route = guidanceRoute ?: return
        val session = guidanceSession ?: return
        if (current.pendingDecision == null) return
        logEvent("event=guidance_start_decision decision=${decision.name.lowercase()}")
        guidanceProgress =
            when (decision) {
                TrailGuidanceStartDecision.START_HERE ->
                    guidanceProgress.copy(
                        startReached = true,
                        distanceFromStartMeters =
                            current.guidance?.distanceFromStartMeters ?: guidanceProgress.distanceFromStartMeters,
                        stableMidRouteSampleCount = 0,
                        dismissedDecisionKey = null,
                    )
                TrailGuidanceStartDecision.REVERSE_ROUTE ->
                    guidanceProgress.copy(
                        reversed = !session.reversed,
                        startReached = false,
                        paused = false,
                        distanceFromStartMeters = null,
                        stableMidRouteSampleCount = 0,
                        dismissedDecisionKey = null,
                    )
            }
        guidanceSession = buildPhoneGuidanceSession(route, guidanceProgress)
        guidanceOffRoute = TrailGuidanceOffRouteConfirmationState()
        guidanceAlertTracker = TrailGuidanceAlertTracker()
        guidanceVoiceAlertedInstructionKey = null
        guidanceVoiceFailureLoggedInstructionKey = null
        guidanceRuntime.persistGuidanceProgress()
        val state = computeTrailGuidanceState(guidanceSession, null, guidanceTuning)
        guidanceRuntime.publishGuidance(
            current.copy(
                session = guidanceSession,
                guidance = state,
                paused = false,
                pendingDecision = null,
                message = PhoneGuidanceMessage.ACTIVE,
            ),
        )
        guidanceRuntime.updateGuidanceGpsInterval(state, null)
        configureLocationUpdates()
    }

    fun dismissGuidanceDecision() {
        serviceScope.launch {
            locationLock.withLock {
                val current = PhoneGuidanceSessionStore.state.value
                val decision = current.pendingDecision ?: return@withLock
                guidanceProgress =
                    guidanceProgress.copy(
                        dismissedDecisionKey = "${guidanceSession?.trackId}:${guidanceSession?.reversed}:$decision",
                    )
                guidanceRuntime.persistGuidanceProgress()
                guidanceRuntime.publishGuidance(current.copy(pendingDecision = null))
            }
        }
    }
}
