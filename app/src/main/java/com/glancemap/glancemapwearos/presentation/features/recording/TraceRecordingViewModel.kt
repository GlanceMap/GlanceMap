package com.glancemap.glancemapwearos.presentation.features.recording

import android.content.res.Resources
import android.location.Location
import android.os.PowerManager
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glancemap.glancemapwearos.R
import com.glancemap.glancemapwearos.core.maps.DemSource
import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
import com.glancemap.glancemapwearos.core.service.diagnostics.RecordingScreenOffActivity
import com.glancemap.glancemapwearos.core.service.diagnostics.RecordingScreenOffDiagnostics
import com.glancemap.glancemapwearos.core.service.location.model.GpsSignalSnapshot
import com.glancemap.glancemapwearos.core.service.location.model.effectiveAccuracyMeters
import com.glancemap.glancemapwearos.core.service.location.policy.LocationFixPolicy
import com.glancemap.glancemapwearos.core.service.location.policy.LocationSourceMode
import com.glancemap.glancemapwearos.data.repository.GpxRepositoryImpl
import com.glancemap.glancemapwearos.data.repository.RecordingProgressVibrationSettings
import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import com.glancemap.glancemapwearos.presentation.SyncManager
import com.glancemap.glancemapwearos.presentation.features.gpx.parseGpxData
import com.glancemap.glancemapwearos.presentation.features.recording.dashboard.RecordingDashboardSnapshot
import com.glancemap.glancemapwearos.presentation.features.recording.dashboard.buildRecordingDashboardSnapshot
import com.glancemap.glancemapwearos.presentation.features.recording.external.ExternalSensorConnectionStatus
import com.glancemap.glancemapwearos.presentation.features.recording.health.RecordingHealthMetric
import com.glancemap.glancemapwearos.presentation.features.recording.health.RecordingHealthPointAssociation
import com.glancemap.glancemapwearos.presentation.features.recording.health.RecordingHealthSample
import com.glancemap.glancemapwearos.presentation.features.recording.sensors.RecordingSensorMetrics
import com.glancemap.glancemapwearos.presentation.features.recording.sensors.RecordingStepCountHandoff
import com.glancemap.glancemapwearos.presentation.features.recording.sensors.freshForRecording
import com.glancemap.glancemapwearos.presentation.features.recording.sensors.recordingStepCountForHandoff
import com.glancemap.trailcore.recording.RecordingAutoResumeRestartBurstBudget
import com.glancemap.trailcore.recording.RecordingSessionAppendContext
import com.glancemap.trailcore.recording.RecordingSessionLifecycle
import com.glancemap.trailcore.recording.appendRecordingSessionPoint
import com.glancemap.trailcore.recording.withSegmentTransitionDistance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.mapsforge.core.model.LatLong
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import com.glancemap.trailcore.recording.RecordingSettings as Rec

private data class RecordingGapTelemetryContext(
    val rawCallbackGapMillis: Long,
    val liveCallbackGapMillis: Long,
    val committedPointGapMillis: Long,
    val continuityRecoveryGapMillis: Long?,
)

private data class BufferedRecordingLocation(
    val location: Location,
    val quality: RecordedLocationQuality,
    val accuracyFloorActive: Boolean,
)

private data class AutoPauseStopDiagnosticContext(
    val profile: String,
    val point: RecordedTracePoint,
    val quality: RecordedLocationQuality,
    val sensor: RecordingSensorMetrics,
    val elapsedMs: Long,
    val expectedIntervalMs: Long,
    val priorFixGapMs: Long?,
    val effectiveAccuracyMeters: Float?,
    val decision: RecordingStopDecision,
    val steps: RecordingPauseStepEvidence,
    val stepSource: String,
    val lastPointDistanceMeters: Double,
    val stationaryDistanceMeters: Double,
    val radiusMeters: Double,
    val durationMs: Long?,
    val timerReset: Boolean,
    val gapRestart: Boolean,
    val ignoredTimestamp: Boolean,
)

// Keep the existing UI API; resource-backed defaults and labels do not change its inputs.
@Suppress("LongParameterList")
class TraceRecordingViewModel(
    private val resources: Resources,
    private val gpxRepository: GpxRepositoryImpl,
    private val settingsRepository: SettingsRepository,
    private val syncManager: SyncManager,
    private val elevationProvider: RecordingElevationProvider,
    private val draftStore: TraceRecordingDraftStore,
    private val runtimeDependencies: RecordingRuntimeDependencies = RecordingRuntimeDependencies(),
) : ViewModel() {
    private val sharedSessionLifecycle = RecordingSessionLifecycle()
    private var lastAppendedFixElapsedRealtimeMillis: Long? = null
    private val _uiState = MutableStateFlow(TraceRecordingUiState())
    val uiState: StateFlow<TraceRecordingUiState> = _uiState.asStateFlow()
    val recordingPresentationState: StateFlow<TraceRecordingUiState> =
        uiState
            .map(TraceRecordingUiState::toRecordingPresentationState)
            .distinctUntilChanged()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000L),
                initialValue = TraceRecordingUiState().toRecordingPresentationState(),
            )
    private val _startWarning = MutableStateFlow<RecordingStartWarning?>(null)
    val startWarning: StateFlow<RecordingStartWarning?> = _startWarning.asStateFlow()
    private val _batterySaverStartWarning = MutableStateFlow(false)

    /** Battery Saver can stop GPS while the screen is off, so REC asks before starting with it on. */
    val batterySaverStartWarning: StateFlow<Boolean> = _batterySaverStartWarning.asStateFlow()
    private val _locationStartWarning = MutableStateFlow<RecordingLocationStartWarning?>(null)
    val locationStartWarning: StateFlow<RecordingLocationStartWarning?> = _locationStartWarning.asStateFlow()
    private val _recordingStartLocationPending = MutableStateFlow(false)
    val recordingStartLocationPending: StateFlow<Boolean> = _recordingStartLocationPending.asStateFlow()

    private var sampleIntervalSeconds = SettingsRepository.DEFAULT_RECORDING_SAMPLE_INTERVAL_SECONDS
    private var recordingElevationSource = SettingsRepository.DEFAULT_RECORDING_ELEVATION_SOURCE
    private var selectedDemSource = DemSource.DEFAULT
    private var recordingHeartRateSource = SettingsRepository.DEFAULT_RECORDING_HEART_RATE_SOURCE
    private var recordingCadenceSource = SettingsRepository.DEFAULT_RECORDING_CADENCE_SOURCE
    private var recordingSpeedSource = SettingsRepository.DEFAULT_RECORDING_SPEED_SOURCE
    private var recordingDistanceSource = SettingsRepository.DEFAULT_RECORDING_DISTANCE_SOURCE
    private var recordingStepsSource = SettingsRepository.DEFAULT_RECORDING_STEPS_SOURCE
    private var recordingAutoPauseMode = SettingsRepository.DEFAULT_RECORDING_AUTO_PAUSE_MODE
    private var recordingTrackSmoothingMode = SettingsRepository.DEFAULT_RECORDING_TRACK_SMOOTHING_MODE
    private var recordingProgressVibrationSettings = RecordingProgressVibrationSettings()
    private var recordingExternalHeartRateAddress: String? = null
    private var recordingExternalRunPodAddress: String? = null
    private var userWeightKg = SettingsRepository.DEFAULT_USER_WEIGHT_KG
    private var backpackWeightKg = SettingsRepository.DEFAULT_BACKPACK_WEIGHT_KG
    private var bikeWeightKg = SettingsRepository.DEFAULT_BIKE_WEIGHT_KG
    private var activityProfile = SettingsRepository.DEFAULT_ACTIVITY_PROFILE
    private var showSavedGpxOnMap = SettingsRepository.DEFAULT_RECORDING_SHOW_SAVED_GPX_ON_MAP
    private var lastAcceptedElapsedMs: Long = Long.MIN_VALUE
    private val autoResumeRecovery = RecordingAutoResumeRecoveryBuffer<BufferedRecordingLocation>()
    private val autoResumeRestartBurst = RecordingAutoResumeRestartBurstBudget()
    private val autoResumeRecoveryGeneration = AtomicLong()
    private val recordingInputMutex = Mutex()
    private val stepResumeEvidence = RecordingStepResumeEvidence()
    private val bikeResumeEvidence = RecordingBikeResumeEvidence()
    private var externalDistanceRebaseAfterAutoPause = false
    private val watchGpsDistanceGeometry = RecordingWatchGpsDistanceGeometry()

    /** Live GPS distance is the saved (canonical) track's length; see RecordingCanonicalDistanceTracker. */
    private val canonicalDistanceTracker = RecordingCanonicalDistanceTracker()
    private val locationPointMutex = Mutex()
    private var skippedIntervalCount = 0
    private var skippedPausedCount = 0
    private var skippedUnusableLocationCount = 0
    private var demElevationHitCount = 0
    private var demElevationMissCount = 0
    private var gpsElevationUsedCount = 0
    private var lastDemTileId: String? = null
    private var lastDemAxisLen: Int? = null
    private var lastDemResolutionLabel: String? = null
    private var acceptedAccuracySumMeters = 0.0
    private var acceptedAccuracyCount = 0
    private var acceptedAccuracyMinMeters: Float? = null
    private var acceptedAccuracyMaxMeters: Float? = null
    private var lastAcceptedPointTimeMillis: Long? = null
    private var gpsActiveDurationMillis: Long = 0L
    private var recordingGapCount: Int = 0
    private var recordingMaxGapMillis: Long = 0L
    private var lastUiAction: String? = null
    private var gapRecoveryAcceptCount = 0
    private var maxSkippedIntervalElapsedMs = 0L
    private var lastSkippedIntervalElapsedMs = 0L
    private var lastLiveFixProvider: String? = null
    private var lastLiveFixAccuracyMeters: Float? = null
    private var lastLiveFixTimeMillis: Long? = null
    private val recordingCallbackGapTracker =
        RecordingCallbackGapTracker(
            SettingsRepository.DEFAULT_RECORDING_SAMPLE_INTERVAL_SECONDS * 1_000L,
        )
    private val recentLiveCallbackIntervalsMs = mutableListOf<Long>()
    private var pendingGpsDeliveryGapMillis: Long = 0L
    private var pendingSegmentStartReason: String? = null
    private var suppressedJitterPointCount = 0
    private var suppressedJitterDistanceMeters = 0.0
    private var latestSensorMetrics = RecordingSensorMetrics()
    private var latestRawSensorMetrics = RecordingSensorMetrics()
    private var stepCountHandoff = RecordingStepCountHandoff()
    private var healthAssociation: RecordingHealthPointAssociation? = null
    private var healthOwnedKinds = emptySet<RecordingHealthMetric>()
    private var heartRateStatistics: RecordingHeartRateStatistics? = null
    internal var prepareHealthDataForSave: suspend () -> Unit = {}

    private fun updateHeartRateStatisticsWindow(atMillis: Long) {
        val statistics = heartRateStatistics ?: return
        val state = _uiState.value
        statistics.setActive(
            state.active && !state.paused && !state.saving,
            recordingHeartRateSource,
            atMillis,
        )
        _uiState.value = state.copy(heartRateStatistics = statistics.snapshot(System.currentTimeMillis()))
    }

    internal fun beginRecordingHealthSession(startedAtMillis: Long) {
        healthAssociation = RecordingHealthPointAssociation(startedAtMillis)
        healthOwnedKinds = emptySet()
    }

    internal fun beginRecordingHealthBackend(atMillis: Long) {
        healthAssociation?.beginBackend(currentStepCount() ?: 0, atMillis)
    }

    internal fun setRecordingHealthOwnership(
        kinds: Set<RecordingHealthMetric>,
        atMillis: Long,
    ) {
        if (RecordingHealthMetric.STEPS_TOTAL in healthOwnedKinds && RecordingHealthMetric.STEPS_TOTAL !in kinds) {
            stepCountHandoff.begin(currentStepCount(), atMillis)
            latestRawSensorMetrics =
                latestRawSensorMetrics.copy(stepCount = currentStepCount(), stepCountUpdatedAtMillis = 0L)
        }
        healthOwnedKinds = kinds
        healthAssociation?.setOwnership(kinds, atMillis)
        applyRecordingHealthBackfill()
        applySensorMetrics(healthAssociation?.overlay(latestRawSensorMetrics) ?: latestRawSensorMetrics)
    }

    internal fun setRecordingHealthPaused(
        paused: Boolean,
        atMillis: Long,
    ) {
        healthAssociation?.setPaused(paused, atMillis)
    }

    internal fun onRecordingHealthSamples(
        startedAtMillis: Long,
        samples: List<RecordingHealthSample>,
    ) {
        val state = _uiState.value
        if ((!state.active && !state.saving) || state.startedAtMillis != startedAtMillis) return
        val now = System.currentTimeMillis()
        val heartRates =
            samples.filter { it.kind == RecordingHealthMetric.HEART_RATE }.map {
                RecordingHeartRateObservation(
                    it.measuredWallTimeMillis,
                    it.value,
                    SettingsRepository.RECORDING_HEART_RATE_SOURCE_WATCH,
                )
            }
        heartRateStatistics?.accept(heartRates, now)
        _uiState.value = state.copy(heartRateStatistics = heartRateStatistics?.snapshot(now))
        healthAssociation?.accept(samples, SystemClock.elapsedRealtime())
        applyRecordingHealthBackfill()
        applySensorMetrics(healthAssociation?.overlay(latestRawSensorMetrics) ?: latestRawSensorMetrics)
        if (state.active && !state.saving && heartRates.isNotEmpty()) schedulePointDraftPersist()
        DebugTelemetry.log(
            "TraceRecordingHealth",
            "event=batch samples=${samples.size} points=${_uiState.value.points.size}",
        )
    }

    private fun applyRecordingHealthBackfill() {
        val state = _uiState.value
        val points = healthAssociation?.backfill(state.points) ?: return
        if (points !== state.points) {
            val firstChanged = points.indices.firstOrNull { points[it] != state.points[it] } ?: 0
            _uiState.value =
                state.copy(
                    points = points,
                    pointsRevision = state.pointsRevision + 1L,
                    pointsChangedFromIndex = firstChanged,
                )
        }
    }

    private var heartRateSensorEventCount = 0
    private var stepSensorEventCount = 0
    private var cadenceSensorEventCount = 0
    private var pressureSensorEventCount = 0
    private var externalDistanceBaseMeters: Double? = null
    private var externalSessionDistanceMeters: Double? = null
    private var externalIntegratedDistanceMeters: Double? = null
    private var externalSpeedIntegrationLastTimeMillis: Long? = null
    private var externalSpeedIntegrationLastMps: Float? = null
    private val autoPauseStepTracker = RecordingPauseStepTracker()
    private val autoPausePositionAnchor = RecordingPausePositionAnchor()
    private val autoPauseStopTelemetry = RecordingAutoPauseStopTelemetry()
    private val autoPauseStationaryWindow = RecordingGpsConfirmationWindow()
    private val autoPauseMovingWindow = RecordingGpsConfirmationWindow()
    private var autoPauseTriggerCount = 0
    private var autoResumeTriggerCount = 0
    private val recordingMovementConfidenceGate = RecordingMovementConfidenceGate()
    private val recordingFixQualityGate = RecordingFixQualityGate()

    fun currentStepCount(): Int? =
        recordingStepCountForHandoff(
            latestSensorMetrics.stepCount,
            _uiState.value.stepCount,
            healthAssociation?.knownSteps,
        )

    private val smartTrackTelemetry = RecordingSmartTrackTelemetry()
    private val recordingPointDensityTelemetry = RecordingPointDensityTelemetry()
    private var qualityHeldFixCount = 0
    private var qualityRejectedFixCount = 0
    private var recordingRecoveredFromDraft = false
    private var qualityRelocationCount = 0
    private var smoothedPointCount = 0
    private var smoothedAdjustmentMeters = 0.0
    private var maxSmoothedAdjustmentMeters = 0.0
    private var confirmedReversalCorrectionCount = 0
    private var straightDriftCorrectedPointCount = 0
    private var continuityDistanceCapCount = 0
    private var continuityDistanceSuppressedMeters = 0.0
    private val recordingDistanceDiagnostics = RecordingDistanceDiagnostics()
    private var trajectoryGapResetCount = 0
    private var trajectoryBarrierCount = 0
    private val hybridElevationFilter = RecordingHybridElevationFilter()
    private var hybridElevationPointCount = 0
    private var hybridPressureDeltaMeters = 0.0
    private var hybridAnchorCorrectionMeters = 0.0
    private var latestRecordingStartLocation: Location? = null
    private var latestGpsSignalSnapshot = GpsSignalSnapshot()
    private var pendingRecordingStartSource: String? = null
    private var pendingRecordingStartTimeout: Job? = null
    private val terminalLocationRefresh = RecordingTerminalLocationRefresh()
    private var pendingTerminalLocationRefreshTimeout: Job? = null
    private var recordingStartLocationOverride = false
    private var latestEffectiveRecordingSamplingIntervalMs =
        SettingsRepository.DEFAULT_RECORDING_SAMPLE_INTERVAL_SECONDS * 1_000L
    private val recordingPointCaptureExpectation = RecordingPointCaptureExpectation()
    private val recordingProgressVibrationTracker = RecordingProgressVibrationTracker()
    private var recordingProgressVibrationTimeJob: Job? = null
    private val draftPersistMutex = Mutex()
    private var pendingDraftPersistJob: Job? = null
    private var lastDraftPersistElapsedMs = Long.MIN_VALUE

    init {
        settingsRepository.recordingSampleIntervalSeconds
            .onEach { sampleIntervalSeconds = it }
            .launchIn(viewModelScope)
        settingsRepository.recordingAutoPauseMode
            .onEach { mode ->
                recordingAutoPauseMode = mode
                _uiState.update {
                    it.copy(
                        recordingAutoPauseEnabled = mode == SettingsRepository.RECORDING_AUTO_PAUSE_ALWAYS,
                    )
                }
            }.launchIn(viewModelScope)
        settingsRepository.recordingTrackSmoothingMode
            .onEach { nextMode ->
                recordingTrackSmoothingMode = nextMode
                val state = _uiState.value
                if (state.active && state.trackSmoothingMode != nextMode) {
                    DebugTelemetry.log(
                        "TraceRecording",
                        "event=track_smoothing_changed_during_rec " +
                            "sessionMode=${state.trackSmoothingMode} nextMode=$nextMode " +
                            "reason=session_mode_frozen",
                    )
                }
            }.launchIn(viewModelScope)
        settingsRepository.recordingProgressVibrationSettings
            .onEach { nextSettings ->
                if (recordingProgressVibrationSettings == nextSettings) return@onEach
                recordingProgressVibrationSettings = nextSettings
                rebaseRecordingProgressVibration(_uiState.value, System.currentTimeMillis())
                syncRecordingProgressVibrationTimer()
            }.launchIn(viewModelScope)
        settingsRepository.recordingElevationSource
            .onEach { recordingElevationSource = it }
            .launchIn(viewModelScope)
        settingsRepository.demSource
            .onEach { selectedDemSource = it }
            .launchIn(viewModelScope)
        settingsRepository.recordingHeartRateSource
            .onEach {
                recordingHeartRateSource = it
                updateHeartRateStatisticsWindow(System.currentTimeMillis())
            }.launchIn(viewModelScope)
        settingsRepository.recordingCadenceSource
            .onEach { source ->
                recordingCadenceSource = source
                updateRecordingSourceState()
            }.launchIn(viewModelScope)
        settingsRepository.recordingSpeedSource
            .onEach { source ->
                recordingSpeedSource = source
                updateRecordingSourceState()
            }.launchIn(viewModelScope)
        settingsRepository.recordingDistanceSource
            .onEach { source ->
                recordingDistanceSource = source
                updateRecordingSourceState()
            }.launchIn(viewModelScope)
        settingsRepository.recordingStepsSource
            .onEach { source ->
                recordingStepsSource = source
                updateRecordingSourceState()
            }.launchIn(viewModelScope)
        settingsRepository.recordingExternalHeartRateAddress
            .onEach { recordingExternalHeartRateAddress = it }
            .launchIn(viewModelScope)
        settingsRepository.recordingExternalRunPodAddress
            .onEach { recordingExternalRunPodAddress = it }
            .launchIn(viewModelScope)
        settingsRepository.userWeightKg
            .onEach { userWeightKg = it }
            .launchIn(viewModelScope)
        settingsRepository.backpackWeightKg
            .onEach { backpackWeightKg = it }
            .launchIn(viewModelScope)
        settingsRepository.bikeWeightKg
            .onEach { bikeWeightKg = it }
            .launchIn(viewModelScope)
        settingsRepository.activityProfile
            .onEach { nextProfile ->
                val previousProfile = activityProfile
                activityProfile = nextProfile
                if (previousProfile != nextProfile && _uiState.value.active) {
                    DebugTelemetry.log(
                        "TraceRecording",
                        "event=activity_profile_changed_during_rec " +
                            "from=$previousProfile to=$nextProfile " +
                            "sampleIntervalSeconds=$sampleIntervalSeconds " +
                            "reason=session_profile_frozen",
                    )
                }
            }.launchIn(viewModelScope)
        settingsRepository.recordingShowSavedGpxOnMap
            .onEach { showSavedGpxOnMap = it }
            .launchIn(viewModelScope)
        restoreDraftIfPresent()
    }

    fun toggleRecording() {
        val state = _uiState.value
        when {
            state.saving -> Unit
            state.active && state.paused -> resumeRecording()
            state.active -> pauseRecording()
            else -> startRecording()
        }
    }

    fun consumeMessage(message: String) {
        val state = _uiState.value
        if (state.message == message) {
            _uiState.value = state.copy(message = null)
        }
    }

    fun startRecording() {
        if (isRecordingStartBlocked()) return
        when {
            isLocationReadyForRecordingStart() -> {
                logRecordingStartLocationCheck(result = "accepted", reason = "fresh_quality_fix")
                startRecordingAfterLocationPreflight()
            }
            !latestGpsSignalSnapshot.isLocationAvailable -> {
                showRecordingStartLocationWarning()
                logRecordingStartLocationCheck(result = "gps_unavailable", reason = "location_unavailable")
            }
            else -> {
                waitForFreshLocationBeforeStartingRecording(source = "rec_tap")
            }
        }
    }

    private fun isRecordingStartBlocked(): Boolean {
        val state = _uiState.value
        if (state.active || state.saving) return true
        return _startWarning.value != null ||
            _locationStartWarning.value != null ||
            _batterySaverStartWarning.value ||
            pendingRecordingStartSource != null
    }

    private fun startRecordingAfterLocationPreflight() {
        val heartRateAvailability =
            ExternalSensorConnectionStatus.availabilitySummary(recordingExternalHeartRateAddress)
        val runPodAvailability =
            ExternalSensorConnectionStatus.availabilitySummary(recordingExternalRunPodAddress)
        val warning =
            resolveRecordingStartWarning(
                heartRateSource = recordingHeartRateSource,
                cadenceSource = recordingCadenceSource,
                speedSource = recordingSpeedSource,
                distanceSource = recordingDistanceSource,
                externalHeartRateAddress = recordingExternalHeartRateAddress,
                externalRunPodAddress = recordingExternalRunPodAddress,
                connectedExternalAddresses =
                    buildSet {
                        addRecentlyAvailableAddress(recordingExternalHeartRateAddress)
                        addRecentlyAvailableAddress(recordingExternalRunPodAddress)
                    },
            )
        DebugTelemetry.log(
            "TraceRecording",
            "event=external_sensor_preflight " +
                "heartRateSelected=${
                    recordingHeartRateSource == SettingsRepository.RECORDING_HEART_RATE_SOURCE_STRAP
                } heartRateAvailability=$heartRateAvailability " +
                "runPodSelected=${
                    recordingCadenceSource == SettingsRepository.RECORDING_SENSOR_SOURCE_POD ||
                        recordingSpeedSource == SettingsRepository.RECORDING_SENSOR_SOURCE_POD ||
                        recordingDistanceSource == SettingsRepository.RECORDING_SENSOR_SOURCE_POD
                } runPodAvailability=$runPodAvailability warning=${warning != null}",
        )
        if (warning != null) {
            _startWarning.value = warning
            DebugTelemetry.log(
                "TraceRecording",
                "event=external_sensor_start_warning " +
                    "unlinked=${warning.unlinkedDevices.joinToString(separator = ",").ifBlank { "none" }} " +
                    "disconnected=${warning.disconnectedDevices.joinToString(separator = ",").ifBlank { "none" }}",
            )
            return
        }

        startRecordingAfterBatterySaverPreflight()
    }

    private fun MutableSet<String>.addRecentlyAvailableAddress(address: String?) {
        if (!ExternalSensorConnectionStatus.isConnectedOrRecentlyVerified(address)) return
        ExternalSensorConnectionStatus.normalizedAddress(address)?.let(::add)
    }

    fun confirmStartRecordingWithUnavailableSensors() {
        val warning = _startWarning.value ?: return
        _startWarning.value = null
        DebugTelemetry.log(
            "TraceRecording",
            "event=external_sensor_start_warning_confirmed " +
                "unlinked=${warning.unlinkedDevices.size} disconnected=${warning.disconnectedDevices.size}",
        )
        if (ensureLocationReadyForRecordingStart(source = "external_sensor_warning_confirm")) {
            startRecordingAfterBatterySaverPreflight()
        }
    }

    fun switchUnavailableSensorSourcesToWatchAndStartRecording() {
        val warning = _startWarning.value ?: return
        val state = _uiState.value
        if (state.active || state.saving) return
        _startWarning.value = null
        DebugTelemetry.log(
            "TraceRecording",
            "event=external_sensor_start_warning_use_watch " +
                "unlinked=${warning.unlinkedDevices.size} disconnected=${warning.disconnectedDevices.size}",
        )
        viewModelScope.launch {
            recordingHeartRateSource = SettingsRepository.RECORDING_HEART_RATE_SOURCE_WATCH
            recordingCadenceSource = SettingsRepository.RECORDING_SENSOR_SOURCE_WATCH_GPS
            recordingSpeedSource = SettingsRepository.RECORDING_SENSOR_SOURCE_WATCH_GPS
            recordingDistanceSource = SettingsRepository.RECORDING_SENSOR_SOURCE_WATCH_GPS
            recordingStepsSource = SettingsRepository.RECORDING_SENSOR_SOURCE_WATCH_GPS
            settingsRepository.setRecordingHeartRateSource(SettingsRepository.RECORDING_HEART_RATE_SOURCE_WATCH)
            settingsRepository.setRecordingCadenceSource(SettingsRepository.RECORDING_SENSOR_SOURCE_WATCH_GPS)
            settingsRepository.setRecordingSpeedSource(SettingsRepository.RECORDING_SENSOR_SOURCE_WATCH_GPS)
            settingsRepository.setRecordingDistanceSource(SettingsRepository.RECORDING_SENSOR_SOURCE_WATCH_GPS)
            settingsRepository.setRecordingStepsSource(SettingsRepository.RECORDING_SENSOR_SOURCE_WATCH_GPS)
            if (ensureLocationReadyForRecordingStart(source = "external_sensor_warning_use_watch")) {
                startRecordingAfterBatterySaverPreflight()
            }
        }
    }

    fun cancelStartRecordingWithUnavailableSensors() {
        if (_startWarning.value == null) return
        _startWarning.value = null
        DebugTelemetry.log("TraceRecording", "event=external_sensor_start_warning_cancelled")
    }

    fun cancelStartRecordingWithoutLocation() {
        if (_locationStartWarning.value == null) return
        _locationStartWarning.value = null
        recordingStartLocationOverride = false
        DebugTelemetry.log("TraceRecording", "event=location_start_warning_cancelled")
    }

    fun recheckRecordingStartLocation() {
        if (_locationStartWarning.value?.kind != RecordingLocationStartWarning.Kind.LOW_ACCURACY) return
        _locationStartWarning.value = null
        waitForFreshLocationBeforeStartingRecording(source = "rec_low_accuracy_recheck")
    }

    fun startRecordingWithLowAccuracyOverride() {
        if (_locationStartWarning.value?.kind != RecordingLocationStartWarning.Kind.LOW_ACCURACY) return
        _locationStartWarning.value = null
        recordingStartLocationOverride = true
        logRecordingStartLocationCheck(result = "user_override", reason = "low_accuracy")
        startRecordingAfterLocationPreflight()
    }

    fun onGpsSignalSnapshot(snapshot: GpsSignalSnapshot) {
        latestGpsSignalSnapshot = snapshot
        startPendingRecordingWhenLocationReady()
    }

    fun onEffectiveRecordingSamplingIntervalChanged(intervalMs: Long) {
        val sanitizedIntervalMs = intervalMs.takeIf { it > 0L } ?: return
        if (latestEffectiveRecordingSamplingIntervalMs == sanitizedIntervalMs) return
        latestEffectiveRecordingSamplingIntervalMs = sanitizedIntervalMs
        recordingCallbackGapTracker.updateEffectiveInterval(sanitizedIntervalMs)
        val state = _uiState.value
        if (state.active && !state.paused) {
            recordingPointCaptureExpectation.updateInterval(
                nowElapsedMs = SystemClock.elapsedRealtime(),
                intervalMs = sanitizedIntervalMs,
            )
        }
    }

    private fun startRecordingAfterBatterySaverPreflight() {
        val powerSaveMode =
            runtimeDependencies.applicationContext
                ?.getSystemService(PowerManager::class.java)
                ?.isPowerSaveMode
        if (shouldWarnBatterySaverAtRecordingStart(powerSaveMode)) {
            _batterySaverStartWarning.value = true
            DebugTelemetry.log("TraceRecording", "event=battery_saver_start_warning")
            return
        }
        startRecordingNow()
    }

    fun startRecordingWithBatterySaver() {
        if (!_batterySaverStartWarning.value) return
        _batterySaverStartWarning.value = false
        val state = _uiState.value
        if (state.active || state.saving) return
        DebugTelemetry.log("TraceRecording", "event=battery_saver_start_warning_confirmed")
        startRecordingNow()
    }

    fun cancelStartRecordingWithBatterySaver() {
        if (!_batterySaverStartWarning.value) return
        _batterySaverStartWarning.value = false
        DebugTelemetry.log("TraceRecording", "event=battery_saver_start_warning_cancelled")
    }

    private fun startRecordingNow() {
        val now = System.currentTimeMillis()
        sharedSessionLifecycle.start(now)
        lastAppendedFixElapsedRealtimeMillis = null
        val powerManager = runtimeDependencies.applicationContext?.getSystemService(PowerManager::class.java)
        lastAcceptedElapsedMs = Long.MIN_VALUE
        resetSessionTelemetry()
        heartRateStatistics =
            RecordingHeartRateStatistics().apply { setActive(true, recordingHeartRateSource, now) }
        recordingPointCaptureExpectation.start(
            nowElapsedMs = SystemClock.elapsedRealtime(),
            intervalMs = latestEffectiveRecordingSamplingIntervalMs,
        )
        recordingStartLocationOverride = false
        _recordingStartLocationPending.value = false
        lastUiAction = "start"
        _uiState.value =
            TraceRecordingUiState(
                active = true,
                paused = false,
                recordingAutoPauseEnabled =
                    recordingAutoPauseMode == SettingsRepository.RECORDING_AUTO_PAUSE_ALWAYS,
                activityProfile = activityProfile,
                trackSmoothingMode = recordingTrackSmoothingMode,
                startedAtMillis = now,
                heartRateStatistics = heartRateStatistics?.snapshot(now),
                recordingMetadata =
                    captureRecordingMetadata(
                        locationSourceMode = latestGpsSignalSnapshot.activeSourceModeValue,
                        sampleIntervalSeconds = sampleIntervalSeconds,
                        effectiveLocationIntervalMillis = latestEffectiveRecordingSamplingIntervalMs,
                        elevationSource = recordingElevationSource,
                        powerSaveMode = powerManager?.isPowerSaveMode,
                    ),
                cadenceSource = recordingCadenceSource,
                speedSource = recordingSpeedSource,
                distanceSource = recordingDistanceSource,
                stepsSource = recordingStepsSource,
                message =
                    resources.getString(
                        R.string.recording_rec_on,
                        recordingProfileLabel(activityProfile, resources = resources),
                    ),
            )
        recordingProgressVibrationTracker.start(recordingProgressVibrationSettings)
        syncRecordingProgressVibrationTimer()
        DebugTelemetry.log(
            "TraceRecording",
            "event=start sampleIntervalSeconds=$sampleIntervalSeconds elevationSource=$recordingElevationSource " +
                "trackSmoothingMode=$recordingTrackSmoothingMode " +
                "trackFilterVersion=$RECORDING_TRACK_FILTER_VERSION " +
                "cadenceSource=$recordingCadenceSource speedSource=$recordingSpeedSource " +
                "distanceSource=$recordingDistanceSource stepsSource=$recordingStepsSource " +
                "activityProfile=$activityProfile " +
                "draftPath=${sanitizeTelemetryValue(draftStore.draftPath())} lastUiAction=$lastUiAction",
        )
        persistDraftAsync(reason = "start")
    }

    fun onLocation(location: Location?): Job? =
        viewModelScope.launch {
            recordingInputMutex.withLock { processLocation(location, null, null)?.join() }
        }

    fun onAutoPauseStepCounter(
        value: Float,
        measuredElapsedMs: Long,
    ) {
        val generation = autoResumeRecoveryGeneration.get()
        viewModelScope.launch {
            recordingInputMutex.withLock {
                val state = _uiState.value
                if (!state.canBufferAutoResumeFix() ||
                    state.activityProfile == SettingsRepository.ACTIVITY_PROFILE_BIKE ||
                    generation != autoResumeRecoveryGeneration.get()
                ) {
                    return@withLock
                }
                val nowElapsed = SystemClock.elapsedRealtime()
                val duration =
                    stepResumeEvidence.observe(value, measuredElapsedMs, nowElapsed, true, autoPauseResumeDurationMs())
                if (duration != null) resumeFromSensor(state, measuredElapsedMs, nowElapsed, duration, "steps")
            }
        }
    }

    fun onAutoPauseCyclingMeasurement(
        speedMps: Float?,
        receivedElapsedMs: Long,
    ) {
        val generation = autoResumeRecoveryGeneration.get()
        viewModelScope.launch {
            recordingInputMutex.withLock {
                val state = _uiState.value
                if (!state.canBufferAutoResumeFix() ||
                    state.activityProfile != SettingsRepository.ACTIVITY_PROFILE_BIKE ||
                    generation != autoResumeRecoveryGeneration.get()
                ) {
                    return@withLock
                }
                val nowElapsed = SystemClock.elapsedRealtime()
                val duration =
                    bikeResumeEvidence.observe(
                        speedMps,
                        receivedElapsedMs,
                        nowElapsed,
                        true,
                        autoPauseResumeDurationMs(),
                    )
                if (duration != null) resumeFromSensor(state, receivedElapsedMs, nowElapsed, duration, "cycling_sensor")
            }
        }
    }

    fun onAutoPauseCyclingSensorUnavailable() {
        viewModelScope.launch {
            recordingInputMutex.withLock { bikeResumeEvidence.reset() }
        }
    }

    private suspend fun resumeFromSensor(
        state: TraceRecordingUiState,
        measuredElapsedMs: Long,
        nowElapsedMs: Long,
        durationMs: Long,
        reason: String,
    ) {
        if (_uiState.value != state || !state.canBufferAutoResumeFix()) return
        val livePoint = state.latestLivePoint ?: state.points.lastOrNull() ?: return
        val restart =
            autoResumeRecovery.recover(
                state.activityProfile,
                earliestElapsedMillis = measuredElapsedMs - durationMs,
                latestElapsedMillis = measuredElapsedMs,
            )
        val measurementWallMillis =
            recordingMeasurementWallTimeMillis(System.currentTimeMillis(), nowElapsedMs, measuredElapsedMs)
        autoResumeRecording(state, livePoint, measuredElapsedMs, durationMs, reason, measurementWallMillis)
        val generation = autoResumeRecoveryGeneration.get()
        restart.forEach { fix -> processLocation(fix.value.location, fix.value, generation)?.join() }
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod", "ReturnCount")
    private fun processLocation(
        location: Location?,
        recovered: BufferedRecordingLocation?,
        recoveryGeneration: Long?,
    ): Job? {
        if (recovered == null) {
            latestRecordingStartLocation = location
            startPendingRecordingWhenLocationReady()
        }
        if (location == null) return null
        val state = _uiState.value
        val replayInvalid =
            recovered != null && (state.paused || recoveryGeneration != autoResumeRecoveryGeneration.get())
        if (!state.active || state.saving || replayInvalid) return null
        val callbackElapsedMs =
            (location.elapsedRealtimeNanos / 1_000_000L)
                .takeIf { it > 0L }
                ?: SystemClock.elapsedRealtime()
        val rawCallbackGapMillis =
            if (recovered != null) {
                0L
            } else {
                recordingPointDensityTelemetry.observeCallbackReceived(
                    callbackElapsedMs = callbackElapsedMs,
                    significantGapMs = recordingGapTelemetryThresholdMillis(),
                )
            }
        val pausedForAutoResumeMonitoring =
            state.isPausedForAutoResumeMonitoring(state.recordingAutoPauseEnabled)
        if (state.paused && !pausedForAutoResumeMonitoring) {
            skippedPausedCount += 1
            return null
        }
        if (!isGpsSamplingEnabled()) {
            skippedIntervalCount += 1
            return null
        }
        if (!isUsableLocation(location)) {
            skippedUnusableLocationCount += 1
            if (callbackElapsedMs > autoPauseStationaryWindow.lastObservationElapsedMillis) {
                autoPausePositionAnchor.reset()
            }
            autoPauseStationaryWindow.observe(callbackElapsedMs, false, latestEffectiveRecordingSamplingIntervalMs)
            autoPauseMovingWindow.observe(callbackElapsedMs, false, latestEffectiveRecordingSamplingIntervalMs)
            if (state.autoPaused) autoResumeRecovery.clear()
            return null
        }

        val callbackGapTiming = observeLiveCallback(callbackElapsedMs)
        val liveCallbackGapMillis = callbackGapTiming.callbackGapMillis
        if (recovered == null) recordingPointDensityTelemetry.observeUsableCallback()
        if (liveCallbackGapMillis >= recordingGapTelemetryThresholdMillis()) {
            pendingGpsDeliveryGapMillis = maxOf(pendingGpsDeliveryGapMillis, liveCallbackGapMillis)
        }
        val livePoint = livePointFromLocation(location)
        if (recovered == null) {
            lastLiveFixProvider = location.provider
            lastLiveFixAccuracyMeters = livePoint.accuracyMeters
            lastLiveFixTimeMillis = livePoint.timeMillis
            _uiState.value = _uiState.value.copy(latestLivePoint = livePoint)
        }

        // Batches retain each fix's monotonic timestamp. Using delivery time here would make
        // every point in the batch look simultaneous and discard all but the first one.
        val sampleElapsedMs = callbackElapsedMs
        val locationQuality =
            recovered?.quality ?: location.recordingLocationQuality(
                sourceMode = latestGpsSignalSnapshot.activeSourceModeValue,
                nowElapsedMillis = SystemClock.elapsedRealtime(),
            )
        if (pausedForAutoResumeMonitoring) {
            val previous = state.points.lastOrNull()
            val floorActive = isKnownWatchGpsAccuracyFloorActive(livePoint.accuracyMeters)
            val effectiveAccuracy = resolveRecordingFilterAccuracyMeters(livePoint.accuracyMeters, floorActive)
            val evidenceInterval =
                maxOf(callbackGapTiming.expectedIntervalMillis, latestEffectiveRecordingSamplingIntervalMs)
            if (autoPauseMovingWindow.crossesGap(sampleElapsedMs, evidenceInterval)) autoResumeRecovery.clear()
            autoResumeRecovery.offer(
                RecordingAutoResumeFix(
                    value = BufferedRecordingLocation(Location(location), locationQuality, floorActive),
                    point = livePoint.copy(effectiveAccuracyMeters = effectiveAccuracy),
                    elapsedMillis = location.elapsedRealtimeNanos / 1_000_000L,
                    speedAccuracyMps = locationQuality.speedAccuracyMps,
                    source = "${locationQuality.sourceMode}:${location.provider}:$floorActive",
                    trustSpeedWithoutAccuracy = floorActive,
                ),
                eligible =
                    state.canBufferAutoResumeFix() &&
                        previous != null &&
                        location.time > previous.timeMillis &&
                        hasReliableAutoPauseFix(livePoint) &&
                        isAutoPauseMoving(livePoint, previous),
            )
            val restart = autoResumeRecovery.recover(state.activityProfile)
            if (!maybeAutoResumeRecording(livePoint, sampleElapsedMs, evidenceInterval)) {
                skippedPausedCount += 1
                return null
            }
            if (restart.isNotEmpty()) {
                val generation = autoResumeRecoveryGeneration.get()
                return viewModelScope.launch {
                    restart.forEach { fix -> processLocation(fix.value.location, fix.value, generation)?.join() }
                }
            }
        } else if (recovered == null &&
            maybeAutoPauseRecording(
                state,
                livePoint,
                sampleElapsedMs,
                callbackGapTiming.expectedIntervalMillis,
                locationQuality,
            )
        ) {
            skippedPausedCount += 1
            return null
        }
        val elapsedSinceAcceptedMs =
            if (lastAcceptedElapsedMs != Long.MIN_VALUE) {
                sampleElapsedMs - lastAcceptedElapsedMs
            } else {
                -1L
            }
        val sampleAcceptThresholdMillis = recordingSampleAcceptThresholdMillis()
        if (elapsedSinceAcceptedMs >= 0L) {
            val elapsedMs = elapsedSinceAcceptedMs
            if (elapsedMs < sampleAcceptThresholdMillis) {
                skippedIntervalCount += 1
                lastSkippedIntervalElapsedMs = elapsedMs
                maxSkippedIntervalElapsedMs = maxOf(maxSkippedIntervalElapsedMs, elapsedMs)
                if (skippedIntervalCount % RECORDING_LIVE_TELEMETRY_SKIP_INTERVAL == 0) {
                    val nowMillis = System.currentTimeMillis()
                    DebugTelemetry.log(
                        "TraceRecording",
                        "event=live_fix_skipped_interval skippedInterval=$skippedIntervalCount " +
                            "sampleIntervalSeconds=$sampleIntervalSeconds " +
                            "acceptThresholdMs=$sampleAcceptThresholdMillis " +
                            "elapsedSinceAcceptedMs=$elapsedMs " +
                            "maxSkippedIntervalElapsedMs=$maxSkippedIntervalElapsedMs " +
                            "liveFixAgeMs=${livePoint.timeMillis.let { nowMillis - it }.coerceAtLeast(0L)} " +
                            "lastPointAgeMs=${_uiState.value.points
                                .lastOrNull()
                                ?.timeMillis
                                ?.let { nowMillis - it }
                                ?.coerceAtLeast(0L) ?: -1} " +
                            "provider=${sanitizeTelemetryValue(location.provider ?: "na")} " +
                            "speedMps=${livePoint.speedMps ?: -1f} " +
                            "accuracyMeters=${livePoint.accuracyMeters?.toInt() ?: -1}",
                    )
                }
                return null
            }
        }
        val previousRecordedPoint = _uiState.value.points.lastOrNull()
        val watchGpsAccuracyFloorActive =
            recovered?.accuracyFloorActive ?: isKnownWatchGpsAccuracyFloorActive(livePoint.accuracyMeters)
        val accuracyProvenance =
            resolveRecordingAccuracyProvenance(
                rawAccuracyMeters = livePoint.accuracyMeters,
                knownWatchGpsAccuracyFloorActive = watchGpsAccuracyFloorActive,
            )
        val filterAccuracyMeters = accuracyProvenance.effectiveAccuracyMeters
        val previousFilterAccuracyMeters =
            resolveRecordingFilterAccuracyMeters(
                rawAccuracyMeters = previousRecordedPoint?.accuracyMeters,
                knownWatchGpsAccuracyFloorActive = watchGpsAccuracyFloorActive,
            )
        val sensorMetricsAtFix =
            if (recovered == null) latestSensorMetrics.freshForRecording(System.currentTimeMillis()) else null
        val smartTrackStartedAtElapsedMs =
            RecordingScreenOffDiagnostics.start()
        val motionResult =
            recordingMovementConfidenceGate.evaluate(
                previous = previousRecordedPoint,
                candidate =
                    RecordingMotionSample(
                        latLong = livePoint.latLong,
                        elapsedRealtimeMillis = location.elapsedRealtimeNanos / 1_000_000L,
                        accuracyMeters = filterAccuracyMeters,
                        speedMps = livePoint.speedMps,
                        speedAccuracyMps =
                            if (location.hasSpeedAccuracy()) {
                                location.speedAccuracyMetersPerSecond
                                    .takeIf { it.isFinite() && it >= 0f }
                            } else {
                                null
                            },
                        stepCount = sensorMetricsAtFix?.stepCount,
                        cadenceSpm = sensorMetricsAtFix?.cadenceSpm,
                        trustReportedSpeedWithoutAccuracy = watchGpsAccuracyFloorActive,
                        delayedDelivery =
                            RecordingDelayedDeliveryEvidence(
                                acceptedPointGapMillis = elapsedSinceAcceptedMs,
                                callbackGapMillis = liveCallbackGapMillis,
                                expectedIntervalMillis = callbackGapTiming.expectedIntervalMillis,
                            ),
                    ),
                activityProfile = state.activityProfile,
                previousFilterAccuracyMeters = previousFilterAccuracyMeters,
            )
        RecordingScreenOffDiagnostics.stop(
            activity = RecordingScreenOffActivity.SMART_TRACK,
            startedAtElapsedMs = smartTrackStartedAtElapsedMs,
        )
        recordingPointDensityTelemetry.observeSmartTrackDecision(motionResult)
        if (DebugTelemetry.isEnabled()) {
            smartTrackTelemetry.observeMotion(
                result = motionResult,
                bypassedForSegmentStart = !motionResult.accepted && pendingSegmentStartReason != null,
            )
        }
        if (!motionResult.accepted && pendingSegmentStartReason == null) {
            suppressedJitterPointCount += 1
            suppressedJitterDistanceMeters += motionResult.displacementMeters
            if (suppressedJitterPointCount <= 10 ||
                suppressedJitterPointCount % RECORDING_JITTER_TELEMETRY_INTERVAL == 0
            ) {
                DebugTelemetry.log(
                    "TraceRecording",
                    {
                        "event=motion_${motionResult.status.name.lowercase(Locale.ROOT)} " +
                            "reason=${motionResult.reason.name.lowercase(Locale.ROOT)} " +
                            "measurementTimeMs=${livePoint.timeMillis} " +
                            "measurementElapsedMs=$sampleElapsedMs " +
                            "count=$suppressedJitterPointCount " +
                            "distanceMeters=${motionResult.displacementMeters.formatTelemetry(1)} " +
                            "totalDistanceMeters=${suppressedJitterDistanceMeters.formatTelemetry(1)} " +
                            "stationaryRadiusMeters=${
                                motionResult.evidence.stationaryRadiusMeters?.formatTelemetry(1) ?: "na"
                            } " +
                            "speedMps=${livePoint.speedMps?.formatTelemetry(2) ?: "na"} " +
                            "accuracyMeters=${livePoint.accuracyMeters?.formatTelemetry(1) ?: "na"} " +
                            "filterAccuracyMeters=${filterAccuracyMeters?.formatTelemetry(1) ?: "na"} " +
                            "watchGpsAccuracyFloor=$watchGpsAccuracyFloorActive " +
                            "speedAboveThreshold=${motionResult.evidence.speedAboveThreshold} " +
                            "speedCredible=${motionResult.evidence.reportedSpeedCredible} " +
                            "stepDataAvailable=${motionResult.evidence.stepDataAvailable} " +
                            "stepsAdvanced=${motionResult.evidence.stepsAdvanced} " +
                            "stepsUnchanged=${motionResult.evidence.stepsUnchanged} " +
                            "cadenceDataAvailable=${motionResult.evidence.cadenceDataAvailable} " +
                            "cadenceShowsMotion=${motionResult.evidence.cadenceShowsMotion} " +
                            "stepCount=${sensorMetricsAtFix?.stepCount ?: -1} " +
                            "cadenceSpm=${sensorMetricsAtFix?.cadenceSpm ?: -1}"
                    },
                )
            }
            if (motionResult.reason == RecordingMotionReason.STATIONARY_JITTER) {
                completeTerminalLocationRefreshAfterResolvedCandidate(
                    candidateElapsedMillis = callbackElapsedMs,
                    resolution = "stationary",
                )
            }
            return null
        }
        if (motionResult.reason == RecordingMotionReason.DELAYED_DELIVERY_RECOVERY) {
            DebugTelemetry.log(
                "TraceRecording",
                {
                    "event=motion_delayed_delivery_recovery " +
                        "acceptedPointGapMs=$elapsedSinceAcceptedMs " +
                        "liveCallbackGapMs=$liveCallbackGapMillis " +
                        "gapExpectedIntervalMs=${callbackGapTiming.expectedIntervalMillis} " +
                        "currentEffectiveIntervalMs=$latestEffectiveRecordingSamplingIntervalMs " +
                        "endpointDisplacementM=${motionResult.displacementMeters.formatTelemetry(1)} " +
                        "previousSpeedMps=${previousRecordedPoint?.speedMps?.formatTelemetry(2) ?: "na"} " +
                        "currentSpeedMps=${livePoint.speedMps?.formatTelemetry(2) ?: "na"} " +
                        "accuracyMeters=${livePoint.accuracyMeters?.formatTelemetry(1) ?: "na"}"
                },
            )
        }
        if (!motionResult.accepted) {
            recordingMovementConfidenceGate.reset()
        }
        val fixQualityStartedAtElapsedMs =
            RecordingScreenOffDiagnostics.start()
        val fixQualityResult =
            recordingFixQualityGate.evaluate(
                candidate =
                    RecordingFixSample(
                        latLong = livePoint.latLong,
                        timeMillis = livePoint.timeMillis,
                        elapsedRealtimeMillis = location.elapsedRealtimeNanos / 1_000_000L,
                        accuracyMeters = filterAccuracyMeters,
                        speedMps = livePoint.speedMps,
                        speedAccuracyMps =
                            if (location.hasSpeedAccuracy()) {
                                location.speedAccuracyMetersPerSecond
                                    .takeIf { it.isFinite() && it >= 0f }
                            } else {
                                null
                            },
                    ),
                activityProfile = state.activityProfile,
            )
        RecordingScreenOffDiagnostics.stop(
            activity = RecordingScreenOffActivity.SMART_TRACK,
            startedAtElapsedMs = fixQualityStartedAtElapsedMs,
        )
        if (DebugTelemetry.isEnabled()) {
            smartTrackTelemetry.observeQuality(
                result = fixQualityResult,
                policy = recordingFixQualityGate.latestAccuracyPolicySnapshot,
            )
        }
        if (!fixQualityResult.accepted) {
            when (fixQualityResult.status) {
                RecordingFixQualityStatus.HELD -> qualityHeldFixCount += 1
                RecordingFixQualityStatus.REJECTED -> qualityRejectedFixCount += 1
                RecordingFixQualityStatus.ACCEPTED -> Unit
            }
            val eventCount = qualityHeldFixCount + qualityRejectedFixCount
            if (eventCount <= 10 || eventCount % RECORDING_QUALITY_TELEMETRY_INTERVAL == 0) {
                val accuracyPolicy = recordingFixQualityGate.latestAccuracyPolicySnapshot
                DebugTelemetry.log(
                    "TraceRecording",
                    {
                        "event=fix_quality_${fixQualityResult.status.name.lowercase(Locale.ROOT)} " +
                            "reason=${fixQualityResult.reason.name.lowercase(Locale.ROOT)} " +
                            "measurementTimeMs=${livePoint.timeMillis} " +
                            "measurementElapsedMs=$sampleElapsedMs " +
                            "held=$qualityHeldFixCount rejected=$qualityRejectedFixCount " +
                            "accuracyMeters=${livePoint.accuracyMeters?.formatTelemetry(1) ?: "na"} " +
                            "filterAccuracyMeters=${filterAccuracyMeters?.formatTelemetry(1) ?: "na"} " +
                            "watchGpsAccuracyFloor=$watchGpsAccuracyFloorActive " +
                            "accuracyBaselineSamples=${accuracyPolicy?.sampleCount ?: -1} " +
                            "accuracyBaselineMedianMeters=${
                                accuracyPolicy?.baselineMedianMeters?.formatTelemetry(1) ?: "na"
                            } " +
                            "accuracyLimitMeters=${accuracyPolicy?.resolvedLimitMeters?.formatTelemetry(1) ?: "na"} " +
                            "adaptiveAccuracyLimit=${accuracyPolicy?.adaptiveLimitActive ?: "na"} " +
                            "speedMps=${livePoint.speedMps?.formatTelemetry(2) ?: "na"} " +
                            "provider=${sanitizeTelemetryValue(location.provider ?: "na")}"
                    },
                )
            }
            return null
        }
        // Filtered points and source relocations stay visually continuous. A GPS recovery
        // becomes a visible break only after the conservative gap-and-displacement check.
        val deliveryGapForAcceptedPoint =
            pendingGpsDeliveryGapMillis.takeIf { it > 0L } ?: liveCallbackGapMillis
        val committedPointGapMillis =
            previousRecordedPoint
                ?.takeIf { pendingSegmentStartReason == null }
                ?.let { previous ->
                    (livePoint.timeMillis - previous.timeMillis).coerceAtLeast(0L)
                } ?: 0L
        val continuityRecoveryGapMillis =
            resolveRecordingContinuityRecoveryGapMillis(
                deliveryGapMillis = deliveryGapForAcceptedPoint,
                committedPointGapMillis = committedPointGapMillis,
                thresholdMillis = recordingGapTelemetryThresholdMillis(),
            )
        val continuityRecoveryReason =
            when {
                fixQualityResult.reason == RecordingFixQualityReason.CONFIRMED_RELOCATION ->
                    RecordingSegmentStartReason.SOURCE_RELOCATION
                continuityRecoveryGapMillis != null ->
                    RecordingSegmentStartReason.GPS_GAP
                else -> null
            }
        if (continuityRecoveryReason != null) {
            pendingGpsDeliveryGapMillis = 0L
        }
        val startsNewGpsGapSegment =
            continuityRecoveryReason == RecordingSegmentStartReason.GPS_GAP &&
                shouldStartRecordingGpsGapSegment(
                    previous = previousRecordedPoint,
                    current = livePoint.copy(effectiveAccuracyMeters = filterAccuracyMeters),
                    continuityGapMillis = continuityRecoveryGapMillis,
                    activityProfile = state.activityProfile,
                )
        val pendingSegmentStartReasonForPoint = pendingSegmentStartReason
        val segmentStartReason =
            pendingSegmentStartReasonForPoint
                ?.takeIf { previousRecordedPoint != null }
                ?: RecordingSegmentStartReason.GPS_GAP.takeIf { startsNewGpsGapSegment }
        val startsNewSegmentForPoint = segmentStartReason != null
        if (fixQualityResult.reason == RecordingFixQualityReason.CONFIRMED_RELOCATION) {
            qualityRelocationCount += 1
            DebugTelemetry.log(
                "TraceRecording",
                "event=fix_quality_confirmed_relocation count=$qualityRelocationCount " +
                    "action=continue_track continuityReason=${continuityRecoveryReason ?: "na"} " +
                    "accuracyMeters=${livePoint.accuracyMeters?.formatTelemetry(1) ?: "na"}",
            )
        }
        if (fixQualityResult.reason == RecordingFixQualityReason.CONFIRMED_SUSTAINED_MOVEMENT) {
            DebugTelemetry.log(
                "TraceRecording",
                "event=fix_quality_confirmed_sustained_movement action=continue_segment " +
                    "speedMps=${livePoint.speedMps?.formatTelemetry(2) ?: "na"} " +
                    "accuracyMeters=${livePoint.accuracyMeters?.formatTelemetry(1) ?: "na"}",
            )
        }
        if (continuityRecoveryReason == RecordingSegmentStartReason.GPS_GAP) {
            gapRecoveryAcceptCount += 1
            DebugTelemetry.log(
                "TraceRecording",
                "event=gap_recovery_accept gapRecoveryAcceptCount=$gapRecoveryAcceptCount " +
                    "acceptedPointGapMs=$committedPointGapMillis " +
                    "liveCallbackGapMs=$deliveryGapForAcceptedPoint " +
                    "continuityGapMs=$continuityRecoveryGapMillis " +
                    "thresholdMs=${recordingGapTelemetryThresholdMillis()} " +
                    "sampleIntervalSeconds=$sampleIntervalSeconds " +
                    "provider=${sanitizeTelemetryValue(location.provider ?: "na")} " +
                    "accuracyMeters=${livePoint.accuracyMeters?.toInt() ?: -1}",
            )
        }
        lastAcceptedElapsedMs = sampleElapsedMs
        val latitude = location.latitude
        val longitude = location.longitude
        val gpsAltitudeMeters = location.altitude.takeIf { location.hasAltitude() && it.isFinite() }
        val timeMillis = location.time.takeIf { it > 0L } ?: System.currentTimeMillis()
        val accuracyMeters = location.accuracy.takeIf { location.hasAccuracy() }
        val speedMps = location.speed.takeIf { location.hasSpeed() }
        val selectedElevationSource = recordingElevationSource
        val pointGeneration = autoResumeRecoveryGeneration.get()
        return viewModelScope.launch {
            locationPointMutex.withLock {
                val recordingPointStartedAtElapsedMs =
                    RecordingScreenOffDiagnostics.start()
                val demLookupStartedAtElapsedMs =
                    RecordingScreenOffDiagnostics.start()
                val elevation =
                    elevationProvider.resolveElevation(
                        latitude = latitude,
                        longitude = longitude,
                        gpsAltitudeMeters = gpsAltitudeMeters,
                        source = selectedElevationSource,
                        demSource = selectedDemSource,
                    )
                RecordingScreenOffDiagnostics.stop(
                    activity = RecordingScreenOffActivity.DEM_LOOKUP,
                    startedAtElapsedMs = demLookupStartedAtElapsedMs,
                )
                val currentState = _uiState.value
                val replayInvalidNow =
                    recovered != null &&
                        (currentState.paused || recoveryGeneration != autoResumeRecoveryGeneration.get())
                if (
                    !currentState.canCommitRecordingPoint(pointGeneration, autoResumeRecoveryGeneration.get()) ||
                    replayInvalidNow
                ) {
                    RecordingScreenOffDiagnostics.stop(
                        activity = RecordingScreenOffActivity.RECORDING_POINT,
                        startedAtElapsedMs = recordingPointStartedAtElapsedMs,
                    )
                    return@withLock
                }
                if (elevation.demAttempted) {
                    if (elevation.demHit) {
                        demElevationHitCount += 1
                        lastDemTileId = elevation.demTileId
                        lastDemAxisLen = elevation.demAxisLen
                        lastDemResolutionLabel = elevation.demResolutionLabel
                    } else {
                        demElevationMissCount += 1
                    }
                }
                if (elevation.gpsUsed) {
                    gpsElevationUsedCount += 1
                }
                val sensorMetrics = sensorMetricsAtFix
                val startsNewSegment = startsNewSegmentForPoint
                val hybridElevationStartedAtElapsedMs =
                    RecordingScreenOffDiagnostics.start()
                val fusedElevation =
                    hybridElevationFilter.update(
                        RecordingHybridElevationInput(
                            demElevationMeters = elevation.demElevationMeters,
                            demAxisLen = elevation.demAxisLen,
                            gpsElevationMeters = elevation.gpsElevationMeters,
                            gpsVerticalAccuracyMeters =
                                location.verticalAccuracyMeters.takeIf { location.hasVerticalAccuracy() },
                            horizontalAccuracyMeters = filterAccuracyMeters,
                            absoluteElevationMeters = elevation.elevationMeters,
                            absoluteElevationSource = elevation.resolvedSource,
                            elapsedRealtimeMillis = sampleElapsedMs,
                            enabled = selectedElevationSource.usesHybridRecordingElevation(),
                            startsNewSegment = startsNewSegment,
                            activityProfile = _uiState.value.activityProfile,
                        ),
                    )
                RecordingScreenOffDiagnostics.stop(
                    activity = RecordingScreenOffActivity.HYBRID_ELEVATION,
                    startedAtElapsedMs = hybridElevationStartedAtElapsedMs,
                )
                if (fusedElevation.pressureUsed) {
                    hybridElevationPointCount += 1
                    hybridPressureDeltaMeters += kotlin.math.abs(fusedElevation.pressureDeltaMeters)
                    hybridAnchorCorrectionMeters += kotlin.math.abs(fusedElevation.absoluteAnchorCorrectionMeters)
                }
                val point =
                    RecordedTracePoint(
                        latLong = LatLong(latitude, longitude),
                        rawLatLong = LatLong(latitude, longitude).takeIf { DebugTelemetry.isEnabled() },
                        elevationMeters = fusedElevation.elevationMeters,
                        timeMillis = timeMillis,
                        accuracyMeters = accuracyMeters,
                        speedMps = speedMps,
                        effectiveAccuracyMeters = accuracyProvenance.effectiveAccuracyMeters,
                        accuracyInterpretation = accuracyProvenance.interpretation,
                        elevationSource = fusedElevation.elevationSource,
                        heartRateBpm = sensorMetrics?.heartRateBpm,
                        stepCount = sensorMetrics?.stepCount,
                        cadenceSpm = sensorMetrics?.cadenceSpm,
                        powerWatts = sensorMetrics?.externalPowerWatts,
                        barometricPressureHpa = sensorMetrics?.barometricPressureHpa,
                        startsNewSegment = startsNewSegment,
                        segmentStartReason = segmentStartReason,
                        locationQuality = locationQuality,
                    ).withSegmentTransitionDistance(
                        previous = currentState.points.lastOrNull(),
                        activityProfile = currentState.activityProfile,
                    )
                // Re-check just before appending: a pause, stop or recovery may have landed meanwhile.
                if (!_uiState.value.canCommitRecordingPoint(pointGeneration, autoResumeRecoveryGeneration.get())) {
                    RecordingScreenOffDiagnostics.stop(
                        activity = RecordingScreenOffActivity.RECORDING_POINT,
                        startedAtElapsedMs = recordingPointStartedAtElapsedMs,
                    )
                    return@withLock
                }
                val sessionAppend =
                    appendRecordingSessionPoint(
                        existingPoints = currentState.points,
                        point = point,
                        options =
                            RecordingPointSmoothingOptions(
                                mode = currentState.trackSmoothingMode,
                                activityProfile = currentState.activityProfile,
                                sampleIntervalSeconds = effectiveSampleIntervalSeconds(),
                                trajectoryContinuityIntervalSeconds =
                                    recordingTrajectoryContinuityIntervalSeconds(
                                        effectiveIntervalMs = latestEffectiveRecordingSamplingIntervalMs,
                                        fallbackSeconds = effectiveSampleIntervalSeconds(),
                                    ),
                            ),
                        context =
                            RecordingSessionAppendContext(
                                elapsedRealtimeMillis = sampleElapsedMs,
                                previousElapsedRealtimeMillis = lastAppendedFixElapsedRealtimeMillis,
                                pendingSegmentStartReason = pendingSegmentStartReasonForPoint,
                            ),
                    )
                if (sessionAppend == null) {
                    RecordingScreenOffDiagnostics.stop(
                        activity = RecordingScreenOffActivity.RECORDING_POINT,
                        startedAtElapsedMs = recordingPointStartedAtElapsedMs,
                    )
                    return@withLock
                }
                lastAppendedFixElapsedRealtimeMillis = sessionAppend.nextLastElapsedRealtimeMillis
                if (pendingSegmentStartReason == pendingSegmentStartReasonForPoint) {
                    pendingSegmentStartReason = sessionAppend.nextPendingSegmentStartReason
                }
                val canonicalAppend = sessionAppend.canonical
                trajectoryGapResetCount += canonicalAppend.trajectoryDiagnostics.gapResetCount
                trajectoryBarrierCount += canonicalAppend.trajectoryDiagnostics.barrierCount
                if (canonicalAppend.adjustedPointCount > 0) {
                    smoothedPointCount += canonicalAppend.adjustedPointCount
                    smoothedAdjustmentMeters += canonicalAppend.adjustmentMeters
                    maxSmoothedAdjustmentMeters =
                        maxOf(maxSmoothedAdjustmentMeters, canonicalAppend.maximumAdjustmentMeters)
                    straightDriftCorrectedPointCount += canonicalAppend.straightDriftCorrectedPointCount
                    if (canonicalAppend.confirmedReversalCorrected) {
                        confirmedReversalCorrectionCount += 1
                    }
                    if (
                        smoothedPointCount == 1 ||
                        smoothedPointCount % RECORDING_SMOOTHING_TELEMETRY_INTERVAL == 0
                    ) {
                        DebugTelemetry.log(
                            "TraceRecording",
                            {
                                "event=track_point_smoothed mode=${currentState.trackSmoothingMode} " +
                                    "count=$smoothedPointCount " +
                                    "adjustmentMeters=${canonicalAppend.adjustmentMeters.formatTelemetry(2)} " +
                                    "totalAdjustmentMeters=${smoothedAdjustmentMeters.formatTelemetry(1)} " +
                                    "maxAdjustmentMeters=${maxSmoothedAdjustmentMeters.formatTelemetry(2)} " +
                                    "straightDriftPoints=$straightDriftCorrectedPointCount " +
                                    "confirmedReversals=$confirmedReversalCorrectionCount"
                            },
                        )
                    }
                }
                val distanceSegment =
                    watchGpsDistanceGeometry.append(
                        current = point.copy(accuracyMeters = filterAccuracyMeters),
                        isContinuityRecovery = continuityRecoveryReason != null,
                        activityProfile = currentState.activityProfile,
                        sampleIntervalSeconds = effectiveSampleIntervalSeconds(),
                    )
                val watchGpsGeometricDelta = distanceSegment?.geometricDeltaMeters ?: 0.0
                val distanceEstimate =
                    distanceSegment?.let { segment ->
                        estimateRecordingDistanceDelta(
                            RecordingDistanceInput(
                                geometricDeltaMeters = segment.geometricDeltaMeters,
                                previous = segment.previous,
                                current = segment.current,
                                elapsedSincePreviousMs = segment.elapsedSincePreviousMs,
                                activityProfile = currentState.activityProfile,
                                isContinuityRecovery = segment.isContinuityRecovery,
                            ),
                        )
                    } ?: RecordingDistanceEstimate(distanceMeters = 0.0, capped = false)
                distanceSegment?.let { segment ->
                    recordingDistanceDiagnostics.record(segment = segment, estimate = distanceEstimate)
                }
                // The local watch-GPS estimate stays for distance diagnostics only; live distance is
                // the canonical track length, so it equals the saved track and drops spikes that
                // fixed-lag smoothing removes later.
                val addedDistance = distanceEstimate.distanceMeters
                val updatedDistanceMeters =
                    canonicalDistanceTracker.distanceMeters(
                        points = canonicalAppend.points,
                        unchangedPointCount = canonicalAppend.firstChangedPointIndex,
                    )
                if (distanceEstimate.capped) {
                    continuityDistanceCapCount += 1
                    val suppressedMeters = watchGpsGeometricDelta - addedDistance
                    continuityDistanceSuppressedMeters += suppressedMeters
                    DebugTelemetry.log(
                        "TraceRecording",
                        {
                            "event=continuity_distance_capped count=$continuityDistanceCapCount " +
                                "reason=${continuityRecoveryReason ?: "na"} " +
                                "geometricMeters=${watchGpsGeometricDelta.formatTelemetry(1)} " +
                                "estimatedMeters=${addedDistance.formatTelemetry(1)} " +
                                "maximumTrustedMeters=${distanceEstimate.maximumTrustedMeters?.formatTelemetry(
                                    1,
                                ) ?: "na"} " +
                                "suppressedMeters=${suppressedMeters.formatTelemetry(1)} " +
                                "totalSuppressedMeters=${continuityDistanceSuppressedMeters.formatTelemetry(1)}"
                        },
                    )
                }
                val pointCount = currentState.points.size + 1
                updateGapTelemetry(
                    point = point,
                    provider = location.provider,
                    segmentStartReason = segmentStartReason,
                    continuityRecoveryReason = continuityRecoveryReason,
                    storedAfterMotion = motionResult.reason != RecordingMotionReason.FIRST_POINT,
                    gapContext =
                        RecordingGapTelemetryContext(
                            rawCallbackGapMillis = rawCallbackGapMillis,
                            liveCallbackGapMillis = deliveryGapForAcceptedPoint,
                            committedPointGapMillis = committedPointGapMillis,
                            continuityRecoveryGapMillis = continuityRecoveryGapMillis,
                        ),
                )
                updateAccuracyTelemetry(point.accuracyMeters)
                val updatedState =
                    currentState.copy(
                        points = canonicalAppend.points,
                        pointsRevision = currentState.pointsRevision + 1L,
                        pointsChangedFromIndex = canonicalAppend.firstChangedPointIndex,
                        latestLivePoint = point,
                        distanceMeters = updatedDistanceMeters.coerceAtLeast(0.0),
                        gpsActiveDurationMillis = gpsActiveDurationMillis,
                        recordingGapCount = recordingGapCount,
                        recordingMaxGapMillis = recordingMaxGapMillis,
                        message = null,
                    )
                _uiState.value =
                    updatedState
                maybeTriggerRecordingProgressVibration(
                    state = updatedState,
                    nowMillis = System.currentTimeMillis(),
                )
                completeTerminalLocationRefreshAfterResolvedCandidate(
                    candidateElapsedMillis = callbackElapsedMs,
                    resolution = "accepted",
                )
                if (pointCount == 1 || pointCount % RECORDING_TELEMETRY_POINT_INTERVAL == 0) {
                    DebugTelemetry.log(
                        "TraceRecording",
                        {
                            "event=point points=$pointCount " +
                                "distanceMeters=${updatedDistanceMeters.toInt()} " +
                                "accuracyMeters=${point.accuracyMeters?.toInt() ?: -1} " +
                                "filterAccuracyMeters=${filterAccuracyMeters?.toInt() ?: -1} " +
                                "watchGpsAccuracyFloor=$watchGpsAccuracyFloorActive " +
                                "elevationMeters=${point.elevationMeters?.toInt() ?: -1} " +
                                "elevationSource=${point.elevationSource ?: "na"} " +
                                "demHits=$demElevationHitCount demMisses=$demElevationMissCount " +
                                "demResolution=${lastDemResolutionLabel ?: "na"} " +
                                "demAxisLen=${lastDemAxisLen ?: -1} demTile=${lastDemTileId ?: "na"} " +
                                "gpsElevationUsed=$gpsElevationUsedCount " +
                                "gpsActiveDurationMs=$gpsActiveDurationMillis " +
                                "recordingGapCount=$recordingGapCount recordingMaxGapMs=$recordingMaxGapMillis " +
                                sensorTelemetryTokens(nowMillis = System.currentTimeMillis()) + " " +
                                "heartRateBpm=${point.heartRateBpm ?: -1} stepCount=${point.stepCount ?: -1} " +
                                "cadenceSpm=${point.cadenceSpm ?: -1} " +
                                "powerWatts=${point.powerWatts ?: -1} " +
                                "pressureHpa=${point.barometricPressureHpa?.toInt() ?: -1} " +
                                "skippedInterval=$skippedIntervalCount skippedPaused=$skippedPausedCount " +
                                "skippedUnusable=$skippedUnusableLocationCount " +
                                "qualityHeld=$qualityHeldFixCount qualityRejected=$qualityRejectedFixCount " +
                                "qualityRelocations=$qualityRelocationCount smoothedPoints=$smoothedPointCount " +
                                "straightDriftPoints=$straightDriftCorrectedPointCount " +
                                "continuityDistanceCaps=$continuityDistanceCapCount " +
                                "continuityDistanceSuppressedM=" +
                                continuityDistanceSuppressedMeters.formatTelemetry(1) +
                                " " +
                                smartTrackTelemetryTokens() + " " +
                                recordingPointDensityTelemetryTokens() + " " +
                                "confirmedReversals=$confirmedReversalCorrectionCount " +
                                "segmentReason=${segmentStartReason ?: "na"} " +
                                "hybridElevationPoints=$hybridElevationPointCount " +
                                smartElevationTelemetryTokens()
                        },
                    )
                }
                schedulePointDraftPersist()
                RecordingScreenOffDiagnostics.stop(
                    activity = RecordingScreenOffActivity.RECORDING_POINT,
                    startedAtElapsedMs = recordingPointStartedAtElapsedMs,
                )
            }
        }
    }

    private fun ensureLocationReadyForRecordingStart(source: String): Boolean {
        if (recordingStartLocationOverride || isLocationReadyForRecordingStart()) return true
        showRecordingStartLocationWarning()
        logRecordingStartLocationCheck(result = "timeout", reason = source)
        return false
    }

    private fun isLocationReadyForRecordingStart(): Boolean =
        isRecordingStartLocationReady(
            hasUsableLocation = latestRecordingStartLocation?.let(::isUsableLocation) == true,
            gpsSignalSnapshot = latestGpsSignalSnapshot,
            decisionFixAgeMs = recordingStartFixAgeMs(),
            activityProfile = activityProfile,
        )

    private fun recordingStartFixAgeMs(): Long =
        latestRecordingStartLocation?.let { location ->
            LocationFixPolicy.locationAgeMs(
                location = location,
                nowElapsedMs = SystemClock.elapsedRealtime(),
            )
        } ?: Long.MAX_VALUE

    private fun waitForFreshLocationBeforeStartingRecording(source: String) {
        pendingRecordingStartSource = source
        _recordingStartLocationPending.value = true
        _uiState.value = _uiState.value.copy(message = RECORDING_START_PENDING_MESSAGE)
        logRecordingStartLocationCheck(result = "waiting", reason = source)
        pendingRecordingStartTimeout =
            viewModelScope.launch {
                delay(RECORDING_START_FRESH_FIX_TIMEOUT_MS)
                if (pendingRecordingStartSource != source) return@launch
                pendingRecordingStartSource = null
                pendingRecordingStartTimeout = null
                _recordingStartLocationPending.value = false
                _uiState.value = _uiState.value.copy(message = null)
                if (latestGpsSignalSnapshot.isLocationAvailable) {
                    showRecordingStartLocationWarning()
                    logRecordingStartLocationCheck(result = "timeout", reason = source)
                } else {
                    showRecordingStartLocationWarning()
                    logRecordingStartLocationCheck(result = "gps_unavailable", reason = "${source}_timeout")
                }
            }
    }

    private fun startPendingRecordingWhenLocationReady() {
        val source = pendingRecordingStartSource ?: return
        if (!isLocationReadyForRecordingStart()) return

        pendingRecordingStartSource = null
        pendingRecordingStartTimeout?.cancel()
        pendingRecordingStartTimeout = null
        _recordingStartLocationPending.value = false
        _uiState.value = _uiState.value.copy(message = null)
        logRecordingStartLocationCheck(result = "accepted", reason = "${source}_fresh_quality_fix")
        startRecordingAfterLocationPreflight()
    }

    private fun showRecordingStartLocationWarning() {
        val location = latestRecordingStartLocation
        _locationStartWarning.value =
            recordingLocationStartWarning(
                gpsSignalSnapshot = latestGpsSignalSnapshot,
                rawAccuracyMeters = location?.accuracy?.takeIf { location.hasAccuracy() },
                decisionFixAgeMs = recordingStartFixAgeMs(),
                provider = location?.provider,
            )
    }

    private fun logRecordingStartLocationCheck(
        result: String,
        reason: String,
    ) {
        val location = latestRecordingStartLocation
        val rawAccuracyMeters = location?.accuracy?.takeIf { location.hasAccuracy() }
        val effectiveAccuracyMeters = latestGpsSignalSnapshot.effectiveAccuracyMeters()
        DebugTelemetry.log(
            "TraceRecording",
            "event=recording_start_location_check result=$result " +
                "rawAccuracyM=${rawAccuracyMeters?.formatTelemetry(1) ?: "na"} " +
                "effectiveAccuracyM=${effectiveAccuracyMeters.takeIf(Float::isFinite)?.formatTelemetry(1) ?: "na"} " +
                "fixAgeMs=${recordingStartFixAgeMs().takeIf { it != Long.MAX_VALUE } ?: -1L} " +
                "provider=${sanitizeTelemetryValue(location?.provider ?: "na")} " +
                "sourceMode=${sanitizeTelemetryValue(latestGpsSignalSnapshot.activeSourceModeValue ?: "na")} " +
                "reason=${sanitizeTelemetryValue(reason)}",
        )
    }

    fun onSensorMetrics(metrics: RecordingSensorMetrics) {
        if (!_uiState.value.active || _uiState.value.saving) return
        val now = System.currentTimeMillis()
        val hasRawHeartRate =
            metrics.heartRateBpm != null &&
                (metrics.heartRateFromBluetooth || RecordingHealthMetric.HEART_RATE !in healthOwnedKinds)
        if (hasRawHeartRate) {
            heartRateStatistics?.accept(
                listOf(
                    RecordingHeartRateObservation(
                        metrics.heartRateUpdatedAtMillis,
                        checkNotNull(metrics.heartRateBpm).toDouble(),
                        if (metrics.heartRateFromBluetooth) {
                            SettingsRepository.RECORDING_HEART_RATE_SOURCE_STRAP
                        } else {
                            SettingsRepository.RECORDING_HEART_RATE_SOURCE_WATCH
                        },
                    ),
                ),
                now,
            )
        }
        val state = _uiState.value
        _uiState.value = state.copy(heartRateStatistics = heartRateStatistics?.snapshot(now))
        latestRawSensorMetrics = stepCountHandoff.apply(metrics)
        applySensorMetrics(healthAssociation?.overlay(latestRawSensorMetrics) ?: latestRawSensorMetrics)
        if (hasRawHeartRate) schedulePointDraftPersist()
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    private fun applySensorMetrics(metrics: RecordingSensorMetrics) {
        val state = _uiState.value
        if (!state.active || state.saving) return
        val previousMetrics = latestSensorMetrics
        updateSensorEventTelemetry(previous = previousMetrics, next = metrics)
        latestSensorMetrics = metrics
        val integratedDistanceMeters =
            if (metrics.externalSpeedUpdatedAtMillis > previousMetrics.externalSpeedUpdatedAtMillis) {
                updateExternalSpeedIntegration(metrics)
            } else {
                externalIntegratedDistanceMeters
            }
        if (externalDistanceRebaseAfterAutoPause &&
            metrics.externalDistanceUpdatedAtMillis > previousMetrics.externalDistanceUpdatedAtMillis
        ) {
            metrics.externalDistanceMeters?.takeIf { it.isFinite() && it >= 0.0 }?.let {
                externalDistanceBaseMeters = it - (externalSessionDistanceMeters ?: 0.0)
                externalDistanceRebaseAfterAutoPause = false
            }
        }
        val externalDistanceUpdate =
            metrics.externalDistanceMeters?.let { distance ->
                advanceExternalDistanceSession(
                    totalDistanceMeters = distance,
                    baseMeters = externalDistanceBaseMeters,
                    previousSessionMeters = externalSessionDistanceMeters,
                )
            }
        externalDistanceUpdate?.let { update ->
            externalDistanceBaseMeters = update.baseMeters
            externalSessionDistanceMeters = update.sessionMeters
        }
        val externalDistanceMeters = externalDistanceUpdate?.sessionMeters
        val hasNewExternalDistance =
            externalDistanceMeters != null &&
                metrics.externalDistanceUpdatedAtMillis > previousMetrics.externalDistanceUpdatedAtMillis
        val nextState =
            state.copy(
                heartRateBpm = metrics.heartRateBpm,
                heartRateFromBluetooth = metrics.heartRateFromBluetooth,
                externalSpeedMps = metrics.externalSpeedMps,
                externalRawDistanceUnits = metrics.externalDistanceRawUnits,
                externalDistanceMeters = externalDistanceMeters ?: state.externalDistanceMeters,
                externalDistanceUpdatedAtMillis =
                    maxOf(state.externalDistanceUpdatedAtMillis, metrics.externalDistanceUpdatedAtMillis),
                externalDistanceFallbackBaseMeters =
                    if (hasNewExternalDistance) externalDistanceMeters else state.externalDistanceFallbackBaseMeters,
                externalDistanceFallbackGpsMeters =
                    if (hasNewExternalDistance) state.distanceMeters else state.externalDistanceFallbackGpsMeters,
                externalIntegratedDistanceMeters = integratedDistanceMeters ?: state.externalIntegratedDistanceMeters,
                externalPowerWatts = metrics.externalPowerWatts,
                externalPowerFromBluetooth = metrics.externalPowerWatts != null,
                externalBatteryLevelPercent = metrics.externalBatteryLevelPercent ?: state.externalBatteryLevelPercent,
                cadenceSource = recordingCadenceSource,
                speedSource = recordingSpeedSource,
                distanceSource = recordingDistanceSource,
                stepsSource = recordingStepsSource,
                stepCount = metrics.stepCount,
                stepCountFromBluetooth = metrics.stepCountFromBluetooth,
                cadenceSpm = metrics.cadenceSpm,
                cadenceFromBluetooth = metrics.cadenceFromBluetooth,
                barometricPressureHpa = metrics.barometricPressureHpa,
            )
        if (nextState != state) {
            _uiState.value = nextState
            maybeTriggerRecordingProgressVibration(
                state = nextState,
                nowMillis = System.currentTimeMillis(),
            )
        }
    }

    fun onPressureSample(sample: RecordingPressureSample) {
        val state = _uiState.value
        if (shouldObserveSmartPressure(state)) {
            val pressureProcessingStartedAtElapsedMs =
                RecordingScreenOffDiagnostics.start()
            hybridElevationFilter.observePressure(sample)
            RecordingScreenOffDiagnostics.stop(
                activity = RecordingScreenOffActivity.HYBRID_ELEVATION,
                startedAtElapsedMs = pressureProcessingStartedAtElapsedMs,
            )
        }
    }

    private fun shouldObserveSmartPressure(state: TraceRecordingUiState): Boolean =
        state.active &&
            !state.paused &&
            !state.saving &&
            recordingElevationSource.usesHybridRecordingElevation()

    private fun updateRecordingSourceState() {
        val currentState = _uiState.value
        val nextState =
            currentState.copy(
                cadenceSource = recordingCadenceSource,
                speedSource = recordingSpeedSource,
                distanceSource = recordingDistanceSource,
                stepsSource = recordingStepsSource,
            )
        _uiState.value = nextState
        if (
            nextState.active &&
            nextState.distanceSource != currentState.distanceSource &&
            recordingProgressVibrationSettings.distanceEnabled
        ) {
            rebaseRecordingProgressVibration(nextState, System.currentTimeMillis())
        }
    }

    private fun rebaseRecordingProgressVibration(
        state: TraceRecordingUiState,
        nowMillis: Long,
    ) {
        recordingProgressVibrationTracker.rebase(
            settings = recordingProgressVibrationSettings,
            distanceMeters = recordingDisplayDistanceMeters(state),
            activeDurationMillis = recordingActiveDurationMillis(state, nowMillis),
        )
    }

    private fun maybeTriggerRecordingProgressVibration(
        state: TraceRecordingUiState,
        nowMillis: Long,
    ) {
        if (!state.active || state.paused || state.saving) return
        val triggers =
            recordingProgressVibrationTracker.next(
                settings = recordingProgressVibrationSettings,
                distanceMeters = recordingDisplayDistanceMeters(state),
                activeDurationMillis = recordingActiveDurationMillis(state, nowMillis),
            )
        if (triggers.isEmpty()) return
        val vibrated = vibrateRecordingProgress(runtimeDependencies.applicationContext)
        DebugTelemetry.log(
            "TraceRecording",
            "event=progress_vibration type=${triggers.joinToString("+") { it.javaClass.simpleName.lowercase() }} " +
                "milestone=${triggers.joinToString("+") { it.milestone.toString() }} " +
                "distanceEnabled=${recordingProgressVibrationSettings.distanceEnabled} " +
                "distanceIntervalMeters=${recordingProgressVibrationSettings.distanceMeters} " +
                "timeEnabled=${recordingProgressVibrationSettings.timeEnabled} " +
                "timeIntervalMinutes=${recordingProgressVibrationSettings.timeMinutes} " +
                "distanceMeters=${recordingDisplayDistanceMeters(state).toInt()} " +
                "activeDurationMs=${recordingActiveDurationMillis(state, nowMillis)} " +
                "vibratorAvailable=$vibrated",
        )
    }

    private fun syncRecordingProgressVibrationTimer() {
        recordingProgressVibrationTimeJob?.cancel()
        recordingProgressVibrationTimeJob = null
        if (!recordingProgressVibrationSettings.timeEnabled) {
            return
        }
        val initialState = _uiState.value
        if (!initialState.active || initialState.paused || initialState.saving) return
        recordingProgressVibrationTimeJob =
            viewModelScope.launch {
                while (isActive) {
                    val state = _uiState.value
                    if (!state.active || state.paused || state.saving) return@launch
                    val nowMillis = System.currentTimeMillis()
                    maybeTriggerRecordingProgressVibration(state, nowMillis)
                    val delayMillis =
                        recordingProgressVibrationTracker.millisecondsUntilNextTimeMilestone(
                            recordingActiveDurationMillis(_uiState.value, System.currentTimeMillis()),
                        ) ?: return@launch
                    delay(delayMillis)
                }
            }
    }

    fun pauseRecording() {
        val state = _uiState.value
        if (!state.active || state.paused || state.saving) return
        if (
            beginTerminalLocationRefresh(
                request = RecordingTerminalActionRequest(action = RecordingTerminalAction.PAUSE),
                state = state,
            )
        ) {
            return
        }
        pauseRecordingNow(state)
    }

    private fun beginTerminalLocationRefresh(
        request: RecordingTerminalActionRequest,
        state: TraceRecordingUiState,
    ): Boolean {
        val nowElapsedMs = SystemClock.elapsedRealtime()
        val latestLocationAgeMillis =
            latestRecordingStartLocation
                ?.takeIf(::isUsableLocation)
                ?.let { LocationFixPolicy.locationAgeMs(it, nowElapsedMs) }
                ?: -1L
        val acceptedPointAgeMillis =
            lastAcceptedElapsedMs
                .takeIf { it != Long.MIN_VALUE }
                ?.let { (nowElapsedMs - it).coerceAtLeast(0L) }
                ?: -1L
        val refreshInput =
            RecordingTerminalLocationRefreshInput(
                active = state.active,
                paused = state.paused,
                saving = state.saving,
                activityProfile = state.activityProfile,
                hasRecordedPoint = state.points.isNotEmpty(),
                previousSpeedMps = state.points.lastOrNull()?.speedMps,
                acceptedPointAgeMillis = acceptedPointAgeMillis,
                latestLocationAgeMillis = latestLocationAgeMillis,
                freshLocationMaxAgeMillis =
                    LocationFixPolicy.strictFreshFixMaxAgeMs(
                        gpsIntervalMs = latestEffectiveRecordingSamplingIntervalMs,
                    ),
            )
        val alreadyPending = terminalLocationRefresh.isPending
        val refreshPending = terminalLocationRefresh.begin(request, refreshInput, nowElapsedMs)
        if (refreshPending && !alreadyPending) {
            pendingTerminalLocationRefreshTimeout =
                viewModelScope.launch {
                    delay(RECORDING_START_FRESH_FIX_TIMEOUT_MS)
                    val timeoutRequest = terminalLocationRefresh.takeActionOnTimeout() ?: return@launch
                    pendingTerminalLocationRefreshTimeout = null
                    DebugTelemetry.log(
                        "TraceRecording",
                        "event=terminal_location_refresh_timeout " +
                            "action=${timeoutRequest.action.name.lowercase(Locale.ROOT)} " +
                            "latestLocationAgeMs=$latestLocationAgeMillis " +
                            "acceptedPointAgeMs=$acceptedPointAgeMillis",
                    )
                    executeTerminalRecordingAction(timeoutRequest)
                }
            runtimeDependencies.requestImmediateLocation("ui_recording_terminal_reacquire")
            DebugTelemetry.log(
                "TraceRecording",
                "event=terminal_location_refresh_requested action=${request.action.name.lowercase(Locale.ROOT)} " +
                    "latestLocationAgeMs=$latestLocationAgeMillis " +
                    "acceptedPointAgeMs=$acceptedPointAgeMillis " +
                    "freshMaxAgeMs=${refreshInput.freshLocationMaxAgeMillis} " +
                    "effectiveIntervalMs=$latestEffectiveRecordingSamplingIntervalMs",
            )
        }
        return refreshPending
    }

    private fun completeTerminalLocationRefreshAfterResolvedCandidate(
        candidateElapsedMillis: Long,
        resolution: String,
    ) {
        val request = terminalLocationRefresh.takeActionAfterResolvedCandidate(candidateElapsedMillis) ?: return
        pendingTerminalLocationRefreshTimeout?.cancel()
        pendingTerminalLocationRefreshTimeout = null
        DebugTelemetry.log(
            "TraceRecording",
            "event=terminal_location_refresh_$resolution action=${request.action.name.lowercase(Locale.ROOT)} " +
                "candidateElapsedMs=$candidateElapsedMillis",
        )
        executeTerminalRecordingAction(request)
    }

    private fun executeTerminalRecordingAction(request: RecordingTerminalActionRequest) {
        when (request.action) {
            RecordingTerminalAction.PAUSE -> {
                _uiState.value
                    .takeIf { it.active && !it.paused && !it.saving }
                    ?.let(::pauseRecordingNow)
            }
            RecordingTerminalAction.SAVE -> finishAndSaveRecordingNow(request.saveTitleOverride)
        }
    }

    private fun pauseRecordingNow(state: TraceRecordingUiState) {
        val pauseWallTime = System.currentTimeMillis()
        sharedSessionLifecycle.pause(pauseWallTime)
        autoResumeRestartBurst.onPauseStarted()
        recordingPointCaptureExpectation.pause(SystemClock.elapsedRealtime())
        val stateWithDistance = flushWatchGpsDistanceGeometry(state)
        watchGpsDistanceGeometry.reset()
        resetAutoPauseMotionState()
        lastUiAction = "pause"
        _uiState.value =
            finalizeSavedRecordingGeometry(stateWithDistance).copy(
                paused = true,
                autoPaused = false,
                pausedAtMillis = System.currentTimeMillis(),
                message = resources.getString(R.string.recording_rec_paused),
            )
        updateHeartRateStatisticsWindow(checkNotNull(_uiState.value.pausedAtMillis))
        syncRecordingProgressVibrationTimer()
        DebugTelemetry.log(
            "TraceRecording",
            "event=pause ${recordingSummaryTokens(state, System.currentTimeMillis())}",
        )
        persistDraftAsync(reason = "pause")
    }

    fun resumeRecording() {
        if (terminalLocationRefresh.cancelPause()) {
            pendingTerminalLocationRefreshTimeout?.cancel()
            pendingTerminalLocationRefreshTimeout = null
            DebugTelemetry.log("TraceRecording", "event=terminal_location_refresh_cancelled action=pause")
            return
        }
        val state = _uiState.value
        if (!state.active || !state.paused || state.saving) return
        val now = System.currentTimeMillis()
        val sharedResumeState = sharedSessionLifecycle.resume(now)
        val addedPausedMillis = state.pausedAtMillis?.let { now - it }?.coerceAtLeast(0L) ?: 0L
        lastAcceptedElapsedMs = Long.MIN_VALUE
        lastAppendedFixElapsedRealtimeMillis = null
        watchGpsDistanceGeometry.reset()
        lastAcceptedPointTimeMillis = null
        recordingCallbackGapTracker.reset()
        recentLiveCallbackIntervalsMs.clear()
        pendingGpsDeliveryGapMillis = 0L
        pendingSegmentStartReason = sharedResumeState.pendingSegmentStartReason.takeIf { state.points.isNotEmpty() }
        recordingMovementConfidenceGate.reset()
        recordingFixQualityGate.reset()
        recordingPointCaptureExpectation.resume(
            nowElapsedMs = SystemClock.elapsedRealtime(),
            intervalMs = latestEffectiveRecordingSamplingIntervalMs,
        )
        resetAutoPauseMotionState()
        lastUiAction = "resume"
        _uiState.value =
            state.copy(
                paused = false,
                autoPaused = false,
                pausedAtMillis = null,
                accumulatedPausedMillis = state.accumulatedPausedMillis + addedPausedMillis,
                message = resources.getString(R.string.recording_rec_on_2),
            )
        updateHeartRateStatisticsWindow(now)
        syncRecordingProgressVibrationTimer()
        DebugTelemetry.log(
            "TraceRecording",
            "event=resume ${recordingSummaryTokens(_uiState.value, now)}",
        )
        persistDraftAsync(reason = "resume")
    }

    private fun finalizeSavedRecordingGeometry(state: TraceRecordingUiState): TraceRecordingUiState {
        val finalized =
            flushCanonicalRecordingTail(
                existingPoints = state.points,
                options =
                    RecordingPointSmoothingOptions(
                        mode = state.trackSmoothingMode,
                        activityProfile = state.activityProfile,
                        sampleIntervalSeconds = effectiveSampleIntervalSeconds(),
                        trajectoryContinuityIntervalSeconds =
                            recordingTrajectoryContinuityIntervalSeconds(
                                effectiveIntervalMs = latestEffectiveRecordingSamplingIntervalMs,
                                fallbackSeconds = effectiveSampleIntervalSeconds(),
                            ),
                    ),
            )
        smoothedPointCount += finalized.adjustedPointCount
        smoothedAdjustmentMeters += finalized.adjustmentMeters
        maxSmoothedAdjustmentMeters = maxOf(maxSmoothedAdjustmentMeters, finalized.maximumAdjustmentMeters)
        trajectoryGapResetCount += finalized.trajectoryDiagnostics.gapResetCount
        trajectoryBarrierCount += finalized.trajectoryDiagnostics.barrierCount
        return state.copy(
            points = finalized.points,
            pointsRevision = state.pointsRevision + 1L,
            pointsChangedFromIndex = finalized.firstChangedPointIndex,
            distanceMeters =
                canonicalDistanceTracker.distanceMeters(
                    points = finalized.points,
                    unchangedPointCount = finalized.firstChangedPointIndex,
                ),
        )
    }

    /** Records the provisional watch-GPS diagnostics tail; live distance already follows the canonical track. */
    private fun flushWatchGpsDistanceGeometry(state: TraceRecordingUiState): TraceRecordingUiState {
        val segment = watchGpsDistanceGeometry.flush() ?: return state
        val estimate =
            estimateRecordingDistanceDelta(
                RecordingDistanceInput(
                    geometricDeltaMeters = segment.geometricDeltaMeters,
                    previous = segment.previous,
                    current = segment.current,
                    elapsedSincePreviousMs = segment.elapsedSincePreviousMs,
                    activityProfile = state.activityProfile,
                    isContinuityRecovery = segment.isContinuityRecovery,
                ),
            )
        recordingDistanceDiagnostics.record(segment = segment, estimate = estimate)
        return state
    }

    fun finishAndSaveRecording(titleOverride: String? = null) {
        val activeState = _uiState.value
        if (!activeState.active || activeState.saving) return
        if (
            beginTerminalLocationRefresh(
                request =
                    RecordingTerminalActionRequest(
                        action = RecordingTerminalAction.SAVE,
                        saveTitleOverride = titleOverride,
                    ),
                state = activeState,
            )
        ) {
            return
        }
        finishAndSaveRecordingNow(titleOverride)
    }

    // Keep the validated save orchestration intact; splitting it would alter its finalization order.
    @Suppress("LongMethod", "CyclomaticComplexMethod")
    private fun finishAndSaveRecordingNow(titleOverride: String? = null) {
        val activeState = _uiState.value
        if (!activeState.active || activeState.saving) return
        autoResumeRecovery.clear()
        autoResumeRecoveryGeneration.incrementAndGet()
        val state = finalizeSavedRecordingGeometry(flushWatchGpsDistanceGeometry(activeState))
        val distanceComparison =
            buildRecordingDistanceComparison(
                activityDistanceMeters = state.distanceMeters,
                diagnostics = recordingDistanceDiagnostics,
                canonicalPoints = state.points,
            )
        _uiState.value = state
        pendingDraftPersistJob?.cancel()
        pendingDraftPersistJob = null
        lastUiAction = "save"
        if (state.points.size < 2) {
            sharedSessionLifecycle.discard()
            _uiState.value = TraceRecordingUiState(message = resources.getString(R.string.recording_too_few_points))
            syncRecordingProgressVibrationTimer()
            DebugTelemetry.log(
                "TraceRecording",
                "event=discard reason=not_enough_points ${recordingSummaryTokens(state, System.currentTimeMillis())}",
            )
            clearDraftAsync(reason = "not_enough_points")
            return
        }

        val now = System.currentTimeMillis()
        val saveGeneration = sharedSessionLifecycle.state.generation
        sharedSessionLifecycle.beginSave()
        val finalPausedMillis =
            if (state.paused) {
                state.pausedAtMillis?.let { now - it }?.coerceAtLeast(0L) ?: 0L
            } else {
                0L
            }
        _uiState.value =
            state.copy(
                active = false,
                paused = false,
                autoPaused = false,
                saving = true,
                accumulatedPausedMillis = state.accumulatedPausedMillis + finalPausedMillis,
                message = resources.getString(R.string.recording_saving_rec),
            )
        updateHeartRateStatisticsWindow(if (state.paused) state.pausedAtMillis ?: now else now)
        syncRecordingProgressVibrationTimer()
        DebugTelemetry.log(
            "TraceRecording",
            "event=save_start ${recordingSummaryTokens(state, now, finalPausedMillis)}",
        )
        val smartElevationDiagnostics = hybridElevationFilter.diagnostics()
        val locationCallbackCount = recordingPointDensityTelemetry.snapshot().callbackReceivedCount
        val rejectedFixCount = qualityRejectedFixCount
        val heldFixCount = qualityHeldFixCount
        val motionSuppressedFixCount = suppressedJitterPointCount
        val countersScope = if (recordingRecoveredFromDraft) "since_recovery" else "session"
        val healthKindsAtSave = healthOwnedKinds.toSet()
        viewModelScope.launch {
            prepareHealthDataForSave()
            if (!_uiState.value.saving || _uiState.value.startedAtMillis != state.startedAtMillis) return@launch
            val healthMetrics = healthAssociation?.overlay(latestRawSensorMetrics, healthKindsAtSave, forExport = true)
            val exportState =
                state.copy(
                    points = _uiState.value.points,
                    heartRateStatistics = heartRateStatistics?.snapshot(now) ?: state.heartRateStatistics,
                    heartRateBpm = healthMetrics?.heartRateBpm ?: state.heartRateBpm,
                    stepCount = healthMetrics?.stepCount ?: state.stepCount,
                    cadenceSpm = healthMetrics?.cadenceSpm ?: state.cadenceSpm,
                )
            val saveResult =
                withContext(Dispatchers.IO) {
                    runCatching {
                        val customTitle =
                            titleOverride?.trim()?.takeIf { it.isNotBlank() }?.take(
                                MAX_RECORDING_TITLE_LENGTH,
                            )
                        val startedAtMillis = state.startedAtMillis ?: now
                        val title =
                            customTitle
                                ?: buildRecordingTitle(
                                    startedAtMillis = startedAtMillis,
                                    endedAtMillis = now,
                                )
                        val fileName =
                            uniqueRecordingFileName(
                                startedAtMillis = startedAtMillis,
                                endedAtMillis = now,
                                titleOverride = customTitle,
                            )
                        val summarySnapshot =
                            buildRecordingDashboardSnapshot(
                                state =
                                    exportState.copy(
                                        accumulatedPausedMillis = state.accumulatedPausedMillis + finalPausedMillis,
                                        paused = false,
                                        autoPaused = false,
                                        pausedAtMillis = null,
                                    ),
                                nowMillis = now,
                                userWeightKg = userWeightKg,
                                backpackWeightKg = backpackWeightKg,
                                bikeWeightKg = bikeWeightKg,
                                activityProfile = state.activityProfile,
                            )
                        val bytes =
                            encodeRecordedTraceAsGpx(
                                title = title,
                                points = exportState.points,
                                summary =
                                    summarySnapshot
                                        .toRecordedTraceSummary(
                                            activityProfile = state.activityProfile,
                                            trackSmoothingMode = state.trackSmoothingMode,
                                            distanceSource = state.distanceSource,
                                            smartElevationDiagnostics = smartElevationDiagnostics,
                                        ).copy(
                                            recordingLocationCallbackCount = locationCallbackCount,
                                            recordingQualityRejectedFixCount = rejectedFixCount,
                                            recordingQualityHeldFixCount = heldFixCount,
                                            recordingMotionSuppressedFixCount = motionSuppressedFixCount,
                                            recordingCountersScope = countersScope,
                                        ),
                                recordingMetadata = state.recordingMetadata,
                            )
                        val gpxPersistStartedAtElapsedMs =
                            RecordingScreenOffDiagnostics.start()
                        gpxRepository.saveGpxFileAtomic(
                            fileName = fileName,
                            inputStream = ByteArrayInputStream(bytes),
                            onProgress = {},
                            expectedSize = bytes.size.toLong(),
                        )
                        RecordingScreenOffDiagnostics.stop(
                            activity = RecordingScreenOffActivity.GPX_PERSIST,
                            startedAtElapsedMs = gpxPersistStartedAtElapsedMs,
                        )
                        val savedPath = gpxRepository.absolutePathForFileName(fileName)
                        runCatching { parseGpxData(File(savedPath)) }
                            .onSuccess { parsed ->
                                DebugTelemetry.log(
                                    "TraceRecording",
                                    "event=saved_gpx_verified fileName=$fileName " +
                                        "writtenPoints=${state.points.size} parsedPoints=${parsed.points.size} " +
                                        "summaryPoints=${parsed.activitySummary?.pointCount ?: -1} " +
                                        "summaryDistanceMeters=${parsed.activitySummary?.distanceMeters?.toInt() ?: -1}",
                                )
                            }.onFailure { error ->
                                DebugTelemetry.log(
                                    "TraceRecording",
                                    "event=saved_gpx_verify_failed fileName=$fileName " +
                                        "error=${sanitizeTelemetryValue(error.javaClass.simpleName)}",
                                )
                            }
                        if (showSavedGpxOnMap) {
                            val activePaths = gpxRepository.getActiveGpxFiles().first()
                            gpxRepository.setActiveGpxFiles(activePaths + savedPath)
                        }
                        RecordingSaveInfo(fileName = fileName, byteSize = bytes.size)
                    }
                }
            if (saveResult.isSuccess) {
                if (!sharedSessionLifecycle.isCurrent(saveGeneration)) return@launch
                sharedSessionLifecycle.saveSucceeded(saveGeneration)
                val saveInfo = saveResult.getOrNull()
                syncManager.requestGpxSync()
                saveInfo?.let { runtimeDependencies.onRecordingSaved(it.fileName) }
                _uiState.value = TraceRecordingUiState(message = resources.getString(R.string.recording_rec_saved))
                syncRecordingProgressVibrationTimer()
                draftPersistMutex.withLock { draftStore.clear() }
                DebugTelemetry.log(
                    "TraceRecording",
                    "event=distance_comparison " +
                        recordingDistanceComparisonTokens(
                            state = state,
                            comparison = distanceComparison,
                        ),
                )
                DebugTelemetry.log(
                    "TraceRecording",
                    "event=save_success ${recordingSummaryTokens(exportState, now, finalPausedMillis)} " +
                        "fileName=${saveInfo?.fileName ?: "na"} byteSize=${saveInfo?.byteSize ?: -1} " +
                        "endReason=user_save",
                )
            } else {
                if (!sharedSessionLifecycle.isCurrent(saveGeneration)) return@launch
                sharedSessionLifecycle.saveFailed(saveGeneration)
                val errorMessage =
                    saveResult
                        .exceptionOrNull()
                        ?.localizedMessage
                        ?.takeIf { it.isNotBlank() }
                        ?: resources.getString(R.string.recording_recording_save_failed)
                _uiState.value =
                    exportState.copy(
                        active = true,
                        saving = false,
                        message = errorMessage,
                    )
                updateHeartRateStatisticsWindow(System.currentTimeMillis())
                syncRecordingProgressVibrationTimer()
                persistDraftAsync(reason = "save_failure")
                DebugTelemetry.log(
                    "TraceRecording",
                    "event=save_failure ${recordingSummaryTokens(exportState, now, finalPausedMillis)} " +
                        "error=${sanitizeTelemetryValue(errorMessage)}",
                )
            }
        }
    }

    fun discardRecording() {
        val state = _uiState.value
        if (!state.active && !state.saving) return
        sharedSessionLifecycle.discard()
        lastAppendedFixElapsedRealtimeMillis = null
        terminalLocationRefresh.clear()
        pendingTerminalLocationRefreshTimeout?.cancel()
        pendingTerminalLocationRefreshTimeout = null
        lastUiAction = "discard"
        _uiState.value = TraceRecordingUiState(message = resources.getString(R.string.recording_discarded))
        syncRecordingProgressVibrationTimer()
        clearDraftAsync(reason = "user_discard")
        DebugTelemetry.log(
            "TraceRecording",
            "event=discard reason=user ${recordingSummaryTokens(state, System.currentTimeMillis())}",
        )
    }

    override fun onCleared() {
        pendingTerminalLocationRefreshTimeout?.cancel()
        pendingTerminalLocationRefreshTimeout = null
        terminalLocationRefresh.clear()
        super.onCleared()
    }

    @Suppress("LongMethod")
    private fun restoreDraftIfPresent() {
        viewModelScope.launch {
            val draft = draftStore.load() ?: return@launch
            if (!draft.active || draft.points.isEmpty()) {
                draftStore.clear()
                return@launch
            }
            resetSessionTelemetry()
            sharedSessionLifecycle.recover(
                startedAtMillis = draft.startedAtMillis ?: System.currentTimeMillis(),
                pausedAtMillis = draft.pausedAtMillis,
                accumulatedPausedMillis = draft.accumulatedPausedMillis,
                paused = draft.paused,
                autoPaused = draft.autoPaused,
            )
            lastAppendedFixElapsedRealtimeMillis = null
            recordingRecoveredFromDraft = true
            lastAcceptedElapsedMs = Long.MIN_VALUE
            lastUiAction = draft.lastUiAction ?: "restore"
            gpsActiveDurationMillis = draft.gpsActiveDurationMillis
            recordingGapCount = draft.recordingGapCount
            recordingMaxGapMillis = draft.recordingMaxGapMillis
            recordingDistanceSource = draft.distanceSource ?: recordingDistanceSource
            externalDistanceBaseMeters = null
            externalDistanceRebaseAfterAutoPause = false
            externalSessionDistanceMeters = draft.externalDistanceMeters
            externalIntegratedDistanceMeters = draft.externalIntegratedDistanceMeters
            externalSpeedIntegrationLastTimeMillis = null
            externalSpeedIntegrationLastMps = null
            rebuildTelemetryFromPoints(draft.points)
            pendingSegmentStartReason =
                RecordingSegmentStartReason.SESSION_RECOVERY
                    .takeIf { !draft.paused && draft.points.isNotEmpty() }
            val recoveredStepCount =
                draft.stepCount
                    ?: draft.points
                        .asReversed()
                        .firstOrNull { point -> point.stepCount != null }
                        ?.stepCount
            heartRateStatistics = draft.heartRateStatistics?.let(::RecordingHeartRateStatistics)
            _uiState.value =
                TraceRecordingUiState(
                    active = true,
                    paused = draft.paused,
                    autoPaused = draft.autoPaused,
                    recordingAutoPauseEnabled =
                        recordingAutoPauseMode == SettingsRepository.RECORDING_AUTO_PAUSE_ALWAYS,
                    saving = false,
                    activityProfile = draft.activityProfile.toRecordingActivityProfile(activityProfile),
                    trackSmoothingMode = draft.trackSmoothingMode.toRecordingTrackSmoothingMode(),
                    recordingMetadata = draft.recordingMetadata,
                    cadenceSource = recordingCadenceSource,
                    speedSource = recordingSpeedSource,
                    distanceSource = recordingDistanceSource,
                    stepsSource = recordingStepsSource,
                    points = draft.points,
                    latestLivePoint = draft.points.lastOrNull(),
                    distanceMeters = recoveredCanonicalDistanceMeters(draft.points),
                    startedAtMillis = draft.startedAtMillis,
                    pausedAtMillis = draft.pausedAtMillis,
                    accumulatedPausedMillis = draft.accumulatedPausedMillis,
                    gpsActiveDurationMillis = draft.gpsActiveDurationMillis,
                    recordingGapCount = draft.recordingGapCount,
                    recordingMaxGapMillis = draft.recordingMaxGapMillis,
                    externalRawDistanceUnits = draft.externalRawDistanceUnits,
                    externalDistanceMeters = draft.externalDistanceMeters,
                    externalIntegratedDistanceMeters = draft.externalIntegratedDistanceMeters,
                    stepCount = recoveredStepCount,
                    heartRateStatistics = draft.heartRateStatistics,
                    message = resources.getString(R.string.recording_rec_recovered),
                )
            recordingDistanceDiagnostics.markPostRecoveryPartial()
            updateHeartRateStatisticsWindow(System.currentTimeMillis())
            rebaseRecordingProgressVibration(_uiState.value, System.currentTimeMillis())
            syncRecordingProgressVibrationTimer()
            DebugTelemetry.log(
                "TraceRecording",
                "event=recovered ${recordingSummaryTokens(_uiState.value, System.currentTimeMillis())} " +
                    "trackSmoothingMode=${_uiState.value.trackSmoothingMode} " +
                    "trackFilterVersion=$RECORDING_TRACK_FILTER_VERSION " +
                    "draftPath=${sanitizeTelemetryValue(draftStore.draftPath())}",
            )
        }
    }

    private fun persistDraftAsync(reason: String) {
        pendingDraftPersistJob?.cancel()
        pendingDraftPersistJob = null
        val state = _uiState.value
        lastDraftPersistElapsedMs = SystemClock.elapsedRealtime()
        viewModelScope.launch {
            persistDraft(state = state, reason = reason)
        }
    }

    private fun schedulePointDraftPersist() {
        if (pendingDraftPersistJob?.isActive == true) return
        val nowElapsedMs = SystemClock.elapsedRealtime()
        val elapsedSincePersist =
            if (lastDraftPersistElapsedMs == Long.MIN_VALUE) {
                RECORDING_DRAFT_PERSIST_INTERVAL_MS
            } else {
                (nowElapsedMs - lastDraftPersistElapsedMs).coerceAtLeast(0L)
            }
        val delayMillis = (RECORDING_DRAFT_PERSIST_INTERVAL_MS - elapsedSincePersist).coerceAtLeast(0L)
        pendingDraftPersistJob =
            viewModelScope.launch {
                delay(delayMillis)
                val latestState = _uiState.value
                lastDraftPersistElapsedMs = SystemClock.elapsedRealtime()
                persistDraft(state = latestState, reason = "point_batch")
                pendingDraftPersistJob = null
            }
    }

    private suspend fun persistDraft(
        state: TraceRecordingUiState,
        reason: String,
    ) {
        if (!state.active || state.saving) return
        draftPersistMutex.withLock {
            val draftPersistStartedAtElapsedMs =
                RecordingScreenOffDiagnostics.start()
            runCatching {
                draftStore.save(
                    state = state,
                    lastUiAction = lastUiAction,
                )
            }.onSuccess { stats ->
                RecordingScreenOffDiagnostics.recordDraftPersist(
                    jsonBytesWritten = stats.jsonBytesWritten.toLong(),
                    gpxBytesWritten = stats.gpxBytesWritten.toLong(),
                    pointCount = stats.pointCount,
                )
            }.onFailure { error ->
                DebugTelemetry.log(
                    "TraceRecording",
                    "event=draft_failure reason=$reason error=${sanitizeTelemetryValue(error.javaClass.simpleName)}",
                )
            }
            RecordingScreenOffDiagnostics.stop(
                activity = RecordingScreenOffActivity.DRAFT_PERSIST,
                startedAtElapsedMs = draftPersistStartedAtElapsedMs,
            )
        }
    }

    private fun clearDraftAsync(reason: String) {
        pendingDraftPersistJob?.cancel()
        pendingDraftPersistJob = null
        viewModelScope.launch {
            draftPersistMutex.withLock {
                runCatching { draftStore.clear() }
                    .onFailure { error ->
                        DebugTelemetry.log(
                            "TraceRecording",
                            "event=draft_clear_failure reason=$reason error=${sanitizeTelemetryValue(
                                error.javaClass.simpleName,
                            )}",
                        )
                    }
            }
        }
    }

    private suspend fun uniqueRecordingFileName(
        startedAtMillis: Long,
        endedAtMillis: Long,
        titleOverride: String?,
    ): String {
        val base =
            titleOverride
                ?.let { buildRecordingFileNameFromTitle(it).removeSuffix(".gpx") }
                ?: buildRecordingFileName(
                    startedAtMillis = startedAtMillis,
                    endedAtMillis = endedAtMillis,
                ).removeSuffix(".gpx")
        var candidate = "$base.gpx"
        var index = 2
        while (gpxRepository.fileExists(candidate)) {
            candidate = "$base-$index.gpx"
            index += 1
        }
        return candidate
    }

    private fun recoveredCanonicalDistanceMeters(points: List<RecordedTracePoint>): Double {
        canonicalDistanceTracker.reset()
        val firstProvisionalIndex =
            points.indexOfFirst { point -> !point.trajectoryFinalized }.takeIf { it >= 0 } ?: points.size
        return canonicalDistanceTracker.distanceMeters(points, unchangedPointCount = firstProvisionalIndex)
    }

    private fun resetSessionTelemetry() {
        autoResumeRestartBurst.reset()
        recordingRecoveredFromDraft = false
        pendingDraftPersistJob?.cancel()
        pendingDraftPersistJob = null
        lastDraftPersistElapsedMs = Long.MIN_VALUE
        skippedIntervalCount = 0
        skippedPausedCount = 0
        skippedUnusableLocationCount = 0
        demElevationHitCount = 0
        demElevationMissCount = 0
        gpsElevationUsedCount = 0
        lastDemTileId = null
        lastDemAxisLen = null
        lastDemResolutionLabel = null
        acceptedAccuracySumMeters = 0.0
        acceptedAccuracyCount = 0
        acceptedAccuracyMinMeters = null
        acceptedAccuracyMaxMeters = null
        lastAcceptedPointTimeMillis = null
        watchGpsDistanceGeometry.reset()
        canonicalDistanceTracker.reset()
        gpsActiveDurationMillis = 0L
        heartRateStatistics = null
        recordingGapCount = 0
        recordingMaxGapMillis = 0L
        gapRecoveryAcceptCount = 0
        maxSkippedIntervalElapsedMs = 0L
        lastSkippedIntervalElapsedMs = 0L
        lastLiveFixProvider = null
        lastLiveFixAccuracyMeters = null
        lastLiveFixTimeMillis = null
        recordingCallbackGapTracker.reset()
        recentLiveCallbackIntervalsMs.clear()
        pendingGpsDeliveryGapMillis = 0L
        pendingSegmentStartReason = null
        suppressedJitterPointCount = 0
        suppressedJitterDistanceMeters = 0.0
        latestSensorMetrics = RecordingSensorMetrics()
        latestRawSensorMetrics = RecordingSensorMetrics()
        stepCountHandoff = RecordingStepCountHandoff()
        healthAssociation = null
        healthOwnedKinds = emptySet()
        externalDistanceBaseMeters = null
        externalDistanceRebaseAfterAutoPause = false
        externalSessionDistanceMeters = null
        externalIntegratedDistanceMeters = null
        externalSpeedIntegrationLastTimeMillis = null
        externalSpeedIntegrationLastMps = null
        heartRateSensorEventCount = 0
        stepSensorEventCount = 0
        cadenceSensorEventCount = 0
        pressureSensorEventCount = 0
        resetAutoPauseMotionState()
        autoPauseTriggerCount = 0
        autoResumeTriggerCount = 0
        recordingMovementConfidenceGate.reset()
        recordingFixQualityGate.reset()
        smartTrackTelemetry.reset()
        recordingPointDensityTelemetry.reset()
        qualityHeldFixCount = 0
        qualityRejectedFixCount = 0
        qualityRelocationCount = 0
        smoothedPointCount = 0
        smoothedAdjustmentMeters = 0.0
        maxSmoothedAdjustmentMeters = 0.0
        confirmedReversalCorrectionCount = 0
        straightDriftCorrectedPointCount = 0
        continuityDistanceCapCount = 0
        continuityDistanceSuppressedMeters = 0.0
        recordingDistanceDiagnostics.reset()
        trajectoryGapResetCount = 0
        trajectoryBarrierCount = 0
        hybridElevationFilter.reset()
        hybridElevationPointCount = 0
        hybridPressureDeltaMeters = 0.0
        hybridAnchorCorrectionMeters = 0.0
    }

    @Suppress("ReturnCount")
    private fun maybeAutoPauseRecording(
        state: TraceRecordingUiState,
        livePoint: RecordedTracePoint,
        nowElapsedMs: Long,
        expectedIntervalMs: Long,
        locationQuality: RecordedLocationQuality,
    ): Boolean {
        if (!isAutoPauseEnabledForCurrentProfile()) {
            resetAutoPauseMotionState()
            return false
        }
        val startedAtMillis = state.startedAtMillis ?: return false
        if (System.currentTimeMillis() - startedAtMillis < AUTO_PAUSE_START_GRACE_MS) return false
        val previousPoint = state.points.lastOrNull() ?: return false
        if (state.points.size < AUTO_PAUSE_MIN_POINTS) return false
        val stationaryDurationMs =
            observeAutoPauseStop(state, livePoint, previousPoint, nowElapsedMs, expectedIntervalMs, locationQuality)
                ?: return false
        if (stationaryDurationMs < autoPauseStopDurationMs()) return false

        autoPauseTriggerCount += 1
        autoResumeRestartBurst.onPauseStarted()
        recordingPointCaptureExpectation.pause(nowElapsedMs)
        val stateWithDistance = flushWatchGpsDistanceGeometry(state)
        watchGpsDistanceGeometry.reset()
        resetAutoPauseMotionState()
        val nowMillis =
            recordingMeasurementWallTimeMillis(System.currentTimeMillis(), SystemClock.elapsedRealtime(), nowElapsedMs)
        val effectivePauseMillis =
            effectiveAutoPauseStartMillis(
                state = state,
                confirmationMillis = nowMillis,
                stationaryDurationMillis = stationaryDurationMs,
            )
        sharedSessionLifecycle.pause(effectivePauseMillis, automatic = true)
        lastUiAction = "auto_pause"
        _uiState.value =
            finalizeSavedRecordingGeometry(stateWithDistance).copy(
                paused = true,
                autoPaused = true,
                pausedAtMillis = effectivePauseMillis,
                latestLivePoint = livePoint,
                message = resources.getString(R.string.recording_rec_auto_paused),
            )
        updateHeartRateStatisticsWindow(effectivePauseMillis)
        syncRecordingProgressVibrationTimer()
        DebugTelemetry.log(
            "TraceRecording",
            "event=auto_pause count=$autoPauseTriggerCount " +
                "mode=$recordingAutoPauseMode activityProfile=${recordingActivityProfile()} " +
                "stationaryDurationMs=$stationaryDurationMs " +
                autoPauseMotionTelemetry(livePoint, previousPoint),
        )
        persistDraftAsync(reason = "auto_pause")
        return true
    }

    @Suppress("LongParameterList", "LongMethod")
    private fun observeAutoPauseStop(
        state: TraceRecordingUiState,
        livePoint: RecordedTracePoint,
        previousPoint: RecordedTracePoint,
        nowElapsedMs: Long,
        expectedIntervalMs: Long,
        locationQuality: RecordedLocationQuality,
    ): Long? {
        val bike = state.activityProfile == SettingsRepository.ACTIVITY_PROFILE_BIKE
        val sensor = latestSensorMetrics
        val priorFixElapsed = autoPauseStationaryWindow.lastObservationElapsedMillis
        val ignoredTimestamp = nowElapsedMs <= priorFixElapsed
        val stepSource =
            when {
                sensor.stepCountFromBluetooth -> "bluetooth"
                RecordingHealthMetric.STEPS_TOTAL in healthOwnedKinds -> "health"
                else -> "watch"
            }
        val steps =
            if (bike || ignoredTimestamp) {
                RecordingPauseStepEvidence.UNKNOWN
            } else {
                autoPauseStepTracker.observe(
                    sensor.stepCount,
                    sensor.stepCountUpdatedAtMillis,
                    livePoint.timeMillis,
                    stepSource,
                )
            }
        val gapRestart = autoPauseStationaryWindow.crossesGap(nowElapsedMs, expectedIntervalMs)
        val lastPointDistanceMeters = haversineMeters(previousPoint.latLong, livePoint.latLong)
        val distanceMeters =
            if (bike) {
                lastPointDistanceMeters
            } else {
                autoPausePositionAnchor.distanceMeters(previousPoint.latLong, livePoint.latLong, gapRestart)
            }
        val radiusMeters = autoPauseStationaryRadiusMeters(livePoint)
        val decision =
            recordingAutoPauseStopDecision(
                bike = bike,
                reliable = hasReliableAutoPauseFix(livePoint),
                distanceMeters = distanceMeters,
                radiusMeters = radiusMeters,
                speedMps = livePoint.speedMps,
                speedAccuracyMps = locationQuality.speedAccuracyMps,
                stopSpeedMps = autoPauseStopSpeedMps(),
                resumeSpeedMps = autoPauseResumeSpeedMps(),
                steps = steps,
            )
        val hadCandidate = autoPauseStationaryWindow.hasCandidate
        val stationaryDurationMs =
            autoPauseStationaryWindow.observe(nowElapsedMs, decision.stationary, expectedIntervalMs)
        if (!bike) {
            autoPausePositionAnchor.update(
                livePoint.latLong,
                decision.stationary,
                stationaryDurationMs,
                ignoredTimestamp,
            )
        }
        if (DebugTelemetry.isEnabled()) {
            logAutoPauseStopEvidence(
                AutoPauseStopDiagnosticContext(
                    profile = state.activityProfile,
                    point = livePoint,
                    quality = locationQuality,
                    sensor = sensor,
                    elapsedMs = nowElapsedMs,
                    expectedIntervalMs = expectedIntervalMs,
                    priorFixGapMs = priorFixElapsed.takeIf { it > 0L }?.let { nowElapsedMs - it },
                    effectiveAccuracyMeters =
                        resolveRecordingFilterAccuracyMeters(
                            livePoint.accuracyMeters,
                            isKnownWatchGpsAccuracyFloorActive(livePoint.accuracyMeters),
                        ),
                    decision = decision,
                    steps = steps,
                    stepSource = stepSource,
                    lastPointDistanceMeters = lastPointDistanceMeters,
                    stationaryDistanceMeters = distanceMeters,
                    radiusMeters = radiusMeters,
                    durationMs = stationaryDurationMs,
                    timerReset = !ignoredTimestamp && hadCandidate && (!decision.stationary || gapRestart),
                    gapRestart = gapRestart,
                    ignoredTimestamp = ignoredTimestamp,
                ),
            )
        }
        return stationaryDurationMs
    }

    @Suppress("CyclomaticComplexMethod")
    private fun logAutoPauseStopEvidence(context: AutoPauseStopDiagnosticContext) {
        val confirming = context.durationMs != null && context.durationMs >= autoPauseStopDurationMs()
        val shouldReport =
            autoPauseStopTelemetry.observe(
                context.elapsedMs,
                context.decision.reason,
                context.timerReset,
                context.gapRestart,
                confirming,
                context.ignoredTimestamp,
            )
        if (!shouldReport) return
        val summary = autoPauseStopTelemetry.takeSummary()
        val reasons = summary.reasons.entries.joinToString(",") { "${it.key.name.lowercase(Locale.ROOT)}:${it.value}" }
        val stepAge =
            context.sensor.stepCountUpdatedAtMillis
                .takeIf { it > 0L }
                ?.let { context.point.timeMillis - it }
        DebugTelemetry.log(
            "TraceRecording",
            "event=auto_pause_evidence phase=${if (confirming) "confirmed" else "monitoring"} " +
                "profile=${context.profile} reason=${context.decision.reason.name.lowercase(Locale.ROOT)} " +
                "qualifies=${context.decision.stationary} durationMs=${context.durationMs ?: -1L} " +
                "requiredMs=${autoPauseStopDurationMs()} sampleElapsedMs=${context.elapsedMs} " +
                "sampleAgeMs=${context.quality.ageMillis ?: -1L} expectedIntervalMs=${context.expectedIntervalMs} " +
                "priorFixGapMs=${context.priorFixGapMs ?: -1L} " +
                "maxEvidenceGapMs=${gpsEvidenceGapLimit(context.expectedIntervalMs)} " +
                "speedMps=${context.point.speedMps?.formatTelemetry(2) ?: "na"} " +
                "speedAccuracyMps=${context.quality.speedAccuracyMps?.formatTelemetry(2) ?: "na"} " +
                "accuracyMeters=${context.point.accuracyMeters?.formatTelemetry(1) ?: "na"} " +
                "effectiveAccuracyMeters=${context.effectiveAccuracyMeters?.formatTelemetry(1) ?: "na"} " +
                "maxAccuracyMeters=${autoPauseMaxAccuracyMeters().formatTelemetry(1)} " +
                "stopSpeedMps=${autoPauseStopSpeedMps().formatTelemetry(2)} " +
                "resumeSpeedMps=${autoPauseResumeSpeedMps().formatTelemetry(2)} " +
                "lastPointDistanceMeters=${context.lastPointDistanceMeters.formatTelemetry(1)} " +
                "stationaryDistanceMeters=${context.stationaryDistanceMeters.formatTelemetry(1)} " +
                "stationaryRadiusMeters=${context.radiusMeters.formatTelemetry(1)} " +
                "stepEvidence=${context.steps.name.lowercase(Locale.ROOT)} stepSource=${context.stepSource} " +
                "stepAgeAtFixMs=${stepAge ?: -1L} " +
                "sourceMode=${sanitizeTelemetryValue(context.quality.sourceMode ?: "na")} " +
                "provider=${sanitizeTelemetryValue(context.quality.provider ?: "na")} " +
                "screenState=${recordingScreenState()} resets=${summary.resets} " +
                "gapRestarts=${summary.gapRestarts} outOfOrder=${summary.outOfOrder} reasons=$reasons",
        )
    }

    @Suppress("ReturnCount")
    private fun maybeAutoResumeRecording(
        livePoint: RecordedTracePoint,
        nowElapsedMs: Long,
        expectedIntervalMs: Long,
    ): Boolean {
        val state = _uiState.value
        if (!state.isPausedForAutoResumeMonitoring(state.recordingAutoPauseEnabled) ||
            state.saving
        ) {
            return false
        }
        val previousPoint = state.points.lastOrNull()
        if (!isAutoPauseEnabledForCurrentProfile() && state.autoPaused) {
            autoResumeRecording(
                state = state,
                livePoint = livePoint,
                nowElapsedMs = nowElapsedMs,
                movingDurationMs = 0L,
                reason = "setting_off",
            )
            return true
        }
        val reliableFix = hasReliableAutoPauseFix(livePoint)
        if (
            previousPoint != null &&
            autoResumeRestartBurst.requestIfNeeded(
                reliableFix = reliableFix,
                speedMps = livePoint.speedMps,
                resumeSpeedMps = autoPauseResumeSpeedMps(),
                nowElapsedMillis = nowElapsedMs,
            )
        ) {
            runtimeDependencies.requestImmediateLocation(AUTO_RESUME_RESTART_BURST_SOURCE)
            DebugTelemetry.log(
                "TraceRecording",
                "event=auto_resume_restart_burst ${autoPauseMotionTelemetry(livePoint, previousPoint)}",
            )
        }
        val moving = previousPoint != null && reliableFix && isAutoPauseMoving(livePoint, previousPoint)
        val movingDurationMs = autoPauseMovingWindow.observe(nowElapsedMs, moving, expectedIntervalMs) ?: return false
        if (movingDurationMs < autoPauseResumeDurationMs()) return false
        autoResumeRecording(
            state = state,
            livePoint = livePoint,
            nowElapsedMs = nowElapsedMs,
            movingDurationMs = movingDurationMs,
            reason = "movement",
            confirmationMillis =
                recordingMeasurementWallTimeMillis(
                    System.currentTimeMillis(),
                    SystemClock.elapsedRealtime(),
                    nowElapsedMs,
                ),
        )
        return true
    }

    private fun autoResumeRecording(
        state: TraceRecordingUiState,
        livePoint: RecordedTracePoint,
        nowElapsedMs: Long,
        movingDurationMs: Long,
        reason: String,
        confirmationMillis: Long = System.currentTimeMillis(),
    ) {
        val addedPausedMillis =
            autoPauseAddedMillisAtResume(
                state = state,
                confirmationMillis = confirmationMillis,
                movingDurationMillis = movingDurationMs,
            )
        val sharedResumeState =
            sharedSessionLifecycle.resume(
                (state.pausedAtMillis ?: confirmationMillis) + addedPausedMillis,
                automatic = true,
            )
        lastAcceptedElapsedMs = Long.MIN_VALUE
        lastAppendedFixElapsedRealtimeMillis = null
        watchGpsDistanceGeometry.reset()
        lastAcceptedPointTimeMillis = null
        recordingCallbackGapTracker.reset()
        recentLiveCallbackIntervalsMs.clear()
        pendingGpsDeliveryGapMillis = 0L
        pendingSegmentStartReason = sharedResumeState.pendingSegmentStartReason.takeIf { state.points.isNotEmpty() }
        recordingMovementConfidenceGate.reset()
        recordingFixQualityGate.reset()
        recordingPointCaptureExpectation.resume(
            nowElapsedMs = nowElapsedMs,
            intervalMs = latestEffectiveRecordingSamplingIntervalMs,
        )
        externalDistanceRebaseAfterAutoPause = true
        externalSpeedIntegrationLastTimeMillis = null
        externalSpeedIntegrationLastMps = null
        resetAutoPauseMotionState()
        autoResumeTriggerCount += 1
        lastUiAction = "auto_resume"
        _uiState.value =
            state.copy(
                paused = false,
                autoPaused = false,
                pausedAtMillis = null,
                latestLivePoint = livePoint,
                accumulatedPausedMillis = state.accumulatedPausedMillis + addedPausedMillis,
                message = resources.getString(R.string.recording_rec_on_2),
            )
        updateHeartRateStatisticsWindow(state.pausedAtMillis?.plus(addedPausedMillis) ?: System.currentTimeMillis())
        syncRecordingProgressVibrationTimer()
        DebugTelemetry.log(
            "TraceRecording",
            "event=auto_resume count=$autoResumeTriggerCount reason=$reason " +
                "mode=$recordingAutoPauseMode activityProfile=${recordingActivityProfile()} " +
                "movingDurationMs=$movingDurationMs pausedAddedMs=$addedPausedMillis " +
                "nowElapsedMs=$nowElapsedMs " +
                if (reason == "movement" || reason == "setting_off") {
                    autoPauseMotionTelemetry(livePoint, state.points.lastOrNull())
                } else {
                    "sensorEvidence=true"
                },
        )
        persistDraftAsync(reason = "auto_resume")
    }

    private fun resetAutoPauseMotionState() {
        autoPauseStationaryWindow.reset()
        autoPauseStepTracker.reset()
        autoPausePositionAnchor.reset()
        autoPauseStopTelemetry.reset()
        autoPauseMovingWindow.reset()
        stepResumeEvidence.reset()
        bikeResumeEvidence.reset()
        autoResumeRecovery.clear()
        autoResumeRecoveryGeneration.incrementAndGet()
    }

    private fun isAutoPauseEnabledForCurrentProfile(): Boolean = _uiState.value.recordingAutoPauseEnabled

    private fun hasReliableAutoPauseFix(livePoint: RecordedTracePoint): Boolean {
        val accuracy =
            resolveRecordingFilterAccuracyMeters(
                rawAccuracyMeters = livePoint.accuracyMeters,
                knownWatchGpsAccuracyFloorActive =
                    isKnownWatchGpsAccuracyFloorActive(livePoint.accuracyMeters),
            ) ?: return false
        if (!accuracy.isFinite() || accuracy < 0f) return false
        return accuracy <= autoPauseMaxAccuracyMeters()
    }

    private fun isAutoPauseMoving(
        livePoint: RecordedTracePoint,
        previousPoint: RecordedTracePoint,
    ): Boolean {
        val speed = livePoint.speedMps?.takeIf { it.isFinite() && it >= 0f }
        val distanceMeters = haversineMeters(previousPoint.latLong, livePoint.latLong)
        return speed?.let { it >= autoPauseResumeSpeedMps() } == true ||
            distanceMeters >= autoPauseResumeDistanceMeters(livePoint)
    }

    private fun autoPauseMotionTelemetry(
        livePoint: RecordedTracePoint,
        previousPoint: RecordedTracePoint?,
    ): String {
        val distanceMeters = previousPoint?.let { haversineMeters(it.latLong, livePoint.latLong) }
        return "speedMps=${livePoint.speedMps?.formatTelemetry(2) ?: "na"} " +
            "accuracyMeters=${livePoint.accuracyMeters?.formatTelemetry(1) ?: "na"} " +
            "distanceFromLastPointMeters=${distanceMeters?.formatTelemetry(1) ?: "na"}"
    }

    private fun autoPauseStopDurationMs(): Long =
        if (recordingActivityProfile() == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
            AUTO_PAUSE_BIKE_STOP_DURATION_MS
        } else {
            AUTO_PAUSE_HIKE_STOP_DURATION_MS
        }

    private fun autoPauseResumeDurationMs(): Long =
        if (recordingActivityProfile() == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
            AUTO_PAUSE_BIKE_RESUME_DURATION_MS
        } else {
            AUTO_PAUSE_HIKE_RESUME_DURATION_MS
        }

    private fun autoPauseStopSpeedMps(): Float =
        if (recordingActivityProfile() == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
            AUTO_PAUSE_BIKE_STOP_SPEED_MPS
        } else {
            AUTO_PAUSE_HIKE_STOP_SPEED_MPS
        }

    private fun autoPauseResumeSpeedMps(): Float =
        if (recordingActivityProfile() == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
            AUTO_PAUSE_BIKE_RESUME_SPEED_MPS
        } else {
            AUTO_PAUSE_HIKE_RESUME_SPEED_MPS
        }

    private fun autoPauseMaxAccuracyMeters(): Float =
        if (recordingActivityProfile() == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
            AUTO_PAUSE_BIKE_MAX_ACCURACY_M
        } else {
            AUTO_PAUSE_HIKE_MAX_ACCURACY_M
        }

    private fun autoPauseStationaryRadiusMeters(livePoint: RecordedTracePoint): Double {
        val base =
            if (recordingActivityProfile() == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
                AUTO_PAUSE_BIKE_STATIONARY_RADIUS_M
            } else {
                AUTO_PAUSE_HIKE_STATIONARY_RADIUS_M
            }
        val accuracy = livePoint.accuracyMeters?.takeIf { it.isFinite() && it >= 0f } ?: return base.toDouble()
        return maxOf(base, accuracy * AUTO_PAUSE_ACCURACY_RADIUS_FACTOR).toDouble()
    }

    private fun autoPauseResumeDistanceMeters(livePoint: RecordedTracePoint): Double {
        val base =
            if (recordingActivityProfile() == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
                AUTO_PAUSE_BIKE_RESUME_DISTANCE_M
            } else {
                AUTO_PAUSE_HIKE_RESUME_DISTANCE_M
            }
        val accuracy = livePoint.accuracyMeters?.takeIf { it.isFinite() && it >= 0f } ?: return base.toDouble()
        return maxOf(base, accuracy * AUTO_PAUSE_ACCURACY_RESUME_FACTOR).toDouble()
    }

    private fun rebuildTelemetryFromPoints(points: List<RecordedTracePoint>) {
        points.forEach { point ->
            updateAccuracyTelemetry(point.accuracyMeters)
        }
        lastAcceptedPointTimeMillis = points.lastOrNull()?.timeMillis
    }

    @Suppress("CyclomaticComplexMethod")
    private fun updateGapTelemetry(
        point: RecordedTracePoint,
        provider: String?,
        segmentStartReason: String?,
        continuityRecoveryReason: String?,
        storedAfterMotion: Boolean,
        gapContext: RecordingGapTelemetryContext,
    ) {
        val previousPoint = _uiState.value.points.lastOrNull()
        val previousPointTimeMillis = lastAcceptedPointTimeMillis
        val gapMillis =
            previousPointTimeMillis
                ?.let { previousTimeMillis -> (point.timeMillis - previousTimeMillis).coerceAtLeast(0L) }
                ?: 0L
        val thresholdMillis = recordingGapTelemetryThresholdMillis()
        val endpointDistanceMeters =
            previousPoint?.let { previous ->
                haversineMeters(previous.latLong, point.latLong)
            }
        val densityGap =
            recordingPointDensityTelemetry.observeStoredPoint(
                acceptedPointGapMs = gapMillis,
                endpointDistanceMeters = endpointDistanceMeters,
                significantGapMs = thresholdMillis,
                storedAfterMotion = storedAfterMotion,
            )
        densityGap?.let { gap ->
            DebugTelemetry.log(
                "TraceRecording",
                "event=point_density_gap classification=${gap.classification.telemetryValue} " +
                    "acceptedPointGapMs=${gap.acceptedPointGapMs} " +
                    "liveCallbackGapMs=${gap.maxLiveCallbackGapMs} " +
                    "currentLiveCallbackGapMs=${gapContext.rawCallbackGapMillis} " +
                    "usableCallbackGapMs=${gapContext.liveCallbackGapMillis} " +
                    "screenState=${recordingScreenState()} " +
                    "effectiveSamplingIntervalMs=$latestEffectiveRecordingSamplingIntervalMs " +
                    "provider=${sanitizeTelemetryValue(provider ?: "na")} " +
                    "sourceMode=${sanitizeTelemetryValue(latestGpsSignalSnapshot.activeSourceModeValue ?: "na")} " +
                    "previousSpeedMps=${previousPoint?.speedMps?.formatTelemetry(2) ?: "na"} " +
                    "currentSpeedMps=${point.speedMps?.formatTelemetry(2) ?: "na"} " +
                    "endpointDisplacementM=${endpointDistanceMeters?.formatTelemetry(1) ?: "na"} " +
                    "smartTrackDecision=${gap.latestSmartTrackReason} " +
                    "credibleMovementExisted=${gap.credibleMovementExisted} " +
                    "callbacksAbsent=${gap.callbacksWereMissing} " +
                    "callbacksRejectedOrNotStored=${!gap.callbacksWereMissing}",
            )
        }
        if (previousPointTimeMillis != null) {
            val expectedActiveGapMillis = expectedActivePointGapMillis()
            gpsActiveDurationMillis += minOf(gapMillis, expectedActiveGapMillis)
            if (
                continuityRecoveryReason == RecordingSegmentStartReason.GPS_GAP &&
                gapContext.continuityRecoveryGapMillis != null
            ) {
                recordingGapCount += 1
                recordingMaxGapMillis = maxOf(recordingMaxGapMillis, gapContext.continuityRecoveryGapMillis)
                val expectedPointCount =
                    recordingPointCaptureExpectation.expectedPointCount(
                        SystemClock.elapsedRealtime(),
                    )
                DebugTelemetry.log(
                    "TraceRecording",
                    "event=gap gapMs=${gapContext.continuityRecoveryGapMillis} " +
                        "liveCallbackGapMs=${gapContext.liveCallbackGapMillis} " +
                        "acceptedPointGapMs=${gapContext.committedPointGapMillis} pointTimeGapMs=$gapMillis " +
                        "thresholdMs=$thresholdMillis " +
                        "segmentReason=${segmentStartReason ?: "na"} " +
                        "continuityRecoveryReason=$continuityRecoveryReason " +
                        "sampleIntervalSeconds=$sampleIntervalSeconds " +
                        "acceptThresholdMs=${recordingSampleAcceptThresholdMillis()} " +
                        "expectedStoredSampleCount=$expectedPointCount " +
                        "acceptedPointCount=${_uiState.value.points.size + 1} " +
                        "accuracyMeters=${point.accuracyMeters?.toInt() ?: -1} " +
                        "gapEndpointDistanceM=${endpointDistanceMeters?.formatTelemetry(1) ?: "na"} " +
                        "gapPreviousSpeedMps=${previousPoint?.speedMps?.formatTelemetry(2) ?: "na"} " +
                        "gapCurrentSpeedMps=${point.speedMps?.formatTelemetry(2) ?: "na"} " +
                        "gapPreviousAccuracyM=${previousPoint?.accuracyMeters?.formatTelemetry(1) ?: "na"} " +
                        "gapCurrentAccuracyM=${point.accuracyMeters?.formatTelemetry(1) ?: "na"} " +
                        "provider=${sanitizeTelemetryValue(provider ?: "na")} " +
                        "lastLiveFixAgeMs=${lastLiveFixAgeMillis()} " +
                        "lastLiveProvider=${sanitizeTelemetryValue(lastLiveFixProvider ?: "na")} " +
                        "lastLiveAccuracyMeters=${lastLiveFixAccuracyMeters?.toInt() ?: -1} " +
                        "skippedInterval=$skippedIntervalCount " +
                        "lastSkippedIntervalElapsedMs=$lastSkippedIntervalElapsedMs " +
                        "maxSkippedIntervalElapsedMs=$maxSkippedIntervalElapsedMs " +
                        "gapCount=$recordingGapCount maxGapMs=$recordingMaxGapMillis",
                )
            }
        }
        lastAcceptedPointTimeMillis = point.timeMillis
    }

    private fun updateSensorEventTelemetry(
        previous: RecordingSensorMetrics,
        next: RecordingSensorMetrics,
    ) {
        if (next.heartRateSensorEventCount > previous.heartRateSensorEventCount) {
            val newEvents = next.heartRateSensorEventCount - previous.heartRateSensorEventCount
            heartRateSensorEventCount =
                (heartRateSensorEventCount.toLong() + newEvents)
                    .coerceAtMost(Int.MAX_VALUE.toLong())
                    .toInt()
        } else if (
            next.heartRateFromBluetooth &&
            next.heartRateUpdatedAtMillis > previous.heartRateUpdatedAtMillis
        ) {
            heartRateSensorEventCount += 1
        }
        if (next.stepCountUpdatedAtMillis > previous.stepCountUpdatedAtMillis) {
            stepSensorEventCount += 1
        }
        if (next.cadenceUpdatedAtMillis > previous.cadenceUpdatedAtMillis) {
            cadenceSensorEventCount += 1
        }
        if (next.barometricPressureSensorEventCount > previous.barometricPressureSensorEventCount) {
            val newEvents =
                next.barometricPressureSensorEventCount - previous.barometricPressureSensorEventCount
            pressureSensorEventCount =
                (pressureSensorEventCount.toLong() + newEvents)
                    .coerceAtMost(Int.MAX_VALUE.toLong())
                    .toInt()
        }
    }

    private fun expectedActivePointGapMillis(): Long =
        effectiveLiveCallbackCadenceMillis()
            .coerceAtLeast(RECORDING_GPS_ACTIVE_GAP_FLOOR_MS)
            .coerceAtMost(RECORDING_GPS_ACTIVE_GAP_CAP_MS)

    private fun recordingGapTelemetryThresholdMillis(): Long =
        maxOf(
            effectiveSampleIntervalSeconds() * 2_000L,
            RECORDING_GAP_TELEMETRY_MIN_THRESHOLD_MS,
            effectiveLiveCallbackCadenceMillis() * RECORDING_GAP_LIVE_CALLBACK_MULTIPLIER,
        )

    private fun observeLiveCallback(callbackElapsedMs: Long): RecordingCallbackGapTiming {
        val timing = recordingCallbackGapTracker.observeCallback(callbackElapsedMs)
        val callbackGapMillis = timing.callbackGapMillis
        if (callbackGapMillis in RECORDING_LIVE_CALLBACK_MIN_INTERVAL_MS..RECORDING_LIVE_CALLBACK_MAX_INTERVAL_MS) {
            recentLiveCallbackIntervalsMs += callbackGapMillis
            while (recentLiveCallbackIntervalsMs.size > RECORDING_LIVE_CALLBACK_CADENCE_WINDOW) {
                recentLiveCallbackIntervalsMs.removeAt(0)
            }
        }
        return timing
    }

    private fun effectiveLiveCallbackCadenceMillis(): Long =
        recentLiveCallbackIntervalsMs
            .takeIf { it.isNotEmpty() }
            ?.sorted()
            ?.let { samples -> samples[samples.size / 2] }
            ?: (effectiveSampleIntervalSeconds() * 1_000L)

    private fun updateAccuracyTelemetry(accuracyMeters: Float?) {
        val accuracy = accuracyMeters ?: return
        if (!accuracy.isFinite() || accuracy < 0f) return
        acceptedAccuracySumMeters += accuracy.toDouble()
        acceptedAccuracyCount += 1
        acceptedAccuracyMinMeters = minOf(acceptedAccuracyMinMeters ?: accuracy, accuracy)
        acceptedAccuracyMaxMeters = maxOf(acceptedAccuracyMaxMeters ?: accuracy, accuracy)
    }

    private fun recordingDistanceComparisonTokens(
        state: TraceRecordingUiState,
        comparison: RecordingDistanceComparison,
    ): String {
        val segmentBoundaryCount = state.points.drop(1).count { it.startsNewSegment }
        val segmentCount = if (state.points.isEmpty()) 0 else segmentBoundaryCount + 1
        return "diagnosticsScope=${comparison.diagnosticsScope} " +
            "activityDistanceMeters=${comparison.activityDistanceMeters.formatTelemetry(2)} " +
            "watchGpsRawGeometryMeters=${comparison.watchGpsRawGeometryMeters.formatTelemetry(2)} " +
            "continuityCappedMeters=${comparison.continuityCappedMeters.formatTelemetry(2)} " +
            "continuityCapCount=${comparison.continuityCapCount} " +
            "canonicalGeometryMeters=${comparison.canonicalGeometryMeters.formatTelemetry(2)} " +
            "activityMinusCanonicalMeters=${comparison.activityMinusCanonicalMeters.formatTelemetry(2)} " +
            "activityVsCanonicalPercent=${comparison.activityVsCanonicalPercent?.formatTelemetry(2) ?: "na"} " +
            "acceptedPointCount=${state.points.size} " +
            "segmentCount=$segmentCount " +
            "segmentBoundaryCount=$segmentBoundaryCount " +
            "continuityRecoverySegmentCount=${comparison.continuityRecoverySegmentCount} " +
            "trackSmoothingMode=${state.trackSmoothingMode} " +
            "smoothedAdjustmentMeters=${smoothedAdjustmentMeters.formatTelemetry(2)} " +
            "smoothedPointCount=$smoothedPointCount " +
            "trajectoryGapResetCount=$trajectoryGapResetCount " +
            "trajectoryBarrierCount=$trajectoryBarrierCount"
    }

    private fun recordingSummaryTokens(
        state: TraceRecordingUiState,
        nowMillis: Long,
        extraPausedMillis: Long = 0L,
    ): String {
        val pausedMillis =
            state.accumulatedPausedMillis +
                if (extraPausedMillis > 0L) {
                    extraPausedMillis
                } else if (state.paused) {
                    state.pausedAtMillis?.let { nowMillis - it }?.coerceAtLeast(0L) ?: 0L
                } else {
                    0L
                }
        val durationMillis =
            state.startedAtMillis
                ?.let { nowMillis - it - pausedMillis }
                ?.coerceAtLeast(0L)
                ?: 0L
        val lastPoint = state.points.lastOrNull()
        val avgAccuracy =
            if (acceptedAccuracyCount > 0) {
                acceptedAccuracySumMeters / acceptedAccuracyCount.toDouble()
            } else {
                null
            }
        val displaySnapshot =
            buildRecordingDashboardSnapshot(
                state = state,
                nowMillis = nowMillis,
                userWeightKg = userWeightKg,
                backpackWeightKg = backpackWeightKg,
                bikeWeightKg = bikeWeightKg,
                activityProfile = state.activityProfile,
            )
        val calories = displaySnapshot.calorieEstimate
        val sensorTokens = sensorTelemetryTokens(nowMillis)
        val smartTrackTokens = smartTrackTelemetryTokens()
        val smartElevationTokens = smartElevationTelemetryTokens()
        val pointDensityTokens = recordingPointDensityTelemetryTokens()
        val expectedPointCount = recordingPointCaptureExpectation.expectedPointCount(SystemClock.elapsedRealtime())
        val averagePointIntervalMillis =
            if (state.points.size > 1) {
                durationMillis / (state.points.size - 1)
            } else {
                -1L
            }
        val pointCaptureRatePercent =
            if (expectedPointCount > 0) {
                ((state.points.size.toDouble() / expectedPointCount.toDouble()) * 100.0).roundToInt()
            } else {
                -1
            }
        return "points=${state.points.size} distanceMeters=${displaySnapshot.distanceMeters.toInt()} " +
            "gpsDistanceMeters=${state.distanceMeters.toInt()} " +
            "displayDistanceMeters=${displaySnapshot.distanceMeters.toInt()} " +
            "podSessionDistanceMeters=${state.externalDistanceMeters?.toInt() ?: -1} " +
            "podIntegratedDistanceMeters=${state.externalIntegratedDistanceMeters?.toInt() ?: -1} " +
            "active=${state.active} paused=${state.paused} autoPaused=${state.autoPaused} " +
            "lastUiAction=${lastUiAction ?: "na"} " +
            "durationMs=$durationMillis pausedMs=$pausedMillis " +
            "cadenceSource=$recordingCadenceSource speedSource=$recordingSpeedSource " +
            "distanceSource=$recordingDistanceSource stepsSource=$recordingStepsSource " +
            "gpsActiveDurationMs=${state.gpsActiveDurationMillis} " +
            "expectedStoredSampleCount=$expectedPointCount averagePointIntervalMs=$averagePointIntervalMillis " +
            "storedSampleCaptureRatePercent=$pointCaptureRatePercent " +
            "recordingGapCount=${state.recordingGapCount} recordingMaxGapMs=${state.recordingMaxGapMillis} " +
            "gapRecoveryAcceptCount=$gapRecoveryAcceptCount " +
            "suppressedJitterPointCount=$suppressedJitterPointCount " +
            "suppressedJitterDistanceMeters=${suppressedJitterDistanceMeters.formatTelemetry(1)} " +
            "lastSkippedIntervalElapsedMs=$lastSkippedIntervalElapsedMs " +
            "maxSkippedIntervalElapsedMs=$maxSkippedIntervalElapsedMs " +
            "lastLiveProvider=${sanitizeTelemetryValue(lastLiveFixProvider ?: "na")} " +
            "lastLiveAccuracyMeters=${lastLiveFixAccuracyMeters?.toInt() ?: -1} " +
            "lastLiveFixAgeMs=${state.latestLivePoint
                ?.timeMillis
                ?.let { nowMillis - it }
                ?.coerceAtLeast(0L) ?: -1} " +
            "lastPointAgeMs=${lastPoint?.timeMillis?.let { nowMillis - it }?.coerceAtLeast(0L) ?: -1} " +
            "elevationGainMeters=${displaySnapshot.elevationGainMeters.toInt()} " +
            "elevationLossMeters=${displaySnapshot.elevationLossMeters.toInt()} " +
            "elevationSource=$recordingElevationSource demHits=$demElevationHitCount " +
            "demResolution=${lastDemResolutionLabel ?: "na"} " +
            "demAxisLen=${lastDemAxisLen ?: -1} demTile=${lastDemTileId ?: "na"} " +
            "$sensorTokens " +
            "sensorStatisticsVersion=1 " +
            "averageHeartRateBpm=${displaySnapshot.averageHeartRateBpm ?: -1} " +
            "heartRateCoveredMs=${displaySnapshot.heartRateCoveredSeconds?.times(1000.0)?.toLong() ?: -1} " +
            "averageCadenceSpm=${displaySnapshot.averageCadenceSpm ?: -1} " +
            "lastHeartRateBpm=${lastPoint?.heartRateBpm ?: -1} lastStepCount=${lastPoint?.stepCount ?: -1} " +
            "lastCadenceSpm=${lastPoint?.cadenceSpm ?: -1} " +
            "lastPowerWatts=${lastPoint?.powerWatts ?: -1} " +
            "lastPressureHpa=${lastPoint?.barometricPressureHpa?.toInt() ?: -1} " +
            "demMisses=$demElevationMissCount gpsElevationUsed=$gpsElevationUsedCount " +
            "activityProfile=${state.activityProfile} " +
            "trackSmoothingMode=${state.trackSmoothingMode} " +
            "trackFilterVersion=$RECORDING_TRACK_FILTER_VERSION " +
            "storedSampleCaptureRateDefinition=configured_cadence_includes_stationary_suppression " +
            "$smartTrackTokens " +
            "$pointDensityTokens " +
            "qualityHeldFixCount=$qualityHeldFixCount " +
            "qualityRejectedFixCount=$qualityRejectedFixCount " +
            "qualityRelocationCount=$qualityRelocationCount " +
            "smoothedPointCount=$smoothedPointCount " +
            "smoothedAdjustmentMeters=${smoothedAdjustmentMeters.formatTelemetry(1)} " +
            "maxSmoothedAdjustmentMeters=${maxSmoothedAdjustmentMeters.formatTelemetry(2)} " +
            "confirmedReversalCorrectionCount=$confirmedReversalCorrectionCount " +
            "hybridElevationPointCount=$hybridElevationPointCount " +
            "hybridPressureDeltaMeters=${hybridPressureDeltaMeters.formatTelemetry(1)} " +
            "hybridAnchorCorrectionMeters=${hybridAnchorCorrectionMeters.formatTelemetry(1)} " +
            "$smartElevationTokens " +
            "draftPersistIntervalMs=$RECORDING_DRAFT_PERSIST_INTERVAL_MS " +
            "calorieModel=${calories.model} " +
            "caloriesGrossKcal=${calories.grossKcal.roundToInt()} " +
            "caloriesActiveKcal=${calories.activeKcal.roundToInt()} " +
            "caloriesRestingKcal=${calories.restingKcal.roundToInt()} " +
            "pandolfBaseGrossKcal=${calories.pandolfBaseGrossKcal.roundToInt()} " +
            "pandolfBaseActiveKcal=${calories.pandolfBaseActiveKcal.roundToInt()} " +
            "pandolfBaseRestingKcal=${calories.pandolfBaseRestingKcal.roundToInt()} " +
            "calorieCompareModel=lcda_2024_weighted_load_backpack_v1 " +
            "lcdaGrossKcal=${calories.lcdaGrossKcal.roundToInt()} " +
            "lcdaActiveKcal=${calories.lcdaActiveKcal.roundToInt()} " +
            "lcdaRestingKcal=${calories.lcdaRestingKcal.roundToInt()} " +
            "cyclingMechanicalKj=${calories.cyclingMechanicalKj.roundToInt()} " +
            "cyclingPowerSampleSegments=${calories.cyclingPowerSampleSegments} " +
            "cyclingPhysicsSegments=${calories.cyclingPhysicsSegments} " +
            "accuracySamples=$acceptedAccuracyCount " +
            "accuracyAvgMeters=${avgAccuracy?.toInt() ?: -1} " +
            "accuracyMinMeters=${acceptedAccuracyMinMeters?.toInt() ?: -1} " +
            "accuracyMaxMeters=${acceptedAccuracyMaxMeters?.toInt() ?: -1} " +
            "skippedInterval=$skippedIntervalCount skippedPaused=$skippedPausedCount " +
            "skippedUnusable=$skippedUnusableLocationCount"
    }

    private fun smartTrackTelemetryTokens(): String {
        val snapshot = smartTrackTelemetry.snapshot()
        val policy = snapshot.accuracyPolicy
        return "smartTrackMotionEvaluatedFixCount=${snapshot.motionEvaluatedFixCount} " +
            "smartTrackAcceptedReportedSpeedCount=${snapshot.acceptedReportedSpeedCount} " +
            "smartTrackAcceptedSensorCount=${snapshot.acceptedSensorCount} " +
            "smartTrackAcceptedConfirmedSlowCount=${snapshot.acceptedConfirmedSlowCount} " +
            "smartTrackAcceptedDelayedDeliveryRecoveryCount=${snapshot.acceptedDelayedDeliveryRecoveryCount} " +
            "smartTrackSuppressedStationaryCount=${snapshot.suppressedStationaryCount} " +
            "smartTrackSuppressedStepStillnessCount=${snapshot.suppressedStepStillnessCount} " +
            "smartTrackHeldSlowCount=${snapshot.heldSlowCount} " +
            "smartTrackSegmentStartBypassCount=${snapshot.segmentStartBypassCount} " +
            "smartTrackStepMotionEvidenceCount=${snapshot.stepMotionEvidenceCount} " +
            "smartTrackCadenceMotionEvidenceCount=${snapshot.cadenceMotionEvidenceCount} " +
            "smartTrackSpeedAboveThresholdCount=${snapshot.speedAboveThresholdCount} " +
            "smartTrackCredibleSpeedCount=${snapshot.credibleSpeedCount} " +
            "smartTrackNoMotionSensorDataCount=${snapshot.noMotionSensorDataCount} " +
            "smartTrackStationaryRadiusSampleCount=${snapshot.stationaryRadiusSampleCount} " +
            "smartTrackStationaryRadiusAvgMeters=${
                snapshot.stationaryRadiusAverageMeters?.formatTelemetry(2) ?: "na"
            } " +
            "smartTrackStationaryRadiusMaxMeters=${
                snapshot.stationaryRadiusMaxMeters?.formatTelemetry(2) ?: "na"
            } " +
            "smartTrackNonAcceptedDisplacementSampleCount=${snapshot.nonAcceptedDisplacementSampleCount} " +
            "smartTrackNonAcceptedDisplacementAvgMeters=${
                snapshot.nonAcceptedDisplacementAverageMeters?.formatTelemetry(2) ?: "na"
            } " +
            "smartTrackNonAcceptedDisplacementMaxMeters=${
                snapshot.nonAcceptedDisplacementMaxMeters?.formatTelemetry(2) ?: "na"
            } " +
            "smartTrackPoorAccuracyRejectedCount=${snapshot.poorAccuracyRejectedCount} " +
            "smartTrackNonMonotonicRejectedCount=${snapshot.nonMonotonicRejectedCount} " +
            "smartTrackImplausibleJumpHeldCount=${snapshot.implausibleJumpHeldCount} " +
            "smartTrackConfirmedSustainedMovementCount=${snapshot.confirmedSustainedMovementCount} " +
            "smartTrackAdaptiveAccuracyFixCount=${snapshot.adaptiveAccuracyFixCount} " +
            "smartTrackAccuracyBaselineSampleCount=${policy?.sampleCount ?: -1} " +
            "smartTrackAccuracyBaselineMedianMeters=${
                policy?.baselineMedianMeters?.formatTelemetry(1) ?: "na"
            } " +
            "smartTrackAccuracyProfileLimitMeters=${policy?.profileLimitMeters?.formatTelemetry(1) ?: "na"} " +
            "smartTrackAccuracyResolvedLimitMeters=${policy?.resolvedLimitMeters?.formatTelemetry(1) ?: "na"} " +
            "smartTrackAdaptiveAccuracyLimitActive=${policy?.adaptiveLimitActive ?: "na"}"
    }

    private fun recordingPointDensityTelemetryTokens(): String {
        val snapshot = recordingPointDensityTelemetry.snapshot()
        return "locationCallbackReceivedCount=${snapshot.callbackReceivedCount} " +
            "usableLocationCallbackCount=${snapshot.usableCallbackCount} " +
            "smartTrackDecisionCount=${snapshot.smartTrackDecisionCount} " +
            "storedPointCount=${snapshot.storedPointCount} " +
            "movingExpectedStoredSampleCount=${snapshot.movingExpectedStoredSampleCount} " +
            "movingStoredSampleCount=${snapshot.movingStoredSampleCount} " +
            "movingStoredSampleCaptureRatePercent=${snapshot.movingStoredSampleCaptureRatePercent ?: "na"} " +
            "movingGapCount=${snapshot.movingGapCount} " +
            "movingGapMaxMs=${snapshot.movingGapMaxMs} " +
            "movingGapEndpointDistanceMaxM=${snapshot.movingGapEndpointDistanceMaxM?.formatTelemetry(1) ?: "na"} " +
            "stationaryGapCount=${snapshot.stationaryGapCount} " +
            "stationaryGapMaxMs=${snapshot.stationaryGapMaxMs} " +
            "slowMovementGapCount=${snapshot.slowMovementGapCount} " +
            "slowMovementGapMaxMs=${snapshot.slowMovementGapMaxMs} " +
            "unknownCallbackGapCount=${snapshot.unknownCallbackGapCount} " +
            "unknownCallbackGapMaxMs=${snapshot.unknownCallbackGapMaxMs}"
    }

    private fun recordingScreenState(): String =
        when (runtimeDependencies.applicationContext?.getSystemService(PowerManager::class.java)?.isInteractive) {
            true -> "INTERACTIVE"
            false -> "SCREEN_OFF"
            null -> "UNKNOWN"
        }

    private fun sensorTelemetryTokens(nowMillis: Long): String =
        "liveHeartRateBpm=${latestSensorMetrics.heartRateBpm ?: -1} " +
            "liveStepCount=${latestSensorMetrics.stepCount ?: -1} " +
            "liveCadenceSpm=${latestSensorMetrics.cadenceSpm ?: -1} " +
            "liveExternalSpeedMps=${latestSensorMetrics.externalSpeedMps ?: -1f} " +
            "liveExternalRawDistanceUnits=${latestSensorMetrics.externalDistanceRawUnits ?: -1} " +
            "liveExternalDistanceMeters=${latestSensorMetrics.externalDistanceMeters?.toInt() ?: -1} " +
            "liveExternalSessionDistanceMeters=${externalSessionDistanceMeters?.toInt() ?: -1} " +
            "liveExternalIntegratedDistanceMeters=${externalIntegratedDistanceMeters?.toInt() ?: -1} " +
            "liveExternalPowerWatts=${latestSensorMetrics.externalPowerWatts ?: -1} " +
            "liveExternalBatteryPercent=${latestSensorMetrics.externalBatteryLevelPercent ?: -1} " +
            "livePressureHpa=${latestSensorMetrics.barometricPressureHpa?.toInt() ?: -1} " +
            "heartRateAgeMs=${sensorAgeMillis(nowMillis, latestSensorMetrics.heartRateUpdatedAtMillis)} " +
            "stepCountAgeMs=${sensorAgeMillis(nowMillis, latestSensorMetrics.stepCountUpdatedAtMillis)} " +
            "cadenceAgeMs=${sensorAgeMillis(nowMillis, latestSensorMetrics.cadenceUpdatedAtMillis)} " +
            "externalSpeedAgeMs=${sensorAgeMillis(nowMillis, latestSensorMetrics.externalSpeedUpdatedAtMillis)} " +
            "externalDistanceAgeMs=${sensorAgeMillis(
                nowMillis,
                latestSensorMetrics.externalDistanceUpdatedAtMillis,
            )} " +
            "externalPowerAgeMs=${sensorAgeMillis(nowMillis, latestSensorMetrics.externalPowerUpdatedAtMillis)} " +
            "externalBatteryAgeMs=${sensorAgeMillis(nowMillis, latestSensorMetrics.externalBatteryUpdatedAtMillis)} " +
            "pressureAgeMs=${sensorAgeMillis(nowMillis, latestSensorMetrics.barometricPressureUpdatedAtMillis)} " +
            "heartRateSensorEvents=$heartRateSensorEventCount " +
            "stepSensorEvents=$stepSensorEventCount " +
            "cadenceSensorEvents=$cadenceSensorEventCount " +
            "pressureSensorEvents=$pressureSensorEventCount"

    private fun smartElevationTelemetryTokens(): String {
        val diagnostics = hybridElevationFilter.diagnostics()
        return "smartElevationVersion=$RECORDING_ELEVATION_FILTER_VERSION " +
            "pressureObservations=${diagnostics.pressure.observationCount} " +
            "pressureOutliers=${diagnostics.pressure.outlierCount} " +
            "pressureInvalid=${diagnostics.pressure.invalidCount} " +
            "pressureRestarts=${diagnostics.pressure.restartCount} " +
            "pressureDeltas=${diagnostics.pressureDeltaCount} " +
            "pressurePlausibilityLimited=${diagnostics.plausibilityLimitedCount} " +
            "pressureWarmupSuppressed=${diagnostics.pressureWarmupSuppressedCount} " +
            "pressureWarmupDownWeighted=${diagnostics.pressureWarmupDownWeightedCount} " +
            "pressureStalePoints=${diagnostics.stalePressurePointCount} " +
            "pressureGapRebases=${diagnostics.gapRebaseCount} " +
            "pressureRawDeltaM=${diagnostics.lastPressureDeltaMeters.formatTelemetry(2)} " +
            "pressureAcceptedDeltaM=${diagnostics.lastAcceptedPressureDeltaMeters.formatTelemetry(2)} " +
            "anchorResidualM=${diagnostics.lastAnchorResidualMeters?.formatTelemetry(1) ?: "na"} " +
            "demAnchorPoints=${diagnostics.demAnchorCount} gpsAnchorPoints=${diagnostics.gpsAnchorCount}"
    }

    private fun updateExternalSpeedIntegration(metrics: RecordingSensorMetrics): Double? {
        val speedMps =
            metrics.externalSpeedMps?.takeIf { it.isFinite() && it >= 0f } ?: return externalIntegratedDistanceMeters
        val sampleTimeMillis =
            metrics.externalSpeedUpdatedAtMillis.takeIf { it > 0L } ?: return externalIntegratedDistanceMeters
        val previousTimeMillis = externalSpeedIntegrationLastTimeMillis
        val previousSpeedMps = externalSpeedIntegrationLastMps
        if (previousTimeMillis != null && sampleTimeMillis > previousTimeMillis) {
            val deltaMillis = sampleTimeMillis - previousTimeMillis
            if (deltaMillis <= EXTERNAL_SPEED_INTEGRATION_MAX_GAP_MS) {
                val averageSpeedMps = ((previousSpeedMps ?: speedMps) + speedMps) / 2.0
                externalIntegratedDistanceMeters =
                    (externalIntegratedDistanceMeters ?: 0.0) + averageSpeedMps * (deltaMillis / 1000.0)
            }
        }
        externalSpeedIntegrationLastTimeMillis = sampleTimeMillis
        externalSpeedIntegrationLastMps = speedMps
        return externalIntegratedDistanceMeters
    }

    private fun recordingSampleAcceptThresholdMillis(): Long =
        (effectiveSampleIntervalSeconds() * 1_000L - RECORDING_SAMPLE_ACCEPT_TOLERANCE_MS)
            .coerceAtLeast(RECORDING_MIN_SAMPLE_ACCEPT_THRESHOLD_MS)

    private fun lastLiveFixAgeMillis(): Long = lastLiveFixTimeMillis?.let { (System.currentTimeMillis() - it).coerceAtLeast(0L) } ?: -1L

    private fun isGpsSamplingEnabled(): Boolean = sampleIntervalSeconds != SettingsRepository.RECORDING_SAMPLE_INTERVAL_DISABLED_SECONDS

    private fun isKnownWatchGpsAccuracyFloorActive(rawAccuracyMeters: Float?): Boolean {
        val snapshot = latestGpsSignalSnapshot
        return isRecordingKnownWatchGpsAccuracyFloor(snapshot, rawAccuracyMeters)
    }

    private fun recordingActivityProfile(): String = _uiState.value.activityProfile

    private fun effectiveSampleIntervalSeconds(): Int {
        val configured = sampleIntervalSeconds
        return configured.takeIf { it > 0 } ?: SettingsRepository.DEFAULT_RECORDING_SAMPLE_INTERVAL_SECONDS
    }
}

/**
 * The fixed 125 m value comes from the watch's own GNSS chip, either through watch GPS or
 * through fused location while the phone is gone (the location service only accepts it from
 * fused location when the phone is not confirmed connected).
 */
internal fun isRecordingKnownWatchGpsAccuracyFloor(
    snapshot: GpsSignalSnapshot,
    rawAccuracyMeters: Float?,
): Boolean {
    if (!isKnownWatchGpsAccuracyFloor(rawAccuracyMeters)) return false
    return when (snapshot.activeSourceModeValue) {
        LocationSourceMode.WATCH_GPS.telemetryValue -> snapshot.watchGpsOnlyActive && !snapshot.watchGpsDegraded
        LocationSourceMode.AUTO_FUSED.telemetryValue -> true
        else -> false
    }
}

internal fun recordingTrajectoryContinuityIntervalSeconds(
    effectiveIntervalMs: Long,
    fallbackSeconds: Int = SettingsRepository.DEFAULT_RECORDING_SAMPLE_INTERVAL_SECONDS,
): Int =
    com.glancemap.trailcore.recording
        .recordingTrajectoryContinuityIntervalSeconds(effectiveIntervalMs, fallbackSeconds)

private fun RecordingDashboardSnapshot.toRecordedTraceSummary(
    activityProfile: String,
    trackSmoothingMode: String,
    distanceSource: String,
    smartElevationDiagnostics: RecordingSmartElevationDiagnostics,
): RecordedTraceSummary =
    RecordedTraceSummary(
        activityProfile = activityProfile,
        durationSeconds = durationSeconds,
        totalDurationSeconds = totalDurationSeconds,
        distanceMeters = distanceMeters,
        elevationGainMeters = elevationGainMeters,
        elevationLossMeters = elevationLossMeters,
        currentElevationMeters = currentElevationMeters,
        currentSpeedMps = currentSpeedMps,
        averageSpeedMps = averageSpeedMps,
        fastestSpeedMps = fastestSpeedMps,
        fastestSpeedMethod = FASTEST_SPEED_METHOD_CONTINUOUS_SEGMENT_GEOMETRY_V2,
        gpsAccuracyMeters = gpsAccuracyMeters,
        pointCount = pointCount,
        gpsActiveDurationSeconds = gpsActiveDurationSeconds,
        recordingGapCount = recordingGapCount,
        recordingMaxGapSeconds = recordingMaxGapSeconds,
        caloriesGrossKcal = calorieEstimate.grossKcal,
        caloriesActiveKcal = calorieEstimate.activeKcal,
        caloriesRestingKcal = calorieEstimate.restingKcal,
        calorieModel = calorieEstimate.model,
        cyclingMechanicalKj = calorieEstimate.cyclingMechanicalKj,
        cyclingPowerSampleSegments = calorieEstimate.cyclingPowerSampleSegments,
        cyclingPhysicsSegments = calorieEstimate.cyclingPhysicsSegments,
        heartRateBpm = averageHeartRateBpm ?: heartRateBpm,
        averageHeartRateBpm = averageHeartRateBpm,
        heartRateCoveredSeconds = heartRateCoveredSeconds,
        maxHeartRateBpm = maxHeartRateBpm,
        stepCount = stepCount,
        cadenceSpm = cadenceSpm,
        averageCadenceSpm = averageCadenceSpm,
        cadenceAverageMethod =
            if (
                activityProfile != SettingsRepository.ACTIVITY_PROFILE_BIKE &&
                cadenceSource == SettingsRepository.RECORDING_SENSOR_SOURCE_WATCH_GPS
            ) {
                "active_time_steps_v1"
            } else {
                null
            },
        maxCadenceSpm = maxCadenceSpm,
        powerWatts = powerWatts,
        averagePowerWatts = averagePowerWatts,
        maxPowerWatts = maxPowerWatts,
        barometricPressureHpa = barometricPressureHpa,
        recordingTrackSmoothingMode = trackSmoothingMode,
        recordingDistanceSource = distanceSource,
        recordingTrackFilterVersion = RECORDING_TRACK_FILTER_VERSION,
        recordingElevationFilterVersion = RECORDING_ELEVATION_FILTER_VERSION,
        smartElevationPressurePointCount = smartElevationDiagnostics.pressureDeltaCount,
        smartElevationDemAnchorPointCount = smartElevationDiagnostics.demAnchorCount,
        smartElevationGpsFallbackPointCount = smartElevationDiagnostics.gpsAnchorCount,
    )

private fun sensorAgeMillis(
    nowMillis: Long,
    updatedAtMillis: Long,
): Long = updatedAtMillis.takeIf { it > 0L }?.let { (nowMillis - it).coerceAtLeast(0L) } ?: -1L

private const val RECORDING_GAP_TELEMETRY_MIN_THRESHOLD_MS = 15_000L
private const val RECORDING_GAP_LIVE_CALLBACK_MULTIPLIER = 5L / 2L
private const val RECORDING_LIVE_CALLBACK_MIN_INTERVAL_MS = 500L
private const val RECORDING_LIVE_CALLBACK_MAX_INTERVAL_MS = 60_000L
private const val RECORDING_LIVE_CALLBACK_CADENCE_WINDOW = 5
private const val RECORDING_GPS_ACTIVE_GAP_FLOOR_MS = 1_000L
private const val RECORDING_GPS_ACTIVE_GAP_CAP_MS = 15_000L
private const val RECORDING_SAMPLE_ACCEPT_TOLERANCE_MS = 500L
private const val RECORDING_MIN_SAMPLE_ACCEPT_THRESHOLD_MS = 850L
private const val RECORDING_QUALITY_TELEMETRY_INTERVAL = 5
private const val RECORDING_SMOOTHING_TELEMETRY_INTERVAL = 25
private const val RECORDING_DRAFT_PERSIST_INTERVAL_MS = 60_000L
private const val EXTERNAL_SPEED_INTEGRATION_MAX_GAP_MS = 5_000L
private const val MAX_RECORDING_TITLE_LENGTH = 64
private const val AUTO_PAUSE_MIN_POINTS = Rec.AUTO_PAUSE_MIN_POINTS
private const val AUTO_PAUSE_START_GRACE_MS = Rec.AUTO_PAUSE_START_GRACE_MS
private const val AUTO_PAUSE_BIKE_STOP_DURATION_MS = Rec.AUTO_PAUSE_BIKE_STOP_DURATION_MS
private const val AUTO_PAUSE_HIKE_STOP_DURATION_MS = Rec.AUTO_PAUSE_HIKE_STOP_DURATION_MS
private const val AUTO_PAUSE_BIKE_RESUME_DURATION_MS = Rec.AUTO_PAUSE_BIKE_RESUME_DURATION_MS
private const val AUTO_PAUSE_HIKE_RESUME_DURATION_MS = Rec.AUTO_PAUSE_HIKE_RESUME_DURATION_MS
private const val AUTO_PAUSE_BIKE_STOP_SPEED_MPS = Rec.AUTO_PAUSE_BIKE_STOP_SPEED_MPS
private const val AUTO_PAUSE_HIKE_STOP_SPEED_MPS = Rec.AUTO_PAUSE_HIKE_STOP_SPEED_MPS
private const val AUTO_PAUSE_BIKE_RESUME_SPEED_MPS = Rec.AUTO_PAUSE_BIKE_RESUME_SPEED_MPS
private const val AUTO_PAUSE_HIKE_RESUME_SPEED_MPS = Rec.AUTO_PAUSE_HIKE_RESUME_SPEED_MPS
private const val AUTO_PAUSE_BIKE_MAX_ACCURACY_M = Rec.AUTO_PAUSE_BIKE_MAX_ACCURACY_M
private const val AUTO_PAUSE_HIKE_MAX_ACCURACY_M = Rec.AUTO_PAUSE_HIKE_MAX_ACCURACY_M
private const val AUTO_PAUSE_BIKE_STATIONARY_RADIUS_M = Rec.AUTO_PAUSE_BIKE_STATIONARY_RADIUS_M
private const val AUTO_PAUSE_HIKE_STATIONARY_RADIUS_M = Rec.AUTO_PAUSE_HIKE_STATIONARY_RADIUS_M
private const val AUTO_PAUSE_BIKE_RESUME_DISTANCE_M = Rec.AUTO_PAUSE_BIKE_RESUME_DISTANCE_M
private const val AUTO_PAUSE_HIKE_RESUME_DISTANCE_M = Rec.AUTO_PAUSE_HIKE_RESUME_DISTANCE_M
private const val AUTO_PAUSE_ACCURACY_RADIUS_FACTOR = Rec.AUTO_PAUSE_ACCURACY_RADIUS_FACTOR
private const val AUTO_PAUSE_ACCURACY_RESUME_FACTOR = Rec.AUTO_PAUSE_ACCURACY_RESUME_FACTOR

private data class RecordingSaveInfo(
    val fileName: String,
    val byteSize: Int,
)

private fun isUsableLocation(location: Location): Boolean =
    location.latitude.isFinite() &&
        location.longitude.isFinite() &&
        location.latitude in -90.0..90.0 &&
        location.longitude in -180.0..180.0

private fun livePointFromLocation(location: Location): RecordedTracePoint =
    RecordedTracePoint(
        latLong = LatLong(location.latitude, location.longitude),
        elevationMeters = location.altitude.takeIf { location.hasAltitude() && it.isFinite() },
        timeMillis = location.time.takeIf { it > 0L } ?: System.currentTimeMillis(),
        accuracyMeters = location.accuracy.takeIf { location.hasAccuracy() },
        speedMps = location.speed.takeIf { location.hasSpeed() },
        elevationSource = SettingsRepository.RECORDING_ELEVATION_SOURCE_GPS,
    )

internal fun haversineMeters(
    a: LatLong,
    b: LatLong,
): Double {
    val dLat = Math.toRadians(b.latitude - a.latitude)
    val dLon = Math.toRadians(b.longitude - a.longitude)
    val lat1 = Math.toRadians(a.latitude)
    val lat2 = Math.toRadians(b.latitude)
    val h =
        sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1) * cos(lat2) * sin(dLon / 2) * sin(dLon / 2)
    return 2.0 * EARTH_RADIUS_METERS * atan2(sqrt(h), sqrt(1.0 - h))
}

private fun sanitizeTelemetryValue(value: String): String =
    value
        .replace(Regex("\\s+"), "_")
        .take(80)

private fun recordingProfileLabel(
    activityProfile: String,
    resources: Resources,
): String =
    if (activityProfile == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
        resources.getString(R.string.common_bike)
    } else {
        resources.getString(R.string.common_hike)
    }

private fun String?.toRecordingActivityProfile(fallback: String): String =
    when (this) {
        SettingsRepository.ACTIVITY_PROFILE_BIKE -> SettingsRepository.ACTIVITY_PROFILE_BIKE
        SettingsRepository.ACTIVITY_PROFILE_HIKE,
        SettingsRepository.ACTIVITY_PROFILE_WALK_HIKE,
        -> SettingsRepository.ACTIVITY_PROFILE_HIKE
        else -> fallback
    }

private fun Double.formatTelemetry(decimalPlaces: Int): String = String.format(Locale.US, "%.${decimalPlaces}f", this)

private fun Float.formatTelemetry(decimalPlaces: Int): String = toDouble().formatTelemetry(decimalPlaces)

private const val RECORDING_TELEMETRY_POINT_INTERVAL = 10
private const val RECORDING_LIVE_TELEMETRY_SKIP_INTERVAL = 20
private const val RECORDING_START_FRESH_FIX_TIMEOUT_MS = 8_000L
private const val RECORDING_JITTER_TELEMETRY_INTERVAL = 10
