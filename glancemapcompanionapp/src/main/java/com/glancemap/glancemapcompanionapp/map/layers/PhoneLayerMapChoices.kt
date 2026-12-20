package com.glancemap.glancemapcompanionapp.map.layers

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.render.isAerialImagery
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsLayerState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer

/** Which side of the map a slot or sheet edits: the base map (A) or the comparison layer (B). */
internal enum class LayerMapRole(
    val tag: String,
) {
    BASE("base"),
    COMPARISON("comparison"),
}

/** One entry in the map picker; [detail] is a warning or the selected offline map's theme, else empty. */
internal data class LayerMapChoice(
    val layer: PhoneMapComparisonLayer,
    val label: String,
    val detail: String = "",
)

private fun PhoneMapComparisonLayer.isNauticalMap(): Boolean {
    val online = this as? PhoneMapComparisonLayer.Online
    return online?.source == PhoneOnlineMapSource.OPEN_WATERS_SEAMAP
}

/** Preserve offline ordering while presenting online maps in the user's settings order. */
internal fun List<LayerMapChoice>.inOnlineSourceOrder(sources: List<PhoneOnlineMapSource>): List<LayerMapChoice> =
    sortedBy { choice ->
        when (val layer = choice.layer) {
            is PhoneMapComparisonLayer.Offline -> -1
            is PhoneMapComparisonLayer.Online -> sources.indexOf(layer.source).takeIf { it >= 0 } ?: Int.MAX_VALUE
        }
    }

/** Compare starts on the same offline map with another theme, else on the most recent other map. */
internal fun layerDefaultComparison(state: MapToolsLayerState): PhoneMapComparisonLayer? {
    val base = state.base.asComparisonLayer(state.baseOnlineSource)
    if (base is PhoneMapComparisonLayer.Offline && !base.map.isMbtiles) return base
    val options =
        comparisonLayerOptions(state.base, state.baseOnlineSource, state.offlineMaps, state.onlineSources)
            .filterNot { it == base }
    return phoneLayerQuickMaps(
        recentMapKeys = state.layerPreferences.recentMapKeys,
        offlineMaps = options.filterIsInstance<PhoneMapComparisonLayer.Offline>().map { it.map },
        onlineSources = options.filterIsInstance<PhoneMapComparisonLayer.Online>().map { it.source },
        limit = 1,
    ).firstOrNull()
}

/** No map is a base-only choice: the base picker (A) offers it, the Compare picker (B) never does. */
internal fun layerPickerOffersNoMap(role: LayerMapRole): Boolean = role == LayerMapRole.BASE

internal fun layerSelected(
    state: MapToolsLayerState,
    role: LayerMapRole,
): PhoneMapComparisonLayer? =
    when (role) {
        LayerMapRole.BASE -> state.base.asComparisonLayer(state.baseOnlineSource)
        LayerMapRole.COMPARISON -> state.comparison.layer
    }

@Composable
internal fun layerThemeSummary(
    state: MapToolsLayerState,
    role: LayerMapRole,
): String {
    val text = LocalResources.current
    return (if (role == LayerMapRole.BASE) state.baseThemeConfig else state.comparisonThemeConfig)
        .summary(text::getString)
}

/** Recent maps first; for B the base's own offline map becomes "same map, other theme". */
@Composable
internal fun layerMapChoices(
    state: MapToolsLayerState,
    role: LayerMapRole,
    limit: Int,
): List<LayerMapChoice> {
    val base = state.base.asComparisonLayer(state.baseOnlineSource)
    val selected = layerSelected(state, role)
    val sameMapLabel = stringResource(R.string.map_layer_same_map_theme)
    val themeSummary = layerThemeSummary(state, role)
    val imageryDetail = stringResource(R.string.map_layer_picker_imagery_date_unknown)
    val notForNavigation = stringResource(R.string.map_layer_picker_not_for_navigation)
    val layers =
        if (role == LayerMapRole.BASE) {
            phoneLayerQuickMaps(
                recentMapKeys = state.layerPreferences.recentMapKeys,
                offlineMaps = state.offlineMaps,
                onlineSources = state.onlineSources,
                limit = limit,
                pinnedFirst = base,
            )
        } else {
            val options =
                comparisonLayerOptions(state.base, state.baseOnlineSource, state.offlineMaps, state.onlineSources)
                    .filterNot { it == base }
            listOfNotNull((base as? PhoneMapComparisonLayer.Offline)?.takeUnless { it.map.isMbtiles }) +
                phoneLayerQuickMaps(
                    recentMapKeys = state.layerPreferences.recentMapKeys,
                    offlineMaps = options.filterIsInstance<PhoneMapComparisonLayer.Offline>().map { it.map },
                    onlineSources = options.filterIsInstance<PhoneMapComparisonLayer.Online>().map { it.source },
                    limit = (limit - 1).coerceAtLeast(1),
                    pinnedFirst = selected?.takeIf { it != base },
                )
        }
    return layers.map { layer ->
        val sameMap = role == LayerMapRole.COMPARISON && layer is PhoneMapComparisonLayer.Offline && layer == base
        LayerMapChoice(
            layer = layer,
            label = if (sameMap) sameMapLabel else comparisonLayerLabel(layer),
            detail =
                when {
                    layer.isNauticalMap() -> notForNavigation
                    layer == selected && layer is PhoneMapComparisonLayer.Offline && !layer.map.isMbtiles ->
                        themeSummary
                    layer is PhoneMapComparisonLayer.Online && layer.source.isAerialImagery() -> imageryDetail
                    else -> ""
                },
        )
    }
}

/** Offline file names without the extension and OpenAndroMaps suffix: "CapeVerde_oam.osm.map" → "Cape Verde". */
internal fun phoneOfflineMapFriendlyName(fileName: String): String {
    var name = fileName
    OFFLINE_MAP_NAME_SUFFIXES.forEach { suffix -> name = name.removeSuffix(suffix, ignoreCase = true) }
    val friendly =
        name
            .replace('_', ' ')
            .replace(CAMEL_CASE_BOUNDARY, "$1 $2")
            .replace(REPEATED_SPACES, " ")
            .trim()
    return friendly.ifBlank { fileName }
}

private fun String.removeSuffix(
    suffix: String,
    ignoreCase: Boolean,
): String = if (endsWith(suffix, ignoreCase)) dropLast(suffix.length) else this

private val OFFLINE_MAP_NAME_SUFFIXES = listOf(".map", ".mbtiles", ".osm", "_oam", "-oam", ".oam")
private val CAMEL_CASE_BOUNDARY = Regex("([a-z])([A-Z])")
private val REPEATED_SPACES = Regex("\\s+")

/** Which tab of the map picker is showing. */
internal enum class LayerPickerTab {
    OFFLINE,
    ONLINE,
}

/** Opens on the tab of the map already in this slot, or on the only tab that has maps. */
internal fun layerPickerInitialTab(
    selected: PhoneMapComparisonLayer?,
    offlineCount: Int,
): LayerPickerTab =
    when {
        selected is PhoneMapComparisonLayer.Offline -> LayerPickerTab.OFFLINE
        selected is PhoneMapComparisonLayer.Online -> LayerPickerTab.ONLINE
        offlineCount > 0 -> LayerPickerTab.OFFLINE
        else -> LayerPickerTab.ONLINE
    }

internal fun List<LayerMapChoice>.matchingLayerSearch(query: String): List<LayerMapChoice> =
    query.trim().takeIf(String::isNotEmpty)?.let { text -> filter { it.label.contains(text, ignoreCase = true) } }
        ?: this
