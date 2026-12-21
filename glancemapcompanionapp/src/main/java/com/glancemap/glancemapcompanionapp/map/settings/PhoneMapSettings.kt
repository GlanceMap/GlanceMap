package com.glancemap.glancemapcompanionapp.map.settings

import android.content.Context
import android.content.SharedPreferences
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapOrientation
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineDemSource
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.tools.DEFAULT_MAP_TOOL_PANEL_FRACTION
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelState
import com.glancemap.glancemapcompanionapp.map.tools.normalizedSizing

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

    /** The dot without the compass direction cone. */
    DOT_ONLY("DOT_ONLY"),
    TRIANGLE("TRIANGLE"),
    ;

    companion object {
        fun fromStorageValue(value: String?): PhoneMapMarkerStyle =
            when (value) {
                DOT_ONLY.storageValue -> DOT_ONLY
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
    HIDE_MINUS("HIDE_MINUS"),
    ;

    companion object {
        fun fromStorageValue(value: String?): PhoneMapZoomButtonsMode =
            when (value) {
                HIDE_BOTH.storageValue -> HIDE_BOTH
                HIDE_PLUS.storageValue -> HIDE_PLUS
                HIDE_MINUS.storageValue -> HIDE_MINUS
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

/** Map controls the user can keep visible in fullscreen mode; only the centre/mode button is kept by default. */
internal enum class PhoneFullscreenControl {
    MENU,
    ZOOM,
    NORTH,
    MODE,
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
    /** The bottom bar shows its icons without labels, in a lower bar. */
    val toolbarIconsOnly: Boolean = false,
    val fullscreenVisibleControls: Set<PhoneFullscreenControl> = DEFAULT_PHONE_FULLSCREEN_VISIBLE_CONTROLS,
    /** While on, the map's full-screen button also shows outside full screen, so its long press can end it. */
    val fullscreenAutoEnabled: Boolean = false,
    val fullscreenAutoDelaySeconds: Int = DEFAULT_PHONE_MAP_FULLSCREEN_AUTO_DELAY_SECONDS,
    val mapLabelSize: PhoneMapLabelSize = PhoneMapLabelSize.DEFAULT,
    /** A plain tap on a road, trail, peak or other named feature of an offline map opens its place card. */
    val offlineFeatureTapEnabled: Boolean = true,
    /** Experimental: offline (Mapsforge) maps draw names in a separate layer that stays upright when rotated. */
    val offlineUprightLabelsEnabled: Boolean = false,
    val gpsAccuracyCircleEnabled: Boolean = false,
    val liveElevationEnabled: Boolean = false,
    val liveDistanceEnabled: Boolean = false,
    val liveRoutingEnabled: Boolean = false,
    val distanceMeasurementEnabled: Boolean = false,
    val hillShadingEnabled: Boolean = false,
    val tiltedViewEnabled: Boolean = false,
    val onlineElevationEnabled: Boolean = true,
    val reliefOverlayEnabled: Boolean = false,
    /** Contour lines and hill shading made from elevation data, on vector MBTiles maps. */
    val contoursEnabled: Boolean = true,
    val nightModeEnabled: Boolean = false,
    val northReferenceMode: PhoneMapNorthReferenceMode = PhoneMapNorthReferenceMode.TRUE,
    val demSource: PhoneOfflineDemSource = PhoneOfflineDemSource.DEFAULT,
    val terrain3dHikingThemeEnabled: Boolean = false,
    val terrain3dReliefStrengthPercent: Int = DEFAULT_PHONE_TERRAIN_3D_RELIEF_PERCENT,
    val hiddenOnlineSources: Set<PhoneOnlineMapSource> = emptySet(),
    val onlineSourceOrder: List<PhoneOnlineMapSource> = PhoneOnlineMapSource.entries,
) {
    /** Every control shows unless fullscreen is active and the user chose to hide it. */
    fun showsInFullscreen(
        control: PhoneFullscreenControl,
        fullscreenActive: Boolean,
    ): Boolean = !fullscreenActive || control in fullscreenVisibleControls

    val livePointerEnabled: Boolean
        get() = liveElevationEnabled || liveDistanceEnabled || liveRoutingEnabled

    fun normalized(): PhoneMapSettings =
        copy(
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
            terrain3dReliefStrengthPercent = terrain3dReliefStrengthPercent.coerceIn(0, 100),
            onlineSourceOrder = normalizePhoneOnlineSourceOrder(onlineSourceOrder),
        )
}

/**
 * The picker order every install saved before maps were grouped worldwide first, then by country. Loading
 * always saves the normalized order, so a saved list equal to this one was never rearranged by the user and
 * moves to the current default order; any other saved order is kept, with new maps appended.
 */
internal val LEGACY_DEFAULT_ONLINE_SOURCE_ORDER =
    listOf(
        "OPEN_TOPO",
        "OPEN_STREET_MAP",
        "OPEN_FREE_MAP",
        "CYCLOSM",
        "ESRI_WORLD_IMAGERY",
        "BKG_TOPPLUS_OPEN",
        "PLAN_IGN_V2",
        "TRACESTRACK_TOPO",
        "SATELLITE",
        "IGN_ORTHOPHOTO",
        "SWISS_TOPO",
        "SWISS_IMAGE",
        "USGS_TOPO",
        "USGS_IMAGERY",
        "OPEN_WATERS_SEAMAP",
    )

/** The saved picker order before normalization; an untouched legacy default yields the current default. */
internal fun parsePhoneOnlineSourceOrder(saved: String?): List<PhoneOnlineMapSource> =
    saved
        ?.split(',')
        ?.takeUnless { it == LEGACY_DEFAULT_ONLINE_SOURCE_ORDER }
        ?.mapNotNull { sourceName -> PhoneOnlineMapSource.entries.firstOrNull { it.name == sourceName } }
        .orEmpty()

internal fun normalizePhoneOnlineSourceOrder(order: List<PhoneOnlineMapSource>): List<PhoneOnlineMapSource> =
    (
        order +
            PhoneOnlineMapSource.entries
    ).distinct()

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
    private val preferences: SharedPreferences,
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE),
    )

    fun load(): PhoneMapSettings {
        // loadStored saves its own result without these keys, so read them first and save them back with it.
        val offlineFeatureTapEnabled = preferences.getBoolean(KEY_OFFLINE_FEATURE_TAP_ENABLED, true)
        val offlineUprightLabelsEnabled = preferences.getBoolean(KEY_OFFLINE_UPRIGHT_LABELS_ENABLED, false)
        val toolbarIconsOnly = loadToolbarIconsOnly()
        return save(
            loadStored().copy(
                offlineFeatureTapEnabled = offlineFeatureTapEnabled,
                offlineUprightLabelsEnabled = offlineUprightLabelsEnabled,
                toolbarIconsOnly = toolbarIconsOnly,
            ),
        )
    }

    fun loadToolbarIconsOnly(): Boolean = preferences.getBoolean(KEY_TOOLBAR_ICONS_ONLY, false)

    /** Calls [onChange] with the new value whenever the icons-only setting is saved; returns how to stop. */
    fun observeToolbarIconsOnly(onChange: (Boolean) -> Unit): () -> Unit {
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == KEY_TOOLBAR_ICONS_ONLY || key == null) onChange(loadToolbarIconsOnly())
            }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        return { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    @Suppress("LongMethod") // Preference keys are kept in one migration-safe read/write boundary.
    private fun loadStored(): PhoneMapSettings {
        val hiddenOnlineSourceNames =
            preferences
                .getStringSet(
                    KEY_HIDDEN_ONLINE_SOURCES,
                    DEFAULT_HIDDEN_ONLINE_MAP_SOURCES.map { it.name }.toSet(),
                ).orEmpty()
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
                fullscreenVisibleControls = loadFullscreenVisibleControls(),
                fullscreenAutoEnabled = preferences.getBoolean(KEY_FULLSCREEN_AUTO_ENABLED, false),
                fullscreenAutoDelaySeconds =
                    preferences.getInt(
                        KEY_FULLSCREEN_AUTO_DELAY_SECONDS,
                        DEFAULT_PHONE_MAP_FULLSCREEN_AUTO_DELAY_SECONDS,
                    ),
                mapLabelSize = PhoneMapLabelSize.fromStorageValue(preferences.getString(KEY_MAP_LABEL_SIZE, null)),
                gpsAccuracyCircleEnabled = preferences.getBoolean(KEY_GPS_ACCURACY_CIRCLE_ENABLED, false),
                liveElevationEnabled = preferences.getBoolean(KEY_LIVE_ELEVATION_ENABLED, false),
                liveDistanceEnabled = preferences.getBoolean(KEY_LIVE_DISTANCE_ENABLED, false),
                liveRoutingEnabled = preferences.getBoolean(KEY_LIVE_ROUTING_ENABLED, false),
                distanceMeasurementEnabled = preferences.getBoolean(KEY_DISTANCE_MEASUREMENT_ENABLED, false),
                hillShadingEnabled = preferences.getBoolean(KEY_HILL_SHADING_ENABLED, false),
                tiltedViewEnabled = preferences.getBoolean(KEY_TILTED_VIEW_ENABLED, false),
                onlineElevationEnabled = preferences.getBoolean(KEY_ONLINE_ELEVATION_ENABLED, true),
                reliefOverlayEnabled = preferences.getBoolean(KEY_RELIEF_OVERLAY_ENABLED, false),
                contoursEnabled = preferences.getBoolean(KEY_CONTOURS_ENABLED, true),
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
                terrain3dHikingThemeEnabled = preferences.getBoolean(KEY_TERRAIN_3D_HIKING_THEME, false),
                terrain3dReliefStrengthPercent = preferences.reliefPercent(KEY_RELIEF_V2, KEY_RELIEF_V1),
                hiddenOnlineSources =
                    PhoneOnlineMapSource.entries.filterTo(mutableSetOf()) { source ->
                        source.name in hiddenOnlineSourceNames
                    },
                onlineSourceOrder = parsePhoneOnlineSourceOrder(preferences.getString(KEY_ONLINE_SOURCE_ORDER, null)),
            ).normalized()
        save(settings)
        return settings
    }

    /**
     * Controls saved before the centre/mode button was kept by default (under the previous key) gain it, since that
     * list could not tell a cleared switch from the old default.
     */
    private fun loadFullscreenVisibleControls(): Set<PhoneFullscreenControl> {
        fun parse(saved: Set<String>) = PhoneFullscreenControl.entries.filterTo(mutableSetOf()) { it.name in saved }
        preferences.getStringSet(KEY_FULLSCREEN_CONTROLS, null)?.let { return parse(it) }
        val previous = preferences.getStringSet(KEY_FULLSCREEN_CONTROLS_V2, null)
        return previous?.let { parse(it) + PhoneFullscreenControl.MODE } ?: DEFAULT_PHONE_FULLSCREEN_VISIBLE_CONTROLS
    }

    fun save(settings: PhoneMapSettings): PhoneMapSettings {
        val normalized = settings.normalized()
        preferences
            .edit()
            .apply { LEGACY_KEYS.forEach(::remove) }
            .putString(KEY_MARKER_ANCHOR, normalized.markerAnchor.storageValue)
            .putBoolean(KEY_AUTO_RECENTER_ENABLED, normalized.autoRecenterEnabled)
            .putInt(KEY_AUTO_RECENTER_DELAY_SECONDS, normalized.autoRecenterDelaySeconds)
            .putString(KEY_NORTH_INDICATOR_MODE, normalized.northIndicatorMode.storageValue)
            .putString(KEY_MARKER_STYLE, normalized.markerStyle.storageValue)
            .putString(KEY_ZOOM_BUTTONS_MODE, normalized.zoomButtonsMode.storageValue)
            .putBoolean(KEY_TOOLBAR_ICONS_ONLY, normalized.toolbarIconsOnly)
            .putStringSet(KEY_FULLSCREEN_CONTROLS, normalized.fullscreenVisibleControls.map { it.name }.toSet())
            .putBoolean(KEY_FULLSCREEN_AUTO_ENABLED, normalized.fullscreenAutoEnabled)
            .putInt(KEY_FULLSCREEN_AUTO_DELAY_SECONDS, normalized.fullscreenAutoDelaySeconds)
            .putString(KEY_MAP_LABEL_SIZE, normalized.mapLabelSize.storageValue)
            .putBoolean(KEY_OFFLINE_FEATURE_TAP_ENABLED, normalized.offlineFeatureTapEnabled)
            .putBoolean(KEY_OFFLINE_UPRIGHT_LABELS_ENABLED, normalized.offlineUprightLabelsEnabled)
            .putBoolean(KEY_GPS_ACCURACY_CIRCLE_ENABLED, normalized.gpsAccuracyCircleEnabled)
            .putBoolean(KEY_LIVE_ELEVATION_ENABLED, normalized.liveElevationEnabled)
            .putBoolean(KEY_LIVE_DISTANCE_ENABLED, normalized.liveDistanceEnabled)
            .putBoolean(KEY_LIVE_ROUTING_ENABLED, normalized.liveRoutingEnabled)
            .putBoolean(KEY_DISTANCE_MEASUREMENT_ENABLED, normalized.distanceMeasurementEnabled)
            .putBoolean(KEY_HILL_SHADING_ENABLED, normalized.hillShadingEnabled)
            .putBoolean(KEY_TILTED_VIEW_ENABLED, normalized.tiltedViewEnabled)
            .putBoolean(KEY_ONLINE_ELEVATION_ENABLED, normalized.onlineElevationEnabled)
            .putBoolean(KEY_RELIEF_OVERLAY_ENABLED, normalized.reliefOverlayEnabled)
            .putBoolean(KEY_CONTOURS_ENABLED, normalized.contoursEnabled)
            .putBoolean(KEY_NIGHT_MODE_ENABLED, normalized.nightModeEnabled)
            .putString(KEY_NORTH_REFERENCE_MODE, normalized.northReferenceMode.storageValue)
            .putString(KEY_DEM_SOURCE, normalized.demSource.id)
            .putBoolean(KEY_TERRAIN_3D_HIKING_THEME, normalized.terrain3dHikingThemeEnabled)
            .putInt(KEY_RELIEF_V2, normalized.terrain3dReliefStrengthPercent)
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
        const val KEY_TOOLBAR_ICONS_ONLY = "toolbar_icons_only"

        // A new key: the centre/mode button became a default; the previous list is migrated on load.
        const val KEY_FULLSCREEN_CONTROLS = "fullscreen_visible_controls_v3"
        const val KEY_FULLSCREEN_CONTROLS_V2 = "fullscreen_visible_controls_v2"
        const val KEY_FULLSCREEN_AUTO_ENABLED = "fullscreen_auto_enabled"
        const val KEY_FULLSCREEN_AUTO_DELAY_SECONDS = "fullscreen_auto_delay_seconds"
        const val KEY_MAP_LABEL_SIZE = "map_label_size"
        const val KEY_OFFLINE_FEATURE_TAP_ENABLED = "offline_feature_tap_enabled"
        const val KEY_OFFLINE_UPRIGHT_LABELS_ENABLED = "offline_upright_labels_enabled"
        const val KEY_GPS_ACCURACY_CIRCLE_ENABLED = "gps_accuracy_circle_enabled"
        const val KEY_LIVE_ELEVATION_ENABLED = "live_elevation_enabled"
        const val KEY_LIVE_DISTANCE_ENABLED = "live_distance_enabled"
        const val KEY_LIVE_ROUTING_ENABLED = "live_routing_enabled"
        const val KEY_DISTANCE_MEASUREMENT_ENABLED = "distance_measurement_enabled"
        const val KEY_HILL_SHADING_ENABLED = "hill_shading_enabled"
        const val KEY_TILTED_VIEW_ENABLED = "tilted_view_enabled"
        const val KEY_ONLINE_ELEVATION_ENABLED = "online_elevation_enabled"
        const val KEY_RELIEF_OVERLAY_ENABLED = "relief_overlay_enabled"
        const val KEY_CONTOURS_ENABLED = "contours_enabled"
        const val KEY_NIGHT_MODE_ENABLED = "night_mode_enabled"
        const val KEY_NORTH_REFERENCE_MODE = "north_reference_mode"
        const val KEY_DEM_SOURCE = "dem_source"
        const val KEY_TERRAIN_3D_HIKING_THEME = "terrain_3d_hiking_theme"

        // A new key: relief became on by default; the previous value is migrated on load.
        const val KEY_RELIEF_V2 = "terrain_3d_relief_strength_percent_v2"
        const val KEY_RELIEF_V1 = "terrain_3d_relief_strength_percent"
        const val KEY_HIDDEN_ONLINE_SOURCES = "hidden_online_sources"
        const val KEY_ONLINE_SOURCE_ORDER = "online_source_order"

        /** Keys of removed settings and one-time upgrades; load() saves once, which clears them. */
        val LEGACY_KEYS =
            listOf(
                "fullscreen_visible_controls",
                KEY_FULLSCREEN_CONTROLS_V2,
                // "Tap map to hide toolbar" and the Layers header's show/hide of the map button were removed.
                "tap_to_toggle_toolbar_enabled",
                "fullscreen_button_enabled",
                "zoom_default_scale_meters",
                "zoom_min_scale_meters",
                "zoom_max_scale_meters",
                "relief_overlay_opacity_percent",
                "plan_ign_v2_hidden_default_applied",
                // 3D elevation colours were removed.
                "terrain_3d_elevation_colors",
                KEY_RELIEF_V1,
            )
    }
}

private fun SharedPreferences.reliefPercent(
    key: String,
    legacyKey: String,
): Int {
    fun stored(name: String): Int? = if (contains(name)) getInt(name, 0) else null
    return phoneTerrain3dReliefPercent(stored = stored(key), legacy = stored(legacyKey))
}

/** 3D relief shading starts at half strength; 50% matches the shading used before the setting existed. */
internal const val DEFAULT_PHONE_TERRAIN_3D_RELIEF_PERCENT = 50

/**
 * The saved relief strength, or the default when none was saved. The first key was written on every load with a
 * default of 0, so its 0 cannot tell "turned off" from "never touched" and takes the new default; any other value
 * was chosen on the slider and is kept.
 */
internal fun phoneTerrain3dReliefPercent(
    stored: Int?,
    legacy: Int?,
): Int = stored ?: legacy?.takeIf { it > 0 } ?: DEFAULT_PHONE_TERRAIN_3D_RELIEF_PERCENT

internal const val DEFAULT_PHONE_MAP_AUTO_RECENTER_DELAY_SECONDS = 5

// The watch's full-screen auto mode range and default.
internal const val DEFAULT_PHONE_MAP_FULLSCREEN_AUTO_DELAY_SECONDS = 5
internal val DEFAULT_PHONE_FULLSCREEN_VISIBLE_CONTROLS: Set<PhoneFullscreenControl> = setOf(PhoneFullscreenControl.MODE)
internal const val MIN_PHONE_MAP_FULLSCREEN_AUTO_DELAY_SECONDS = 1
internal const val MAX_PHONE_MAP_FULLSCREEN_AUTO_DELAY_SECONDS = 20
internal const val PHONE_RELIEF_OVERLAY_OPACITY_PERCENT = 100
internal const val MIN_PHONE_MAP_AUTO_RECENTER_DELAY_SECONDS = 1
internal const val MAX_PHONE_MAP_AUTO_RECENTER_DELAY_SECONDS = 30

// Map scale bar lengths: where a centred map starts, and how far out and in it zooms.
internal const val PHONE_MAP_DEFAULT_SCALE_METERS = 250
internal const val PHONE_MAP_FARTHEST_SCALE_METERS = 5_000_000
internal const val PHONE_MAP_CLOSEST_SCALE_METERS = 1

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
