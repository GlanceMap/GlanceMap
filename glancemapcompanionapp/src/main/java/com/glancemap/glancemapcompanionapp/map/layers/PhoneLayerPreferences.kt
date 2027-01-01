package com.glancemap.glancemapcompanionapp.map.layers

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer

/**
 * Map display shortcuts the Layers panel can show; the order of [entries] is the default order.
 * [addedInOrderVersion] is the saved-order version that first knew the shortcut, so older saved orders gain it;
 * the shortcuts from before versioned orders have 0. One that is [hiddenByDefault] waits in the tile editor.
 */
internal enum class PhoneLayerShortcut(
    val addedInOrderVersion: Int = 0,
    val hiddenByDefault: Boolean = false,
) {
    ELEVATION,
    DISTANCE,
    LIVE_ROUTING,
    MEASURE,
    TERRAIN_3D,
    HILLSHADE(addedInOrderVersion = 2),
    SLOPE(addedInOrderVersion = 3),
    NIGHT(hiddenByDefault = true),
    CONTOURS(hiddenByDefault = true),
    MAGNIFIER(addedInOrderVersion = 4),
}

/**
 * Tiles of the Overlays row, all fetched online, by the [id] of their [LayerOverlaySpec]; the order of [entries] is
 * the default order: names, 3D buildings, the tile overlays in [PhoneTileOverlay] order, the forecast (a shortcut
 * until order version 7), then rain radar, lightning, snow cover and heat hotspots. An overlay added later gets a
 * higher [addedInOrderVersion] and [OVERLAY_ORDER_VERSION] is raised, so saved orders gain it. One that is
 * [hiddenByDefault] waits in the tile editor.
 */
internal enum class PhoneLayerOverlay(
    val id: String,
    val addedInOrderVersion: Int = 1,
    /** The name in saved orders of the overlay this one replaced, whose place in the row it takes. */
    val formerName: String? = null,
    val hiddenByDefault: Boolean = false,
) {
    NAMES("names", addedInOrderVersion = 2),
    BUILDINGS_3D("buildings_3d", addedInOrderVersion = 3, hiddenByDefault = true),
    HIKING_ROUTES(PhoneTileOverlay.HIKING_ROUTES.id),
    WINTER_ROUTES(PhoneTileOverlay.WINTER_ROUTES.id),
    SKI_PISTES(PhoneTileOverlay.SKI_PISTES.id, hiddenByDefault = true),
    GPS_TRACES(PhoneTileOverlay.GPS_TRACES.id, hiddenByDefault = true),
    PARKS(PhoneTileOverlay.PARKS.id, formerName = "PROTECTED_AREAS_FR", hiddenByDefault = true),
    QUIET_ZONES(PhoneTileOverlay.QUIET_ZONES.id, formerName = "WILDLIFE_ZONES_CH", hiddenByDefault = true),
    SEAMARKS(PhoneTileOverlay.SEAMARKS.id, hiddenByDefault = true),
    FORECAST("forecast", addedInOrderVersion = 7),
    RADAR("radar"),
    LIGHTNING("lightning", addedInOrderVersion = 4),
    SNOW("snow", addedInOrderVersion = 6),
    HOTSPOTS("hotspots", hiddenByDefault = true),
}

/** The tiles a panel nobody has edited starts with; the others wait in the tile editor. */
internal val defaultLayerShortcuts: List<PhoneLayerShortcut> =
    PhoneLayerShortcut.entries.filterNot { it.hiddenByDefault }

internal val defaultLayerOverlays: List<PhoneLayerOverlay> =
    PhoneLayerOverlay.entries.filterNot { it.hiddenByDefault }

/** Which shortcuts and overlays the Layers panel shows, in which order, and which maps were used last. */
internal data class PhoneLayerPreferencesState(
    val visibleShortcuts: List<PhoneLayerShortcut> = defaultLayerShortcuts,
    val visibleOverlays: List<PhoneLayerOverlay> = defaultLayerOverlays,
    val recentMapKeys: List<String> = emptyList(),
    val measureHintSeen: Boolean = false,
    /** The one-time card saying that more tiles are available was read, or the tile editor was opened. */
    val hiddenTilesHintSeen: Boolean = false,
    /** The Overlays row was left open, with every tile in a grid. */
    val overlaysExpanded: Boolean = false,
    /** The Measure card was left with its drawing open. */
    val measureDrawingOpen: Boolean = false,
) {
    val hiddenShortcuts: List<PhoneLayerShortcut>
        get() = PhoneLayerShortcut.entries.filterNot { it in visibleShortcuts }

    val hiddenOverlays: List<PhoneLayerOverlay>
        get() = PhoneLayerOverlay.entries.filterNot { it in visibleOverlays }

    val hiddenTileCount: Int
        get() = hiddenShortcuts.size + hiddenOverlays.size
}

internal const val PHONE_LAYER_RECENT_MAP_LIMIT = 8

/** Stable key for a map choice, independent of an offline file's content revision. */
internal fun PhoneMapComparisonLayer.recentMapKey(): String =
    when (this) {
        is PhoneMapComparisonLayer.Online -> "online:${source.name}"
        is PhoneMapComparisonLayer.Offline -> "offline:${map.selectionIdentity}"
    }

/** Moves [key] to the front, keeping at most [PHONE_LAYER_RECENT_MAP_LIMIT] keys. */
internal fun List<String>.withRecentMap(key: String): List<String> {
    val others = filterNot { it == key }
    return (listOf(key) + others).take(PHONE_LAYER_RECENT_MAP_LIMIT)
}

/**
 * Maps for the quick-switch row: recently used maps that still exist, then installed offline maps
 * and online sources to fill the row on first use. [pinnedFirst] (the current selection) always leads.
 */
internal fun phoneLayerQuickMaps(
    recentMapKeys: List<String>,
    offlineMaps: List<PhoneOfflineMap>,
    onlineSources: List<PhoneOnlineMapSource>,
    limit: Int,
    pinnedFirst: PhoneMapComparisonLayer? = null,
): List<PhoneMapComparisonLayer> {
    val available =
        offlineMaps.map(PhoneMapComparisonLayer::Offline) + onlineSources.map(PhoneMapComparisonLayer::Online)
    val byKey = available.associateBy { it.recentMapKey() }
    val recent = recentMapKeys.mapNotNull(byKey::get)
    return (listOfNotNull(pinnedFirst) + recent + available)
        .distinctBy { it.recentMapKey() }
        .take(limit)
}

/** Measured shortcut grid: cell pitch in pixels (tile plus spacing), column count and tile count. */
internal data class PhoneLayerShortcutGrid(
    val cellWidthPx: Int,
    val cellHeightPx: Int,
    val columns: Int,
    val count: Int,
) {
    val isMeasured: Boolean
        get() = cellWidthPx > 0 && cellHeightPx > 0 && columns > 0 && count > 0
}

/** The grid cell a dragged shortcut would drop into, from its drag offset in whole cells. */
internal fun PhoneLayerShortcutGrid.dropIndex(
    fromIndex: Int,
    dragX: Float,
    dragY: Float,
): Int {
    if (fromIndex < 0 || !isMeasured) return fromIndex
    val column = (fromIndex % columns + Math.round(dragX / cellWidthPx)).coerceIn(0, columns - 1)
    val row = (fromIndex / columns + Math.round(dragY / cellHeightPx)).coerceAtLeast(0)
    return (row * columns + column).coerceIn(0, count - 1)
}

/** The slot a tile shows in while the tile at [from] is held over [to]: the tiles between them make room. */
internal fun heldShortcutSlot(
    index: Int,
    from: Int,
    to: Int,
): Int =
    when {
        index == from -> to
        index in (from + 1)..to -> index - 1
        index in to until from -> index + 1
        else -> index
    }

internal class PhoneLayerPreferences(
    private val preferences: SharedPreferences,
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE),
    )

    fun load(): PhoneLayerPreferencesState {
        val shortcutVersion = preferences.getInt(KEY_SHORTCUT_ORDER, 0)
        val visible =
            preferences
                .getString(KEY_VISIBLE_SHORTCUTS, null)
                ?.let { parseTiles(it) { name -> PhoneLayerShortcut.entries.firstOrNull { it.name == name } } }
                ?.upgradedShortcutOrder(shortcutVersion)
                ?.takeUnless { it.isUneditedFullOrder(shortcutVersion, PhoneLayerShortcut.entries) }
                ?: defaultLayerShortcuts
        val overlayVersion = preferences.getInt(KEY_OVERLAY_ORDER, 0)
        val overlays =
            preferences
                .getString(KEY_VISIBLE_OVERLAYS, null)
                ?.let { parseTiles(it, ::savedOverlay) }
                ?.upgradedOverlayOrder(overlayVersion)
                ?.takeUnless { it.isUneditedFullOrder(overlayVersion, PhoneLayerOverlay.entries) }
                ?: defaultLayerOverlays
        val recent =
            preferences
                .getString(KEY_RECENT_MAPS, null)
                ?.split('\n')
                ?.filter(String::isNotBlank)
                .orEmpty()
        return PhoneLayerPreferencesState(
            visibleShortcuts = visible,
            visibleOverlays = overlays,
            recentMapKeys = recent,
            measureHintSeen = preferences.getBoolean(KEY_MEASURE_HINT_SEEN, false),
            hiddenTilesHintSeen = preferences.getBoolean(KEY_HIDDEN_TILES_HINT_SEEN, false),
            overlaysExpanded = preferences.getBoolean(KEY_OVERLAYS_EXPANDED, false),
            measureDrawingOpen = preferences.getBoolean(KEY_MEASURE_DRAWING_OPEN, false),
        )
    }

    fun save(state: PhoneLayerPreferencesState): PhoneLayerPreferencesState {
        preferences
            .edit()
            .putString(KEY_VISIBLE_SHORTCUTS, state.visibleShortcuts.joinToString(",") { it.name })
            .remove(LEGACY_KEY_LIVE_ROUTING_SHORTCUT_ADDED)
            .putInt(KEY_SHORTCUT_ORDER, SHORTCUT_ORDER_VERSION)
            .putString(KEY_VISIBLE_OVERLAYS, state.visibleOverlays.joinToString(",") { it.name })
            .putInt(KEY_OVERLAY_ORDER, OVERLAY_ORDER_VERSION)
            .putString(KEY_RECENT_MAPS, state.recentMapKeys.joinToString("\n"))
            .putBoolean(KEY_MEASURE_HINT_SEEN, state.measureHintSeen)
            .putBoolean(KEY_HIDDEN_TILES_HINT_SEEN, state.hiddenTilesHintSeen)
            .putBoolean(KEY_OVERLAYS_EXPANDED, state.overlaysExpanded)
            .putBoolean(KEY_MEASURE_DRAWING_OPEN, state.measureDrawingOpen)
            .apply()
        return state
    }

    /** Settings' Reset to defaults: the default shortcuts and overlays, in the default order; recent maps stay. */
    fun resetTileOrders() {
        preferences
            .edit()
            .remove(KEY_VISIBLE_SHORTCUTS)
            .remove(LEGACY_KEY_LIVE_ROUTING_SHORTCUT_ADDED)
            .remove(KEY_SHORTCUT_ORDER)
            .remove(KEY_VISIBLE_OVERLAYS)
            .remove(KEY_OVERLAY_ORDER)
            .commit()
    }

    private fun <T : Enum<T>> parseTiles(
        value: String,
        tileNamed: (String) -> T?,
    ): List<T> = value.split(',').mapNotNull(tileNamed).distinct()

    private fun savedOverlay(name: String): PhoneLayerOverlay? {
        val overlays = PhoneLayerOverlay.entries
        return overlays.firstOrNull { it.name == name || it.formerName == name }
    }

    private companion object {
        const val PREFERENCES_NAME = "phone_layer_panel"
        const val KEY_VISIBLE_SHORTCUTS = "visible_shortcuts"
        const val LEGACY_KEY_LIVE_ROUTING_SHORTCUT_ADDED = "live_routing_shortcut_added"
        const val KEY_SHORTCUT_ORDER = "shortcut_order"
        const val KEY_VISIBLE_OVERLAYS = "visible_overlays"
        const val KEY_OVERLAY_ORDER = "overlay_order"
        const val KEY_RECENT_MAPS = "recent_maps"
        const val KEY_MEASURE_HINT_SEEN = "measure_hint_seen"
        const val KEY_HIDDEN_TILES_HINT_SEEN = "hidden_tiles_hint_seen"
        const val KEY_OVERLAYS_EXPANDED = "overlays_expanded"
        const val KEY_MEASURE_DRAWING_OPEN = "measure_drawing_open"
    }
}

/** Saved Layers panel preferences, shared by the panel and the map so both see one state. */
@Stable
internal class PhoneLayerPreferencesHolder private constructor(
    private val store: PhoneLayerPreferences,
) {
    var state by mutableStateOf(store.load())
        private set

    /** Layers settings asked for the tile editors; the panel opens them when it shows and clears this. */
    var tileEditRequested by mutableStateOf(false)

    fun update(preferences: PhoneLayerPreferencesState) {
        state = store.save(preferences)
    }

    fun markMeasureHintSeen() {
        if (!state.measureHintSeen) update(state.copy(measureHintSeen = true))
    }

    fun toggleMeasureDrawing() {
        update(state.copy(measureDrawingOpen = !state.measureDrawingOpen))
    }

    fun recordRecent(layers: List<PhoneMapComparisonLayer>) {
        // The last layer ends up first, so callers pass the comparison before the base.
        val recent = layers.fold(state.recentMapKeys) { keys, layer -> keys.withRecentMap(layer.recentMapKey()) }
        if (recent != state.recentMapKeys) update(state.copy(recentMapKeys = recent))
    }

    companion object {
        @Volatile private var instance: PhoneLayerPreferencesHolder? = null

        fun get(context: Context): PhoneLayerPreferencesHolder =
            instance ?: synchronized(this) {
                instance ?: PhoneLayerPreferencesHolder(PhoneLayerPreferences(context.applicationContext))
                    .also { instance = it }
            }
    }
}

@Composable
internal fun rememberPhoneLayerPreferences(): PhoneLayerPreferencesHolder {
    val context = LocalContext.current
    return remember(context) { PhoneLayerPreferencesHolder.get(context) }
}

/** Keeps the Layers panel's quick-switch row on the maps used last, wherever they were chosen. */
@Composable
internal fun PhoneLayerRecentMapsEffect(
    base: PhoneMapComparisonLayer?,
    comparison: PhoneMapComparisonLayer?,
) {
    val holder = rememberPhoneLayerPreferences()
    // No map (a null base) is not recorded, so the map used before it stays first in the quick-switch row.
    LaunchedEffect(holder, base?.recentMapKey(), comparison?.recentMapKey()) {
        holder.recordRecent(listOfNotNull(comparison, base))
    }
}
