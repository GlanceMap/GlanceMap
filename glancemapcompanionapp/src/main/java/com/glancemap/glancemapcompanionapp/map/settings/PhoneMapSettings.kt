package com.glancemap.glancemapcompanionapp.map.settings

import android.content.Context
import com.glancemap.glancemapcompanionapp.map.controls.PHONE_MAP_SCALE_STEPS_METERS
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapOrientation
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineDemSource
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.tools.DEFAULT_MAP_TOOL_PANEL_FRACTION
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelState
import com.glancemap.glancemapcompanionapp.map.tools.normalizedSizing
import kotlin.math.abs

private val DEFAULT_HIDDEN_ONLINE_MAP_SOURCES =
    setOf(
        PhoneOnlineMapSource.PLAN_IGN_V2,
        PhoneOnlineMapSource.IGN_ORTHOPHOTO,
        PhoneOnlineMapSource.SWISS_TOPO,
        PhoneOnlineMapSource.SWISS_IMAGE,
        PhoneOnlineMapSource.USGS_TOPO,
        PhoneOnlineMapSource.USGS_IMAGERY,
    )

internal enum class PhoneMapMarkerAnchor(
    val storageValue: String,
) {
    CENTER("CENTER"),
    LOWER("LOWER"),
    ;

    companion object {
        fun fromStorageValue(value: String?): PhoneMapMarkerAnchor =
            when (value) {
                LOWER.storageValue -> LOWER
                else -> CENTER
            }
    }
}

internal enum class PhoneMapNorthIndicatorMode(
    val storageValue: String,
) {
    ALWAYS("ALWAYS"),
    COMPASS_ONLY("COMPASS_ONLY"),
    NORTH_UP_ONLY("NORTH_UP_ONLY"),
    NEVER("NEVER"),
    ;

    companion object {
        fun fromStorageValue(value: String?): PhoneMapNorthIndicatorMode =
            when (value) {
                COMPASS_ONLY.storageValue -> COMPASS_ONLY
                NORTH_UP_ONLY.storageValue -> NORTH_UP_ONLY
                NEVER.storageValue -> NEVER
                else -> ALWAYS
            }
    }
}

/** North reference used by the phone compass and both map renderers. */
internal enum class PhoneMapNorthReferenceMode(
    val storageValue: String,
) {
    TRUE("TRUE"),
    MAGNETIC("MAGNETIC"),
    ;

    companion object {
        fun fromStorageValue(value: String?): PhoneMapNorthReferenceMode =
            entries
                .firstOrNull { mode -> mode.storageValue == value }
                ?: TRUE
    }
}

internal enum class PhoneMapMarkerStyle(
    val storageValue: String,
) {
    DOT("DOT"),
    TRIANGLE("TRIANGLE"),
    ;

    companion object {
        fun fromStorageValue(value: String?): PhoneMapMarkerStyle =
            when (value) {
                TRIANGLE.storageValue -> TRIANGLE
                else -> DOT
            }
    }
}

internal enum class PhoneMapZoomButtonsMode(
    val storageValue: String,
) {
    BOTH("BOTH"),
    HIDE_BOTH("HIDE_BOTH"),
    HIDE_PLUS("HIDE_PLUS"),
    ;

    companion object {
        fun fromStorageValue(value: String?): PhoneMapZoomButtonsMode =
            when (value) {
                HIDE_BOTH.storageValue -> HIDE_BOTH
                HIDE_PLUS.storageValue -> HIDE_PLUS
                else -> BOTH
            }
    }
}

/** Label sizes and scales match the watch. */
internal enum class PhoneMapLabelSize(
    val storageValue: String,
    val scale: Float,
) {
    SMALL("SMALL", 0.80f),
    DEFAULT("DEFAULT", 1f),
    LARGE("LARGE", 1.50f),
    EXTRA_LARGE("EXTRA_LARGE", 1.75f),
    ;

    companion object {
        fun fromStorageValue(value: String?): PhoneMapLabelSize = entries.find { it.storageValue == value } ?: DEFAULT
    }
}

/** Map controls the user can keep visible in fullscreen mode; like the watch, none are kept by default. */
internal enum class PhoneFullscreenControl {
    MENU,
    ZOOM,
    NORTH,
    MODE,
    TIME,
    METRICS,
    SEARCH,
}

/** Phone-side equivalent of the watch Maps settings that both phone renderers can honor. */
internal data class PhoneMapSettings(
    val markerAnchor: PhoneMapMarkerAnchor = PhoneMapMarkerAnchor.CENTER,
    val autoRecenterEnabled: Boolean = false,
    val autoRecenterDelaySeconds: Int = DEFAULT_PHONE_MAP_AUTO_RECENTER_DELAY_SECONDS,
    val northIndicatorMode: PhoneMapNorthIndicatorMode = PhoneMapNorthIndicatorMode.ALWAYS,
    val markerStyle: PhoneMapMarkerStyle = PhoneMapMarkerStyle.DOT,
    val zoomButtonsMode: PhoneMapZoomButtonsMode = PhoneMapZoomButtonsMode.BOTH,
    val tapToToggleToolbarEnabled: Boolean = false,
    val fullscreenVisibleControls: Set<PhoneFullscreenControl> = emptySet(),
    val fullscreenAutoEnabled: Boolean = false,
    val fullscreenAutoDelaySeconds: Int = DEFAULT_PHONE_MAP_FULLSCREEN_AUTO_DELAY_SECONDS,
    val mapLabelSize: PhoneMapLabelSize = PhoneMapLabelSize.DEFAULT,
    val showTimeOnMap: Boolean = false,
    /** A plain tap on a road, trail, peak or other named feature of an offline map opens its place card. */
    val offlineFeatureTapEnabled: Boolean = true,
    val mapTime24Hour: Boolean = true,
    val gpsAccuracyCircleEnabled: Boolean = false,
    val zoomDefaultScaleMeters: Int = DEFAULT_PHONE_MAP_ZOOM_DEFAULT_SCALE_METERS,
    val zoomMinScaleMeters: Int = DEFAULT_PHONE_MAP_ZOOM_MIN_SCALE_METERS,
    val zoomMaxScaleMeters: Int = DEFAULT_PHONE_MAP_ZOOM_MAX_SCALE_METERS,
    val liveElevationEnabled: Boolean = false,
    val liveDistanceEnabled: Boolean = false,
    val liveRoutingEnabled: Boolean = false,
    val distanceMeasurementEnabled: Boolean = false,
    val hillShadingEnabled: Boolean = false,
    val tiltedViewEnabled: Boolean = false,
    val onlineElevationEnabled: Boolean = true,
    val reliefOverlayEnabled: Boolean = false,
    val reliefOverlayOpacityPercent: Int = DEFAULT_PHONE_RELIEF_OVERLAY_OPACITY_PERCENT,
    val nightModeEnabled: Boolean = false,
    val northReferenceMode: PhoneMapNorthReferenceMode = PhoneMapNorthReferenceMode.TRUE,
    val demSource: PhoneOfflineDemSource = PhoneOfflineDemSource.DEFAULT,
    val terrain3dElevationColorsEnabled: Boolean = false,
    val terrain3dHikingThemeEnabled: Boolean = false,
    val terrain3dReliefStrengthPercent: Int = 0,
    val hiddenOnlineSources: Set<PhoneOnlineMapSource> = emptySet(),
    val onlineSourceOrder: List<PhoneOnlineMapSource> = PhoneOnlineMapSource.entries,
) {
    /** A tap hides or restores the controls; it always restores controls that are hidden. */
    fun tapTogglesFullscreen(controlsHidden: Boolean): Boolean = tapToToggleToolbarEnabled || controlsHidden

    /** Every control shows unless fullscreen is active and the user chose to hide it. */
    fun showsInFullscreen(
        control: PhoneFullscreenControl,
        fullscreenActive: Boolean,
    ): Boolean = !fullscreenActive || control in fullscreenVisibleControls

    val livePointerEnabled: Boolean
        get() = liveElevationEnabled || liveDistanceEnabled || liveRoutingEnabled

    fun normalized(): PhoneMapSettings {
        val farthestOut = nearestPhoneMapScaleStep(zoomMinScaleMeters)
        val closestIn = nearestPhoneMapScaleStep(zoomMaxScaleMeters)
        val orderedFarthestOut = maxOf(farthestOut, closestIn)
        val orderedClosestIn = minOf(farthestOut, closestIn)
        return copy(
            fullscreenAutoDelaySeconds =
                fullscreenAutoDelaySeconds.coerceIn(
                    MIN_PHONE_MAP_FULLSCREEN_AUTO_DELAY_SECONDS,
                    MAX_PHONE_MAP_FULLSCREEN_AUTO_DELAY_SECONDS,
                ),
            autoRecenterDelaySeconds =
                autoRecenterDelaySeconds.coerceIn(
                    MIN_PHONE_MAP_AUTO_RECENTER_DELAY_SECONDS,
                    MAX_PHONE_MAP_AUTO_RECENTER_DELAY_SECONDS,
                ),
            zoomDefaultScaleMeters =
                nearestPhoneMapScaleStep(zoomDefaultScaleMeters)
                    .coerceIn(orderedClosestIn, orderedFarthestOut),
            zoomMinScaleMeters = orderedFarthestOut,
            zoomMaxScaleMeters = orderedClosestIn,
            reliefOverlayOpacityPercent = reliefOverlayOpacityPercent.coerceIn(0, 100),
            terrain3dReliefStrengthPercent = terrain3dReliefStrengthPercent.coerceIn(0, 100),
            onlineSourceOrder = normalizePhoneOnlineSourceOrder(onlineSourceOrder),
        )
    }
}

internal fun normalizePhoneOnlineSourceOrder(order: List<PhoneOnlineMapSource>): List<PhoneOnlineMapSource> =
    (
        order +
            PhoneOnlineMapSource.entries
    ).distinct()

/**
 * Plan IGN v2 is hidden by default. Settings saved before that default hide it once; showing it
 * again afterwards is kept.
 */
internal fun phoneHiddenOnlineSourceNamesWithPlanIgnV2Default(
    savedNames: Set<String>,
    planIgnV2DefaultApplied: Boolean,
): Set<String> = if (planIgnV2DefaultApplied) savedNames else savedNames + PhoneOnlineMapSource.PLAN_IGN_V2.name

internal fun reorderPhoneOnlineSourceOrder(
    order: List<PhoneOnlineMapSource>,
    visibleSources: List<PhoneOnlineMapSource>,
    source: PhoneOnlineMapSource,
    targetIndex: Int,
): List<PhoneOnlineMapSource> {
    val normalizedOrder = normalizePhoneOnlineSourceOrder(order)
    val visible = visibleSources.toSet()
    val visibleOrder = normalizedOrder.filter { it in visible }
    val currentIndex = visibleOrder.indexOf(source)
    if (currentIndex < 0) return normalizedOrder

    val reorderedVisible = visibleOrder.toMutableList()
    reorderedVisible.add(targetIndex.coerceIn(visibleOrder.indices), reorderedVisible.removeAt(currentIndex))
    var nextVisibleIndex = 0
    return normalizedOrder.map { item ->
        if (item in visible) reorderedVisible[nextVisibleIndex++] else item
    }
}

internal class PhoneMapSettingsPreferences(
    context: Context,
) {
    private val preferences =
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun load(): PhoneMapSettings {
        val offlineFeatureTapEnabled = preferences.getBoolean(KEY_OFFLINE_FEATURE_TAP_ENABLED, true)
        return loadStored().copy(offlineFeatureTapEnabled = offlineFeatureTapEnabled)
    }

    @Suppress("LongMethod") // Preference keys are kept in one migration-safe read/write boundary.
    private fun loadStored(): PhoneMapSettings {
        val savedHiddenOnlineSourceNames =
            preferences
                .getStringSet(
                    KEY_HIDDEN_ONLINE_SOURCES,
                    DEFAULT_HIDDEN_ONLINE_MAP_SOURCES.map { it.name }.toSet(),
                ).orEmpty()
        val hiddenOnlineSourceNames =
            phoneHiddenOnlineSourceNamesWithPlanIgnV2Default(
                savedHiddenOnlineSourceNames,
                planIgnV2DefaultApplied = preferences.getBoolean(KEY_PLAN_IGN_V2_HIDDEN_DEFAULT_APPLIED, false),
            )
        val settings =
            PhoneMapSettings(
                markerAnchor =
                    PhoneMapMarkerAnchor.fromStorageValue(
                        preferences.getString(
                            KEY_MARKER_ANCHOR,
                            PhoneMapMarkerAnchor.CENTER.storageValue,
                        ),
                    ),
                autoRecenterEnabled = preferences.getBoolean(KEY_AUTO_RECENTER_ENABLED, false),
                autoRecenterDelaySeconds =
                    preferences.getInt(
                        KEY_AUTO_RECENTER_DELAY_SECONDS,
                        DEFAULT_PHONE_MAP_AUTO_RECENTER_DELAY_SECONDS,
                    ),
                northIndicatorMode =
                    PhoneMapNorthIndicatorMode.fromStorageValue(
                        preferences.getString(KEY_NORTH_INDICATOR_MODE, PhoneMapNorthIndicatorMode.ALWAYS.storageValue),
                    ),
                markerStyle =
                    PhoneMapMarkerStyle.fromStorageValue(
                        preferences.getString(KEY_MARKER_STYLE, PhoneMapMarkerStyle.DOT.storageValue),
                    ),
                zoomButtonsMode =
                    PhoneMapZoomButtonsMode.fromStorageValue(
                        preferences.getString(KEY_ZOOM_BUTTONS_MODE, PhoneMapZoomButtonsMode.BOTH.storageValue),
                    ),
                tapToToggleToolbarEnabled = preferences.getBoolean(KEY_TAP_TO_TOGGLE_TOOLBAR_ENABLED, false),
                fullscreenVisibleControls =
                    preferences
                        .getStringSet(KEY_FULLSCREEN_CONTROLS, null)
                        ?.let { saved -> PhoneFullscreenControl.entries.filterTo(mutableSetOf()) { it.name in saved } }
                        .orEmpty(),
                fullscreenAutoEnabled = preferences.getBoolean(KEY_FULLSCREEN_AUTO_ENABLED, false),
                fullscreenAutoDelaySeconds =
                    preferences.getInt(
                        KEY_FULLSCREEN_AUTO_DELAY_SECONDS,
                        DEFAULT_PHONE_MAP_FULLSCREEN_AUTO_DELAY_SECONDS,
                    ),
                mapLabelSize = PhoneMapLabelSize.fromStorageValue(preferences.getString(KEY_MAP_LABEL_SIZE, null)),
                gpsAccuracyCircleEnabled = preferences.getBoolean(KEY_GPS_ACCURACY_CIRCLE_ENABLED, false),
                showTimeOnMap = preferences.getBoolean(KEY_SHOW_TIME_ON_MAP, false),
                mapTime24Hour = preferences.getBoolean(KEY_MAP_TIME_24_HOUR, true),
                zoomDefaultScaleMeters =
                    preferences.getInt(
                        KEY_ZOOM_DEFAULT_SCALE_METERS,
                        DEFAULT_PHONE_MAP_ZOOM_DEFAULT_SCALE_METERS,
                    ),
                zoomMinScaleMeters =
                    preferences.getInt(
                        KEY_ZOOM_MIN_SCALE_METERS,
                        DEFAULT_PHONE_MAP_ZOOM_MIN_SCALE_METERS,
                    ),
                zoomMaxScaleMeters =
                    preferences.getInt(
                        KEY_ZOOM_MAX_SCALE_METERS,
                        DEFAULT_PHONE_MAP_ZOOM_MAX_SCALE_METERS,
                    ),
                liveElevationEnabled = preferences.getBoolean(KEY_LIVE_ELEVATION_ENABLED, false),
                liveDistanceEnabled = preferences.getBoolean(KEY_LIVE_DISTANCE_ENABLED, false),
                liveRoutingEnabled = preferences.getBoolean(KEY_LIVE_ROUTING_ENABLED, false),
                distanceMeasurementEnabled = preferences.getBoolean(KEY_DISTANCE_MEASUREMENT_ENABLED, false),
                hillShadingEnabled = preferences.getBoolean(KEY_HILL_SHADING_ENABLED, false),
                tiltedViewEnabled = preferences.getBoolean(KEY_TILTED_VIEW_ENABLED, false),
                onlineElevationEnabled = preferences.getBoolean(KEY_ONLINE_ELEVATION_ENABLED, true),
                reliefOverlayEnabled = preferences.getBoolean(KEY_RELIEF_OVERLAY_ENABLED, false),
                reliefOverlayOpacityPercent =
                    preferences.getInt(
                        KEY_RELIEF_OVERLAY_OPACITY_PERCENT,
                        DEFAULT_PHONE_RELIEF_OVERLAY_OPACITY_PERCENT,
                    ),
                nightModeEnabled = preferences.getBoolean(KEY_NIGHT_MODE_ENABLED, false),
                northReferenceMode =
                    PhoneMapNorthReferenceMode.fromStorageValue(
                        preferences.getString(
                            KEY_NORTH_REFERENCE_MODE,
                            PhoneMapNorthReferenceMode.TRUE.storageValue,
                        ),
                    ),
                demSource =
                    PhoneOfflineDemSource.fromId(
                        preferences.getString(KEY_DEM_SOURCE, PhoneOfflineDemSource.DEFAULT.id),
                    ),
                terrain3dElevationColorsEnabled = preferences.getBoolean(KEY_TERRAIN_3D_ELEVATION_COLORS, false),
                terrain3dHikingThemeEnabled = preferences.getBoolean(KEY_TERRAIN_3D_HIKING_THEME, false),
                terrain3dReliefStrengthPercent = preferences.getInt(KEY_TERRAIN_3D_RELIEF_STRENGTH, 0),
                hiddenOnlineSources =
                    PhoneOnlineMapSource.entries.filterTo(mutableSetOf()) { source ->
                        source.name in hiddenOnlineSourceNames
                    },
                onlineSourceOrder =
                    preferences
                        .getString(KEY_ONLINE_SOURCE_ORDER, null)
                        ?.split(',')
                        ?.mapNotNull { sourceName ->
                            PhoneOnlineMapSource.entries.firstOrNull { it.name == sourceName }
                        }.orEmpty(),
            ).normalized()
        save(settings)
        preferences.edit().putBoolean(KEY_PLAN_IGN_V2_HIDDEN_DEFAULT_APPLIED, true).apply()
        return settings
    }

    fun save(settings: PhoneMapSettings): PhoneMapSettings {
        val normalized = settings.normalized()
        preferences
            .edit()
            .putString(KEY_MARKER_ANCHOR, normalized.markerAnchor.storageValue)
            .putBoolean(KEY_AUTO_RECENTER_ENABLED, normalized.autoRecenterEnabled)
            .putInt(KEY_AUTO_RECENTER_DELAY_SECONDS, normalized.autoRecenterDelaySeconds)
            .putString(KEY_NORTH_INDICATOR_MODE, normalized.northIndicatorMode.storageValue)
            .putString(KEY_MARKER_STYLE, normalized.markerStyle.storageValue)
            .putString(KEY_ZOOM_BUTTONS_MODE, normalized.zoomButtonsMode.storageValue)
            .putBoolean(KEY_TAP_TO_TOGGLE_TOOLBAR_ENABLED, normalized.tapToToggleToolbarEnabled)
            .putStringSet(KEY_FULLSCREEN_CONTROLS, normalized.fullscreenVisibleControls.map { it.name }.toSet())
            .putBoolean(KEY_FULLSCREEN_AUTO_ENABLED, normalized.fullscreenAutoEnabled)
            .putInt(KEY_FULLSCREEN_AUTO_DELAY_SECONDS, normalized.fullscreenAutoDelaySeconds)
            .putString(KEY_MAP_LABEL_SIZE, normalized.mapLabelSize.storageValue)
            .putBoolean(KEY_SHOW_TIME_ON_MAP, normalized.showTimeOnMap)
            .putBoolean(KEY_OFFLINE_FEATURE_TAP_ENABLED, normalized.offlineFeatureTapEnabled)
            .putBoolean(KEY_MAP_TIME_24_HOUR, normalized.mapTime24Hour)
            .putBoolean(KEY_GPS_ACCURACY_CIRCLE_ENABLED, normalized.gpsAccuracyCircleEnabled)
            .putInt(KEY_ZOOM_DEFAULT_SCALE_METERS, normalized.zoomDefaultScaleMeters)
            .putInt(KEY_ZOOM_MIN_SCALE_METERS, normalized.zoomMinScaleMeters)
            .putInt(KEY_ZOOM_MAX_SCALE_METERS, normalized.zoomMaxScaleMeters)
            .putBoolean(KEY_LIVE_ELEVATION_ENABLED, normalized.liveElevationEnabled)
            .putBoolean(KEY_LIVE_DISTANCE_ENABLED, normalized.liveDistanceEnabled)
            .putBoolean(KEY_LIVE_ROUTING_ENABLED, normalized.liveRoutingEnabled)
            .putBoolean(KEY_DISTANCE_MEASUREMENT_ENABLED, normalized.distanceMeasurementEnabled)
            .putBoolean(KEY_HILL_SHADING_ENABLED, normalized.hillShadingEnabled)
            .putBoolean(KEY_TILTED_VIEW_ENABLED, normalized.tiltedViewEnabled)
            .putBoolean(KEY_ONLINE_ELEVATION_ENABLED, normalized.onlineElevationEnabled)
            .putBoolean(KEY_RELIEF_OVERLAY_ENABLED, normalized.reliefOverlayEnabled)
            .putInt(KEY_RELIEF_OVERLAY_OPACITY_PERCENT, normalized.reliefOverlayOpacityPercent)
            .putBoolean(KEY_NIGHT_MODE_ENABLED, normalized.nightModeEnabled)
            .putString(KEY_NORTH_REFERENCE_MODE, normalized.northReferenceMode.storageValue)
            .putString(KEY_DEM_SOURCE, normalized.demSource.id)
            .putBoolean(KEY_TERRAIN_3D_ELEVATION_COLORS, normalized.terrain3dElevationColorsEnabled)
            .putBoolean(KEY_TERRAIN_3D_HIKING_THEME, normalized.terrain3dHikingThemeEnabled)
            .putInt(KEY_TERRAIN_3D_RELIEF_STRENGTH, normalized.terrain3dReliefStrengthPercent)
            .putStringSet(KEY_HIDDEN_ONLINE_SOURCES, normalized.hiddenOnlineSources.map { it.name }.toSet())
            .putString(KEY_ONLINE_SOURCE_ORDER, normalized.onlineSourceOrder.joinToString(",") { it.name })
            .apply()
        return normalized
    }

    fun loadToolPanelSizing(): MapToolPanelState =
        MapToolPanelState(
            splitFraction = preferences.getFloat(KEY_TOOL_PANEL_FRACTION, DEFAULT_MAP_TOOL_PANEL_FRACTION),
        ).normalizedSizing()

    fun saveToolPanelSizing(state: MapToolPanelState) {
        val normalized = state.normalizedSizing()
        preferences.edit().putFloat(KEY_TOOL_PANEL_FRACTION, normalized.splitFraction).apply()
    }

    /** Whether the one-time hint about the toolbar resize grip was dismissed. */
    fun toolPanelGripHintSeen(): Boolean = preferences.getBoolean(KEY_TOOL_PANEL_GRIP_HINT_SEEN, false)

    fun markToolPanelGripHintSeen() {
        preferences.edit().putBoolean(KEY_TOOL_PANEL_GRIP_HINT_SEEN, true).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "phone_map_settings"
        const val KEY_TOOL_PANEL_GRIP_HINT_SEEN = "tool_panel_grip_hint_seen"
        const val KEY_TOOL_PANEL_FRACTION = "tool_panel_fraction"
        const val KEY_MARKER_ANCHOR = "marker_anchor"
        const val KEY_AUTO_RECENTER_ENABLED = "auto_recenter_enabled"
        const val KEY_AUTO_RECENTER_DELAY_SECONDS = "auto_recenter_delay_seconds"
        const val KEY_NORTH_INDICATOR_MODE = "north_indicator_mode"
        const val KEY_MARKER_STYLE = "marker_style"
        const val KEY_ZOOM_BUTTONS_MODE = "zoom_buttons_mode"
        const val KEY_TAP_TO_TOGGLE_TOOLBAR_ENABLED = "tap_to_toggle_toolbar_enabled"

        // A new key: the earlier default kept every control, but full screen now keeps none unless chosen.
        const val KEY_FULLSCREEN_CONTROLS = "fullscreen_visible_controls_v2"
        const val KEY_FULLSCREEN_AUTO_ENABLED = "fullscreen_auto_enabled"
        const val KEY_FULLSCREEN_AUTO_DELAY_SECONDS = "fullscreen_auto_delay_seconds"
        const val KEY_MAP_LABEL_SIZE = "map_label_size"
        const val KEY_SHOW_TIME_ON_MAP = "show_time_on_map"
        const val KEY_OFFLINE_FEATURE_TAP_ENABLED = "offline_feature_tap_enabled"
        const val KEY_MAP_TIME_24_HOUR = "map_time_24_hour"
        const val KEY_GPS_ACCURACY_CIRCLE_ENABLED = "gps_accuracy_circle_enabled"
        const val KEY_ZOOM_DEFAULT_SCALE_METERS = "zoom_default_scale_meters"
        const val KEY_ZOOM_MIN_SCALE_METERS = "zoom_min_scale_meters"
        const val KEY_ZOOM_MAX_SCALE_METERS = "zoom_max_scale_meters"
        const val KEY_LIVE_ELEVATION_ENABLED = "live_elevation_enabled"
        const val KEY_LIVE_DISTANCE_ENABLED = "live_distance_enabled"
        const val KEY_LIVE_ROUTING_ENABLED = "live_routing_enabled"
        const val KEY_DISTANCE_MEASUREMENT_ENABLED = "distance_measurement_enabled"
        const val KEY_HILL_SHADING_ENABLED = "hill_shading_enabled"
        const val KEY_TILTED_VIEW_ENABLED = "tilted_view_enabled"
        const val KEY_ONLINE_ELEVATION_ENABLED = "online_elevation_enabled"
        const val KEY_RELIEF_OVERLAY_ENABLED = "relief_overlay_enabled"
        const val KEY_RELIEF_OVERLAY_OPACITY_PERCENT = "relief_overlay_opacity_percent"
        const val KEY_NIGHT_MODE_ENABLED = "night_mode_enabled"
        const val KEY_NORTH_REFERENCE_MODE = "north_reference_mode"
        const val KEY_DEM_SOURCE = "dem_source"
        const val KEY_TERRAIN_3D_ELEVATION_COLORS = "terrain_3d_elevation_colors"
        const val KEY_TERRAIN_3D_HIKING_THEME = "terrain_3d_hiking_theme"
        const val KEY_TERRAIN_3D_RELIEF_STRENGTH = "terrain_3d_relief_strength_percent"
        const val KEY_HIDDEN_ONLINE_SOURCES = "hidden_online_sources"
        const val KEY_ONLINE_SOURCE_ORDER = "online_source_order"
        const val KEY_PLAN_IGN_V2_HIDDEN_DEFAULT_APPLIED = "plan_ign_v2_hidden_default_applied"
    }
}

private fun nearestPhoneMapScaleStep(value: Int): Int =
    PHONE_MAP_SCALE_STEPS_METERS.minByOrNull { step -> abs(step - value) }
        ?: DEFAULT_PHONE_MAP_ZOOM_DEFAULT_SCALE_METERS

internal const val DEFAULT_PHONE_MAP_AUTO_RECENTER_DELAY_SECONDS = 5

// The watch's full-screen auto mode range and default.
internal const val DEFAULT_PHONE_MAP_FULLSCREEN_AUTO_DELAY_SECONDS = 5
internal const val MIN_PHONE_MAP_FULLSCREEN_AUTO_DELAY_SECONDS = 1
internal const val MAX_PHONE_MAP_FULLSCREEN_AUTO_DELAY_SECONDS = 20
internal const val DEFAULT_PHONE_RELIEF_OVERLAY_OPACITY_PERCENT = 100
internal const val MIN_PHONE_MAP_AUTO_RECENTER_DELAY_SECONDS = 1
internal const val MAX_PHONE_MAP_AUTO_RECENTER_DELAY_SECONDS = 30
internal const val DEFAULT_PHONE_MAP_ZOOM_DEFAULT_SCALE_METERS = 250
internal const val DEFAULT_PHONE_MAP_ZOOM_MIN_SCALE_METERS = 5_000_000
internal const val DEFAULT_PHONE_MAP_ZOOM_MAX_SCALE_METERS = 1

internal fun PhoneMapNorthIndicatorMode.isVisibleFor(
    mapMode: PhoneMapMode,
    compassRenderable: Boolean,
): Boolean =
    when (this) {
        PhoneMapNorthIndicatorMode.ALWAYS -> true
        PhoneMapNorthIndicatorMode.COMPASS_ONLY ->
            compassRenderable && mapMode.orientation == PhoneMapOrientation.HEADING_UP
        PhoneMapNorthIndicatorMode.NORTH_UP_ONLY -> mapMode.orientation == PhoneMapOrientation.NORTH_UP
        PhoneMapNorthIndicatorMode.NEVER -> false
    }
