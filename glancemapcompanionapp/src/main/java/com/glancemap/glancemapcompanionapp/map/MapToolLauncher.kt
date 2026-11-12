package com.glancemap.glancemapcompanionapp.map

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
) {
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
    Box(modifier) {
        if (expanded) {
            Column(
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 12.dp, bottom = mapToolLauncherHeight + 8.dp)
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
        mapToolBar(
            Modifier.align(Alignment.BottomCenter).height(mapToolLauncherHeight).testTag("map-tool-toolbar"),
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
                onClick = actions.onToggleLauncher,
            )
        }
    }
}

/** Compact bottom bar: equal-width items whose selection pill is centred on the icon. */
@Composable
private fun mapToolBar(
    modifier: Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Surface(modifier = modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            modifier = Modifier.fillMaxSize().selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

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
                    interactionSource = null,
                    indication = ripple(bounded = false, radius = 32.dp),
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
