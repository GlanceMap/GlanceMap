@file:Suppress("TooManyFunctions")

package com.glancemap.glancemapcompanionapp.livetracking

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.glancemap.glancemapcompanionapp.MainActivityMobile
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.location.PhoneSharedLocationStore
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield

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

// The service intentionally owns the complete foreground-session orchestration and its retries.
@Suppress("LargeClass")
class LiveTrackingService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var locationClient: FusedLocationProviderClient
    private lateinit var arkluzClient: ArkluzLiveTrackingClient
    private lateinit var cellularSignalMonitor: CellularSignalMonitor
    private lateinit var networkMonitor: LiveTrackingNetworkMonitor
    private var networkMonitoringStarted = false
    private val locationQualityGate = LiveTrackingLocationQualityGate()
    private var settings: LiveTrackingSettings? = null
    private val scheduledCycleMutex = Mutex()

    private val orchestration = LiveTrackingOrchestration<ActiveAcquisition>()
    private val diagnosticServiceId = SystemClock.elapsedRealtimeNanos()
    private var periodicDiagnosticContext: LiveTrackingDiagnosticContext? = null

    @Volatile
    private var lastLocation: Location? = null

    private var locationCallback: LocationCallback? = null
    private var poorSignalBackoff = LiveTrackingPoorSignalBackoff()
    private var sentStart = false
    private var dateId: String? = null

    @Volatile
    private var isPaused = false

    @Volatile
    private var isStopping = false

    @Volatile
    private var pauseRequested = false
    private var lastProcessedFix: LiveTrackingLocationFix? = null
    private var nextAcquisitionCycleId = 0L

    private val sendMutex = Mutex()
    private val sessionStateLock = Any()
    private val recoveryLock = Any()
    private val retainedCycles = LiveTrackingRetainedCycles()
    private var lastStoredPosition: ArkluzLocationUpdate? = null
    private var resumeControlPending = false
    private var pauseControlPending = false
    private var recoveryJob: Job? = null
    private var controlRetryJob: Job? = null
    private val controlRetrySignals = Channel<Unit>(Channel.CONFLATED)
    private var stopRetryJob: Job? = null
    private var deliveryWatchJob: Job? = null
    private var sharedLocationJob: Job? = null

    @Volatile private var sharedRejectedUntilElapsedMillis = 0L
    private val sharedRejectionSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    @Volatile
    private var retryNotBeforeElapsedMillis = 0L

    override fun onCreate() {
        super.onCreate()
        locationClient = LocationServices.getFusedLocationProviderClient(this)
        cellularSignalMonitor = CellularSignalMonitor(this)
        arkluzClient = ArkluzLiveTrackingClient(this, cellularSignalMonitor::currentPercent)
        createNotificationChannel()
        networkMonitor = LiveTrackingNetworkMonitor(this)
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int =
        when (intent?.action) {
            ACTION_PAUSE -> {
                if (restoreActiveSessionIfNeeded()) pauseTracking()
                START_REDELIVER_INTENT
            }

            ACTION_RESUME -> {
                if (restoreActiveSessionIfNeeded()) resumeTracking()
                START_REDELIVER_INTENT
            }

            ACTION_UPDATE_ALERT_SETTINGS -> {
                if (!restoreActiveSessionIfNeeded()) {
                    stopSelf(startId)
                    START_NOT_STICKY
                } else {
                    updateAlertSettings(intent)
                    START_REDELIVER_INTENT
                }
            }

            ACTION_STOP -> {
                if (restoreActiveSessionIfNeeded(startUpdates = false)) stopTracking() else finishStopped("Stopped")
                START_REDELIVER_INTENT
            }

            else -> startOrRestoreTracking(intent)
        }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        isStopping = true
        pauseRequested = false
        stopLocationUpdates("destroy")
        cellularSignalMonitor.stop()
        networkMonitor.stop()
        LiveTrackingDiagnostics.finishLiveTrackingSession()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startOrRestoreTracking(intent: Intent?): Int =
        if (restoreActiveSessionIfNeeded()) {
            START_REDELIVER_INTENT
        } else {
            val parsedSettings = intent?.toLiveTrackingSettings()
            if (parsedSettings == null) {
                LiveTrackingSessionStore.setStopped("Missing live tracking settings")
                stopSelf()
                START_NOT_STICKY
            } else {
                settings = parsedSettings
                sentStart = false
                dateId = null
                isPaused = false
                isStopping = false
                pauseRequested = false
                orchestration.resetRescueCooldown()
                lastProcessedFix = null
                LiveTrackingControlQueue.clear(this)
                persistActiveSession()
                LiveTrackingSessionStore.setStarting()
                startForegroundNotification("Starting live tracking")
                startTracking()
                START_REDELIVER_INTENT
            }
        }

    private fun restoreActiveSessionIfNeeded(startUpdates: Boolean = true): Boolean =
        if (settings != null) {
            true
        } else {
            restoreSavedSession(startUpdates)
        }

    private fun restoreSavedSession(startUpdates: Boolean): Boolean {
        val session = LiveTrackingActiveSessionStore.load(this) ?: return false
        settings = session.settings
        isPaused = session.isPaused || session.pausePending
        sentStart = session.sentStart
        dateId = session.dateId
        isStopping = session.isStopping
        resumeControlPending = session.resumePending
        pauseControlPending = session.pausePending
        lastStoredPosition = session.lastPosition
        lastLocation = session.lastPosition?.toAndroidLocation()
        recordLiveTrackingDelivery(
            LiveTrackingDeliveryDiagnostic(
                "session_restored_" + liveTrackingRecoveryMode(isPaused, isStopping).name.lowercase(),
                pointId = session.lastPosition?.pointId,
                fixTimestampEpochMillis = session.lastPosition?.epochMilliseconds,
                durationMillis = (System.currentTimeMillis() - session.savedAtEpochMilliseconds).coerceAtLeast(0L),
            ),
        )
        when (liveTrackingRecoveryMode(isPaused, isStopping)) {
            LiveTrackingRecoveryMode.STOPPING -> {
                startForegroundNotification("Waiting to confirm stop")
                startNetworkMonitoring()
                startStopRetry()
            }
            LiveTrackingRecoveryMode.PAUSED -> {
                startForegroundNotification("Live tracking paused")
                LiveTrackingSessionStore.setPaused()
                startNetworkMonitoring()
            }
            LiveTrackingRecoveryMode.ACTIVE -> {
                startForegroundNotification("Restoring live tracking")
                LiveTrackingSessionStore.setActive(status = "Restoring GPS tracking")
                if (startUpdates) startTracking() else startNetworkMonitoring()
            }
        }
        return true
    }

    private fun updateAlertSettings(intent: Intent) {
        val notificationEmails = intent.getStringExtra(EXTRA_NOTIFICATION_EMAILS).orEmpty()
        val alertEmails = intent.getStringExtra(EXTRA_ALERT_EMAILS).orEmpty()
        val stuckAlarmMinutes = intent.getStringExtra(EXTRA_STUCK_ALARM_MINUTES).orEmpty()
        serviceScope.launch {
            sendMutex.withLock {
                settings =
                    settings?.copy(
                        notificationEmails = notificationEmails,
                        alertEmails = alertEmails,
                        stuckAlarmMinutes = stuckAlarmMinutes,
                    )
                persistActiveSession()
            }
        }
    }

    private fun startTracking() {
        if (!hasLocationPermission()) {
            finishStopped("Location permission is required")
            return
        }

        val activeSettings = settings ?: return
        LiveTrackingDiagnostics.beginLiveTrackingSession(
            trackingUrl = activeSettings.trackingUrl,
            updateIntervalSeconds = activeSettings.updateIntervalSeconds,
            cellularMonitorAvailable = cellularSignalMonitor.isAvailable(),
        )
        cellularSignalMonitor.start()
        startNetworkMonitoring()
        serviceScope.launch {
            runCatching {
                LiveTrackingSessionStore.setStatus("Waiting for GPS fix")
                updateNotification("Waiting for GPS fix")
                startLocationUpdates()?.let { generation ->
                    sendLastKnownLocationIfAvailable(generation)
                }
            }.onFailure { if (it is CancellationException) throw it }.onFailure { error ->
                recordLiveTrackingDelivery(
                    LiveTrackingDeliveryDiagnostic(
                        "tracking_start_failed",
                        failure = error.toLiveTrackingFailureCode(),
                    ),
                )
                LiveTrackingSessionStore.setError(error.message ?: "Live tracking start failed")
                updateNotification("Live tracking error")
            }
        }
    }

    // A stale cache must return immediately so the active high-accuracy request can provide the fix.
    @Suppress("ReturnCount", "LongMethod")
    @SuppressLint("MissingPermission")
    private suspend fun sendLastKnownLocationIfAvailable(generation: LiveTrackingGeneration) {
        if (!hasLocationPermission()) return
        val location =
            runCatching { locationClient.lastLocation.await() }
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull()
        if (location == null) {
            LiveTrackingDiagnostics.recordLiveTrackingStartup(
                cachedLocationExists = false,
                cachedLocationAgeMillis = null,
                cachedLocationAccepted = null,
                context = trackingContext(generation),
                fineLocationGranted = hasFineLocationPermission(),
            )
            return
        }
        val fix = location.toLiveTrackingLocationFix()
        val nowElapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        val nowEpochMilliseconds = System.currentTimeMillis()
        val ageMillis =
            liveTrackingLocationAgeMillis(
                fix = fix,
                nowElapsedRealtimeNanos = nowElapsedRealtimeNanos,
                nowEpochMilliseconds = nowEpochMilliseconds,
            )
        val isFresh =
            isFreshLiveTrackingCachedLocation(
                fix = fix,
                nowElapsedRealtimeNanos = nowElapsedRealtimeNanos,
                nowEpochMilliseconds = nowEpochMilliseconds,
            )
        LiveTrackingDiagnostics.recordLiveTrackingStartup(
            cachedLocationExists = true,
            cachedLocationAgeMillis = ageMillis,
            cachedLocationAccepted = isFresh,
            context = trackingContext(generation),
            fineLocationGranted = hasFineLocationPermission(),
        )
        if (!isFresh) {
            val decision =
                LiveTrackingLocationQualityDecision(
                    result = LiveTrackingLocationQualityResult.REJECT,
                    reason = if (ageMillis == null) "unknown_startup_cache_age" else "stale_startup_cache",
                    accuracyMeters = fix.accuracyMeters,
                    fixAgeMillis = ageMillis,
                    distanceFromPreviousMeters = null,
                    impliedSpeedMetersPerSecond = null,
                )
            LiveTrackingDiagnostics.recordLiveTrackingFix(
                source = LiveTrackingFixSource.CACHED_STARTUP,
                decision = decision,
                androidSpeedMetersPerSecond = fix.speedMetersPerSecond,
                isMockLocation = location.isMockLocationForDiagnostics(),
                gsmSignalPercent = cellularSignalMonitor.currentPercent(),
                queueSize = diagnosticPositionQueueSize(),
                context = trackingContext(generation),
                fixTimestampEpochMillis = fix.epochMilliseconds,
            )
            LiveTrackingDiagnostics.recordLocationQuality(
                decision = decision,
                gsmSignalPercent = cellularSignalMonitor.currentPercent(),
            )
            return
        }
        sendLocations(
            locations = listOf(location),
            source = LiveTrackingFixSource.CACHED_STARTUP,
            generation = generation,
            cadenceTicket = generation.admission.initialTicket(),
        )
    }

    private data class PreparedScheduledCycle(
        val id: Long,
        val intervalMillis: Long,
        val initialDecision: LiveTrackingLocationQualityDecision?,
        val initialCandidates: List<LiveTrackingCandidate<Location>>,
        val acquisition: ActiveAcquisition?,
        val confirmationBudget: LiveTrackingCycleConfirmationBudget,
        val allObservationsRejected: Boolean,
    )

    private data class TransmissionResult(
        val outcome: String,
        val selection: LiveTrackingCandidateSelection<Location>?,
    )

    private data class AcquisitionRequest(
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

    private data class ActiveAcquisition(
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
    ) : GenerationOwnedLiveTrackingAcquisition

    private fun trackingContext(
        generation: LiveTrackingGeneration,
        cycleId: Long? = null,
        cadenceWindow: Long? = null,
    ): LiveTrackingDiagnosticContext =
        LiveTrackingDiagnosticContext(
            diagnosticServiceId,
            generation.id,
            cycleId,
            cadenceWindow,
        )

    private fun ActiveAcquisition.trackingContext(): LiveTrackingDiagnosticContext =
        trackingContext(
            generation,
            cycle.id,
        )

    // The coroutine boundary reports storage/provider/HTTP failures without losing retained data.
    @Suppress("LongMethod", "CyclomaticComplexMethod", "ReturnCount", "TooGenericExceptionCaught")
    private suspend fun sendLocations(
        locations: List<Location>,
        source: LiveTrackingFixSource,
        generation: LiveTrackingGeneration,
        cadenceTicket: LiveTrackingCadenceTicket,
        fromSharedSource: Boolean = false,
    ) {
        val context = trackingContext(generation, cadenceWindow = cadenceTicket.windowIndex)
        if (!orchestration.isCurrent(generation)) {
            recordLiveTrackingEvent(context, "late_normal_callback_ignored")
            return
        }
        var retainedCycleId: Long? = null
        var recoverAfterCycle = false
        try {
            scheduledCycleMutex.withLock {
                if (!orchestration.reserveAdmission(generation, cadenceTicket)) {
                    recordLiveTrackingEvent(context, "cadence_admission_denied")
                    return
                }
                recordLiveTrackingEvent(context, "cadence_admission_reserved")
                val prepared =
                    orchestration.withGeneration(generation) {
                        val cycleId = ++nextAcquisitionCycleId
                        retainedCycleId = cycleId
                        prepareScheduledCycleLocked(locations, source, generation, cycleId)
                    } ?: return
                val cycleContext = context.copy(cycleId = prepared.id)
                if (fromSharedSource && prepared.initialDecision?.result != LiveTrackingLocationQualityResult.ACCEPT) {
                    sharedRejectedUntilElapsedMillis = SystemClock.elapsedRealtime() + updateIntervalMs()
                    sharedRejectionSignal.tryEmit(Unit)
                }
                recordLiveTrackingEvent(cycleContext, "cycle_prepared")
                if (prepared.allObservationsRejected && prepared.acquisition == null) {
                    if (orchestration.releaseRejectedStartup(generation, cadenceTicket)) {
                        recordLiveTrackingEvent(cycleContext, "startup_admission_released")
                    }
                }
                prepared.acquisition?.let { awaitAcquisition(it) }

                var selection: LiveTrackingCandidateSelection<Location>? = null
                var selectedTransmission = TransmissionResult("no_candidate", null)
                val sendOutcome =
                    sendMutex.withLock {
                        if (!orchestration.isCurrent(generation)) {
                            "stale_request_generation"
                        } else if (
                            !canContinueLiveTrackingSend(
                                isPaused,
                                isStopping,
                                stop = false,
                                isPauseRequested = pauseRequested,
                            )
                        ) {
                            "cancelled_lifecycle"
                        } else if (generation.admission.isSuperseded(cadenceTicket)) {
                            "superseded_cadence"
                        } else {
                            val candidates =
                                prepared.acquisition?.cycle?.eligibleCandidates()
                                    ?: prepared.initialCandidates
                            selection = selectLiveTrackingCandidate(candidates)
                            val activeSettings = settings
                            if (selection == null || activeSettings == null) {
                                "no_candidate"
                            } else if (
                                !canContinueLiveTrackingSend(
                                    isPaused,
                                    isStopping,
                                    stop = false,
                                    isPauseRequested = pauseRequested,
                                )
                            ) {
                                "cancelled_lifecycle"
                            } else {
                                selectedTransmission =
                                    transmitSelectedLocationLocked(
                                        settings = activeSettings,
                                        candidates = candidates,
                                        generation = generation,
                                        context = cycleContext,
                                    )
                                selection = selectedTransmission.selection
                                selectedTransmission.outcome
                            }
                        }
                    }

                if (fromSharedSource && sendOutcome == "no_candidate") {
                    sharedRejectedUntilElapsedMillis = SystemClock.elapsedRealtime() + updateIntervalMs()
                    sharedRejectionSignal.tryEmit(Unit)
                }
                recoverAfterCycle = sendOutcome != "queued"
                recordLiveTrackingDelivery(
                    LiveTrackingDeliveryDiagnostic(
                        "cycle_" + sendOutcome,
                        retainedCycles.pointId(prepared.id),
                        selection?.candidate?.fix?.epochMilliseconds,
                        context = cycleContext,
                    ),
                )
                val acquisition = prepared.acquisition
                val selectedCandidate = selection?.candidate
                recordLiveTrackingAcquisition(
                    LiveTrackingAcquisitionDiagnostic(
                        cycleId = prepared.id,
                        intervalMillis = acquisition?.cycle?.intervalMillis ?: prepared.intervalMillis,
                        reason = acquisition?.cycle?.reason ?: LiveTrackingAcquisitionReason.NONE,
                        initialAccuracyMeters = prepared.initialDecision?.accuracyMeters,
                        initialQualityResult = prepared.initialDecision?.result,
                        extraFixesDelivered = acquisition?.cycle?.extraFixesDelivered ?: 0,
                        extraFixesAccepted = acquisition?.cycle?.extraFixesAccepted ?: 0,
                        extraFixesRejected = acquisition?.cycle?.extraFixesRejected ?: 0,
                        extraFixesSuspect = acquisition?.cycle?.extraFixesSuspect ?: 0,
                        durationMillis = acquisition?.durationMillis ?: 0L,
                        selectedCandidateAccuracyMeters = selectedCandidate?.decision?.accuracyMeters,
                        selectedCandidateAgeMillis =
                            selectedCandidate?.fix?.let {
                                liveTrackingLocationAgeMillis(
                                    it,
                                    SystemClock.elapsedRealtimeNanos(),
                                    System.currentTimeMillis(),
                                )
                            },
                        selectionReason = selection?.selectionReason ?: "none",
                        usedScheduledFallback = selectedCandidate?.isScheduledFallback == true,
                        earlyTargetReached = acquisition?.cycle?.earlyTargetReached == true,
                        timedOut = acquisition?.timedOut == true,
                        registrationFailed = acquisition?.registrationFailed == true,
                        cancellation = acquisition?.cancellation,
                        staleFixesIgnored = acquisition?.cycle?.staleFixesIgnored ?: 0,
                        duplicateFixesIgnored = acquisition?.cycle?.duplicateFixesIgnored ?: 0,
                        outcome = acquisitionOutcome(acquisition, sendOutcome, selectedCandidate),
                        cleanupTimedOut = acquisition?.cleanupTimedOut == true,
                        cleanupFailed = acquisition?.cleanupFailed == true,
                        context = cycleContext,
                    ),
                )
                acquisition
                    ?.takeIf { it.cycle.reason == LiveTrackingAcquisitionReason.SUSPECT_CONFIRMATION }
                    ?.let { recordRescueOutcome(it, selectedCandidate) }
            }
        } catch (error: CancellationException) {
            recordLiveTrackingDelivery(LiveTrackingDeliveryDiagnostic("cycle_cancelled_retained", context = context))
            throw error
        } catch (error: Exception) {
            recordLiveTrackingDelivery(
                LiveTrackingDeliveryDiagnostic(
                    "cycle_failed",
                    failure = error.toLiveTrackingFailureCode(),
                    context = context,
                ),
            )
            LiveTrackingSessionStore.setError(
                "Tracking data could not be processed: " + error.toLiveTrackingErrorText(),
            )
        } finally {
            retainedCycleId?.let(retainedCycles::release)
            if (recoverAfterCycle) requestUploadRecovery()
        }
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod", "ReturnCount")
    private fun prepareScheduledCycleLocked(
        locations: List<Location>,
        source: LiveTrackingFixSource,
        generation: LiveTrackingGeneration,
        cycleId: Long,
    ): PreparedScheduledCycle? {
        if (!canContinueLiveTrackingSend(isPaused, isStopping, stop = false, isPauseRequested = pauseRequested)) {
            return null
        }
        if (settings == null || locations.isEmpty()) return null

        val context = trackingContext(generation, cycleId)
        val intervalMillis = updateIntervalMs()
        var lastLocation: Location? = null
        var lastFix: LiveTrackingLocationFix? = null
        var initialDecision: LiveTrackingLocationQualityDecision? = null
        val candidatePool = LiveTrackingScheduledCandidatePool<Location>()
        val confirmationBudget = LiveTrackingCycleConfirmationBudget()
        var allObservationsRejected = true

        val orderedLocations =
            sortLiveTrackingFixesChronologically(
                locations.map { it to it.toLiveTrackingLocationFix() },
            )
        for ((location, fix) in orderedLocations) {
            val comparison = lastProcessedFix?.let { compareLiveTrackingFixTime(fix, it) }
            if (comparison?.let { it <= 0 } == true) {
                recordLiveTrackingEvent(
                    context,
                    if (comparison == 0) "duplicate_ignored" else "stale_ignored",
                    fixTimestampEpochMillis = fix.epochMilliseconds,
                )
                continue
            }
            val allowPendingAreaConfirmation = confirmationBudget.allowsPendingAreaConfirmation()
            val decision =
                locationQualityGate.evaluate(
                    fix = fix,
                    nowElapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos(),
                    nowEpochMilliseconds = System.currentTimeMillis(),
                    startupStaleReason =
                        if (source == LiveTrackingFixSource.CACHED_STARTUP) {
                            "stale_startup_cache"
                        } else {
                            "stale_startup_callback"
                        },
                    allowPendingAreaConfirmation = allowPendingAreaConfirmation,
                )
            confirmationBudget.record(decision)
            // Rejected startup observations must not exclude an older, valid startup cache either.
            if (decision.result != LiveTrackingLocationQualityResult.REJECT || locationQualityGate.hasFreshInitialFix) {
                lastProcessedFix = fix
            }
            if (decision.result != LiveTrackingLocationQualityResult.REJECT) allObservationsRejected = false
            lastLocation = location
            lastFix = fix
            initialDecision = decision
            candidatePool.record(
                decision,
                if (decision.result == LiveTrackingLocationQualityResult.ACCEPT) {
                    LiveTrackingCandidate(location, fix, decision)
                } else {
                    null
                },
            )
            retainCycleCandidate(cycleId, candidatePool.acceptedCandidates(), context)
            LiveTrackingDiagnostics.recordLiveTrackingFix(
                source = source,
                decision = decision,
                androidSpeedMetersPerSecond = fix.speedMetersPerSecond,
                isMockLocation = location.isMockLocationForDiagnostics(),
                gsmSignalPercent = cellularSignalMonitor.currentPercent(),
                queueSize = diagnosticPositionQueueSize(),
                context = context,
                fixTimestampEpochMillis = fix.epochMilliseconds,
            )
            if (decision.result != LiveTrackingLocationQualityResult.ACCEPT) {
                LiveTrackingDiagnostics.recordLocationQuality(
                    decision = decision,
                    gsmSignalPercent = cellularSignalMonitor.currentPercent(),
                )
            }
        }

        val decision =
            initialDecision ?: return PreparedScheduledCycle(
                id = cycleId,
                intervalMillis = intervalMillis,
                initialDecision = null,
                initialCandidates = candidatePool.acceptedCandidates(),
                acquisition = null,
                confirmationBudget = confirmationBudget,
                allObservationsRejected = allObservationsRejected,
            )
        val location =
            lastLocation
                ?: return PreparedScheduledCycle(
                    cycleId,
                    intervalMillis,
                    decision,
                    candidatePool.acceptedCandidates(),
                    null,
                    confirmationBudget,
                    allObservationsRejected,
                )
        val fix = checkNotNull(lastFix)
        val scheduledFallbacks = candidatePool.scheduledFallbacks()
        var acquisition: ActiveAcquisition? = null
        when (decision.result) {
            LiveTrackingLocationQualityResult.ACCEPT -> {
                val eligible =
                    shouldRefineLiveTrackingAccuracy(
                        LiveTrackingAccuracyRefinementContext(
                            source = source,
                            result = decision.result,
                            intervalMillis = intervalMillis,
                            accuracyMeters = decision.accuracyMeters,
                            hasFineLocationPermission = hasFineLocationPermission(),
                            sessionActive =
                                settings != null &&
                                    !isPaused &&
                                    !isStopping &&
                                    !pauseRequested,
                            acquisitionRunning = orchestration.hasActiveAcquisition(),
                        ),
                    )
                if (eligible) {
                    acquisition =
                        createActiveAcquisition(
                            AcquisitionRequest(
                                generation = generation,
                                cycleId = cycleId,
                                intervalMillis = intervalMillis,
                                reason = LiveTrackingAcquisitionReason.ACCURACY_REFINEMENT,
                                initialFix = fix,
                                initialDecision = decision,
                                initialCandidates = scheduledFallbacks,
                                trigger = null,
                                confirmationBudget = confirmationBudget,
                                rescueCooldownPending = false,
                            ),
                        ).takeIf { orchestration.publishAcquisition(it) }
                }
            }
            LiveTrackingLocationQualityResult.SUSPECT -> {
                if (source == LiveTrackingFixSource.CALLBACK) {
                    LiveTrackingSessionStore.setStatus("Waiting for GPS confirmation")
                    updateNotification("Waiting for GPS confirmation")
                }
                val cooldownRemaining =
                    orchestration.rescueCooldownRemainingMillis(
                        nowElapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos(),
                        cooldownMillis = RESCUE_COOLDOWN_MILLIS,
                    )
                val canRescue =
                    source == LiveTrackingFixSource.CALLBACK && cooldownRemaining == null && hasLocationPermission()
                if (canRescue) {
                    acquisition =
                        createActiveAcquisition(
                            AcquisitionRequest(
                                generation = generation,
                                cycleId = cycleId,
                                intervalMillis = intervalMillis,
                                reason = LiveTrackingAcquisitionReason.SUSPECT_CONFIRMATION,
                                initialFix = fix,
                                initialDecision = decision,
                                initialCandidates = scheduledFallbacks,
                                trigger = decision.reason,
                                confirmationBudget = confirmationBudget,
                                rescueCooldownPending = true,
                            ),
                        ).takeIf { orchestration.publishAcquisition(it) }
                } else {
                    recordLiveTrackingRescue(
                        LiveTrackingRescueDiagnostic(
                            requested = false,
                            trigger = decision.reason,
                            context = context,
                            cooldownRemainingMillis = cooldownRemaining,
                            skippedBecauseCooldown =
                                source == LiveTrackingFixSource.CALLBACK && cooldownRemaining != null,
                            outcome =
                                if (source == LiveTrackingFixSource.CALLBACK) {
                                    "unavailable"
                                } else {
                                    "not_periodic_callback"
                                },
                        ),
                    )
                }
            }
            LiveTrackingLocationQualityResult.REJECT -> Unit
        }

        acquisition?.let {
            recordLiveTrackingEvent(it.trackingContext(), "acquisition_published_${it.cycle.reason.name}")
        }
        return PreparedScheduledCycle(
            id = cycleId,
            intervalMillis = intervalMillis,
            initialDecision = decision,
            initialCandidates = candidatePool.acceptedCandidates(),
            acquisition = acquisition,
            confirmationBudget = confirmationBudget,
            allObservationsRejected = allObservationsRejected,
        )
    }

    private fun createActiveAcquisition(request: AcquisitionRequest): ActiveAcquisition {
        val cycle =
            LiveTrackingAcquisitionCycle(
                request.cycleId,
                request.reason,
                request.intervalMillis,
                request.initialCandidates,
            )
        lateinit var acquisition: ActiveAcquisition
        val callback =
            object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    val locations = result.locations.toList()
                    if (locations.isEmpty()) return
                    serviceScope.launch { handleAcquisitionResult(acquisition, locations) }
                }
            }
        acquisition =
            ActiveAcquisition(
                generation = request.generation,
                cycle = cycle,
                initialFix = request.initialFix,
                initialDecision = request.initialDecision,
                trigger = request.trigger,
                startedElapsedRealtimeMillis = SystemClock.elapsedRealtime(),
                callback = callback,
                confirmationBudget = request.confirmationBudget,
                rescueCooldownPending = request.rescueCooldownPending,
            )
        return acquisition
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod", "LoopWithTooManyJumpStatements")
    private suspend fun handleAcquisitionResult(
        acquisition: ActiveAcquisition,
        locations: List<Location>,
    ) {
        var completionReason: String? = null
        run {
            val handled =
                orchestration.withAcquisition(acquisition) {
                    val ordered =
                        sortLiveTrackingFixesChronologically(
                            locations.map { it to it.toLiveTrackingLocationFix() },
                        )
                    for ((location, fix) in ordered) {
                        if (
                            !canContinueLiveTrackingSend(
                                isPaused,
                                isStopping,
                                stop = false,
                                isPauseRequested = pauseRequested,
                            )
                        ) {
                            return@withAcquisition
                        }
                        if (!acquisition.cycle.consumeDeliveredFix()) {
                            recordLiveTrackingEvent(acquisition.trackingContext(), "update_budget_exhausted")
                            continue
                        }
                        val initialComparison = compareLiveTrackingFixTime(fix, acquisition.initialFix)
                        val previousComparison = lastProcessedFix?.let { compareLiveTrackingFixTime(fix, it) }
                        if (initialComparison <= 0 || previousComparison?.let { it <= 0 } == true) {
                            val duplicate = initialComparison == 0 || previousComparison == 0
                            acquisition.cycle.recordIgnoredFix(duplicate)
                            recordLiveTrackingEvent(
                                acquisition.trackingContext(),
                                if (duplicate) "duplicate_ignored" else "stale_ignored",
                                fixTimestampEpochMillis = fix.epochMilliseconds,
                            )
                            continue
                        }
                        if (acquisition.rescueCooldownPending && !beginRescueActivity(acquisition)) {
                            completionReason = "confirmation_cooldown_blocked"
                            break
                        }
                        lastProcessedFix = fix
                        val mayAdvanceConfirmation = acquisition.confirmationBudget.allowsPendingAreaConfirmation()
                        val decision =
                            locationQualityGate.evaluate(
                                fix = fix,
                                nowElapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos(),
                                nowEpochMilliseconds = System.currentTimeMillis(),
                                startupStaleReason = "stale_refinement_fix",
                                allowPendingAreaConfirmation = mayAdvanceConfirmation,
                            )
                        acquisition.confirmationBudget.record(decision)
                        val candidate =
                            if (decision.result == LiveTrackingLocationQualityResult.ACCEPT) {
                                LiveTrackingCandidate(location, fix, decision)
                            } else {
                                null
                            }
                        acquisition.cycle.recordDecision(decision, candidate)
                        retainCycleCandidate(
                            acquisition.cycle.id,
                            acquisition.cycle.eligibleCandidates(),
                            acquisition.trackingContext(),
                        )
                        LiveTrackingDiagnostics.recordLiveTrackingFix(
                            source = LiveTrackingFixSource.EXPLICIT_FRESH,
                            decision = decision,
                            androidSpeedMetersPerSecond = fix.speedMetersPerSecond,
                            isMockLocation = location.isMockLocationForDiagnostics(),
                            gsmSignalPercent = cellularSignalMonitor.currentPercent(),
                            queueSize = diagnosticPositionQueueSize(),
                            context = acquisition.trackingContext(),
                            fixTimestampEpochMillis = fix.epochMilliseconds,
                        )
                        if (decision.result != LiveTrackingLocationQualityResult.ACCEPT) {
                            LiveTrackingDiagnostics.recordLocationQuality(
                                decision,
                                cellularSignalMonitor.currentPercent(),
                            )
                        }
                        if (decision.result == LiveTrackingLocationQualityResult.SUSPECT &&
                            acquisition.cycle.reason == LiveTrackingAcquisitionReason.ACCURACY_REFINEMENT
                        ) {
                            completionReason = handOffRefinementToSuspectConfirmation(acquisition, decision)
                            if (completionReason != null) break
                        }
                        if (acquisition.cycle.reason == LiveTrackingAcquisitionReason.SUSPECT_CONFIRMATION &&
                            decision.result == LiveTrackingLocationQualityResult.ACCEPT
                        ) {
                            completionReason = "suspect_confirmed"
                        }
                        if (completionReason == null && acquisition.cycle.hasReachedTarget()) {
                            completionReason = "target_reached"
                        }
                        if (completionReason != null) break
                    }
                    if (completionReason == null && acquisition.cycle.extraFixesDelivered >= MAX_ACCURACY_EXTRA_FIXES) {
                        completionReason = "budget_exhausted"
                    }
                    completionReason?.let { completeAcquisitionLocked(acquisition, it) }
                    true
                }
            if (handled == null) {
                recordLiveTrackingEvent(acquisition.trackingContext(), "late_callback_ignored")
            }
        }
        if (completionReason != null) removeAcquisitionCallback(acquisition)
    }

    @Suppress("ReturnCount")
    private fun handOffRefinementToSuspectConfirmation(
        acquisition: ActiveAcquisition,
        decision: LiveTrackingLocationQualityDecision,
    ): String? {
        acquisition.trigger = decision.reason
        val now = SystemClock.elapsedRealtimeNanos()
        val cooldownRemaining =
            orchestration.rescueCooldownRemainingMillis(
                nowElapsedRealtimeNanos = now,
                cooldownMillis = RESCUE_COOLDOWN_MILLIS,
            )
        when (
            handoffLiveTrackingAcquisitionToConfirmation(
                acquisition.cycle,
                cooldownRemaining,
                hasLocationPermission(),
            )
        ) {
            LiveTrackingConfirmationHandoff.UNAVAILABLE -> return "confirmation_unavailable"
            LiveTrackingConfirmationHandoff.COOLDOWN_BLOCKED -> {
                acquisition.rescueSkippedCooldown = true
                return "confirmation_cooldown_blocked"
            }
            LiveTrackingConfirmationHandoff.NOT_APPLICABLE -> return null
            LiveTrackingConfirmationHandoff.CONTINUE -> Unit
        }
        return if (beginRescueActivity(acquisition)) null else "confirmation_cooldown_blocked"
    }

    @SuppressLint("MissingPermission")
    // Keep registration, bounded waiting and cleanup together to preserve lifecycle ordering.
    @Suppress("CyclomaticComplexMethod", "LongMethod")
    private suspend fun awaitAcquisition(acquisition: ActiveAcquisition) {
        try {
            val request = liveTrackingRefinementLocationRequest()
            val registrationTask =
                orchestration.registerAcquisition(
                    acquisition = acquisition,
                    sessionActive = { canRegisterAcquisition(acquisition) },
                    register = {
                        recordLiveTrackingEvent(acquisition.trackingContext(), "registration_requested")
                        locationClient
                            .requestLocationUpdates(request, acquisition.callback, mainLooper)
                            .also { task ->
                                task.addOnCompleteListener { completedTask ->
                                    onAcquisitionRegistrationComplete(acquisition, completedTask)
                                }
                            }
                    },
                )
            if (registrationTask == null) {
                completeAcquisitionLocked(acquisition, "cancelled_before_registration")
                return
            }
            val remainingBeforeRegistration = acquisitionRemainingMillis(acquisition)
            val registered =
                withTimeoutOrNull(remainingBeforeRegistration) {
                    select<Boolean?> {
                        acquisition.registrationResult.onAwait { it }
                        acquisition.completion.onAwait { null }
                    }
                }
            if (registered == null && !acquisition.cycle.completed) {
                acquisition.timedOut = true
                completeAcquisitionLocked(acquisition, "timeout")
            } else if (registered == false && !acquisition.cycle.completed) {
                completeAcquisitionLocked(acquisition, "registration_cancelled")
            } else if (registered == true && !isAcquisitionActive(acquisition)) {
                requestAcquisitionCallbackRemoval(acquisition, "late_registration_cleanup")
            } else if (registered == true) {
                val completed =
                    withTimeoutOrNull(acquisitionRemainingMillis(acquisition)) {
                        acquisition.completion.await()
                    }
                if (completed == null && !acquisition.cycle.completed) {
                    acquisition.timedOut = true
                    completeAcquisitionLocked(acquisition, "timeout")
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            if (!acquisition.cycle.completed) {
                acquisition.registrationFailed = true
                completeAcquisitionLocked(acquisition, "registration_failure")
            }
        } finally {
            removeAcquisitionCallback(acquisition)
            acquisition.durationMillis =
                (SystemClock.elapsedRealtime() - acquisition.startedElapsedRealtimeMillis).coerceAtLeast(0L)
        }
    }

    private fun completeAcquisitionLocked(
        acquisition: ActiveAcquisition,
        outcome: String,
    ) {
        orchestration.finishAcquisition(acquisition) {
            acquisition.outcome = outcome
            acquisition.cycle.complete()
            recordLiveTrackingEvent(acquisition.trackingContext(), "acquisition_completed_$outcome")
            acquisition.completion.complete(outcome)
        }
    }

    private fun recordCancelledAcquisition(
        acquisition: ActiveAcquisition,
        reason: String,
    ) {
        acquisition.cancellation = reason
        acquisition.outcome = "cancelled_$reason"
        acquisition.cycle.complete()
        acquisition.completion.complete(checkNotNull(acquisition.outcome))
        recordLiveTrackingEvent(acquisition.trackingContext(), "cancelled_$reason")
        requestAcquisitionCallbackRemoval(acquisition, "cancel_cleanup")
    }

    private suspend fun removeAcquisitionCallback(acquisition: ActiveAcquisition) {
        withContext(NonCancellable) {
            recordLiveTrackingEvent(acquisition.trackingContext(), "callback_removal_requested")
            val removal =
                runCatching { locationClient.removeLocationUpdates(acquisition.callback) }
                    .getOrElse {
                        acquisition.cleanupFailed = true
                        recordLiveTrackingEvent(acquisition.trackingContext(), "callback_cleanup_failure")
                        return@withContext
                    }
            // Observe late acknowledgements even if the bounded cleanup wait has already timed out.
            removal.addOnCompleteListener { task ->
                recordLiveTrackingEvent(
                    acquisition.trackingContext(),
                    if (task.isSuccessful) "callback_removal_acknowledged" else "callback_removal_ack_failed",
                )
            }
            val finished =
                runCatching {
                    withTimeoutOrNull(ACQUISITION_CLEANUP_TIMEOUT_MS) {
                        removal.await()
                        true
                    } ?: false
                }.getOrElse {
                    acquisition.cleanupFailed = true
                    recordLiveTrackingEvent(acquisition.trackingContext(), "callback_cleanup_failure")
                    false
                }
            if (!finished && !acquisition.cleanupFailed) {
                acquisition.cleanupTimedOut = true
                recordLiveTrackingEvent(acquisition.trackingContext(), "callback_cleanup_timeout")
            }
        }
    }

    private fun canRegisterAcquisition(acquisition: ActiveAcquisition): Boolean =
        orchestration.isAcquisitionActive(acquisition) &&
            !acquisition.cycle.completed &&
            settings != null &&
            !isPaused &&
            !pauseRequested &&
            !isStopping &&
            (
                acquisition.cycle.reason != LiveTrackingAcquisitionReason.ACCURACY_REFINEMENT ||
                    hasFineLocationPermission()
            )

    private fun isAcquisitionActive(acquisition: ActiveAcquisition): Boolean =
        orchestration.isAcquisitionActive(acquisition) &&
            settings != null &&
            !isPaused &&
            !pauseRequested &&
            !isStopping

    private fun acquisitionRemainingMillis(acquisition: ActiveAcquisition): Long =
        (
            ACQUISITION_WINDOW_MS -
                (SystemClock.elapsedRealtime() - acquisition.startedElapsedRealtimeMillis).coerceAtLeast(0L)
        ).coerceAtLeast(0L)

    @Suppress("ReturnCount")
    private fun onAcquisitionRegistrationComplete(
        acquisition: ActiveAcquisition,
        task: Task<Void>,
    ) {
        if (!task.isSuccessful) {
            recordLiveTrackingEvent(acquisition.trackingContext(), "registration_ack_failed")
            acquisition.registrationResult.completeExceptionally(
                task.exception ?: IllegalStateException("Location callback registration failed"),
            )
            return
        }
        val retained =
            orchestration.acknowledgeRegistration(
                acquisition = acquisition,
                sessionActive = { canRegisterAcquisition(acquisition) },
                removeLateRegistration = {
                    requestAcquisitionCallbackRemoval(acquisition, "late_registration_cleanup")
                },
            )
        if (!retained) {
            recordLiveTrackingEvent(acquisition.trackingContext(), "registration_ack_cleanup_only")
            acquisition.registrationResult.complete(false)
            return
        }
        recordLiveTrackingEvent(acquisition.trackingContext(), "registration_ack_owned")
        val registered =
            orchestration.withAcquisition(acquisition) {
                if (acquisition.rescueCooldownPending && !beginRescueActivity(acquisition)) {
                    completeAcquisitionLocked(acquisition, "confirmation_cooldown_blocked")
                    requestAcquisitionCallbackRemoval(acquisition, "cooldown_cleanup")
                    false
                } else {
                    true
                }
            } ?: false
        acquisition.registrationResult.complete(registered)
    }

    private fun beginRescueActivity(acquisition: ActiveAcquisition): Boolean =
        orchestration.withAcquisition(acquisition) {
            orchestration
                .beginRescueActivity(
                    acquisition = acquisition,
                    nowElapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos(),
                    cooldownMillis = RESCUE_COOLDOWN_MILLIS,
                ) {
                    acquisition.rescueCooldownPending = false
                    acquisition.rescueWasRequested = true
                    recordLiveTrackingEvent(
                        acquisition.trackingContext(),
                        "rescue_cooldown_initialized",
                        RESCUE_COOLDOWN_MILLIS,
                    )
                    recordLiveTrackingRescue(
                        LiveTrackingRescueDiagnostic(
                            requested = true,
                            trigger = acquisition.trigger ?: acquisition.initialDecision.reason,
                            context = acquisition.trackingContext(),
                            cooldownRemainingMillis = RESCUE_COOLDOWN_MILLIS,
                        ),
                    )
                }.also { allowed ->
                    recordLiveTrackingEvent(
                        acquisition.trackingContext(),
                        if (allowed) "rescue_cooldown_allowed" else "rescue_cooldown_blocked",
                        orchestration.rescueCooldownRemainingMillis(
                            SystemClock.elapsedRealtimeNanos(),
                            RESCUE_COOLDOWN_MILLIS,
                        ),
                    )
                    if (!allowed) acquisition.rescueSkippedCooldown = true
                }
        } ?: false

    private fun requestAcquisitionCallbackRemoval(
        acquisition: ActiveAcquisition,
        event: String,
    ) {
        recordLiveTrackingEvent(acquisition.trackingContext(), event)
        val removal =
            runCatching { locationClient.removeLocationUpdates(acquisition.callback) }
                .getOrElse {
                    acquisition.cleanupFailed = true
                    recordLiveTrackingEvent(acquisition.trackingContext(), "callback_cleanup_failure")
                    return
                }
        val cleanupTimeoutHandler = if (event == "late_registration_cleanup") Handler(mainLooper) else null
        val cleanupTimeout =
            Runnable {
                if (!removal.isComplete) {
                    acquisition.cleanupTimedOut = true
                    recordLiveTrackingEvent(acquisition.trackingContext(), "callback_cleanup_timeout")
                }
            }
        cleanupTimeoutHandler?.postDelayed(cleanupTimeout, ACQUISITION_CLEANUP_TIMEOUT_MS)
        removal.addOnCompleteListener { task ->
            cleanupTimeoutHandler?.removeCallbacks(cleanupTimeout)
            if (!task.isSuccessful) {
                acquisition.cleanupFailed = true
                recordLiveTrackingEvent(acquisition.trackingContext(), "callback_cleanup_failure")
            } else {
                recordLiveTrackingEvent(acquisition.trackingContext(), "callback_removal_acknowledged")
            }
        }
    }

    private fun acquisitionOutcome(
        acquisition: ActiveAcquisition?,
        sendOutcome: String,
        selected: LiveTrackingCandidate<Location>?,
    ): String =
        liveTrackingAcquisitionOutcome(
            acquisitionOutcome = acquisition?.outcome,
            transmissionOutcome = sendOutcome,
            hasCandidate = selected != null,
            usesScheduledFallback = selected?.isScheduledFallback == true,
        )

    private fun recordRescueOutcome(
        acquisition: ActiveAcquisition,
        selected: LiveTrackingCandidate<Location>?,
    ) {
        val decision = selected?.decision
        recordLiveTrackingRescue(
            LiveTrackingRescueDiagnostic(
                requested = acquisition.rescueWasRequested,
                trigger = acquisition.trigger ?: acquisition.initialDecision.reason,
                context = acquisition.trackingContext(),
                skippedBecauseCooldown = acquisition.rescueSkippedCooldown,
                resultAgeMillis = decision?.fixAgeMillis,
                accuracyMeters = decision?.accuracyMeters,
                speedMetersPerSecond = selected?.fix?.speedMetersPerSecond,
                outcome =
                    when {
                        acquisition.rescueSkippedCooldown -> "cooldown_blocked"
                        !acquisition.rescueWasRequested -> acquisition.outcome ?: "unavailable"
                        selected == null -> acquisition.outcome ?: "inconclusive"
                        selected.isScheduledFallback -> "fallback_after_inconclusive"
                        decision?.suspectResolution == LiveTrackingSuspectResolution.REJECTED ->
                            "returned_previous_area"
                        else -> "confirmed_candidate"
                    },
            ),
        )
    }

    @Suppress(
        "LongMethod",
        "CyclomaticComplexMethod",
        "ReturnCount",
        "TooGenericExceptionCaught",
        "NestedBlockDepth",
        "LoopWithTooManyJumpStatements",
    )
    private suspend fun transmitSelectedLocationLocked(
        settings: LiveTrackingSettings,
        candidates: List<LiveTrackingCandidate<Location>>,
        generation: LiveTrackingGeneration,
        context: LiveTrackingDiagnosticContext,
    ): TransmissionResult {
        val cycleId = checkNotNull(context.cycleId)
        var selection = selectLiveTrackingCandidate(candidates)
        val pointId = retainedCycles.pointId(cycleId) ?: return TransmissionResult("no_candidate", selection)
        var attemptedUpdate: ArkluzLocationUpdate? = null
        if (!orchestration.isCurrent(generation) ||
            !canContinueLiveTrackingSend(isPaused, isStopping, false, pauseRequested)
        ) {
            return TransmissionResult("cancelled_lifecycle", selection)
        }
        val before = diagnosticPositionQueueSize()
        try {
            val retained = LiveTrackingPositionQueue.findById(this, pointId)
            if (retained == null) return TransmissionResult("no_candidate", selection)
            ensurePendingResume(retained)
            val controlsStarted = SystemClock.elapsedRealtime()
            flushPendingSessionControlsLocked()
            recordLiveTrackingDelivery(
                LiveTrackingDeliveryDiagnostic(
                    "control_wait_finished",
                    pointId,
                    retained.epochMilliseconds,
                    durationMillis = SystemClock.elapsedRealtime() - controlsStarted,
                    context = context,
                ),
            )
            // A successful start already transmitted this cycle's retained point.
            if (LiveTrackingPositionQueue.findById(this, pointId) == null) {
                return TransmissionResult("sent", selection)
            }
            if (!orchestration.isCurrent(generation) ||
                !canContinueLiveTrackingSend(isPaused, isStopping, false, pauseRequested)
            ) {
                return TransmissionResult("cancelled_lifecycle", selection)
            }
            selection =
                selectFreshLiveTrackingCandidate(
                    candidates,
                    SystemClock.elapsedRealtimeNanos(),
                    System.currentTimeMillis(),
                )
            if (selection == null) return TransmissionResult("queued_stale_before_send", null)
            val selected = selection.candidate
            val update =
                arkluzClient
                    .buildLocationUpdate(
                        settings,
                        selected.value,
                        start = !sentStart,
                        stop = false,
                        locationDiagnostics = selected.decision.toDiagnostics(),
                    ).copy(pointId = pointId)
                    .withRetainedSignal()
            val retainedUnderOwner =
                orchestration.withGeneration(generation) {
                    if (canContinueLiveTrackingSend(isPaused, isStopping, false, pauseRequested)) {
                        LiveTrackingPositionQueue.enqueue(this, update)
                        true
                    } else {
                        false
                    }
                }
            if (retainedUnderOwner != true) return TransmissionResult("cancelled_lifecycle", selection)
            val afterBuild =
                selectFreshLiveTrackingCandidate(
                    listOf(selected),
                    SystemClock.elapsedRealtimeNanos(),
                    System.currentTimeMillis(),
                )
            if (afterBuild == null) return TransmissionResult("queued_stale_before_send", selection)
            if (!orchestration.isCurrent(generation) ||
                !canContinueLiveTrackingSend(isPaused, isStopping, false, pauseRequested)
            ) {
                return TransmissionResult("cancelled_lifecycle", selection)
            }
            attemptedUpdate = update
            val result =
                sendTrackingUpdate(
                    update,
                    context,
                    liveTrackingLocationAgeMillis(
                        selected.fix,
                        SystemClock.elapsedRealtimeNanos(),
                        System.currentTimeMillis(),
                    ),
                    canSend = {
                        orchestration.isCurrent(generation) &&
                            canContinueLiveTrackingSend(isPaused, isStopping, false, pauseRequested) &&
                            selectFreshLiveTrackingCandidate(
                                listOf(selected),
                                SystemClock.elapsedRealtimeNanos(),
                                System.currentTimeMillis(),
                            ) != null
                    },
                )
            if (update.start) {
                sentStart = true
                result.dateId?.let { dateId = it }
                persistActiveSession()
            }
            LiveTrackingPositionQueue.acknowledge(this, update)
            LiveTrackingDiagnostics.recordLiveTrackingTransmission(
                false,
                update.epochMilliseconds,
                diagnosticFixAgeMillis(update.epochMilliseconds),
                update.gsmSignalPercent,
                before,
                diagnosticPositionQueueSize(),
                "success",
                context,
            )
            if (canContinueLiveTrackingSend(isPaused, isStopping, false, pauseRequested)) {
                LiveTrackingSessionStore.setSent("Position sent")
                updateNotification("Position sent")
            }
            return TransmissionResult("sent", selection)
        } catch (error: CancellationException) {
            recordLiveTrackingDelivery(
                LiveTrackingDeliveryDiagnostic("send_cancelled_retained", pointId, context = context),
            )
            throw error
        } catch (error: Exception) {
            // A failed replay elsewhere must not alter signal measured at the historical point.
            attemptedUpdate?.let { markFailedGpsTransmission(it, error) }
            attemptedUpdate?.takeIf { it.start && !sentStart }?.let { startup ->
                orchestration.withGeneration(generation) {
                    if (canContinueLiveTrackingSend(isPaused, isStopping, false, pauseRequested) &&
                        LiveTrackingControlQueue.load(this).none { it.start }
                    ) {
                        LiveTrackingControlQueue.enqueue(this, startup.withRetainedSignal())
                        ensureControlRetry()
                    }
                }
            }
            recordLiveTrackingDelivery(
                LiveTrackingDeliveryDiagnostic(
                    "send_failed_retained",
                    pointId,
                    selection?.candidate?.fix?.epochMilliseconds,
                    failure = error.toLiveTrackingFailureCode(),
                    context = context,
                ),
            )
            LiveTrackingDiagnostics.recordLiveTrackingPositionQueued(diagnosticPositionQueueSize() ?: 0)
            if (!isStopping && !isPaused) {
                LiveTrackingSessionStore.setError("GPS stored for retry: " + error.toLiveTrackingErrorText())
                updateNotification("GPS stored for retry")
            }
            return TransmissionResult("queued", selection)
        }
    }

    private fun retainCycleCandidate(
        cycleId: Long,
        candidates: List<LiveTrackingCandidate<Location>>,
        context: LiveTrackingDiagnosticContext,
    ) {
        val activeSettings =
            settings?.takeIf {
                canContinueLiveTrackingSend(isPaused, isStopping, false, pauseRequested)
            } ?: return
        val selected =
            selectFreshLiveTrackingCandidate(
                candidates,
                SystemClock.elapsedRealtimeNanos(),
                System.currentTimeMillis(),
            )?.candidate ?: return
        val pointId = retainedCycles.claim(cycleId)
        val update =
            arkluzClient
                .buildLocationUpdate(
                    activeSettings,
                    selected.value,
                    start = false,
                    stop = false,
                    locationDiagnostics = selected.decision.toDiagnostics(),
                ).copy(
                    pointId = pointId,
                    gsmSignalPercent =
                        if (networkMonitor.isDisconnected()) 0 else cellularSignalMonitor.currentPercent(),
                )
        val previous = LiveTrackingPositionQueue.findById(this, pointId)
        if (previous?.isSameGpsPoint(update) != true) {
            val size = LiveTrackingPositionQueue.enqueue(this, update)
            lastLocation = selected.value
            lastStoredPosition = update
            persistActiveSession()
            recordLiveTrackingDelivery(
                LiveTrackingDeliveryDiagnostic(
                    "point_retained",
                    pointId,
                    update.epochMilliseconds,
                    size,
                    context = context,
                ),
            )
        }
    }

    private fun ensurePendingPause(position: ArkluzLocationUpdate) {
        if (!pauseControlPending || (!isPaused && !isStopping)) return
        val controls = LiveTrackingControlQueue.load(this)
        if (controls.lastOrNull()?.pause != true) {
            LiveTrackingControlQueue.enqueue(
                this,
                position.asStoredGpsPoint().copy(pause = true, dateId = dateId, pointId = null),
            )
            ensureControlRetry()
        }
        pauseControlPending = false
        persistActiveSession()
    }

    private fun ensurePendingResume(position: ArkluzLocationUpdate) {
        val controls = LiveTrackingControlQueue.load(this)
        if (resumeControlPending) {
            if (controls.lastOrNull()?.resume != true) {
                LiveTrackingControlQueue.enqueue(
                    this,
                    position.asStoredGpsPoint().copy(resume = true, dateId = dateId, pointId = null),
                )
                ensureControlRetry()
            }
            resumeControlPending = false
            persistActiveSession()
        }
    }

    private suspend fun sendTrackingUpdate(
        update: ArkluzLocationUpdate,
        context: LiveTrackingDiagnosticContext? = null,
        fixAgeMillis: Long? = diagnosticFixAgeMillis(update.epochMilliseconds),
        canSend: () -> Boolean = { true },
        batch: List<ArkluzLocationUpdate> = listOf(update),
    ): ArkluzServerResult {
        val queueSize = diagnosticPositionQueueSize()
        if (!networkMonitor.state.value.canAttemptUpload()) {
            LiveTrackingDiagnostics.recordLiveTrackingTransmission(
                isCatchUp = update.isCatchUp,
                fixTimestampEpochMillis = update.epochMilliseconds,
                fixAgeMillis = fixAgeMillis,
                gsmSignalPercent = update.gsmSignalPercent,
                queueSizeBefore = queueSize,
                queueSizeAfter = queueSize,
                outcome = "offline_skipped",
                context = context,
            )
            throw LiveTrackingOfflineException()
        }
        checkUploadRetryDelay()
        recordLiveTrackingDelivery(
            LiveTrackingDeliveryDiagnostic(
                "http_attempt",
                update.pointId,
                update.epochMilliseconds,
                context = context,
            ),
        )
        if (context != null) {
            LiveTrackingDiagnostics.recordLiveTrackingTransmission(
                isCatchUp = update.isCatchUp,
                fixTimestampEpochMillis = update.epochMilliseconds,
                fixAgeMillis = fixAgeMillis,
                gsmSignalPercent = update.gsmSignalPercent,
                queueSizeBefore = queueSize,
                queueSizeAfter = queueSize,
                outcome = "attempt",
                context = context,
            )
        }
        return try {
            arkluzClient.sendLocationBatch(batch, canSend)
        } catch (error: ArkluzHttpException) {
            error.retryAfterMillis?.let { delayMillis ->
                val now = SystemClock.elapsedRealtime()
                retryNotBeforeElapsedMillis = now + delayMillis.coerceAtMost(Long.MAX_VALUE - now)
            }
            throw error
        }
    }

    private fun markFailedGpsTransmission(
        update: ArkluzLocationUpdate,
        error: Exception,
    ) {
        if (error.isArkluzTransportFailure() ||
            (error is LiveTrackingOfflineException && networkMonitor.isDisconnected())
        ) {
            LiveTrackingPositionQueue.markTransmissionFailed(this, update)
        }
    }

    private fun checkUploadRetryDelay() {
        val retryWait = retryNotBeforeElapsedMillis - SystemClock.elapsedRealtime()
        if (retryWait > 0L) throw ArkluzRetryDeferredException(retryWait)
    }

    private fun startNetworkMonitoring() {
        if (networkMonitoringStarted) return
        networkMonitoringStarted = true
        networkMonitor.start()
        ensureControlRetry()
        serviceScope.launch {
            networkMonitor.state.collect { state ->
                recordNetworkEvent("state_changed")
                if (state == LiveTrackingNetworkState.VALIDATED) {
                    requestUploadRecovery()
                }
            }
        }
    }

    private fun requestUploadRecovery() {
        synchronized(recoveryLock) {
            if (isStopping || recoveryJob?.isActive == true) return
            recoveryJob = serviceScope.launch { recoverPendingUploads() }
        }
    }

    // Recovery retains data for every failure class, including parser and storage failures.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun recoverPendingUploads() {
        try {
            while (!isStopping && settings != null) {
                val replayed =
                    sendMutex.withLock {
                        if (isStopping) return@withLock false
                        val controls = LiveTrackingControlQueue.load(this)
                        if (!sentStart && controls.none { it.start }) return@withLock false
                        recordNetworkEvent("recovery_started")
                        recoverLiveTrackingPendingUploads(
                            canAttemptUpload = { networkMonitor.state.value.canAttemptUpload() },
                            flushControls = { flushPendingSessionControlsLocked() },
                            replayPositions = {},
                        )
                        if (sentStart && canContinueLiveTrackingSend(isPaused, isStopping, false, pauseRequested)) {
                            replayStoredGpsPointsLocked() > 0
                        } else {
                            false
                        }
                    }
                if (!replayed) break
                yield()
            }
            recordNetworkEvent("recovery_finished")
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            recordLiveTrackingDelivery(
                LiveTrackingDeliveryDiagnostic("recovery_pending", failure = error.toLiveTrackingFailureCode()),
            )
        }
        if (!isStopping) updateControlSyncStatus()
    }

    private suspend fun awaitNetworkForRetry() {
        if (!networkMonitor.state.value.canAttemptUpload()) recordNetworkEvent("retry_waiting_for_network")
        networkMonitor.state.first { it.canAttemptUpload() }
        val retryWait = retryNotBeforeElapsedMillis - SystemClock.elapsedRealtime()
        if (retryWait > 0L) delay(retryWait)
    }

    private fun recordNetworkEvent(
        event: String,
        fixTimestamp: Long? = null,
        queueSize: Int? = diagnosticPositionQueueSize(),
    ) {
        PhoneDebugCapture.log(
            "LiveTracking",
            "network_event event=$event state=${networkMonitor.state.value} serviceId=$diagnosticServiceId " +
                "fixTsMs=${fixTimestamp ?: "na"} queue=${queueSize ?: "na"}",
        )
    }

    private fun ensureControlRetry() {
        controlRetrySignals.trySend(Unit)
        synchronized(recoveryLock) {
            if (controlRetryJob?.isActive == true) return
            controlRetryJob =
                serviceScope.launch {
                    runLiveTrackingControlRetry(
                        signals = controlRetrySignals,
                        retryDelayMillis = CONTROL_RETRY_DELAY_MS,
                        hasPending = {
                            !isStopping &&
                                (
                                    pauseControlPending ||
                                        resumeControlPending ||
                                        LiveTrackingControlQueue.load(this@LiveTrackingService).isNotEmpty()
                                )
                        },
                        retry = {
                            awaitNetworkForRetry()
                            if (!isStopping) {
                                flushPendingSessionControls()
                                updateControlSyncStatus()
                                requestUploadRecovery()
                            }
                        },
                        onFailure = { error ->
                            recordLiveTrackingDelivery(
                                LiveTrackingDeliveryDiagnostic(
                                    "control_retry_pending",
                                    failure = error.toLiveTrackingFailureCode(),
                                ),
                            )
                        },
                    )
                }
        }
    }

    // One JSON call per batch; points are acknowledged only after the whole batch succeeded.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun replayStoredGpsBatchLocked(
        started: Long,
        queueSize: Int,
    ): Int {
        val stored = selectArkluzReplayBatch(LiveTrackingPositionQueue.load(this), retainedCycles::canReplay)
        if (stored.isEmpty()) return 0
        val batch = stored.map { it.asCatchUpPoint().withCurrentAlertSettings() }
        try {
            sendTrackingUpdate(batch.last(), canSend = { !isStopping }, batch = batch)
        } catch (error: Exception) {
            recordLiveTrackingDelivery(
                LiveTrackingDeliveryDiagnostic(
                    "replay_batch_failed_retained",
                    stored.first().pointId,
                    stored.first().epochMilliseconds,
                    count = stored.size,
                    failure = error.toLiveTrackingFailureCode(),
                ),
            )
            throw error
        }
        stored.forEach { LiveTrackingPositionQueue.acknowledge(this, it) }
        LiveTrackingDiagnostics.recordLiveTrackingTransmission(
            true,
            batch.last().epochMilliseconds,
            diagnosticFixAgeMillis(batch.last().epochMilliseconds),
            batch.last().gsmSignalPercent,
            queueSize,
            queueSize - stored.size,
            "success",
        )
        recordLiveTrackingDelivery(
            LiveTrackingDeliveryDiagnostic(
                "replay_pass",
                count = stored.size,
                durationMillis = SystemClock.elapsedRealtime() - started,
            ),
        )
        LiveTrackingDiagnostics.recordLiveTrackingCatchUpReplay(diagnosticPositionQueueSize() ?: 0)
        return stored.size
    }

    // A failed acknowledgement or request always leaves the historical point recoverable.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun replayStoredGpsPointsLocked(): Int {
        val started = SystemClock.elapsedRealtime()
        val queueSize = LiveTrackingPositionQueue.count(this)
        val next = LiveTrackingPositionQueue.firstMatching(this, retainedCycles::canReplay)
        if (next != null && usesArkluzJsonBatch(next.trackingUrl)) return replayStoredGpsBatchLocked(started, queueSize)
        val replayed =
            replayOneLiveTrackingPosition(
                listOfNotNull(next),
                canReplay = retainedCycles::canReplay,
                send = { stored ->
                    val update = stored.asCatchUpPoint().withCurrentAlertSettings()
                    try {
                        sendTrackingUpdate(update, canSend = { !isStopping })
                        LiveTrackingDiagnostics.recordLiveTrackingTransmission(
                            true,
                            update.epochMilliseconds,
                            diagnosticFixAgeMillis(update.epochMilliseconds),
                            update.gsmSignalPercent,
                            queueSize,
                            queueSize - 1,
                            "success",
                        )
                    } catch (error: Exception) {
                        recordLiveTrackingDelivery(
                            LiveTrackingDeliveryDiagnostic(
                                "replay_failed_retained",
                                stored.pointId,
                                stored.epochMilliseconds,
                                failure = error.toLiveTrackingFailureCode(),
                            ),
                        )
                        throw error
                    }
                },
                acknowledge = { LiveTrackingPositionQueue.acknowledge(this, it) },
            )
        recordLiveTrackingDelivery(
            LiveTrackingDeliveryDiagnostic(
                "replay_pass",
                count = if (replayed) 1 else 0,
                durationMillis = SystemClock.elapsedRealtime() - started,
            ),
        )
        if (replayed) LiveTrackingDiagnostics.recordLiveTrackingCatchUpReplay(diagnosticPositionQueueSize() ?: 0)
        return if (replayed) 1 else 0
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates(): LiveTrackingGeneration? {
        if (!hasLocationPermission()) return null
        stopLocationUpdates()
        val intervalMillis = updateIntervalMs()
        val generation =
            orchestration.startGeneration(intervalMillis, SystemClock.elapsedRealtime()) {
                canContinueLiveTrackingSend(isPaused, isStopping, stop = false, isPauseRequested = pauseRequested)
            }
        generation?.let { registerPeriodicLocationUpdates(it, intervalMillis) }
        return generation
    }

    @SuppressLint("MissingPermission")
    private fun registerPeriodicLocationUpdates(
        generation: LiveTrackingGeneration,
        intervalMillis: Long,
    ) {
        val deliveryWatch = LiveTrackingDeliveryWatch(SystemClock.elapsedRealtime(), intervalMillis)
        orchestration.withGeneration(generation) {
            periodicDiagnosticContext = trackingContext(generation)
            recordLiveTrackingEvent(trackingContext(generation), "generation_started")
            startDeliveryWatch(generation, deliveryWatch, intervalMillis)
        }
        sharedRejectedUntilElapsedMillis = 0L
        orchestration.withGeneration(generation) { poorSignalBackoff = LiveTrackingPoorSignalBackoff() }
        sharedLocationJob =
            serviceScope.launch {
                var lastSharedFixNanos = 0L
                val expiryChecks =
                    flow {
                        while (orchestration.isCurrent(generation)) {
                            emit(Unit)
                            val checkInterval = PhoneSharedLocationStore.state.value?.intervalMillis ?: 30_000L
                            delay(checkInterval.coerceIn(3_000L, 30_000L))
                        }
                    }
                merge(PhoneSharedLocationStore.state.map { Unit }, expiryChecks, sharedRejectionSignal).collect {
                    val shared = PhoneSharedLocationStore.state.value
                    val location = shared?.location
                    val age = location?.let { SystemClock.elapsedRealtime() - it.elapsedRealtimeNanos / 1_000_000L }
                    val usable =
                        shared != null &&
                            location != null &&
                            hasLocationPermission() &&
                            SystemClock.elapsedRealtime() >= sharedRejectedUntilElapsedMillis &&
                            shouldUseSharedLocation(
                                true,
                                shared.intervalMillis,
                                intervalMillis,
                                age ?: -1L,
                                if (location.hasAccuracy()) location.accuracy else Float.NaN,
                            )
                    if (usable) {
                        disablePeriodicFallback(generation)
                        if (location.elapsedRealtimeNanos > lastSharedFixNanos) {
                            lastSharedFixNanos = location.elapsedRealtimeNanos
                            handlePeriodicLocations(
                                generation,
                                deliveryWatch,
                                intervalMillis,
                                listOf(location),
                                fromSharedSource = true,
                            )
                        }
                    } else {
                        enablePeriodicFallback(generation, deliveryWatch, intervalMillis)
                    }
                }
            }
    }

    private fun handlePeriodicLocations(
        generation: LiveTrackingGeneration,
        deliveryWatch: LiveTrackingDeliveryWatch,
        intervalMillis: Long,
        locations: List<Location>,
        fromSharedSource: Boolean,
    ) {
        if (locations.isEmpty()) {
            orchestration.withGeneration(generation) {
                deliveryWatch.delivered(SystemClock.elapsedRealtime())
                recordLiveTrackingEvent(trackingContext(generation), "empty_periodic_result")
            }
            return
        }
        val ticket =
            orchestration.withGeneration(generation) {
                deliveryWatch.delivered(SystemClock.elapsedRealtime())
                recordLiveTrackingDelivery(
                    LiveTrackingDeliveryDiagnostic(
                        if (fromSharedSource) "shared_periodic_callback" else "periodic_callback",
                        count = locations.size,
                        fixTimestampEpochMillis = locations.lastOrNull()?.time,
                        context = trackingContext(generation),
                    ),
                )
                generation.admission.observe(SystemClock.elapsedRealtime())
            } ?: return
        updatePoorSignalBackoff(generation, deliveryWatch, intervalMillis, locations)
        serviceScope.launch {
            sendLocations(locations, LiveTrackingFixSource.CALLBACK, generation, ticket, fromSharedSource)
        }
    }

    /** Slows the own fallback request while only no-GNSS fixes arrive; the first usable fix restores it. */
    private fun updatePoorSignalBackoff(
        generation: LiveTrackingGeneration,
        deliveryWatch: LiveTrackingDeliveryWatch,
        intervalMillis: Long,
        locations: List<Location>,
    ) {
        val bestAccuracy =
            locations
                .mapNotNull { location -> location.accuracy.takeIf { location.hasAccuracy() && it.isFinite() } }
                .minOrNull()
        val reregister =
            orchestration.withGeneration(generation) {
                if (!poorSignalBackoff.record(bestAccuracy)) return@withGeneration false
                recordLiveTrackingEvent(
                    trackingContext(generation),
                    if (poorSignalBackoff.active) "poor_signal_backoff_started" else "poor_signal_backoff_ended",
                )
                locationCallback != null
            } ?: false
        if (reregister) {
            disablePeriodicFallback(generation)
            enablePeriodicFallback(generation, deliveryWatch, intervalMillis)
        }
    }

    @SuppressLint("MissingPermission")
    private fun enablePeriodicFallback(
        generation: LiveTrackingGeneration,
        deliveryWatch: LiveTrackingDeliveryWatch,
        intervalMillis: Long,
    ) {
        orchestration.withGeneration(generation) {
            if (locationCallback != null ||
                !hasLocationPermission() ||
                !canContinueLiveTrackingSend(isPaused, isStopping, stop = false, isPauseRequested = pauseRequested)
            ) {
                return@withGeneration
            }
            val requestIntervalMillis = liveTrackingFallbackIntervalMillis(intervalMillis, poorSignalBackoff.active)
            val request =
                LocationRequest
                    .Builder(Priority.PRIORITY_HIGH_ACCURACY, requestIntervalMillis)
                    .setMinUpdateIntervalMillis(requestIntervalMillis)
                    .setMaxUpdateDelayMillis(requestIntervalMillis)
                    .build()
            val callback =
                object : LocationCallback() {
                    override fun onLocationResult(result: LocationResult) {
                        val current = orchestration.withGeneration(generation) { locationCallback === this } ?: false
                        if (current) {
                            handlePeriodicLocations(
                                generation,
                                deliveryWatch,
                                intervalMillis,
                                result.locations.toList(),
                                fromSharedSource = false,
                            )
                        }
                    }
                }
            locationCallback = callback
            val context = trackingContext(generation)
            recordLiveTrackingEvent(context, "periodic_registration_requested")
            try {
                locationClient.requestLocationUpdates(request, callback, mainLooper).addOnCompleteListener { task ->
                    val owned =
                        orchestration.withGeneration(generation) {
                            if (locationCallback !== callback) return@withGeneration false
                            if (!task.isSuccessful) {
                                locationCallback = null
                                LiveTrackingSessionStore.setError("Unable to register GPS updates")
                            }
                            recordLiveTrackingDelivery(
                                LiveTrackingDeliveryDiagnostic(
                                    if (task.isSuccessful) {
                                        "periodic_registration_acknowledged"
                                    } else {
                                        "periodic_registration_failed"
                                    },
                                    failure = task.exception?.javaClass?.simpleName,
                                    context = context,
                                ),
                            )
                            true
                        } ?: false
                    if (!owned) locationClient.removeLocationUpdates(callback)
                }
            } catch (_: SecurityException) {
                locationCallback = null
                LiveTrackingSessionStore.setError("Location permission is required")
            }
        }
    }

    private fun disablePeriodicFallback(generation: LiveTrackingGeneration) {
        orchestration.withGeneration(generation) {
            val callback = locationCallback ?: return@withGeneration
            locationCallback = null
            runCatching { locationClient.removeLocationUpdates(callback) }
        }
    }

    private fun stopLocationUpdates(reason: String = "request_replaced") {
        orchestration.invalidateGeneration(
            onCancelled = { recordCancelledAcquisition(it, reason) },
            stopPeriodicUpdates = {
                deliveryWatchJob?.cancel()
                deliveryWatchJob = null
                sharedLocationJob?.cancel()
                sharedLocationJob = null
                periodicDiagnosticContext?.let { recordLiveTrackingEvent(it, "generation_invalidated_$reason") }
                periodicDiagnosticContext = null
                val callback = locationCallback
                locationCallback = null
                if (callback != null) runCatching { locationClient.removeLocationUpdates(callback) }
            },
        )
    }

    private fun startDeliveryWatch(
        generation: LiveTrackingGeneration,
        watch: LiveTrackingDeliveryWatch,
        intervalMillis: Long,
    ) {
        deliveryWatchJob =
            serviceScope.launch {
                while (orchestration.isCurrent(generation)) {
                    delay(intervalMillis)
                    orchestration.withGeneration(generation) {
                        watch.deliveryGapMillis(SystemClock.elapsedRealtime())?.let { gap ->
                            recordLiveTrackingDelivery(
                                LiveTrackingDeliveryDiagnostic(
                                    "periodic_delivery_gap",
                                    count = watch.deliveredCallbacks,
                                    durationMillis = gap,
                                    context = trackingContext(generation),
                                ),
                            )
                        }
                    }
                }
            }
    }

    private fun pauseTracking() {
        if (isPaused || isStopping || !sentStart) return
        if (lastLocation == null) {
            LiveTrackingSessionStore.setError("Wait for the first GPS position before pausing")
            return
        }
        pauseRequested = true
        pauseControlPending = true
        ensureControlRetry()
        persistActiveSession()
        stopLocationUpdates("pause")
        serviceScope.launch {
            var pauseStarted = false
            sendMutex.withLock {
                if (isPaused || isStopping || !sentStart) return@withLock
                val activeSettings = settings ?: return@withLock
                val location =
                    lastLocation ?: run {
                        LiveTrackingSessionStore.setError("Wait for the first GPS position before pausing")
                        return@withLock
                    }
                isPaused = true
                pauseRequested = false
                persistActiveSession()
                val control = buildSessionControl(activeSettings, location, pause = true)
                ensurePendingResume(control)
                ensurePendingPause(control)
                pauseStarted = true
            }
            if (!pauseStarted) {
                pauseRequested = false
                return@launch
            }
            cellularSignalMonitor.stop()
            LiveTrackingSessionStore.setPaused(serverSyncPending = true)
            updateNotification("Pause pending; a no-movement alert may still be sent")
            runCatching { flushPendingSessionControls() }
            updateControlSyncStatus()
            ensureControlRetry()
        }
    }

    private fun resumeTracking() {
        val activeSettings = settings ?: return
        val location = lastLocation
        if (!isPaused || isStopping) return
        if (!hasLocationPermission()) {
            finishStopped("Location permission is required")
            return
        }
        lastStoredPosition?.let(::ensurePendingPause)
        cellularSignalMonitor.start()
        isPaused = false
        pauseRequested = false
        resumeControlPending = true
        ensureControlRetry()
        persistActiveSession()
        if (location != null) {
            ensurePendingResume(buildSessionControl(activeSettings, location, resume = true))
        }
        LiveTrackingSessionStore.setActive(
            status = "Waiting for GPS fix",
            serverSyncPending = true,
        )
        updateNotification("Tracking resumed; notifying Arkluz")
        startLocationUpdates()
        serviceScope.launch {
            runCatching { flushPendingSessionControls() }
            updateControlSyncStatus()
        }
    }

    private fun buildSessionControl(
        settings: LiveTrackingSettings,
        location: Location,
        pause: Boolean = false,
        resume: Boolean = false,
    ): ArkluzLocationUpdate =
        arkluzClient.buildLocationUpdate(
            settings = settings,
            location = location,
            start = false,
            stop = false,
            pause = pause,
            resume = resume,
            dateId = dateId,
        )

    private suspend fun flushPendingSessionControls() {
        sendMutex.withLock {
            flushPendingSessionControlsLocked()
        }
    }

    private suspend fun flushPendingSessionControlsLocked(): Int {
        lastStoredPosition?.let { position ->
            if (isPaused) {
                ensurePendingResume(position)
                ensurePendingPause(position)
            } else {
                ensurePendingPause(position)
                ensurePendingResume(position)
            }
        }
        var sentCount = 0
        while (!isStopping) {
            val update = LiveTrackingControlQueue.load(this).firstOrNull() ?: break
            if (update.start && sentStart) {
                LiveTrackingPositionQueue.acknowledge(this, update)
                LiveTrackingControlQueue.removeFirst(this)
            } else {
                sendPendingSessionControlLocked(update)
                sentCount += 1
            }
        }
        return sentCount
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun sendPendingSessionControlLocked(update: ArkluzLocationUpdate) {
        val updateToSend = update.withRetainedSignal().withCurrentAlertSettings()
        val queueSizeBefore = diagnosticPositionQueueSize()
        val result =
            try {
                sendTrackingUpdate(updateToSend, canSend = { !isStopping })
            } catch (error: Throwable) {
                LiveTrackingDiagnostics.recordLiveTrackingTransmission(
                    isCatchUp = false,
                    fixTimestampEpochMillis = updateToSend.epochMilliseconds,
                    fixAgeMillis = null,
                    gsmSignalPercent = updateToSend.gsmSignalPercent,
                    queueSizeBefore = queueSizeBefore,
                    queueSizeAfter = diagnosticPositionQueueSize(),
                    outcome = if (error.isRetryableArkluzFailure()) "network_retry" else "failed",
                )
                throw error
            }
        LiveTrackingDiagnostics.recordLiveTrackingTransmission(
            isCatchUp = false,
            fixTimestampEpochMillis = updateToSend.epochMilliseconds,
            fixAgeMillis = null,
            gsmSignalPercent = updateToSend.gsmSignalPercent,
            queueSizeBefore = queueSizeBefore,
            queueSizeAfter = diagnosticPositionQueueSize(),
            outcome = "success",
        )
        if (update.start) {
            sentStart = true
            result.dateId?.let { dateId = it }
            persistActiveSession()
            val remaining = LiveTrackingPositionQueue.acknowledge(this, update)
            recordNetworkEvent("startup_position_acknowledged", update.epochMilliseconds, remaining)
        }
        persistActiveSession()
        LiveTrackingControlQueue.removeFirst(this)
    }

    private fun ArkluzLocationUpdate.withRetainedSignal(): ArkluzLocationUpdate {
        val retained =
            LiveTrackingPositionQueue.findSameFix(this@LiveTrackingService, this)
                ?: return this
        return copy(gsmSignalPercent = retained.gsmSignalPercent)
    }

    private fun ArkluzLocationUpdate.withCurrentAlertSettings(): ArkluzLocationUpdate {
        val activeSettings = settings ?: return this
        return copy(
            notificationEmails = activeSettings.notificationEmails,
            alertEmails = activeSettings.alertEmails,
            stuckAlarmMinutes = activeSettings.stuckAlarmMinutes,
        )
    }

    private fun updateControlSyncStatus() {
        if (isStopping) return
        val pendingControls = LiveTrackingControlQueue.load(this)
        val serverSyncPending = pendingControls.isNotEmpty()
        val queuedPositions = LiveTrackingPositionQueue.count(this)
        if (isPaused) {
            LiveTrackingSessionStore.setPaused(serverSyncPending)
            updateNotification(
                if (serverSyncPending) {
                    "Pause pending; a no-movement alert may still be sent"
                } else {
                    "Live tracking paused"
                },
            )
        } else if (pendingControls.any { it.start }) {
            LiveTrackingSessionStore.setStartPending()
            updateNotification("Waiting for network to start tracking")
        } else {
            LiveTrackingSessionStore.setActive(
                status =
                    if (queuedPositions > 0) {
                        "GPS stored for retry ($queuedPositions waiting)"
                    } else {
                        "Tracking active"
                    },
                serverSyncPending = serverSyncPending || queuedPositions > 0,
            )
            updateNotification(
                if (serverSyncPending) {
                    "Tracking active; Arkluz notification pending"
                } else if (queuedPositions > 0) {
                    "GPS stored for retry ($queuedPositions waiting)"
                } else {
                    "Live tracking active"
                },
            )
        }
    }

    private fun updateIntervalMs(): Long =
        normalLiveTrackingIntervalMs(
            settings?.updateIntervalSeconds ?: DEFAULT_UPDATE_INTERVAL_SECONDS,
        )

    private fun stopTracking() {
        if (isStopping) {
            startStopRetry()
            return
        }
        isStopping = true
        pauseRequested = false
        isPaused = false
        persistActiveSession()
        stopLocationUpdates("stop")
        recordLiveTrackingDelivery(LiveTrackingDeliveryDiagnostic("stop_requested"))
        startStopRetry()
    }

    private fun startStopRetry() {
        if (stopRetryJob?.isActive == true) return
        stopRetryJob = serviceScope.launch { retryStopUntilConfirmed() }
    }

    private suspend fun retryStopUntilConfirmed() {
        val location =
            lastLocation ?: if (hasLocationPermission()) {
                runCatching {
                    try {
                        locationClient.lastLocation.await()
                    } catch (_: SecurityException) {
                        null
                    }
                }.getOrElse {
                    if (it is CancellationException) throw it
                    null
                }
            } else {
                null
            }
        if (location == null) {
            if (!sentStart && LiveTrackingPositionQueue.count(this) == 0) {
                finishStopped("Stopped", clearPlannedDraft = true)
            } else {
                LiveTrackingSessionStore.setStopping("Stop pending: no saved GPS position")
                updateNotification("Stop pending: no saved GPS position")
            }
            return
        }
        retryStopWithLocation(location)
    }

    private suspend fun retryStopWithLocation(location: Location) {
        var attempt = 1
        while (isStopping) {
            LiveTrackingSessionStore.setStopping("Live tracking stopped, waiting for server confirmation")
            updateNotification("Live tracking stopped, waiting for server confirmation")
            awaitNetworkForRetry()
            val result = runCatching { sendStopConfirmation(location) }
            if (result.isSuccess) {
                val pending = diagnosticPositionQueueSize() ?: 0
                val status = if (pending > 0) "Stopped; $pending positions retained for retry" else "Stopped"
                finishStopped(status, clearPlannedDraft = true)
                return
            }
            val error = result.exceptionOrNull()!!
            if (error is CancellationException) throw error
            recordLiveTrackingDelivery(
                LiveTrackingDeliveryDiagnostic(
                    "stop_pending",
                    count = attempt,
                    failure = error.toLiveTrackingFailureCode(),
                ),
            )
            updateNotification("Stop pending; tracking data retained")
            if (!error.isRetryableArkluzFailure()) {
                LiveTrackingSessionStore.setStoppedWithError(
                    "Stop confirmation pending",
                    "Arkluz rejected the request; pending tracking data is retained",
                )
                return
            }
            attempt += 1
            delay(STOP_RETRY_DELAY_MS)
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun sendStopConfirmation(location: Location) {
        scheduledCycleMutex.withLock { /* Wait for bounded acquisition cleanup and release of retained ownership. */ }
        sendMutex.withLock {
            val activeSettings = settings ?: return@withLock
            val update =
                arkluzClient.buildLocationUpdate(
                    settings = activeSettings,
                    location = location,
                    start = false,
                    stop = true,
                )
            recoverLiveTrackingPendingUploads(
                canAttemptUpload = { networkMonitor.state.value.canAttemptUpload() },
                flushControls = { flushPendingSessionControlsLocked() },
                replayPositions = { replayStoredGpsPointsLocked() },
                stopInstead = {
                    val queueSizeBefore = diagnosticPositionQueueSize()
                    try {
                        sendTrackingUpdate(update)
                        LiveTrackingDiagnostics.recordLiveTrackingTransmission(
                            isCatchUp = false,
                            fixTimestampEpochMillis = update.epochMilliseconds,
                            fixAgeMillis = diagnosticFixAgeMillis(update.epochMilliseconds),
                            gsmSignalPercent = update.gsmSignalPercent,
                            queueSizeBefore = queueSizeBefore,
                            queueSizeAfter = diagnosticPositionQueueSize(),
                            outcome = "success",
                        )
                    } catch (error: Throwable) {
                        LiveTrackingDiagnostics.recordLiveTrackingTransmission(
                            isCatchUp = false,
                            fixTimestampEpochMillis = update.epochMilliseconds,
                            fixAgeMillis = diagnosticFixAgeMillis(update.epochMilliseconds),
                            gsmSignalPercent = update.gsmSignalPercent,
                            queueSizeBefore = queueSizeBefore,
                            queueSizeAfter = diagnosticPositionQueueSize(),
                            outcome = if (error.isRetryableArkluzFailure()) "network_retry" else "failed",
                        )
                        throw error
                    }
                },
            )
        }
    }

    private fun finishStopped(
        status: String,
        clearPlannedDraft: Boolean = false,
    ) {
        isStopping = true
        pauseRequested = false
        stopLocationUpdates("stop")
        cellularSignalMonitor.stop()
        networkMonitor.stop()
        LiveTrackingDiagnostics.finishLiveTrackingSession()
        LiveTrackingControlQueue.clear(this)
        LiveTrackingActiveSessionStore.clear(this)
        if (clearPlannedDraft) {
            LiveTrackingPreferences.clearDraft(this)
        }
        LiveTrackingSessionStore.setStopped(status)
        ServiceCompat.stopForeground(this@LiveTrackingService, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startForegroundNotification(text: String) {
        val type =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            } else {
                0
            }
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(text).build(),
            type,
        )
    }

    private fun updateNotification(text: String) {
        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.notify(NOTIFICATION_ID, buildNotification(text).build())
    }

    private fun buildNotification(text: String): NotificationCompat.Builder {
        val openIntent =
            PendingIntent.getActivity(
                this,
                REQ_OPEN_APP,
                Intent(this, MainActivityMobile::class.java)
                    .setAction(LiveTrackingOpenIntentContract.ACTION_OPEN_LIVE_TRACKING)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val stopIntent =
            PendingIntent.getService(
                this,
                REQ_STOP,
                Intent(this, LiveTrackingService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val pauseResumeIntent =
            PendingIntent.getService(
                this,
                if (isPaused) REQ_RESUME else REQ_PAUSE,
                Intent(this, LiveTrackingService::class.java)
                    .setAction(if (isPaused) ACTION_RESUME else ACTION_PAUSE),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val pauseResumeLabel = getString(if (isPaused) R.string.common_action_resume else R.string.common_action_pause)
        val titleResource =
            if (isStopping) {
                R.string.tracking_notification_live_tracking_stopped
            } else {
                R.string.tracking_notification_live_tracking_running
            }
        val builder =
            NotificationCompat
                .Builder(this, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher_companionapp_foreground)
                .setContentTitle(getString(titleResource))
                .setContentText(localizedLiveTrackingMessage(text, ::getString))
                .setOngoing(true)
                .setAutoCancel(false)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOnlyAlertOnce(true)
                .setContentIntent(openIntent)
        if (!isStopping) {
            builder
                .addAction(0, pauseResumeLabel, pauseResumeIntent)
                .addAction(0, getString(R.string.tracking_notification_stop_live_tracking), stopIntent)
        }
        return builder
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.live_tracking_title),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
    }

    private fun diagnosticPositionQueueSize(): Int? =
        if (PhoneDebugCapture.isActive()) {
            LiveTrackingPositionQueue.count(this)
        } else {
            null
        }

    private fun diagnosticFixAgeMillis(epochMilliseconds: Long): Long? {
        if (!PhoneDebugCapture.isActive() || epochMilliseconds <= 0L) return null
        return (System.currentTimeMillis() - epochMilliseconds).takeIf { it >= 0L }
    }

    private fun hasLocationPermission(): Boolean =
        ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun hasFineLocationPermission(): Boolean =
        ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun persistActiveSession() {
        synchronized(sessionStateLock) {
            val activeSettings = settings ?: return
            LiveTrackingActiveSessionStore.save(
                this,
                LiveTrackingActiveSessionStore.Session(
                    activeSettings,
                    isPaused,
                    sentStart,
                    dateId,
                    isStopping,
                    resumeControlPending,
                    pauseControlPending,
                    lastStoredPosition,
                    System.currentTimeMillis(),
                ),
            )
        }
    }

    private fun ArkluzLocationUpdate.toAndroidLocation(): Location =
        Location("saved_live_tracking").also {
            it.latitude = latitude
            it.longitude = longitude
            it.time = epochMilliseconds
            it.accuracy = accuracyMeters
            altitudeMeters?.let { value -> it.altitude = value }
            speedMetersPerSecond?.let { value -> it.speed = value }
        }

    companion object {
        private const val CHANNEL_ID = "live_tracking_channel"
        private const val NOTIFICATION_ID = 42
        private const val REQ_OPEN_APP = 4201
        private const val REQ_STOP = 4202
        private const val REQ_PAUSE = 4203
        private const val REQ_RESUME = 4204
        private const val DEFAULT_UPDATE_INTERVAL_SECONDS = 60
        private const val MIN_UPDATE_INTERVAL_SECONDS = 15
        private const val MAX_UPDATE_INTERVAL_SECONDS = 600
        private const val STOP_RETRY_DELAY_MS = 30_000L
        private const val CONTROL_RETRY_DELAY_MS = 30_000L
        private const val ACQUISITION_CLEANUP_TIMEOUT_MS = 500L

        // Two minutes prevents repeated suspect callbacks from becoming fast GPS polling.
        private const val RESCUE_COOLDOWN_MILLIS = 2 * 60 * 1000L
        private const val ACTION_STOP = "com.glancemap.glancemapcompanionapp.livetracking.STOP"
        private const val ACTION_PAUSE = "com.glancemap.glancemapcompanionapp.livetracking.PAUSE"
        private const val ACTION_RESUME = "com.glancemap.glancemapcompanionapp.livetracking.RESUME"
        private const val ACTION_UPDATE_ALERT_SETTINGS =
            "com.glancemap.glancemapcompanionapp.livetracking.UPDATE_ALERT_SETTINGS"

        private const val EXTRA_GROUP = "group"
        private const val EXTRA_TRACKING_URL = "tracking_url"
        private const val EXTRA_UPDATE_INTERVAL_SECONDS = "update_interval_seconds"
        private const val EXTRA_PARTICIPANT_PASSWORD = "participant_password"
        private const val EXTRA_FOLLOWER_PASSWORD = "follower_password"
        private const val EXTRA_USER_NAME = "user_name"
        private const val EXTRA_NOTIFICATION_EMAILS = "notification_emails"
        private const val EXTRA_ALERT_EMAILS = "alert_emails"
        private const val EXTRA_STUCK_ALARM_MINUTES = "stuck_alarm_minutes"
        private const val EXTRA_COMMENTS = "comments"
        private const val EXTRA_GPX_URI = "gpx_uri"
        private const val EXTRA_GPX_NAME = "gpx_name"

        fun start(
            context: Context,
            settings: LiveTrackingSettings,
        ) {
            // A user-initiated start supersedes any session that Android was eligible to restore.
            LiveTrackingActiveSessionStore.clear(context)
            val intent =
                Intent(context, LiveTrackingService::class.java)
                    .putExtra(EXTRA_TRACKING_URL, settings.trackingUrl)
                    .putExtra(EXTRA_UPDATE_INTERVAL_SECONDS, settings.updateIntervalSeconds)
                    .putExtra(EXTRA_GROUP, settings.group)
                    .putExtra(EXTRA_PARTICIPANT_PASSWORD, settings.participantPassword)
                    .putExtra(EXTRA_FOLLOWER_PASSWORD, settings.followerPassword)
                    .putExtra(EXTRA_USER_NAME, settings.userName)
                    .putExtra(EXTRA_NOTIFICATION_EMAILS, settings.notificationEmails)
                    .putExtra(EXTRA_ALERT_EMAILS, settings.alertEmails)
                    .putExtra(EXTRA_STUCK_ALARM_MINUTES, settings.stuckAlarmMinutes)
                    .putExtra(EXTRA_COMMENTS, settings.comments)
                    .putExtra(EXTRA_GPX_URI, settings.gpxUri?.toString())
                    .putExtra(EXTRA_GPX_NAME, settings.gpxName)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, LiveTrackingService::class.java).setAction(ACTION_STOP),
            )
        }

        fun pause(context: Context) {
            context.startService(
                Intent(context, LiveTrackingService::class.java).setAction(ACTION_PAUSE),
            )
        }

        fun resume(context: Context) {
            context.startService(
                Intent(context, LiveTrackingService::class.java).setAction(ACTION_RESUME),
            )
        }

        fun updateAlertSettings(
            context: Context,
            notificationEmails: String,
            alertEmails: String,
            stuckAlarmMinutes: String,
        ) {
            context.startService(
                Intent(context, LiveTrackingService::class.java)
                    .setAction(ACTION_UPDATE_ALERT_SETTINGS)
                    .putExtra(EXTRA_NOTIFICATION_EMAILS, notificationEmails)
                    .putExtra(EXTRA_ALERT_EMAILS, alertEmails)
                    .putExtra(EXTRA_STUCK_ALARM_MINUTES, stuckAlarmMinutes),
            )
        }

        private fun Intent.toLiveTrackingSettings(): LiveTrackingSettings? {
            val group = getStringExtra(EXTRA_GROUP).orEmpty()
            val pass = getStringExtra(EXTRA_PARTICIPANT_PASSWORD).orEmpty()
            val user = getStringExtra(EXTRA_USER_NAME).orEmpty()
            if (group.isBlank() || pass.isBlank() || user.isBlank()) return null
            val gpxUri = getStringExtra(EXTRA_GPX_URI)?.takeIf { it.isNotBlank() }?.let(Uri::parse)
            return LiveTrackingSettings(
                trackingUrl =
                    getStringExtra(EXTRA_TRACKING_URL)
                        .orEmpty()
                        .ifBlank { ArkluzTrackingEndpoint.defaultUrl },
                updateIntervalSeconds =
                    getIntExtra(
                        EXTRA_UPDATE_INTERVAL_SECONDS,
                        DEFAULT_UPDATE_INTERVAL_SECONDS,
                    ).coerceIn(MIN_UPDATE_INTERVAL_SECONDS, MAX_UPDATE_INTERVAL_SECONDS),
                group = group,
                participantPassword = pass,
                followerPassword = getStringExtra(EXTRA_FOLLOWER_PASSWORD).orEmpty(),
                userName = user,
                notificationEmails = getStringExtra(EXTRA_NOTIFICATION_EMAILS).orEmpty(),
                alertEmails = getStringExtra(EXTRA_ALERT_EMAILS).orEmpty(),
                stuckAlarmMinutes = getStringExtra(EXTRA_STUCK_ALARM_MINUTES).orEmpty(),
                comments = getStringExtra(EXTRA_COMMENTS).orEmpty(),
                gpxUri = gpxUri,
                gpxName = getStringExtra(EXTRA_GPX_NAME).orEmpty(),
            )
        }
    }
}

private fun Throwable.toLiveTrackingErrorText(): String = toArkluzFailureDetail()

@Suppress("NewApi")
private fun Location.isMockLocationForDiagnostics(): Boolean? =
    when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> isMock
        else -> null
    }
