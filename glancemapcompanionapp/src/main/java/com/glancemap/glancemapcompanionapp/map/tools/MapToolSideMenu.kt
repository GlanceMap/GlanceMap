package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.layout.CompanionWidthClass
import com.glancemap.glancemapcompanionapp.layout.LocalCompanionLayoutContext
import com.glancemap.glancemapcompanionapp.map.MapNewActionStrip
import com.glancemap.glancemapcompanionapp.map.MapNewBarItem
import com.glancemap.glancemapcompanionapp.map.recording.rememberPhoneRecordingStartAction
import kotlin.math.roundToInt

// Wide windows (an unfolded foldable, a tablet, a phone in landscape) show the tool bar as a menu down the start
// edge: menu, then the open panel, then the map. The menu never moves and a full panel never covers it.

internal fun mapToolSideMenuWidth(iconsOnly: Boolean): Dp = if (iconsOnly) 64.dp else 80.dp

private val mapToolSideMenuItemHeight = 56.dp

/** Whether the map tools use the side menu instead of the bottom bar. */
@Composable
internal fun mapToolsUseSideMenu(): Boolean {
    val widthClass = LocalCompanionLayoutContext.current.widthClass
    return widthClass != CompanionWidthClass.COMPACT
}

/** Height the bottom bar covers on the map; the side menu sits beside the map and covers none. */
@Composable
internal fun mapToolbarCoverHeight(toolbarVisible: Boolean): Dp {
    val coversMap = toolbarVisible && !mapToolsUseSideMenu()
    return if (coversMap) LocalMapToolbarHeight.current else 0.dp
}

/** The bottom bar's items in a column, with the New actions opening beside them. */
@Composable
internal fun MapToolSideMenu(
    presentation: MapToolScaffoldState,
    actions: MapToolScaffoldActions,
    modifier: Modifier = Modifier,
) {
    val iconsOnly = rememberMapToolBarIconsOnly()
    // Remembered outside the strip: its permission request must outlive the strip closing.
    val startRecording = rememberPhoneRecordingStartAction()
    Row(modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
        Surface(
            modifier = Modifier.width(mapToolSideMenuWidth(iconsOnly)).fillMaxHeight().testTag("map-tool-toolbar"),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            // Centred for the thumb; scrolls in a window too short for every item.
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            ) {
                val itemModifier = Modifier.fillMaxWidth().height(mapToolSideMenuItemHeight)
                MapToolBarItems(presentation, actions, showLabels = !iconsOnly, itemModifier)
                MapNewBarItem(
                    expanded = presentation.launcherExpanded,
                    onToggle = actions.onToggleLauncher,
                    modifier = itemModifier,
                    showLabel = !iconsOnly,
                )
            }
        }
        if (presentation.launcherExpanded) MapNewActionStrip(presentation.panel, actions, startRecording)
    }
}

/** Where a wide window's parts go, in px from the start edge: menu, panel, map. */
internal data class MapToolWidePlacement(
    val menuWidth: Int,
    val panelWidth: Int,
    val mapStart: Int,
    val mapWidth: Int,
)

/** A split panel takes its [panelFraction] of the whole window; a full one lies over the map beside the menu. */
internal fun mapToolWidePlacement(
    windowWidth: Int,
    menuWidth: Int,
    panelMode: MapToolPanelMode,
    panelFraction: Float,
): MapToolWidePlacement {
    val besideMenu = (windowWidth - menuWidth).coerceAtLeast(0)
    val panelWidth =
        when (panelMode) {
            MapToolPanelMode.CLOSED -> 0
            MapToolPanelMode.SPLIT -> (windowWidth * panelFraction).roundToInt().coerceAtMost(besideMenu)
            MapToolPanelMode.EXPANDED -> besideMenu
        }
    val mapOffset = if (panelMode == MapToolPanelMode.SPLIT) panelWidth else 0
    return MapToolWidePlacement(menuWidth, panelWidth, menuWidth + mapOffset, besideMenu - mapOffset)
}

/** Lays out [MapToolScaffold]'s parts (map, panel, menu, New dismiss area) in a wide window. */
internal fun MeasureScope.layoutWideMapTools(
    measurables: List<Measurable>,
    constraints: Constraints,
    placement: MapToolWidePlacement,
): MeasureResult {
    val width = constraints.maxWidth
    val height = constraints.maxHeight
    val mapPlaceable = measurables[0].measure(Constraints.fixed(placement.mapWidth, height))
    val panelPlaceable = measurables[1].measure(Constraints.fixed(placement.panelWidth, height))
    val menuPlaceable = measurables[2].measure(Constraints(maxWidth = width, maxHeight = height))
    val newDismissPlaceable = measurables[3].measure(Constraints.fixed(width, height))
    return layout(width, height) {
        mapPlaceable.placeRelative(placement.mapStart, 0)
        panelPlaceable.placeRelative(placement.menuWidth, 0)
        newDismissPlaceable.placeRelative(0, 0)
        menuPlaceable.placeRelative(0, 0)
    }
}
