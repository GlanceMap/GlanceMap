package com.glancemap.glancemapcompanionapp.map.layers

import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelColumn
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsLayerState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer

/** The legend in the Layers panel: the theme of each map on screen, or a theme picked by hand, and its links. */
@Composable
internal fun PhoneMapLegendPanel(
    layer: MapToolsLayerState,
    onOpenGuide: () -> Unit,
) {
    val context = LocalContext.current
    val legend = rememberPhoneMapLegendState()
    val mapViews =
        phoneMapLegendViews(layer).map { view ->
            val themeLabel = view.themeId?.let { PhoneOfflineThemeCatalog.themeFor(it).label }
            val links =
                legend.sources
                    .firstOrNull { it.label == themeLabel }
                    ?.links
                    .orEmpty()
            view.label to ThemeLegendSource(label = view.sourceLabel, links = links)
        }
    var selectedViewIndex by rememberSaveable(mapViews.size) { mutableIntStateOf(0) }
    val effectiveThemeLegend = mapViews.getOrNull(selectedViewIndex)?.second ?: legend.selected
    MapToolPanelColumn {
        val intro = if (mapViews.isEmpty()) R.string.map_legend_intro else R.string.map_legend_selected_map_intro
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(intro),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onOpenGuide) {
                Icon(
                    Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = stringResource(R.string.common_quick_guide_content_description),
                )
            }
        }
        if (mapViews.isNotEmpty()) {
            MapLegendViewPicker(mapViews, selectedViewIndex) { selectedViewIndex = it }
            Text(effectiveThemeLegend.label, style = MaterialTheme.typography.titleSmall)
        } else {
            MapLegendThemeDropdown(legend)
        }
        MapLegendLinks(effectiveThemeLegend) { openCompanionUrl(context, it) }
    }
}

/** The base map, then the comparison map when one is shown, with the offline theme of each. */
@Composable
internal fun phoneMapLegendViews(layer: MapToolsLayerState): List<PhoneMapLegendView> {
    val resources = LocalResources.current
    val base = layer.base.asComparisonLayer(layer.baseOnlineSource)
    val baseLabel = stringResource(R.string.map_layer_base_source)
    val baseView =
        if (base == null) {
            PhoneMapLegendView(baseLabel, stringResource(R.string.map_layer_no_map), themeId = null)
        } else {
            legendView(
                label = baseLabel,
                layer = base,
                sourceLabel = comparisonLayerLabel(base),
                themeSummary = layer.baseThemeConfig.summary(resources::getString),
                themeId = layer.baseThemeConfig.themeId,
            )
        }
    val comparisonLabel = stringResource(R.string.map_layer_comparison)
    val comparisonView =
        layer.comparison.layer?.let { comparison ->
            legendView(
                label = comparisonLabel,
                layer = comparison,
                sourceLabel = comparisonLayerLabel(comparison),
                themeSummary = layer.comparisonThemeConfig.summary(resources::getString),
                themeId = layer.comparisonThemeConfig.themeId,
            )
        }
    return listOfNotNull(baseView, comparisonView)
}

private fun legendView(
    label: String,
    layer: PhoneMapComparisonLayer,
    sourceLabel: String,
    themeSummary: String,
    themeId: String,
): PhoneMapLegendView {
    val offline = layer is PhoneMapComparisonLayer.Offline && !layer.map.isMbtiles
    return PhoneMapLegendView(
        label = label,
        sourceLabel = if (offline) themeSummary else sourceLabel,
        themeId = themeId.takeIf { offline },
    )
}
