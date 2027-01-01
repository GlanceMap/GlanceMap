package com.glancemap.glancemapwearos.data.repository

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import com.glancemap.glancemapwearos.data.repository.SettingsRepositoryImpl.PrefKeys
import com.glancemap.trailcore.recording.recordingGpsUsageTiming
import com.glancemap.trailcore.recording.RecordingSettings as Rec

/*
 * Value rules for [SettingsRepositoryImpl]: allowed values, sanitizers, per-profile defaults and
 * per-profile preference keys. Pure functions of their inputs; storage stays in the repository.
 */

internal val allowedTimeFormats =
    setOf(
        SettingsRepository.TIME_FORMAT_24_HOUR,
        SettingsRepository.TIME_FORMAT_12_HOUR,
    )

internal const val LEGACY_TIME_FORMAT_SYSTEM = "SYSTEM"

internal val allowedZoomButtonModes =
    setOf(
        SettingsRepository.ZOOM_BUTTONS_BOTH,
        SettingsRepository.ZOOM_BUTTONS_HIDE_BOTH,
        SettingsRepository.ZOOM_BUTTONS_HIDE_PLUS,
    )

internal val allowedMarkerStyles =
    setOf(
        SettingsRepository.MARKER_STYLE_DOT,
        SettingsRepository.MARKER_STYLE_TRIANGLE,
        SettingsRepository.MARKER_STYLE_DOT_ONLY,
    )

internal val allowedMarkerAnchorModes =
    setOf(
        SettingsRepository.NAVIGATION_MARKER_ANCHOR_CENTER,
        SettingsRepository.NAVIGATION_MARKER_ANCHOR_LOWER,
    )

internal val allowedGpxListPages =
    setOf(
        SettingsRepository.GPX_LIST_PAGE_TRACKS,
        SettingsRepository.GPX_LIST_PAGE_HIKE_ACTIVITIES,
        SettingsRepository.GPX_LIST_PAGE_BIKE_ACTIVITIES,
    )

internal val allowedNorthReferenceModes =
    setOf(
        SettingsRepository.NORTH_REFERENCE_TRUE,
        SettingsRepository.NORTH_REFERENCE_MAGNETIC,
    )

internal val allowedCompassSettingsModes =
    setOf(
        SettingsRepository.COMPASS_SETTINGS_MODE_AUTOMATIC,
        SettingsRepository.COMPASS_SETTINGS_MODE_ADVANCED,
    )

internal val allowedCompassProviderModes =
    setOf(
        SettingsRepository.COMPASS_PROVIDER_GOOGLE_FUSED,
        SettingsRepository.COMPASS_PROVIDER_SENSOR_MANAGER,
    )

internal val allowedCompassHeadingSourceModes =
    setOf(
        SettingsRepository.COMPASS_HEADING_SOURCE_AUTO,
        SettingsRepository.COMPASS_HEADING_SOURCE_TYPE_HEADING,
        SettingsRepository.COMPASS_HEADING_SOURCE_ROTATION_VECTOR,
        SettingsRepository.COMPASS_HEADING_SOURCE_MAGNETOMETER,
    )

internal val allowedTurnByTurnTurnAlertModes =
    setOf(
        SettingsRepository.TURN_BY_TURN_TURN_ALERTS_OFF,
        SettingsRepository.TURN_BY_TURN_TURN_ALERTS_IMPORTANT,
        SettingsRepository.TURN_BY_TURN_TURN_ALERTS_ALL,
    )

internal val allowedTurnByTurnOffRouteThresholdMeters =
    setOf(20, 40, 60, 80, 100)

internal val allowedTurnByTurnOffRouteRepeatSeconds =
    setOf(30, 60, 120)

internal val allowedTurnByTurnRouteStartBehaviors =
    setOf(
        SettingsRepository.TURN_BY_TURN_ROUTE_START_GO_TO_START,
        SettingsRepository.TURN_BY_TURN_ROUTE_START_NEAREST_POINT,
        SettingsRepository.TURN_BY_TURN_ROUTE_START_ASK,
    )

internal val allowedTurnByTurnReverseSuggestionModes =
    setOf(
        SettingsRepository.TURN_BY_TURN_REVERSE_SUGGESTION_ASK,
        SettingsRepository.TURN_BY_TURN_REVERSE_SUGGESTION_NEVER,
    )

private val LEGACY_RECORDING_DASHBOARD_ALL_METRICS =
    listOf(
        SettingsRepository.RECORDING_METRIC_DISTANCE,
        SettingsRepository.RECORDING_METRIC_ELEVATION_GAIN,
        SettingsRepository.RECORDING_METRIC_ELEVATION_LOSS,
        SettingsRepository.RECORDING_METRIC_DURATION,
        SettingsRepository.RECORDING_METRIC_CURRENT_ELEVATION,
        SettingsRepository.RECORDING_METRIC_CURRENT_SPEED,
        SettingsRepository.RECORDING_METRIC_AVERAGE_SPEED,
        SettingsRepository.RECORDING_METRIC_CURRENT_PACE,
    )

private val LEGACY_BIKE_RECORDING_DASHBOARD_METRICS =
    listOf(
        SettingsRepository.RECORDING_METRIC_DISTANCE,
        SettingsRepository.RECORDING_METRIC_DURATION,
        SettingsRepository.RECORDING_METRIC_CURRENT_SPEED,
        SettingsRepository.RECORDING_METRIC_AVERAGE_SPEED,
        SettingsRepository.RECORDING_METRIC_HEART_RATE,
        SettingsRepository.RECORDING_METRIC_CADENCE,
        SettingsRepository.RECORDING_METRIC_POWER,
        SettingsRepository.RECORDING_METRIC_CURRENT_ELEVATION,
    )

internal val allowedTurnByTurnDashboardMetricIds =
    setOf(
        SettingsRepository.TURN_BY_TURN_METRIC_REMAINING_DISTANCE,
        SettingsRepository.TURN_BY_TURN_METRIC_REMAINING_ASCENT,
        SettingsRepository.TURN_BY_TURN_METRIC_REMAINING_DESCENT,
        SettingsRepository.TURN_BY_TURN_METRIC_ETA,
        SettingsRepository.TURN_BY_TURN_METRIC_REMAINING_TIME,
        SettingsRepository.TURN_BY_TURN_METRIC_PROGRESS,
        SettingsRepository.TURN_BY_TURN_METRIC_DISTANCE_COVERED,
        SettingsRepository.TURN_BY_TURN_METRIC_CURRENT_ALTITUDE,
    )

private val allowedPoiIconSizesPx =
    setOf(
        SettingsRepository.POI_ICON_SIZE_SMALL_PX,
        SettingsRepository.POI_ICON_SIZE_MEDIUM_PX,
        SettingsRepository.POI_ICON_SIZE_LARGE_PX,
    )

internal fun sanitizePoiIconSizePx(sizePx: Int?): Int =
    when (sizePx) {
        18 -> SettingsRepository.POI_ICON_SIZE_SMALL_PX
        22, 24 -> SettingsRepository.POI_ICON_SIZE_MEDIUM_PX
        26 -> SettingsRepository.POI_ICON_SIZE_LARGE_PX
        in allowedPoiIconSizesPx -> sizePx ?: SettingsRepository.POI_ICON_SIZE_DEFAULT_PX
        else -> SettingsRepository.POI_ICON_SIZE_DEFAULT_PX
    }

private val allowedPoiMarkerStyles =
    setOf(
        SettingsRepository.POI_MARKER_STYLE_BADGE,
        SettingsRepository.POI_MARKER_STYLE_THEME_ICON,
    )

internal val allowedGpxTrackColorModes =
    setOf(
        SettingsRepository.GPX_TRACK_COLOR_MODE_SOLID,
        SettingsRepository.GPX_TRACK_COLOR_MODE_ELEVATION,
    )

private val allowedGpxToolRouteStyles =
    setOf(
        SettingsRepository.GPX_TOOL_ROUTE_STYLE_BALANCED_HIKE,
        SettingsRepository.GPX_TOOL_ROUTE_STYLE_PREFER_TRAILS,
        SettingsRepository.GPX_TOOL_ROUTE_STYLE_PREFER_EASIEST,
        SettingsRepository.GPX_TOOL_ROUTE_STYLE_CUSTOM_HIKE,
        SettingsRepository.GPX_TOOL_ROUTE_STYLE_BIKE_TOURING,
        SettingsRepository.GPX_TOOL_ROUTE_STYLE_BIKE_ROAD,
        SettingsRepository.GPX_TOOL_ROUTE_STYLE_BIKE_QUIET_ROAD,
        SettingsRepository.GPX_TOOL_ROUTE_STYLE_BIKE_GRAVEL,
        SettingsRepository.GPX_TOOL_ROUTE_STYLE_BIKE_MTB,
    )

private val allowedHikeGpxToolRouteStyles =
    setOf(
        SettingsRepository.GPX_TOOL_ROUTE_STYLE_BALANCED_HIKE,
        SettingsRepository.GPX_TOOL_ROUTE_STYLE_PREFER_TRAILS,
        SettingsRepository.GPX_TOOL_ROUTE_STYLE_PREFER_EASIEST,
        SettingsRepository.GPX_TOOL_ROUTE_STYLE_CUSTOM_HIKE,
    )

private val allowedBikeGpxToolRouteStyles =
    setOf(
        SettingsRepository.GPX_TOOL_ROUTE_STYLE_BIKE_TOURING,
        SettingsRepository.GPX_TOOL_ROUTE_STYLE_BIKE_ROAD,
        SettingsRepository.GPX_TOOL_ROUTE_STYLE_BIKE_QUIET_ROAD,
        SettingsRepository.GPX_TOOL_ROUTE_STYLE_BIKE_GRAVEL,
        SettingsRepository.GPX_TOOL_ROUTE_STYLE_BIKE_MTB,
    )

internal const val LEGACY_ZOOM_BUTTONS_HIDE_MINUS = "HIDE_MINUS"

internal fun sanitizePoiPopupTimeoutSeconds(seconds: Int): Int =
    seconds.coerceIn(
        SettingsRepository.POI_POPUP_TIMEOUT_MIN_SECONDS,
        SettingsRepository.POI_POPUP_TIMEOUT_MAX_SECONDS,
    )

internal fun sanitizePoiMarkerStyle(style: String?): String =
    if (style in allowedPoiMarkerStyles) {
        style.orEmpty()
    } else {
        SettingsRepository.POI_MARKER_STYLE_THEME_ICON
    }

internal fun sanitizeGpxTrackOpacityPercent(opacityPercent: Int): Int =
    opacityPercent.coerceIn(
        SettingsRepository.MIN_GPX_TRACK_OPACITY_PERCENT,
        SettingsRepository.MAX_GPX_TRACK_OPACITY_PERCENT,
    )

internal fun defaultGpxTrackOpacityPercentFor(mode: String): Int =
    when (mode) {
        SettingsRepository.GPX_TRACK_COLOR_MODE_ELEVATION ->
            SettingsRepository.DEFAULT_GPX_ELEVATION_TRACK_OPACITY_PERCENT
        else -> SettingsRepository.DEFAULT_GPX_SOLID_TRACK_OPACITY_PERCENT
    }

internal fun sanitizeGpxUphillVerticalMetersPerHour(metersPerHour: Float): Float =
    metersPerHour.coerceIn(
        SettingsRepository.MIN_GPX_VERTICAL_METERS_PER_HOUR,
        SettingsRepository.MAX_GPX_UPHILL_VERTICAL_METERS_PER_HOUR,
    )

internal fun sanitizeGpxDownhillVerticalMetersPerHour(metersPerHour: Float): Float =
    metersPerHour.coerceIn(
        SettingsRepository.MIN_GPX_VERTICAL_METERS_PER_HOUR,
        SettingsRepository.MAX_GPX_DOWNHILL_VERTICAL_METERS_PER_HOUR,
    )

private fun sanitizeGpxToolRouteStyle(style: String?): String =
    style
        ?.takeIf { it in allowedGpxToolRouteStyles }
        ?: SettingsRepository.DEFAULT_GPX_TOOL_ROUTE_STYLE

internal fun sanitizeGpxToolRouteStyleForProfile(
    profile: String,
    style: String?,
): String {
    val normalized = sanitizeGpxToolRouteStyle(style)
    return if (profile == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
        normalized
            .takeIf { it in allowedBikeGpxToolRouteStyles }
            ?: SettingsRepository.DEFAULT_BIKE_GPX_TOOL_ROUTE_STYLE
    } else {
        normalized
            .takeIf { it in allowedHikeGpxToolRouteStyles }
            ?: SettingsRepository.DEFAULT_GPX_TOOL_ROUTE_STYLE
    }
}

internal fun sanitizeGpxToolHikeHikingRoutesPreference(preference: Float?): Float =
    (preference ?: SettingsRepository.DEFAULT_GPX_TOOL_HIKE_HIKING_ROUTES_PREFERENCE)
        .coerceIn(
            SettingsRepository.MIN_GPX_TOOL_HIKE_HIKING_ROUTES_PREFERENCE,
            SettingsRepository.MAX_GPX_TOOL_HIKE_HIKING_ROUTES_PREFERENCE,
        )

internal fun sanitizeGpxToolHikePathPreference(preference: Float?): Float =
    (preference ?: SettingsRepository.DEFAULT_GPX_TOOL_HIKE_PATH_PREFERENCE)
        .coerceIn(
            SettingsRepository.MIN_GPX_TOOL_HIKE_PATH_PREFERENCE,
            SettingsRepository.MAX_GPX_TOOL_HIKE_PATH_PREFERENCE,
        )

internal fun sanitizeGpxToolHikeSacScale(
    scale: Int?,
    default: Int,
): Int =
    (scale ?: default)
        .coerceIn(
            SettingsRepository.MIN_GPX_TOOL_HIKE_SAC_SCALE,
            SettingsRepository.MAX_GPX_TOOL_HIKE_SAC_SCALE,
        )

internal fun gpxToolRouteStyleKeyForProfile(profile: String): Preferences.Key<String> =
    if (profile == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
        PrefKeys.GPX_TOOL_BIKE_ROUTE_STYLE
    } else {
        PrefKeys.GPX_TOOL_HIKE_ROUTE_STYLE
    }

internal fun sanitizeActivityProfile(profile: String?): String = Rec.normalizeActivityProfile(profile)

internal fun recordingDashboardMetricSlotsKeyForProfile(profile: String): Preferences.Key<String> =
    if (profile == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
        PrefKeys.RECORDING_BIKE_DASHBOARD_METRIC_SLOTS
    } else {
        PrefKeys.RECORDING_DASHBOARD_METRIC_SLOTS
    }

internal fun defaultGpxFlatSpeedMpsForProfile(profile: String): Float =
    when (profile) {
        SettingsRepository.ACTIVITY_PROFILE_BIKE -> SettingsRepository.DEFAULT_BIKE_GPX_FLAT_SPEED_MPS
        else -> SettingsRepository.DEFAULT_GPX_FLAT_SPEED_MPS
    }

internal fun defaultRecordingSampleIntervalSecondsForProfile(profile: String): Int =
    recordingGpsUsageTiming(Rec.DEFAULT_GPS_USAGE_PROFILE, profile)
        .recordingScreenOnSeconds

internal fun defaultRecordingScreenOffSampleIntervalSecondsForProfile(profile: String): Int =
    recordingGpsUsageTiming(Rec.DEFAULT_GPS_USAGE_PROFILE, profile)
        .recordingScreenOffSeconds

internal fun defaultTurnByTurnGpsIntervalSecondsForProfile(profile: String): Int =
    recordingGpsUsageTiming(Rec.DEFAULT_GPS_USAGE_PROFILE, profile)
        .turnByTurnScreenOnSeconds

internal fun noFixBackoffEnabled(preferences: Preferences): Boolean =
    preferences[PrefKeys.RECORDING_NO_FIX_BACKOFF_ENABLED]
        ?: SettingsRepository.DEFAULT_RECORDING_NO_FIX_BACKOFF_ENABLED

internal fun gpsUsageTimingFromPreferences(
    preferences: Preferences,
    activityProfile: String,
): GpsUsageTiming =
    GpsUsageTiming(
        recordingScreenOnSeconds =
            sanitizeScreenOnGpsIntervalSeconds(
                preferences[PrefKeys.RECORDING_SAMPLE_INTERVAL_SECONDS],
                defaultRecordingSampleIntervalSecondsForProfile(activityProfile),
            ),
        recordingScreenOffSeconds =
            sanitizeScreenOffGpsIntervalSeconds(
                preferences[PrefKeys.RECORDING_SCREEN_OFF_SAMPLE_INTERVAL_SECONDS],
                defaultRecordingScreenOffSampleIntervalSecondsForProfile(activityProfile),
            ),
        turnByTurnScreenOnSeconds =
            sanitizeScreenOnGpsIntervalSeconds(
                preferences[PrefKeys.TURN_BY_TURN_GPS_INTERVAL_SECONDS],
                defaultTurnByTurnGpsIntervalSecondsForProfile(activityProfile),
            ),
        // Same legacy-aware read as the effective screen-off setting, so a watch that only
        // has the old "off" boolean infers its profile from the disabled cadence it uses.
        turnByTurnScreenOffSeconds = sanitizeTurnByTurnScreenOffGpsIntervalSeconds(preferences),
    )

internal fun MutablePreferences.applyGpsUsageTiming(
    usageProfile: String,
    activityProfile: String,
) {
    this[PrefKeys.GPS_USAGE_PROFILE] = usageProfile
    writeGpsUsageTiming(gpsUsageTiming(usageProfile, activityProfile))
}

internal fun sanitizeScreenOnGpsIntervalSeconds(
    seconds: Int?,
    defaultSeconds: Int,
): Int = Rec.normalizeScreenOnGpsInterval(seconds, defaultSeconds)

internal fun sanitizeScreenOffGpsIntervalSeconds(
    seconds: Int?,
    defaultSeconds: Int,
): Int = Rec.normalizeRecordingScreenOffGpsInterval(seconds, defaultSeconds)

internal fun sanitizeTurnByTurnScreenOffGpsIntervalSeconds(
    seconds: Int?,
    defaultSeconds: Int,
): Int =
    if (seconds == SettingsRepository.GPS_INTERVAL_ADAPTIVE_SCREEN_OFF_SECONDS) {
        seconds
    } else {
        Rec.normalizeRecordingScreenOffGpsInterval(seconds, defaultSeconds)
    }

internal fun sanitizeRecordingAutoPauseMode(mode: String?): String = Rec.normalizeAutoPauseMode(mode)

internal fun sanitizeRecordingAutoPauseMode(
    mode: String?,
    legacyMode: String?,
    profile: String,
): String =
    mode
        ?.let(::sanitizeRecordingAutoPauseMode)
        ?: legacyRecordingAutoPauseModeForProfile(
            legacyMode = legacyMode,
            profile = profile,
        )

private fun legacyRecordingAutoPauseModeForProfile(
    legacyMode: String?,
    profile: String,
): String = Rec.normalizeLegacyAutoPauseMode(legacyMode, profile)

internal fun autoPauseModeKeyFor(profile: String): Preferences.Key<String> =
    if (profile == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
        PrefKeys.RECORDING_AUTO_PAUSE_MODE_BIKE
    } else {
        PrefKeys.RECORDING_AUTO_PAUSE_MODE_HIKE
    }

internal fun sanitizeRecordingTrackSmoothingMode(mode: String?): String = Rec.normalizeTrackSmoothingMode(mode)

internal fun recordingTrackSmoothingModeKeyFor(profile: String): Preferences.Key<String> =
    if (profile == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
        PrefKeys.RECORDING_TRACK_SMOOTHING_MODE_BIKE
    } else {
        PrefKeys.RECORDING_TRACK_SMOOTHING_MODE_HIKE
    }

private fun sanitizeRecordingProgressVibrationMode(mode: String?): String = normalizeProgressMode(mode)

internal fun recordingProgressVibrationSettingsFor(
    preferences: Preferences,
    profile: String,
): RecordingProgressVibrationSettings {
    val legacySettings =
        legacyRecordingProgressVibrationSettings(
            preferences[recordingProgressVibrationModeKeyFor(profile)],
        )
    return RecordingProgressVibrationSettings(
        distanceEnabled =
            preferences[recordingProgressVibrationDistanceEnabledKeyFor(profile)]
                ?: legacySettings.distanceEnabled,
        distanceMeters =
            sanitizeRecordingProgressVibrationDistanceMeters(
                preferences[recordingProgressVibrationDistanceMetersKeyFor(profile)]
                    ?: legacySettings.distanceMeters,
            ),
        timeEnabled =
            preferences[recordingProgressVibrationTimeEnabledKeyFor(profile)]
                ?: legacySettings.timeEnabled,
        timeMinutes =
            sanitizeRecordingProgressVibrationTimeMinutes(
                preferences[recordingProgressVibrationTimeMinutesKeyFor(profile)]
                    ?: legacySettings.timeMinutes,
            ),
    )
}

internal fun MutablePreferences.materializeRecordingProgressVibrationSettings(profile: String) {
    val settings = recordingProgressVibrationSettingsFor(this, profile)
    this[recordingProgressVibrationDistanceEnabledKeyFor(profile)] = settings.distanceEnabled
    this[recordingProgressVibrationDistanceMetersKeyFor(profile)] = settings.distanceMeters
    this[recordingProgressVibrationTimeEnabledKeyFor(profile)] = settings.timeEnabled
    this[recordingProgressVibrationTimeMinutesKeyFor(profile)] = settings.timeMinutes
}

private fun legacyRecordingProgressVibrationSettings(mode: String?): RecordingProgressVibrationSettings =
    when (sanitizeRecordingProgressVibrationMode(mode)) {
        SettingsRepository.RECORDING_PROGRESS_VIBRATION_DISTANCE_500_METERS ->
            RecordingProgressVibrationSettings(distanceEnabled = true, distanceMeters = 500)
        SettingsRepository.RECORDING_PROGRESS_VIBRATION_DISTANCE_1_KILOMETER ->
            RecordingProgressVibrationSettings(distanceEnabled = true, distanceMeters = 1_000)
        SettingsRepository.RECORDING_PROGRESS_VIBRATION_DISTANCE_2_KILOMETERS ->
            RecordingProgressVibrationSettings(distanceEnabled = true, distanceMeters = 2_000)
        SettingsRepository.RECORDING_PROGRESS_VIBRATION_DISTANCE_5_KILOMETERS ->
            RecordingProgressVibrationSettings(distanceEnabled = true, distanceMeters = 5_000)
        SettingsRepository.RECORDING_PROGRESS_VIBRATION_TIME_15_MINUTES ->
            RecordingProgressVibrationSettings(timeEnabled = true, timeMinutes = 15)
        SettingsRepository.RECORDING_PROGRESS_VIBRATION_TIME_30_MINUTES ->
            RecordingProgressVibrationSettings(timeEnabled = true, timeMinutes = 30)
        SettingsRepository.RECORDING_PROGRESS_VIBRATION_TIME_60_MINUTES ->
            RecordingProgressVibrationSettings(timeEnabled = true, timeMinutes = 60)
        else -> RecordingProgressVibrationSettings()
    }

internal fun sanitizeRecordingProgressVibrationDistanceMeters(
    meters: Int?,
): Int = normalizeProgressDistance(meters)

internal fun sanitizeRecordingProgressVibrationTimeMinutes(minutes: Int?): Int = normalizeProgressTime(minutes)

private fun recordingProgressVibrationModeKeyFor(profile: String): Preferences.Key<String> =
    if (profile == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
        PrefKeys.RECORDING_PROGRESS_VIBRATION_MODE_BIKE
    } else {
        PrefKeys.RECORDING_PROGRESS_VIBRATION_MODE_HIKE
    }

internal fun recordingProgressVibrationDistanceEnabledKeyFor(profile: String): Preferences.Key<Boolean> =
    if (profile == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
        PrefKeys.RECORDING_PROGRESS_VIBRATION_DISTANCE_ENABLED_BIKE
    } else {
        PrefKeys.RECORDING_PROGRESS_VIBRATION_DISTANCE_ENABLED_HIKE
    }

internal fun recordingProgressVibrationDistanceMetersKeyFor(profile: String): Preferences.Key<Int> =
    if (profile == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
        PrefKeys.RECORDING_PROGRESS_VIBRATION_DISTANCE_METERS_BIKE
    } else {
        PrefKeys.RECORDING_PROGRESS_VIBRATION_DISTANCE_METERS_HIKE
    }

internal fun recordingProgressVibrationTimeEnabledKeyFor(profile: String): Preferences.Key<Boolean> =
    if (profile == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
        PrefKeys.RECORDING_PROGRESS_VIBRATION_TIME_ENABLED_BIKE
    } else {
        PrefKeys.RECORDING_PROGRESS_VIBRATION_TIME_ENABLED_HIKE
    }

internal fun recordingProgressVibrationTimeMinutesKeyFor(profile: String): Preferences.Key<Int> =
    if (profile == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
        PrefKeys.RECORDING_PROGRESS_VIBRATION_TIME_MINUTES_BIKE
    } else {
        PrefKeys.RECORDING_PROGRESS_VIBRATION_TIME_MINUTES_HIKE
    }

internal fun sanitizeTurnByTurnScreenOffGpsIntervalSeconds(preferences: Preferences): Int {
    preferences[PrefKeys.TURN_BY_TURN_SCREEN_OFF_GPS_INTERVAL_SECONDS]
        ?.takeIf {
            sanitizeTurnByTurnScreenOffGpsIntervalSeconds(
                it,
                SettingsRepository.RECORDING_SAMPLE_INTERVAL_DISABLED_SECONDS,
            ) == it
        }?.let { return it }
    preferences[PrefKeys.TURN_BY_TURN_GPS_IN_AMBIENT_MODE]?.let { legacyEnabled ->
        // The legacy boolean captured only whether GPS continued while the screen was
        // off, not the cadence. Preserve an explicit modern cadence above, but migrate
        // the old enabled default to the new adaptive policy.
        return if (legacyEnabled) {
            SettingsRepository.GPS_INTERVAL_ADAPTIVE_SCREEN_OFF_SECONDS
        } else {
            SettingsRepository.RECORDING_SAMPLE_INTERVAL_DISABLED_SECONDS
        }
    }
    return SettingsRepository.DEFAULT_TURN_BY_TURN_SCREEN_OFF_GPS_INTERVAL_SECONDS
}

internal fun sanitizeRecordingSensorSource(
    source: String?,
    defaultSource: String,
): String = Rec.normalizeSensorSource(source, defaultSource)

internal fun sanitizeDiagnosticsCaptureMode(mode: String?): String =
    mode
        ?.takeIf {
            it == SettingsRepository.DIAGNOSTICS_CAPTURE_MODE_FULL ||
                it == SettingsRepository.DIAGNOSTICS_CAPTURE_MODE_BATTERY
        } ?: SettingsRepository.DEFAULT_DIAGNOSTICS_CAPTURE_MODE

internal fun sanitizeRecordingStepsSource(source: String?): String = Rec.normalizeStepsSource(source)

internal fun sanitizeRecordingDashboardMetricSlots(
    raw: String?,
    profile: String,
): List<String> {
    val rawSlots =
        raw
            ?.split(RECORDING_DASHBOARD_SLOT_SEPARATOR)
            ?.map(String::trim)
            .orEmpty()
    val defaultMetricSlots = defaultRecordingDashboardMetricSlotsForProfile(profile)
    if (
        rawSlots == LEGACY_RECORDING_DASHBOARD_ALL_METRICS ||
        rawSlots == LEGACY_BIKE_RECORDING_DASHBOARD_METRICS
    ) {
        return defaultMetricSlots
    }
    val parsed =
        rawSlots.mapIndexed { index, metricId ->
            metricId.takeIf { isRecordingDashboardMetricAllowedForProfile(profile, it) }
                ?: fallbackRecordingDashboardMetricForSlot(profile, index)
        }
    return normalizeRecordingDashboardMetricSlots(
        metricSlots = parsed,
        defaultMetricSlots = defaultMetricSlots,
        newPageMetricSlots = newRecordingDashboardPageMetricSlotsForProfile(profile),
    )
}

internal fun sanitizeTurnByTurnDashboardMetricSlots(raw: String?): List<String> {
    val parsed =
        raw
            ?.split(RECORDING_DASHBOARD_SLOT_SEPARATOR)
            ?.mapNotNull { value ->
                value.trim().takeIf { it in allowedTurnByTurnDashboardMetricIds }
            }.orEmpty()
    return normalizeTurnByTurnDashboardMetricSlots(parsed)
}

internal fun sanitizeUserWeightKg(weightKg: Float?): Float = Rec.normalizeUserWeightKg(weightKg)

internal fun sanitizeBackpackWeightKg(weightKg: Float?): Float = Rec.normalizeBackpackWeightKg(weightKg)

internal fun sanitizeBikeWeightKg(weightKg: Float?): Float = Rec.normalizeBikeWeightKg(weightKg)

internal fun sanitizeCyclingWheelCircumferenceMeters(meters: Float?): Float =
    meters
        ?.takeIf { it.isFinite() }
        ?.coerceIn(
            SettingsRepository.MIN_CYCLING_WHEEL_CIRCUMFERENCE_METERS,
            SettingsRepository.MAX_CYCLING_WHEEL_CIRCUMFERENCE_METERS,
        )
        ?: SettingsRepository.DEFAULT_CYCLING_WHEEL_CIRCUMFERENCE_METERS

internal fun applyProfileDefaultIfUncustomized(
    preferences: MutablePreferences,
    previousProfile: String,
    nextProfile: String,
) {
    val nextTurnByTurnDashboard =
        if (nextProfile == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
            SettingsRepository.DEFAULT_BIKE_TURN_BY_TURN_DASHBOARD_METRICS
        } else {
            SettingsRepository.DEFAULT_TURN_BY_TURN_DASHBOARD_METRICS
        }
    val previousFlatSpeed = defaultGpxFlatSpeedMpsForProfile(previousProfile)
    val nextFlatSpeed = defaultGpxFlatSpeedMpsForProfile(nextProfile)
    val managedGpsUsageProfile =
        preferences[PrefKeys.GPS_USAGE_PROFILE]
            ?.takeIf { Rec.normalizeGpsUsageProfile(it) == it }
            ?: inferGpsUsageProfile(
                activityProfile = previousProfile,
                timing = gpsUsageTimingFromPreferences(preferences, previousProfile),
            )
    val currentTurnByTurnDashboard =
        sanitizeTurnByTurnDashboardMetricSlots(preferences[PrefKeys.TURN_BY_TURN_DASHBOARD_METRIC_SLOTS])
    val currentFlatSpeed =
        preferences[PrefKeys.GPX_FLAT_SPEED_MPS]
            ?.takeIf { it.isFinite() }
            ?.coerceIn(0f, SettingsRepository.MAX_GPX_FLAT_SPEED_MPS)

    if (currentTurnByTurnDashboard.isProfileDefaultTurnByTurnDashboard()) {
        preferences[PrefKeys.TURN_BY_TURN_DASHBOARD_METRIC_SLOTS] =
            nextTurnByTurnDashboard.joinToString(RECORDING_DASHBOARD_SLOT_SEPARATOR)
    }
    if (currentFlatSpeed == null || currentFlatSpeed.isProfileManagedFlatSpeed(previousFlatSpeed, nextFlatSpeed)) {
        preferences[PrefKeys.GPX_FLAT_SPEED_MPS] = nextFlatSpeed
    }
    if (
        Rec.normalizeGpsUsageProfile(managedGpsUsageProfile) == managedGpsUsageProfile &&
        managedGpsUsageProfile != SettingsRepository.GPS_USAGE_PROFILE_CUSTOM
    ) {
        preferences.applyGpsUsageTiming(
            usageProfile = managedGpsUsageProfile,
            activityProfile = nextProfile,
        )
    } else {
        applyCustomGpsDefaultsForProfile(preferences, nextProfile)
    }
}

private fun applyCustomGpsDefaultsForProfile(
    preferences: MutablePreferences,
    nextProfile: String,
) {
    val currentRecordingSampleInterval = preferences[PrefKeys.RECORDING_SAMPLE_INTERVAL_SECONDS]
    if (currentRecordingSampleInterval == null ||
        currentRecordingSampleInterval == SettingsRepository.DEFAULT_RECORDING_SAMPLE_INTERVAL_SECONDS ||
        currentRecordingSampleInterval == SettingsRepository.DEFAULT_BIKE_RECORDING_SAMPLE_INTERVAL_SECONDS
    ) {
        preferences[PrefKeys.RECORDING_SAMPLE_INTERVAL_SECONDS] =
            defaultRecordingSampleIntervalSecondsForProfile(nextProfile)
    }
    val currentRecordingScreenOffInterval = preferences[PrefKeys.RECORDING_SCREEN_OFF_SAMPLE_INTERVAL_SECONDS]
    val profileDefaultRecordingScreenOffIntervals =
        setOf(
            SettingsRepository.DEFAULT_RECORDING_SCREEN_OFF_SAMPLE_INTERVAL_SECONDS,
            SettingsRepository.DEFAULT_BIKE_RECORDING_SCREEN_OFF_SAMPLE_INTERVAL_SECONDS,
        )
    if (currentRecordingScreenOffInterval == null ||
        currentRecordingScreenOffInterval in profileDefaultRecordingScreenOffIntervals
    ) {
        preferences[PrefKeys.RECORDING_SCREEN_OFF_SAMPLE_INTERVAL_SECONDS] =
            defaultRecordingScreenOffSampleIntervalSecondsForProfile(nextProfile)
    }
    val currentTurnByTurnGpsInterval = preferences[PrefKeys.TURN_BY_TURN_GPS_INTERVAL_SECONDS]
    if (currentTurnByTurnGpsInterval == null ||
        currentTurnByTurnGpsInterval == SettingsRepository.DEFAULT_TURN_BY_TURN_GPS_INTERVAL_SECONDS ||
        currentTurnByTurnGpsInterval == SettingsRepository.DEFAULT_BIKE_TURN_BY_TURN_GPS_INTERVAL_SECONDS
    ) {
        preferences[PrefKeys.TURN_BY_TURN_GPS_INTERVAL_SECONDS] =
            defaultTurnByTurnGpsIntervalSecondsForProfile(nextProfile)
    }
}

private fun List<String>.isProfileDefaultTurnByTurnDashboard(): Boolean =
    this == SettingsRepository.DEFAULT_TURN_BY_TURN_DASHBOARD_METRICS ||
        this == SettingsRepository.DEFAULT_BIKE_TURN_BY_TURN_DASHBOARD_METRICS

private fun Float.isProfileManagedFlatSpeed(
    previousFlatSpeed: Float,
    nextFlatSpeed: Float,
): Boolean =
    approximatelyEquals(previousFlatSpeed) ||
        approximatelyEquals(nextFlatSpeed) ||
        approximatelyEquals(SettingsRepository.DEFAULT_GPX_FLAT_SPEED_MPS) ||
        approximatelyEquals(SettingsRepository.DEFAULT_BIKE_GPX_FLAT_SPEED_MPS)

private fun Float.approximatelyEquals(other: Float): Boolean = kotlin.math.abs(this - other) < 0.001f

internal fun sanitizeMapLabelSize(size: String?): String =
    when (size) {
        SettingsRepository.MAP_LABEL_SIZE_SMALL,
        SettingsRepository.MAP_LABEL_SIZE_DEFAULT,
        SettingsRepository.MAP_LABEL_SIZE_LARGE,
        SettingsRepository.MAP_LABEL_SIZE_EXTRA_LARGE,
        -> size
        else -> SettingsRepository.MAP_LABEL_SIZE_DEFAULT
    }
