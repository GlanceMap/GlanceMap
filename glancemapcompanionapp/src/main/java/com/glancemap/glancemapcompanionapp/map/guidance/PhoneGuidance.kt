package com.glancemap.glancemapcompanionapp.map.guidance

import android.content.Context
import com.glancemap.glancemapcompanionapp.map.gpx.DEFAULT_PHONE_BIKE_GPX_FLAT_SPEED_METERS_PER_SECOND
import com.glancemap.glancemapcompanionapp.map.gpx.DEFAULT_PHONE_GPX_FLAT_SPEED_METERS_PER_SECOND
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxElevationFilter
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.trailcore.guidance.TrailGuidanceEtaConfig
import com.glancemap.trailcore.guidance.TrailGuidanceMode
import com.glancemap.trailcore.guidance.TrailGuidanceSession
import com.glancemap.trailcore.guidance.TrailGuidanceState
import com.glancemap.trailcore.guidance.buildTrailGuidanceSession
import com.glancemap.trailcore.guidance.reverseTrailPoints
import com.glancemap.trailcore.guidance.shouldAlertForTurn
import com.glancemap.trailcore.guidance.turnAlertDistanceMeters
import com.glancemap.trailcore.profile.TrailPacingConfig
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.profile.buildTrailRouteProfile
import com.glancemap.trailcore.recording.RecordingElevationProfileConfig
import com.glancemap.trailcore.recording.RecordingElevationProfilePoint
import com.glancemap.trailcore.recording.RecordingSettings
import com.glancemap.trailcore.recording.buildRecordingElevationProfileCumulative
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.UUID

internal enum class PhoneGuidanceMessage {
    IDLE,
    LOADING,
    ACTIVE,
    PAUSED,
    FINISHED,
    GPS_UNAVAILABLE,
    PERMISSION_REQUIRED,
    FAILED,
}

internal enum class PhoneGuidanceDecision { START_HERE, REVERSE_ROUTE }

/** Guards asynchronous GPX preparation against repeated taps and late completions. */
internal class PhoneGuidanceStartGate {
    private var generation = 0L
    private var pendingGeneration: Long? = null

    @Synchronized
    fun begin(alreadyActive: Boolean): Long? {
        if (alreadyActive || pendingGeneration != null) return null
        generation += 1L
        pendingGeneration = generation
        return generation
    }

    @Synchronized
    fun isCurrent(token: Long): Boolean = pendingGeneration == token && generation == token

    @Synchronized
    fun complete(token: Long): Boolean {
        if (!isCurrent(token)) return false
        pendingGeneration = null
        return true
    }

    @Synchronized
    fun completeCurrent(): Boolean {
        val token = pendingGeneration ?: return false
        return complete(token)
    }

    @Synchronized
    fun invalidate() {
        generation += 1L
        pendingGeneration = null
    }
}

internal data class PhoneGuidanceUiState(
    val session: TrailGuidanceSession? = null,
    val guidance: TrailGuidanceState? = null,
    val activityProfile: PhoneActivityProfile = PhoneActivityProfile.HIKE,
    val paused: Boolean = false,
    val pendingDecision: PhoneGuidanceDecision? = null,
    val message: PhoneGuidanceMessage = PhoneGuidanceMessage.IDLE,
)

/** Keeps route progress while removing location-dependent guidance until a fresh fix arrives. */
internal fun PhoneGuidanceUiState.withLocationUnavailable(message: PhoneGuidanceMessage): PhoneGuidanceUiState {
    if (session == null || paused || guidance?.mode == TrailGuidanceMode.FINISHED) return this
    val waitingGuidance =
        guidance?.copy(
            active = true,
            mode = TrailGuidanceMode.WAITING_FOR_LOCATION,
            nextInstruction = null,
            distanceToInstructionMeters = null,
            followingInstruction = null,
            distanceToFollowingInstructionMeters = null,
            distanceToStartMeters = null,
            bearingToStartDegrees = null,
            distanceToRouteMeters = null,
            bearingToRouteDegrees = null,
            offRoute = false,
            currentAltitudeMeters = null,
        )
    return copy(guidance = waitingGuidance, pendingDecision = null, message = message)
}

/** Published by the service so navigation and activity recreation cannot own the guidance lifetime. */
internal object PhoneGuidanceSessionStore {
    private val mutableState = MutableStateFlow(PhoneGuidanceUiState())
    val state: StateFlow<PhoneGuidanceUiState> = mutableState.asStateFlow()

    fun publish(value: PhoneGuidanceUiState) {
        mutableState.value = value
    }
}

internal data class PhoneGuidanceRouteDraft(
    val trackId: String,
    val trackTitle: String,
    val points: List<TrailPoint>,
    val routeOffsetMeters: Double,
    val activityProfile: String,
    val etaConfig: TrailGuidanceEtaConfig,
    val sessionActive: Boolean = false,
)

internal data class PhoneGuidanceProgressDraft(
    val reversed: Boolean = false,
    val startReached: Boolean = false,
    val paused: Boolean = false,
    val distanceFromStartMeters: Double? = null,
    val stableMidRouteSampleCount: Int = 0,
    val offRoute: Boolean = false,
    val outsideSampleCount: Int = 0,
    val recoverySampleCount: Int = 0,
    val lastAlertInstructionKey: String? = null,
    val dismissedDecisionKey: String? = null,
)

internal fun shouldCheckpointGuidanceProgress(
    saved: PhoneGuidanceProgressDraft?,
    current: PhoneGuidanceProgressDraft,
    elapsedSinceSaveMillis: Long,
): Boolean =
    saved == null ||
        elapsedSinceSaveMillis >= 30_000L ||
        saved.reversed != current.reversed ||
        saved.startReached != current.startReached ||
        saved.paused != current.paused ||
        saved.offRoute != current.offRoute ||
        saved.lastAlertInstructionKey != current.lastAlertInstructionKey ||
        saved.dismissedDecisionKey != current.dismissedDecisionKey

internal fun buildPhoneGuidanceSession(
    route: PhoneGuidanceRouteDraft,
    progress: PhoneGuidanceProgressDraft = PhoneGuidanceProgressDraft(),
    elevationFilter: RecordingElevationProfileConfig = PhoneGpxElevationFilter.config,
): TrailGuidanceSession {
    val points = if (progress.reversed) reverseTrailPoints(route.points) else route.points
    val profile = buildTrailRouteProfile(points, TrailPacingConfig())
    val elevation =
        if (points.count { it.elevationMeters?.isFinite() == true } >= 2) {
            val cumulativeDistances = profile.cumulativeDistanceMeters.toDoubleArray()
            val segmentLengths =
                DoubleArray(points.lastIndex) { index ->
                    (cumulativeDistances[index + 1] - cumulativeDistances[index]).coerceAtLeast(0.0)
                }
            buildRecordingElevationProfileCumulative(
                points =
                    points.map {
                        RecordingElevationProfilePoint(
                            it.elevationMeters,
                            it.startsNewSegment,
                            it.hasTimestamp,
                        )
                    },
                segmentLengths = segmentLengths,
                cumulativeDistances = cumulativeDistances,
                elevationFilterConfig = elevationFilter,
            )
        } else {
            null
        }
    return buildTrailGuidanceSession(
        trackId = route.trackId,
        trackTitle = route.trackTitle,
        trackPoints = points,
        startReached = progress.startReached,
        reversed = progress.reversed,
        cumulativeDistancesMeters = profile.cumulativeDistanceMeters,
        routeOffsetMeters = route.routeOffsetMeters,
    ).copy(
        cumulativeAscentMeters = elevation?.first?.toList() ?: emptyList(),
        cumulativeDescentMeters = elevation?.second?.toList() ?: emptyList(),
    )
}

internal data class PhoneGuidanceFeedbackSettings(
    val voiceEnabled: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val turnAlertsMode: String = "ALL",
    val routeStartBehavior: String = "GO_TO_START",
    val reverseSuggestionMode: String = "ASK",
    val offRouteAlertsEnabled: Boolean = true,
    val offRouteThresholdMeters: Int = 40,
    val offRouteRepeatSeconds: Int = 60,
    val compactPopupEnabled: Boolean = true,
    val mapProgressEnabled: Boolean = false,
    val elevationProgressEnabled: Boolean = false,
    val screenOffSaverEnabled: Boolean = false,
    /** Zero keeps the activity's own foreground interval. */
    val screenOnGpsSeconds: Int = PHONE_GUIDANCE_GPS_AUTOMATIC,
    val screenOffGpsSeconds: Int = RecordingSettings.GPS_INTERVAL_ADAPTIVE_SCREEN_OFF_SECONDS,
)

/** Bumped when guidance settings change, so the map controls read them again. */
internal object PhoneGuidanceFeedbackChanges {
    val revision = MutableStateFlow(0)

    fun invalidate() {
        revision.value += 1
    }
}

@Suppress(
    "ComplexCondition",
    "LongParameterList",
    "ReturnCount",
) // Keeps the existing branch order, early exits, explicit inputs unchanged.
internal fun phoneGuidanceVoiceInstructionKey(
    guidance: TrailGuidanceState,
    paused: Boolean,
    voiceEnabled: Boolean,
    speedMps: Float?,
    activityProfile: String,
    turnAlertsMode: String,
): String? {
    if (!guidance.active ||
        !voiceEnabled ||
        paused ||
        guidance.mode != TrailGuidanceMode.FOLLOW_ROUTE ||
        guidance.offRoute
    ) {
        return null
    }
    val instruction = guidance.nextInstruction ?: return null
    if (!shouldAlertForTurn(turnAlertsMode, instruction.command)) return null
    val instructionDistance = guidance.distanceToInstructionMeters?.takeIf { it.isFinite() } ?: return null
    val routeProgress = guidance.distanceFromStartMeters?.takeIf { it.isFinite() } ?: return null
    if (routeProgress > instruction.distanceFromStartMeters ||
        instructionDistance > turnAlertDistanceMeters(speedMps, activityProfile)
    ) {
        return null
    }
    val sessionKey = guidance.alertSessionKey ?: return null
    return "$sessionKey:${instruction.trackPointIndex}:${instruction.command}"
}

internal class PhoneGuidanceFeedbackPreferences(
    context: Context,
) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun load() =
        PhoneGuidanceFeedbackSettings(
            voiceEnabled = preferences.getBoolean(KEY_VOICE_ENABLED, false),
            hapticsEnabled = preferences.getBoolean(KEY_HAPTICS_ENABLED, true),
            turnAlertsMode =
                preferences
                    .getString(KEY_TURN_ALERTS_MODE, "ALL")
                    ?.takeIf { it in PHONE_TURN_ALERT_MODES } ?: "ALL",
            routeStartBehavior =
                preferences
                    .getString(KEY_ROUTE_START, "GO_TO_START")
                    ?.takeIf { it in PHONE_ROUTE_START_MODES } ?: "GO_TO_START",
            reverseSuggestionMode =
                preferences
                    .getString(KEY_REVERSE_SUGGESTION, "ASK")
                    ?.takeIf { it in PHONE_REVERSE_SUGGESTION_MODES } ?: "ASK",
            offRouteAlertsEnabled = preferences.getBoolean(KEY_OFF_ROUTE_ALERTS, true),
            offRouteThresholdMeters =
                preferences.getInt(KEY_OFF_ROUTE_THRESHOLD, 40).takeIf { it in PHONE_OFF_ROUTE_DISTANCES } ?: 40,
            offRouteRepeatSeconds =
                preferences.getInt(KEY_OFF_ROUTE_REPEAT, 60).takeIf { it in PHONE_OFF_ROUTE_REPEATS } ?: 60,
            compactPopupEnabled = preferences.getBoolean(KEY_COMPACT_POPUP, true),
            mapProgressEnabled = preferences.getBoolean(KEY_MAP_PROGRESS, false),
            elevationProgressEnabled = preferences.getBoolean(KEY_ELEVATION_PROGRESS, false),
            screenOffSaverEnabled = preferences.getBoolean(KEY_SCREEN_OFF_SAVER, false),
            screenOnGpsSeconds =
                preferences
                    .getInt(KEY_SCREEN_ON_GPS, PHONE_GUIDANCE_GPS_AUTOMATIC)
                    .takeIf { it in phoneGuidanceScreenOnGpsOptions } ?: PHONE_GUIDANCE_GPS_AUTOMATIC,
            screenOffGpsSeconds =
                preferences
                    .getInt(KEY_SCREEN_OFF_GPS, RecordingSettings.GPS_INTERVAL_ADAPTIVE_SCREEN_OFF_SECONDS)
                    .takeIf { it in phoneGuidanceScreenOffGpsOptions }
                    ?: RecordingSettings.GPS_INTERVAL_ADAPTIVE_SCREEN_OFF_SECONDS,
        )

    fun save(settings: PhoneGuidanceFeedbackSettings) {
        val routeStart = settings.routeStartBehavior.takeIf { it in PHONE_ROUTE_START_MODES } ?: "GO_TO_START"
        val reverse = settings.reverseSuggestionMode.takeIf { it in PHONE_REVERSE_SUGGESTION_MODES } ?: "ASK"
        val threshold = settings.offRouteThresholdMeters.takeIf { it in PHONE_OFF_ROUTE_DISTANCES } ?: 40
        preferences
            .edit()
            .putBoolean(KEY_VOICE_ENABLED, settings.voiceEnabled)
            .putBoolean(KEY_HAPTICS_ENABLED, settings.hapticsEnabled)
            .putString(KEY_TURN_ALERTS_MODE, settings.turnAlertsMode.takeIf { it in PHONE_TURN_ALERT_MODES } ?: "ALL")
            .putString(KEY_ROUTE_START, routeStart)
            .putString(KEY_REVERSE_SUGGESTION, reverse)
            .putBoolean(KEY_OFF_ROUTE_ALERTS, settings.offRouteAlertsEnabled)
            .putInt(KEY_OFF_ROUTE_THRESHOLD, threshold)
            .putInt(KEY_OFF_ROUTE_REPEAT, settings.offRouteRepeatSeconds.takeIf { it in PHONE_OFF_ROUTE_REPEATS } ?: 60)
            .putBoolean(KEY_COMPACT_POPUP, settings.compactPopupEnabled)
            .putBoolean(KEY_MAP_PROGRESS, settings.mapProgressEnabled)
            .putBoolean(KEY_ELEVATION_PROGRESS, settings.elevationProgressEnabled)
            .putBoolean(KEY_SCREEN_OFF_SAVER, settings.screenOffSaverEnabled)
            .putInt(KEY_SCREEN_ON_GPS, settings.screenOnGpsSeconds)
            .putInt(KEY_SCREEN_OFF_GPS, settings.screenOffGpsSeconds)
            .apply()
        PhoneGuidanceFeedbackChanges.invalidate()
    }

    private companion object {
        const val PREFERENCES_NAME = "phone_guidance_feedback"
        const val KEY_VOICE_ENABLED = "voice_enabled"
        const val KEY_HAPTICS_ENABLED = "haptics_enabled"
        const val KEY_TURN_ALERTS_MODE = "turn_alerts_mode"
        const val KEY_ROUTE_START = "route_start"
        const val KEY_REVERSE_SUGGESTION = "reverse_suggestion"
        const val KEY_OFF_ROUTE_ALERTS = "off_route_alerts"
        const val KEY_OFF_ROUTE_THRESHOLD = "off_route_threshold"
        const val KEY_OFF_ROUTE_REPEAT = "off_route_repeat"
        const val KEY_COMPACT_POPUP = "compact_popup"
        const val KEY_MAP_PROGRESS = "map_progress"
        const val KEY_ELEVATION_PROGRESS = "elevation_progress"
        const val KEY_SCREEN_OFF_SAVER = "screen_off_saver"
        const val KEY_SCREEN_ON_GPS = "screen_on_gps_seconds"
        const val KEY_SCREEN_OFF_GPS = "screen_off_gps_seconds"
    }
}

private val PHONE_TURN_ALERT_MODES = setOf("ALL", "IMPORTANT", "OFF")
private val PHONE_ROUTE_START_MODES = setOf("GO_TO_START", "NEAREST_POINT", "ASK")
private val PHONE_REVERSE_SUGGESTION_MODES = setOf("ASK", "NEVER")
internal val PHONE_OFF_ROUTE_DISTANCES = listOf(20, 40, 60, 80, 100)
internal val PHONE_OFF_ROUTE_REPEATS = listOf(30, 60, 120)

internal enum class PhoneGuidanceFeedbackEvent { OFF_ROUTE, BACK_ON_ROUTE, ARRIVAL }

@Suppress("ReturnCount") // Keeps the existing early exits unchanged.
internal fun phoneGuidanceFeedbackEvent(
    previous: TrailGuidanceState?,
    current: TrailGuidanceState,
    offRouteAlertsEnabled: Boolean = true,
): PhoneGuidanceFeedbackEvent? {
    if (!current.active) return null
    if (current.mode == TrailGuidanceMode.FINISHED) {
        return if (previous?.mode == TrailGuidanceMode.FINISHED) null else PhoneGuidanceFeedbackEvent.ARRIVAL
    }
    if (!offRouteAlertsEnabled) return null
    if (current.mode != TrailGuidanceMode.FOLLOW_ROUTE) return null
    return when {
        current.offRoute && (previous?.mode != TrailGuidanceMode.FOLLOW_ROUTE || previous.offRoute != true) ->
            PhoneGuidanceFeedbackEvent.OFF_ROUTE
        !current.offRoute && previous?.mode == TrailGuidanceMode.FOLLOW_ROUTE && previous.offRoute ->
            PhoneGuidanceFeedbackEvent.BACK_ON_ROUTE
        else -> null
    }
}

internal fun persistGuidanceProgressSafely(
    write: () -> Unit,
    onFailure: () -> Unit = {},
): Boolean =
    try {
        write()
        true
    } catch (_: Exception) {
        runCatching(onFailure)
        false
    }

internal fun phoneGuidanceEtaConfig(
    gpx: PhoneMapGpxSettings,
    general: PhoneGeneralSettings,
    activityProfile: PhoneActivityProfile = general.activityProfile,
): TrailGuidanceEtaConfig {
    val flatSpeed =
        if (activityProfile == PhoneActivityProfile.BIKE &&
            gpx.flatSpeedMetersPerSecond == DEFAULT_PHONE_GPX_FLAT_SPEED_METERS_PER_SECOND
        ) {
            DEFAULT_PHONE_BIKE_GPX_FLAT_SPEED_METERS_PER_SECOND
        } else {
            gpx.flatSpeedMetersPerSecond
        }
    return TrailGuidanceEtaConfig(
        flatSpeedMps = flatSpeed.toDouble(),
        advancedVerticalRateEnabled = gpx.advancedEtaEnabled,
        staminaAdjustmentEnabled = gpx.staminaAdjustmentEnabled,
        activityProfile = activityProfile.storageValue,
        userWeightKg = general.userWeightKg.toDouble(),
        backpackWeightKg = general.backpackWeightKg.toDouble(),
        bikeWeightKg = general.bikeWeightKg.toDouble(),
        uphillVerticalMetersPerHour = gpx.uphillVerticalMetersPerHour.toDouble(),
        downhillVerticalMetersPerHour = gpx.downhillVerticalMetersPerHour.toDouble(),
    )
}

internal class PhoneGuidanceDraftStore(
    context: Context,
) {
    private val directory = File(context.applicationContext.filesDir, "guidance/phone-tbt")
    private val routeFile = File(directory, "route.json")
    private val progressFile = File(directory, "progress.json")
    private val gson = Gson()
    private val routeType = object : TypeToken<PhoneGuidanceRouteDraft>() {}.type
    private val progressType = object : TypeToken<PhoneGuidanceProgressDraft>() {}.type

    fun saveRoute(route: PhoneGuidanceRouteDraft) = write(routeFile, route)

    fun loadRoute(): PhoneGuidanceRouteDraft? = read(routeFile, routeType)

    fun saveProgress(progress: PhoneGuidanceProgressDraft) = write(progressFile, progress)

    fun loadProgress(): PhoneGuidanceProgressDraft =
        read<PhoneGuidanceProgressDraft>(
            progressFile,
            progressType,
        ) ?: PhoneGuidanceProgressDraft()

    fun clear() {
        routeFile.delete()
        progressFile.delete()
    }

    private fun <T> read(
        file: File,
        type: java.lang.reflect.Type,
    ): T? = runCatching { file.takeIf(File::isFile)?.reader()?.use { gson.fromJson<T>(it, type) } }.getOrNull()

    private fun <T> write(
        file: File,
        value: T,
    ) {
        directory.mkdirs()
        val temporary = File(directory, "${file.name}.${UUID.randomUUID()}.tmp")
        try {
            temporary.outputStream().use { output ->
                val writer = output.writer(Charsets.UTF_8)
                gson.toJson(value, writer)
                writer.flush()
                output.fd.sync()
            }
            check(temporary.renameTo(file)) { "Could not replace phone guidance state" }
        } finally {
            temporary.delete()
        }
    }
}

internal fun PhoneGuidanceUiState.isNavigating(): Boolean = session != null && message != PhoneGuidanceMessage.FAILED

internal fun TrailGuidanceState.isFollowingRoute(): Boolean =
    mode == TrailGuidanceMode.FOLLOW_ROUTE ||
        mode == TrailGuidanceMode.FINISHED
