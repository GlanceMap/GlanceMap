package com.glancemap.glancemapcompanionapp.map

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

@Composable
internal fun mapToolLauncher(
    presentation: MapToolScaffoldState,
    actions: MapToolScaffoldActions,
    modifier: Modifier = Modifier,
    dock: MapToolBarDock = MapToolBarDock(),
) {
    val atTop = dock.atTop
    val expanded = presentation.launcherExpanded
    val startRecording = rememberPhoneRecordingStartAction()
    val selectTool: (MapTool) -> Unit = { tool ->
        if (expanded) actions.onToggleLauncher()
        actions.onToolSelected(tool)
    }
    val openScreen: (() -> Unit) -> Unit = { open ->
        if (expanded) actions.onToggleLauncher()
        open()
    }
    // Shortcuts open towards the map: above a bottom bar, below a bar docked at the top of a full panel.
    val shortcuts: @Composable () -> Unit = {
        if (expanded) {
            Column(
                modifier =
                    Modifier
                        .padding(end = 12.dp, top = if (atTop) 8.dp else 0.dp, bottom = if (atTop) 0.dp else 8.dp)
                        .heightIn(max = 360.dp)
                        .width(IntrinsicSize.Max)
                        .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                mapShortcut(R.string.map_tool_shortcut_poi, Icons.Filled.Place) { openScreen(actions.onAddPoi) }
                mapShortcut(R.string.map_tool_shortcut_rec, Icons.Filled.FiberManualRecord) {
                    openScreen(startRecording)
                }
                mapShortcut(R.string.map_tool_shortcut_gpx, Icons.Filled.Route) { openScreen(actions.onOpenGpxTools) }
            }
        }
    }
    Column(modifier, horizontalAlignment = Alignment.End) {
        if (!atTop) shortcuts()
        mapToolBar(
            Modifier.height(mapToolLauncherHeight).testTag("map-tool-toolbar"),
            ends =
                MapToolBarEnds(
                    start =
                        dock.resizeGrip ?: dock.onOpenPanel?.let { open ->
                            { mapToolBarOpenGrip(open, dock.onHideToolbar, dock.openGripDotRows) }
                        },
                    end = dock.closeButton ?: dock.onHideToolbar?.let { hide -> { mapToolBarHideGrip(hide) } },
                ),
            rounded = dock.resizeGrip != null && !atTop,
        ) {
            mapToolBarItems(presentation, expanded, selectTool, actions.onToggleLauncher)
        }
        if (atTop) shortcuts()
    }
}

@Composable
internal fun mapToolReopenHandle(onOpen: () -> Unit) {
    val description = stringResource(R.string.menu_open_content_description)
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(24.dp)
                .semantics { contentDescription = description }
                .testTag("map-tool-reopen-handle")
                .clickable(onClick = onOpen),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 48.dp, height = 6.dp)
                .background(MaterialTheme.colorScheme.onSurfaceVariant, RoundedCornerShape(50)),
        )
    }
}

@Composable
private fun RowScope.mapToolBarItems(
    presentation: MapToolScaffoldState,
    expanded: Boolean,
    selectTool: (MapTool) -> Unit,
    onToggleLauncher: () -> Unit,
) {
    mapToolBarItem(
        selected = !expanded && presentation.panel.activeTool == MapTool.LIBRARY,
        item = MapToolBarItem(Icons.Filled.FolderOpen, stringResource(R.string.library_title)),
        onClick = { selectTool(MapTool.LIBRARY) },
    )
    val activeLayersDescription = stringResource(R.string.map_layers_active)
    mapToolBarItem(
        selected = !expanded && presentation.panel.activeTool == MapTool.LAYER,
        item =
            MapToolBarItem(
                Icons.Filled.Layers,
                stringResource(R.string.map_navigation_layers),
                activeDot = presentation.layersActive,
            ),
        modifier =
            Modifier.semantics {
                if (presentation.layersActive) stateDescription = activeLayersDescription
            },
        onClick = { selectTool(MapTool.LAYER) },
    )
    mapToolBarItem(
        selected = !expanded && presentation.panel.activeTool == MapTool.HIKE,
        item = MapToolBarItem(Icons.Filled.Today, stringResource(R.string.map_navigation_hike)),
        onClick = { selectTool(MapTool.HIKE) },
    )
    mapToolBarItem(
        selected = expanded || presentation.panel.activeTool == MapTool.GPX_TOOLS,
        item = MapToolBarItem(Icons.Filled.Build, stringResource(R.string.map_tool_launcher_label)),
        onClick = onToggleLauncher,
    )
}

/**
 * Where the bar sits relative to a docked portrait panel. While docked, [resizeGrip] is the start end and
 * [closeButton] the end. Without a panel, the start grip opens [onOpenPanel] and both ends can hide the bar.
 */
internal data class MapToolBarDock(
    val resizeGrip: (@Composable () -> Unit)? = null,
    val closeButton: (@Composable () -> Unit)? = null,
    val atTop: Boolean = false,
    val onHideToolbar: (() -> Unit)? = null,
    val onOpenPanel: (() -> Unit)? = null,
    /** Dot rows for the size [onOpenPanel] opens at (see [mapToolPanelSizeDotRows]). */
    val openGripDotRows: Int = 2,
)

/** What sits at each end of the bar; a missing end shows a plain grip mark. */
private data class MapToolBarEnds(
    val start: (@Composable () -> Unit)?,
    val end: (@Composable () -> Unit)?,
)

/**
 * Equal-width items whose selection pill is centred on the icon, between two end slots: the resize grip
 * (start) and the close button (end) while a portrait panel is docked to the bar.
 */
@Composable
private fun mapToolBar(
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
                Modifier.width(mapToolBarGripWidth).fillMaxHeight().testTag("map-tool-grip-start"),
                contentAlignment = Alignment.Center,
            ) {
                ends.start?.invoke() ?: mapToolBarGripMark()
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
                    .testTag("map-tool-grip-end"),
                contentAlignment = Alignment.Center,
            ) {
                ends.end?.invoke() ?: mapToolBarGripMark()
            }
        }
    }
}

// Wide enough for a comfortable touch target on the close button.
private val mapToolBarGripWidth = 40.dp

/** What a bottom bar item shows; the dot marks a tool with active settings. */
private data class MapToolBarItem(
    val icon: ImageVector,
    val label: String,
    val activeDot: Boolean = false,
)

@Composable
private fun RowScope.mapToolBarItem(
    selected: Boolean,
    item: MapToolBarItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val pillColor by animateColorAsState(
        if (selected) colors.primaryContainer else Color.Transparent,
        label = "mapToolBarPill",
    )
    val contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant
    Column(
        modifier =
            modifier
                .weight(1f)
                .fillMaxHeight()
                .selectable(
                    selected = selected,
                    onClick = onClick,
                    role = Role.Tab,
                    // No grey press overlay: the animated green pill is the tap feedback.
                    interactionSource = null,
                    indication = null,
                ),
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

@Composable
private fun mapShortcut(
    @StringRes label: Int,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("map-shortcut-$label"),
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 3.dp,
    ) {
        Row(
            // Compact chip look; the clickable Surface still keeps the 48dp minimum touch target.
            modifier = Modifier.heightIn(min = 36.dp).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(
                stringResource(label),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
