package com.glancemap.glancemapcompanionapp.map

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** Which side of the map a chip row or sheet edits: the base map (A) or the comparison layer (B). */
internal enum class LayerMapRole(
    val tag: String,
) {
    BASE("base"),
    COMPARISON("comparison"),
}

/** One entry in a map chip row or the full map picker. */
internal data class LayerMapChoice(
    val layer: PhoneMapComparisonLayer,
    val label: String,
    val detail: String,
)

/** Compare starts on the same offline map with another theme, else on the most recent other map. */
internal fun layerDefaultComparison(state: MapToolsLayerState): PhoneMapComparisonLayer? {
    val base = state.base.asComparisonLayer(state.baseOnlineSource)
    if (base is PhoneMapComparisonLayer.Offline) return base
    val options = comparisonLayerOptions(state.base, state.baseOnlineSource, state.offlineMaps, state.onlineSources)
    return phoneLayerQuickMaps(
        recentMapKeys = state.layerPreferences.recentMapKeys,
        offlineMaps = options.filterIsInstance<PhoneMapComparisonLayer.Offline>().map { it.map },
        onlineSources = options.filterIsInstance<PhoneMapComparisonLayer.Online>().map { it.source },
        limit = 1,
    ).firstOrNull()
}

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
    val onlineLabel = stringResource(R.string.map_layer_group_online)
    val offlineLabel = stringResource(R.string.map_layer_group_offline)
    val sameMapLabel = stringResource(R.string.map_layer_same_map_theme)
    val themeSummary = layerThemeSummary(state, role)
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
            listOfNotNull(base as? PhoneMapComparisonLayer.Offline) +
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
                    layer == selected && layer is PhoneMapComparisonLayer.Offline -> themeSummary
                    layer is PhoneMapComparisonLayer.Offline -> offlineLabel
                    else -> onlineLabel
                },
        )
    }
}

internal const val LAYER_GROUP_OFFLINE = "offline"
internal const val LAYER_GROUP_ONLINE = "online"

/** Position of the selected chip among the row's items (group labels count as items). */
internal fun layerMapRowItemIndex(
    offline: List<LayerMapChoice>,
    online: List<LayerMapChoice>,
    selectedKey: String?,
): Int {
    var index = 0
    listOf(offline, online).filter { it.isNotEmpty() }.forEach { group ->
        index++ // the group label
        group.forEach { choice ->
            if (choice.layer.recentMapKey() == selectedKey) return index
            index++
        }
    }
    return -1
}

/** Small "Offline" / "Online" marker that starts each group of chips in the row. */
@Composable
internal fun layerMapGroupLabel(
    group: String,
    label: String,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(48.dp).testTag("layer-map-group-$group").semantics { heading() },
    ) {
        Icon(
            if (group == LAYER_GROUP_OFFLINE) Icons.Filled.DownloadForOffline else Icons.Filled.Cloud,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
