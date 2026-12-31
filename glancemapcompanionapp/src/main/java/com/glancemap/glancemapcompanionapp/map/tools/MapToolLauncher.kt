package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.MapNewActionStrip
import com.glancemap.glancemapcompanionapp.map.MapNewBarItem
import com.glancemap.glancemapcompanionapp.map.MapNewRouteDialog
import com.glancemap.glancemapcompanionapp.map.recording.rememberPhoneRecordingStartAction
import kotlin.math.roundToInt

@Composable
internal fun MapToolLauncher(
    presentation: MapToolScaffoldState,
    actions: MapToolScaffoldActions,
    modifier: Modifier = Modifier,
    dock: MapToolBarDock = MapToolBarDock(),
) {
    val atTop = dock.atTop
    val expanded = presentation.launcherExpanded
    val iconsOnly = rememberMapToolBarIconsOnly()
    // Remembered outside the strip: its permission request must outlive the strip closing.
    val startRecording = rememberPhoneRecordingStartAction()
    var choosingRoute by rememberSaveable { mutableStateOf(false) }
    val startRoute: () -> Unit = {
        if (actions.newRoute == null) {
            actions.onOpenGpxTools()
        } else {
            choosingRoute = true
        }
    }
    actions.newRoute?.let { MapNewRouteDialog(choosingRoute, it) { choosingRoute = false } }
    val newStripAlignment = rememberMapNewStripAlignment()
    // Weighted so the bar keeps its height and a strip with too little room scrolls.
    val newActions: @Composable ColumnScope.() -> Unit = {
        if (expanded) {
            MapNewActionStrip(
                presentation.panel,
                actions,
                startRecording,
                startRoute,
                Modifier.align(newStripAlignment).weight(1f, fill = false),
            )
        }
    }
    Column(modifier) {
        if (!dock.stripBelow) newActions()
        MapToolBar(
            Modifier.height(mapToolBarHeight(iconsOnly)).testTag("map-tool-toolbar"),
            ends =
                MapToolBarEnds(
                    start = dock.resizeGrip,
                    end = dock.endGrip,
                ),
            rounded = dock.panelBelow && !atTop,
        ) {
            val itemModifier = Modifier.weight(1f).fillMaxHeight()
            MapToolBarItems(presentation, actions, showLabels = !iconsOnly, itemModifier)
            MapNewBarItem(expanded, actions.onToggleLauncher, itemModifier, showLabel = !iconsOnly)
        }
        if (dock.stripBelow) newActions()
    }
}

/** Centres the New strip on the New button: the last of the bar's equal items, before the end grip. */
@Composable
private fun rememberMapNewStripAlignment(): Alignment.Horizontal {
    val gripPx = with(LocalDensity.current) { mapToolBarGripWidth.toPx() }
    return remember(gripPx) {
        Alignment.Horizontal { size, space, layoutDirection ->
            val itemWidth = (space - 2 * gripPx) / MAP_TOOL_BAR_ITEMS
            val fromEnd = (gripPx + (itemWidth - size) / 2f).roundToInt().coerceIn(0, (space - size).coerceAtLeast(0))
            if (layoutDirection == LayoutDirection.Ltr) space - size - fromEnd else fromEnd
        }
    }
}

/** Library, Layers and Hike, for the bottom bar; [itemModifier] sizes each one. */
@Composable
internal fun MapToolBarItems(
    presentation: MapToolScaffoldState,
    actions: MapToolScaffoldActions,
    showLabels: Boolean,
    itemModifier: Modifier,
) {
    val selectTool: (MapTool) -> Unit = { tool ->
        if (presentation.launcherExpanded) actions.onToggleLauncher()
        actions.onToolSelected(tool)
    }
    MapToolBarButton(
        selected = presentation.panel.activeTool == MapTool.LIBRARY,
        item = MapToolBarItem(Icons.Filled.FolderOpen, stringResource(R.string.library_title), showLabel = showLabels),
        modifier = itemModifier,
        onClick = { selectTool(MapTool.LIBRARY) },
    )
    val activeLayersDescription = stringResource(R.string.map_layers_active)
    MapToolBarButton(
        selected = presentation.panel.activeTool == MapTool.LAYER,
        item =
            MapToolBarItem(
                Icons.Filled.Layers,
                stringResource(R.string.map_navigation_layers),
                activeDot = presentation.layersActive,
                showLabel = showLabels,
            ),
        modifier =
            itemModifier.semantics {
                if (presentation.layersActive) stateDescription = activeLayersDescription
            },
        onClick = { selectTool(MapTool.LAYER) },
    )
    MapToolBarButton(
        selected = presentation.panel.activeTool == MapTool.HIKE,
        item = MapToolBarItem(Icons.Filled.Today, stringResource(R.string.map_navigation_hike), showLabel = showLabels),
        modifier = itemModifier,
        onClick = { selectTool(MapTool.HIKE) },
    )
}

/**
 * Where the bar sits relative to a docked portrait panel ([panelBelow]): [resizeGrip] at the start and
 * [endGrip] at the end, which closes the panel and then opens it again. A missing grip shows plain dots and does
 * nothing. [stripBelow] opens the New strip under the bar, when the map above it is too short.
 */
internal data class MapToolBarDock(
    val resizeGrip: (@Composable () -> Unit)? = null,
    val endGrip: (@Composable () -> Unit)? = null,
    val panelBelow: Boolean = false,
    val atTop: Boolean = false,
    val stripBelow: Boolean = atTop,
)

/** What sits at each end of the bar; a missing end shows a plain grip mark. */
private data class MapToolBarEnds(
    val start: (@Composable () -> Unit)?,
    val end: (@Composable () -> Unit)?,
)

/**
 * Equal-width items whose selection pill is centred on the icon, between two end slots: the resize grip
 * (start) while a portrait panel is docked to the bar, and the close or reopen grip (end).
 */
@Composable
private fun MapToolBar(
    modifier: Modifier,
    ends: MapToolBarEnds,
    rounded: Boolean,
    content: @Composable RowScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape =
            if (rounded) {
                RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
            } else {
                RectangleShape
            },
    ) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(mapToolBarGripWidth)
                    .fillMaxHeight()
                    .mapToolGripHintOutline()
                    .testTag("map-tool-grip-start"),
                contentAlignment = Alignment.Center,
            ) {
                ends.start?.invoke() ?: MapToolBarGripMark()
            }
            Row(
                modifier = Modifier.weight(1f).fillMaxHeight().selectableGroup(),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
            Box(
                Modifier
                    .width(mapToolBarGripWidth)
                    .fillMaxHeight()
                    .mapToolGripHintOutline()
                    .testTag("map-tool-grip-end"),
                contentAlignment = Alignment.Center,
            ) {
                ends.end?.invoke() ?: MapToolBarGripMark()
            }
        }
    }
}

// Wide enough for a comfortable touch target on the end grip.
internal val mapToolBarGripWidth = 40.dp
private const val MAP_TOOL_BAR_ITEMS = 4

/**
 * What a bottom bar item shows; the dot marks a tool with active settings. Without [showLabel] the label is only
 * read out by accessibility services.
 */
private data class MapToolBarItem(
    val icon: ImageVector,
    val label: String,
    val activeDot: Boolean = false,
    val showLabel: Boolean = true,
)

@Composable
private fun MapToolBarButton(
    selected: Boolean,
    item: MapToolBarItem,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    // Fades the green itself: Color.Transparent is a clear black, so the pill would turn grey on the way.
    val pillColor by animateColorAsState(
        if (selected) colors.primaryContainer else colors.primaryContainer.copy(alpha = 0f),
        label = "mapToolBarPill",
    )
    val contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant
    Column(
        modifier =
            modifier
                .selectable(
                    selected = selected,
                    onClick = onClick,
                    role = Role.Tab,
                    // No grey press overlay: the animated green pill is the tap feedback.
                    interactionSource = null,
                    indication = null,
                ).semantics { if (!item.showLabel) contentDescription = item.label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(width = 56.dp, height = 28.dp)
                    .background(pillColor, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(item.icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(22.dp))
            if (item.activeDot) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 3.dp, end = 12.dp)
                        .size(8.dp)
                        .background(colors.primary, CircleShape),
                )
            }
        }
        if (!item.showLabel) return@Column
        Spacer(Modifier.height(2.dp))
        Text(
            item.label,
            color = if (selected) colors.onSurface else colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
