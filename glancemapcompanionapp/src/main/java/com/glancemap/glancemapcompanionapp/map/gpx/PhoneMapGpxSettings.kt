package com.glancemap.glancemapcompanionapp.map.gpx

import android.content.Context
import android.content.SharedPreferences
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.trailcore.geo.haversineDistanceMeters
import com.glancemap.trailcore.profile.TrailPacingConfig
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.recording.RecordingElevationProfileConfig
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName

internal enum class PhoneMapGpxColorMode(
    val storageValue: String,
) {
    @SerializedName("SOLID")
    SOLID("SOLID"),

    @SerializedName("ELEVATION")
    ELEVATION("ELEVATION"),
    ;

    companion object {
        fun fromStorageValue(value: String?): PhoneMapGpxColorMode =
            entries
                .firstOrNull { mode -> mode.storageValue == value }
                ?: SOLID
    }
}

/** GPX appearance settings shared by the phone renderers. Values mirror the watch settings. */
internal data class PhoneMapGpxSettings(
    val trackColorArgb: Int = DEFAULT_PHONE_GPX_TRACK_COLOR_ARGB,
    val colorMode: PhoneMapGpxColorMode = PhoneMapGpxColorMode.SOLID,
    val trackWidth: Float = DEFAULT_PHONE_GPX_TRACK_WIDTH,
    val trackOpacityPercent: Int = DEFAULT_PHONE_GPX_TRACK_OPACITY_PERCENT,
    val directionArrowsEnabled: Boolean = DEFAULT_PHONE_GPX_DIRECTION_ARROWS_ENABLED,
    val inspectionEnabled: Boolean = DEFAULT_PHONE_GPX_INSPECTION_ENABLED,
    /** Hiking speed on the flat. */
    val flatSpeedMetersPerSecond: Float = DEFAULT_PHONE_GPX_FLAT_SPEED_METERS_PER_SECOND,
    /** Cycling speed on the flat. */
    val bikeFlatSpeedMetersPerSecond: Float = DEFAULT_PHONE_BIKE_GPX_FLAT_SPEED_METERS_PER_SECOND,
    val advancedEtaEnabled: Boolean = DEFAULT_PHONE_GPX_ADVANCED_ETA_ENABLED,
    val staminaAdjustmentEnabled: Boolean = DEFAULT_PHONE_GPX_STAMINA_ADJUSTMENT_ENABLED,
    val uphillVerticalMetersPerHour: Float = DEFAULT_PHONE_GPX_UPHILL_VERTICAL_METERS_PER_HOUR,
    val downhillVerticalMetersPerHour: Float = DEFAULT_PHONE_GPX_DOWNHILL_VERTICAL_METERS_PER_HOUR,
    val elevationFilter: RecordingElevationProfileConfig = RecordingElevationProfileConfig(),
) {
    fun flatSpeed(activity: PhoneActivityProfile): Float {
        val bike = activity == PhoneActivityProfile.BIKE
        return if (bike) bikeFlatSpeedMetersPerSecond else flatSpeedMetersPerSecond
    }

    fun withFlatSpeed(
        activity: PhoneActivityProfile,
        metersPerSecond: Float,
    ): PhoneMapGpxSettings =
        if (activity == PhoneActivityProfile.BIKE) {
            copy(bikeFlatSpeedMetersPerSecond = metersPerSecond)
        } else {
            copy(flatSpeedMetersPerSecond = metersPerSecond)
        }

    fun normalized(): PhoneMapGpxSettings =
        copy(
            trackWidth = trackWidth.coerceIn(MIN_PHONE_GPX_TRACK_WIDTH, MAX_PHONE_GPX_TRACK_WIDTH),
            trackOpacityPercent =
                trackOpacityPercent.coerceIn(
                    MIN_PHONE_GPX_TRACK_OPACITY_PERCENT,
                    MAX_PHONE_GPX_TRACK_OPACITY_PERCENT,
                ),
            flatSpeedMetersPerSecond =
                flatSpeedMetersPerSecond.coerceIn(
                    MIN_PHONE_GPX_FLAT_SPEED_METERS_PER_SECOND,
                    MAX_PHONE_GPX_FLAT_SPEED_METERS_PER_SECOND,
                ),
            bikeFlatSpeedMetersPerSecond =
                bikeFlatSpeedMetersPerSecond.coerceIn(
                    MIN_PHONE_GPX_FLAT_SPEED_METERS_PER_SECOND,
                    MAX_PHONE_GPX_FLAT_SPEED_METERS_PER_SECOND,
                ),
            uphillVerticalMetersPerHour =
                uphillVerticalMetersPerHour.coerceIn(
                    MIN_PHONE_GPX_VERTICAL_METERS_PER_HOUR,
                    MAX_PHONE_GPX_UPHILL_VERTICAL_METERS_PER_HOUR,
                ),
            downhillVerticalMetersPerHour =
                downhillVerticalMetersPerHour.coerceIn(
                    MIN_PHONE_GPX_VERTICAL_METERS_PER_HOUR,
                    MAX_PHONE_GPX_DOWNHILL_VERTICAL_METERS_PER_HOUR,
                ),
            elevationFilter = elevationFilter.sanitized(),
        )
}

/** Small local preference store for phone-only GPX appearance settings. */
internal class PhoneMapGpxSettingsPreferences(
    private val preferences: SharedPreferences,
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PHONE_GPX_SETTINGS_PREFERENCES_NAME, Context.MODE_PRIVATE),
    )

    fun load(): PhoneMapGpxSettings {
        val (hikeSpeed, bikeSpeed) = loadFlatSpeeds()
        val settings =
            PhoneMapGpxSettings(
                trackColorArgb =
                    preferences.getInt(KEY_TRACK_COLOR_ARGB, DEFAULT_PHONE_GPX_TRACK_COLOR_ARGB),
                colorMode =
                    PhoneMapGpxColorMode.fromStorageValue(
                        preferences.getString(KEY_COLOR_MODE, PhoneMapGpxColorMode.SOLID.storageValue),
                    ),
                trackWidth = preferences.getFloat(KEY_TRACK_WIDTH, DEFAULT_PHONE_GPX_TRACK_WIDTH),
                trackOpacityPercent =
                    preferences.getInt(
                        KEY_TRACK_OPACITY_PERCENT,
                        DEFAULT_PHONE_GPX_TRACK_OPACITY_PERCENT,
                    ),
                directionArrowsEnabled =
                    preferences.getBoolean(
                        KEY_DIRECTION_ARROWS_ENABLED,
                        DEFAULT_PHONE_GPX_DIRECTION_ARROWS_ENABLED,
                    ),
                inspectionEnabled =
                    preferences.getBoolean(
                        KEY_INSPECTION_ENABLED,
                        DEFAULT_PHONE_GPX_INSPECTION_ENABLED,
                    ),
                flatSpeedMetersPerSecond = hikeSpeed,
                bikeFlatSpeedMetersPerSecond = bikeSpeed,
                advancedEtaEnabled =
                    preferences.getBoolean(
                        KEY_ADVANCED_ETA_ENABLED,
                        DEFAULT_PHONE_GPX_ADVANCED_ETA_ENABLED,
                    ),
                staminaAdjustmentEnabled =
                    preferences.getBoolean(
                        KEY_STAMINA_ADJUSTMENT_ENABLED,
                        DEFAULT_PHONE_GPX_STAMINA_ADJUSTMENT_ENABLED,
                    ),
                uphillVerticalMetersPerHour =
                    preferences.getFloat(
                        KEY_UPHILL_VERTICAL_METERS_PER_HOUR,
                        DEFAULT_PHONE_GPX_UPHILL_VERTICAL_METERS_PER_HOUR,
                    ),
                downhillVerticalMetersPerHour =
                    preferences.getFloat(
                        KEY_DOWNHILL_VERTICAL_METERS_PER_HOUR,
                        DEFAULT_PHONE_GPX_DOWNHILL_VERTICAL_METERS_PER_HOUR,
                    ),
                elevationFilter = loadElevationFilter(),
            ).normalized()
        save(settings)
        return settings
    }

    fun save(
        settings: PhoneMapGpxSettings,
        customization: PhoneGpxCustomizationState? = null,
    ): PhoneMapGpxSettings {
        val normalized = settings.normalized()
        val editor =
            preferences
                .edit()
                .putInt(KEY_TRACK_COLOR_ARGB, normalized.trackColorArgb)
                .putString(KEY_COLOR_MODE, normalized.colorMode.storageValue)
                .putFloat(KEY_TRACK_WIDTH, normalized.trackWidth)
                .putInt(KEY_TRACK_OPACITY_PERCENT, normalized.trackOpacityPercent)
                .putBoolean(KEY_DIRECTION_ARROWS_ENABLED, normalized.directionArrowsEnabled)
                .putBoolean(KEY_INSPECTION_ENABLED, normalized.inspectionEnabled)
                .putFloat(KEY_FLAT_SPEED_METERS_PER_SECOND, normalized.flatSpeedMetersPerSecond)
                .putFloat(KEY_BIKE_FLAT_SPEED_METERS_PER_SECOND, normalized.bikeFlatSpeedMetersPerSecond)
                .putBoolean(KEY_ADVANCED_ETA_ENABLED, normalized.advancedEtaEnabled)
                .putBoolean(KEY_STAMINA_ADJUSTMENT_ENABLED, normalized.staminaAdjustmentEnabled)
                .putFloat(KEY_UPHILL_VERTICAL_METERS_PER_HOUR, normalized.uphillVerticalMetersPerHour)
                .putFloat(KEY_DOWNHILL_VERTICAL_METERS_PER_HOUR, normalized.downhillVerticalMetersPerHour)
                .putFloat(KEY_FILTER_SMOOTHING, normalized.elevationFilter.smoothingDistanceMeters)
                .putFloat(KEY_FILTER_NOISE, normalized.elevationFilter.neutralDiffThresholdMeters)
                .putFloat(KEY_FILTER_TREND, normalized.elevationFilter.trendActivationThresholdMeters)
                .putBoolean(KEY_FILTER_AUTO_ADJUST, normalized.elevationFilter.autoAdjustPerGpx)
        customization?.let { editor.putString(PHONE_GPX_CUSTOMIZATION_KEY, Gson().toJson(it)) }
        editor.apply()
        PhoneGpxElevationFilter.apply(normalized)
        return normalized
    }

    /** The hiking and cycling speeds. One speed used to pace both; one too fast to walk was meant for cycling. */
    private fun loadFlatSpeeds(): Pair<Float, Float> {
        val hikeDefault = DEFAULT_PHONE_GPX_FLAT_SPEED_METERS_PER_SECOND
        val bikeDefault = DEFAULT_PHONE_BIKE_GPX_FLAT_SPEED_METERS_PER_SECOND
        val saved = preferences.getFloat(KEY_FLAT_SPEED_METERS_PER_SECOND, hikeDefault)
        return when {
            preferences.contains(KEY_BIKE_FLAT_SPEED_METERS_PER_SECOND) ->
                saved to preferences.getFloat(KEY_BIKE_FLAT_SPEED_METERS_PER_SECOND, bikeDefault)
            saved > FASTEST_SHARED_HIKING_SPEED_METERS_PER_SECOND -> hikeDefault to saved
            else -> saved to bikeDefault
        }
    }

    private fun loadElevationFilter(): RecordingElevationProfileConfig {
        val defaults = RecordingElevationProfileConfig()
        return RecordingElevationProfileConfig(
            smoothingDistanceMeters = preferences.getFloat(KEY_FILTER_SMOOTHING, defaults.smoothingDistanceMeters),
            neutralDiffThresholdMeters = preferences.getFloat(KEY_FILTER_NOISE, defaults.neutralDiffThresholdMeters),
            trendActivationThresholdMeters =
                preferences.getFloat(KEY_FILTER_TREND, defaults.trendActivationThresholdMeters),
            autoAdjustPerGpx = preferences.getBoolean(KEY_FILTER_AUTO_ADJUST, defaults.autoAdjustPerGpx),
        )
    }

    private companion object {
        const val KEY_FILTER_SMOOTHING = "elevation_filter_smoothing_meters"
        const val KEY_FILTER_NOISE = "elevation_filter_noise_meters"
        const val KEY_FILTER_TREND = "elevation_filter_trend_meters"
        const val KEY_FILTER_AUTO_ADJUST = "elevation_filter_auto_adjust"
        const val KEY_TRACK_COLOR_ARGB = "track_color_argb"
        const val KEY_COLOR_MODE = "color_mode"
        const val KEY_TRACK_WIDTH = "track_width"
        const val KEY_TRACK_OPACITY_PERCENT = "track_opacity_percent"
        const val KEY_DIRECTION_ARROWS_ENABLED = "direction_arrows_enabled"
        const val KEY_INSPECTION_ENABLED = "inspection_enabled"
        const val KEY_FLAT_SPEED_METERS_PER_SECOND = "flat_speed_meters_per_second"
        const val KEY_BIKE_FLAT_SPEED_METERS_PER_SECOND = "bike_flat_speed_meters_per_second"
        const val FASTEST_SHARED_HIKING_SPEED_METERS_PER_SECOND = 10f / 3.6f
        const val KEY_ADVANCED_ETA_ENABLED = "advanced_eta_enabled"
        const val KEY_STAMINA_ADJUSTMENT_ENABLED = "stamina_adjustment_enabled"
        const val KEY_UPHILL_VERTICAL_METERS_PER_HOUR = "uphill_vertical_meters_per_hour"
        const val KEY_DOWNHILL_VERTICAL_METERS_PER_HOUR = "downhill_vertical_meters_per_hour"
    }
}

internal const val PHONE_GPX_SETTINGS_PREFERENCES_NAME = "phone_gpx_settings"
internal const val PHONE_GPX_CUSTOMIZATION_KEY = "appearance_customization"

internal const val DEFAULT_PHONE_GPX_TRACK_COLOR_ARGB: Int = 0xFFFF00FF.toInt()
internal const val PHONE_GPX_BLUE_ARGB: Int = 0xFF0000FF.toInt()
internal const val PHONE_GPX_ORANGE_ARGB: Int = 0xFFFFA500.toInt()
internal const val PHONE_GPX_RED_ARGB: Int = 0xFFFF0000.toInt()

/** The solid track colours the appearance editors offer, in the order they are shown. */
internal val PHONE_GPX_COLOR_PALETTE_ARGB: List<Int> =
    listOf(DEFAULT_PHONE_GPX_TRACK_COLOR_ARGB, PHONE_GPX_BLUE_ARGB, PHONE_GPX_ORANGE_ARGB, PHONE_GPX_RED_ARGB)
internal const val DEFAULT_PHONE_GPX_TRACK_WIDTH = 8f
internal const val DEFAULT_PHONE_GPX_TRACK_OPACITY_PERCENT = 70
internal const val MIN_PHONE_GPX_TRACK_WIDTH = 1f
internal const val MAX_PHONE_GPX_TRACK_WIDTH = 15f
internal const val MIN_PHONE_GPX_TRACK_OPACITY_PERCENT = 10
internal const val MAX_PHONE_GPX_TRACK_OPACITY_PERCENT = 100
internal const val DEFAULT_PHONE_GPX_DIRECTION_ARROWS_ENABLED = false
internal const val DEFAULT_PHONE_GPX_INSPECTION_ENABLED = true
internal const val DEFAULT_PHONE_GPX_FLAT_SPEED_METERS_PER_SECOND = 3.5f / 3.6f
internal const val DEFAULT_PHONE_BIKE_GPX_FLAT_SPEED_METERS_PER_SECOND = 15f / 3.6f
internal const val MIN_PHONE_GPX_FLAT_SPEED_METERS_PER_SECOND = 0.1f
internal const val MAX_PHONE_GPX_FLAT_SPEED_METERS_PER_SECOND = 60f / 3.6f
internal const val DEFAULT_PHONE_GPX_ADVANCED_ETA_ENABLED = false
internal const val DEFAULT_PHONE_GPX_STAMINA_ADJUSTMENT_ENABLED = false
internal const val DEFAULT_PHONE_GPX_UPHILL_VERTICAL_METERS_PER_HOUR = 600f
internal const val DEFAULT_PHONE_GPX_DOWNHILL_VERTICAL_METERS_PER_HOUR = 900f
internal const val MIN_PHONE_GPX_VERTICAL_METERS_PER_HOUR = 1f
internal const val MAX_PHONE_GPX_UPHILL_VERTICAL_METERS_PER_HOUR = 2_000f
internal const val MAX_PHONE_GPX_DOWNHILL_VERTICAL_METERS_PER_HOUR = 3_000f

/** Converts the phone controls to the shared profile model used by Route Library and trip planning. */
internal fun PhoneMapGpxSettings.toTrailPacingConfig(
    points: List<TrailPoint>,
    generalSettings: PhoneGeneralSettings = PhoneGeneralSettings(),
): TrailPacingConfig {
    val routeDistanceMeters =
        points
            .zipWithNext()
            .filterNot { (_, to) -> to.startsNewSegment }
            .sumOf { (from, to) -> haversineDistanceMeters(from.location, to.location) }
    return toTrailPacingConfig(routeDistanceMeters, generalSettings.activityProfile)
}

/** The same for a route known only by its length. */
internal fun PhoneMapGpxSettings.toTrailPacingConfig(
    routeDistanceMeters: Double,
    activity: PhoneActivityProfile,
): TrailPacingConfig {
    val flatSpeed = flatSpeed(activity).toDouble()
    val adjustedFlatSpeed =
        if (staminaAdjustmentEnabled) {
            phoneStaminaAdjustedFlatSpeed(flatSpeed, routeDistanceMeters)
        } else {
            flatSpeed
        }
    return TrailPacingConfig(
        flatSpeedMetersPerSecond = adjustedFlatSpeed,
        uphillVerticalMetersPerHour =
            if (advancedEtaEnabled) {
                uphillVerticalMetersPerHour.toDouble()
            } else {
                DEFAULT_PHONE_GPX_UPHILL_VERTICAL_METERS_PER_HOUR.toDouble()
            },
        downhillVerticalMetersPerHour =
            if (advancedEtaEnabled) downhillVerticalMetersPerHour.toDouble() else 0.0,
    )
}

private fun phoneStaminaAdjustedFlatSpeed(
    flatSpeedMetersPerSecond: Double,
    routeDistanceMeters: Double,
): Double {
    if (routeDistanceMeters <= 0.0) return flatSpeedMetersPerSecond
    val estimatedHours = routeDistanceMeters / flatSpeedMetersPerSecond / 3_600.0
    val multiplier =
        when {
            estimatedHours <= 1.0 -> 1.0
            estimatedHours <= 3.0 -> 1.0 - (estimatedHours - 1.0) * 0.03 / 2.0
            estimatedHours <= 6.0 -> 0.97 - (estimatedHours - 3.0) * 0.04 / 3.0
            estimatedHours <= 10.0 -> 0.93 - (estimatedHours - 6.0) * 0.05 / 4.0
            else -> 0.85
        }
    return flatSpeedMetersPerSecond * multiplier
}
