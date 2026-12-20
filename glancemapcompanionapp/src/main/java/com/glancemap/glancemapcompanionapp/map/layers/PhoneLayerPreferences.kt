package com.glancemap.glancemapcompanionapp.map.layers

import android.content.Context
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

/** Map display shortcuts the Layers panel can show; the order of [entries] is the default order. */
internal enum class PhoneLayerShortcut {
    ELEVATION,
    DISTANCE,
    LIVE_ROUTING,
    MEASURE,
    TERRAIN_3D,
    SLOPE,
    NIGHT,
    TILT,
    CONTOURS,
}

/** Which shortcuts the Layers panel shows, in which order, and which maps were used last. */
internal data class PhoneLayerPreferencesState(
    val visibleShortcuts: List<PhoneLayerShortcut> = PhoneLayerShortcut.entries,
    val recentMapKeys: List<String> = emptyList(),
    val measureHintSeen: Boolean = false,
) {
    val hiddenShortcuts: List<PhoneLayerShortcut>
        get() = PhoneLayerShortcut.entries.filterNot { it in visibleShortcuts }
}

/** The saved order is also written when nothing was rearranged, so a new default order is applied to it once. */
internal fun List<PhoneLayerShortcut>.inDefaultOrder(): List<PhoneLayerShortcut> = sortedBy { it.ordinal }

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

/** Moves the shortcut at [fromIndex] to [toIndex] within the visible list. */
internal fun List<PhoneLayerShortcut>.movedShortcut(
    fromIndex: Int,
    toIndex: Int,
): List<PhoneLayerShortcut> {
    if (fromIndex !in indices || toIndex !in indices || fromIndex == toIndex) return this
    return toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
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
    context: Context,
) {
    private val preferences =
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun load(): PhoneLayerPreferencesState {
        val visible =
            preferences
                .getString(KEY_VISIBLE_SHORTCUTS, null)
                ?.let(::parseShortcuts)
                ?.let { saved ->
                    val isCurrent = preferences.getInt(KEY_SHORTCUT_ORDER, 0) >= SHORTCUT_ORDER_VERSION
                    if (isCurrent) saved else saved.inDefaultOrder()
                }
                ?: PhoneLayerShortcut.entries
        val recent =
            preferences
                .getString(KEY_RECENT_MAPS, null)
                ?.split('\n')
                ?.filter(String::isNotBlank)
                .orEmpty()
        return PhoneLayerPreferencesState(
            visibleShortcuts = visible,
            recentMapKeys = recent,
            measureHintSeen = preferences.getBoolean(KEY_MEASURE_HINT_SEEN, false),
        )
    }

    fun save(state: PhoneLayerPreferencesState): PhoneLayerPreferencesState {
        preferences
            .edit()
            .putString(KEY_VISIBLE_SHORTCUTS, state.visibleShortcuts.joinToString(",") { it.name })
            .remove(LEGACY_KEY_LIVE_ROUTING_SHORTCUT_ADDED)
            .putInt(KEY_SHORTCUT_ORDER, SHORTCUT_ORDER_VERSION)
            .putString(KEY_RECENT_MAPS, state.recentMapKeys.joinToString("\n"))
            .putBoolean(KEY_MEASURE_HINT_SEEN, state.measureHintSeen)
            .apply()
        return state
    }

    /** Settings' Reset to defaults: every shortcut back, in the default order; recent maps and hints stay. */
    fun resetShortcuts() {
        preferences
            .edit()
            .remove(KEY_VISIBLE_SHORTCUTS)
            .remove(LEGACY_KEY_LIVE_ROUTING_SHORTCUT_ADDED)
            .remove(KEY_SHORTCUT_ORDER)
            .commit()
    }

    private fun parseShortcuts(value: String): List<PhoneLayerShortcut> =
        value
            .split(',')
            .mapNotNull { name -> PhoneLayerShortcut.entries.firstOrNull { it.name == name } }
            .distinct()

    private companion object {
        const val PREFERENCES_NAME = "phone_layer_panel"
        const val KEY_VISIBLE_SHORTCUTS = "visible_shortcuts"
        const val LEGACY_KEY_LIVE_ROUTING_SHORTCUT_ADDED = "live_routing_shortcut_added"
        const val KEY_SHORTCUT_ORDER = "shortcut_order"

        /** Raise when the default order changes, to apply it once to saved orders. */
        const val SHORTCUT_ORDER_VERSION = 1
        const val KEY_RECENT_MAPS = "recent_maps"
        const val KEY_MEASURE_HINT_SEEN = "measure_hint_seen"
    }
}

/** Saved Layers panel preferences, shared by the panel and the map so both see one state. */
@Stable
internal class PhoneLayerPreferencesHolder private constructor(
    private val store: PhoneLayerPreferences,
) {
    var state by mutableStateOf(store.load())
        private set

    fun update(preferences: PhoneLayerPreferencesState) {
        state = store.save(preferences)
    }

    fun markMeasureHintSeen() {
        if (!state.measureHintSeen) update(state.copy(measureHintSeen = true))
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
