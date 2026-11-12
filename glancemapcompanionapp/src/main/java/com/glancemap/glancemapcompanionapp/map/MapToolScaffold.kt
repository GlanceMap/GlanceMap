@file:Suppress("MatchingDeclarationName") // The reusable callback contract belongs beside its scaffold.

package com.glancemap.glancemapcompanionapp.map

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.layout.CompanionWidthClass
import com.glancemap.glancemapcompanionapp.layout.LocalCompanionLayoutContext
import kotlin.math.roundToInt

/** Bottom bar height with no panel open; the map keeps as much room as possible. */
internal val mapToolLauncherHeight = 50.dp

/** Bar height while a portrait panel is docked to it: adds the strip that holds the resize handle. */
internal val mapToolDockedLauncherHeight = 64.dp

/** Height the tool bar currently covers at the bottom of the map, for map overlays that must clear it. */
internal val LocalMapToolbarHeight = staticCompositionLocalOf { mapToolLauncherHeight }

internal data class MapToolScaffoldState(
    val panel: MapToolPanelState,
    val launcherExpanded: Boolean = false,
    val fullScreenPage: Boolean = false,
    val layersActive: Boolean = false,
    val toolbarVisible: Boolean = true,
)

/** Hosts the map and every tool panel without letting a panel own map renderer state. */
internal data class MapToolScaffoldActions(
    val onToolSelected: (MapTool) -> Unit,
    val onToggleLauncher: () -> Unit,
    val onAddPoi: () -> Unit,
    val onOpenRecording: () -> Unit,
    val onOpenGpxTools: () -> Unit,
    val onCycleSize: () -> Unit,
    val onResize: (Float) -> Unit,
    val onResizeFinished: () -> Unit,
    val onBack: () -> Unit,
    val onClose: () -> Unit,
    val onFeatureSettings: () -> Unit,
)

@Composable
@Suppress(
    "LongMethod",
    "CyclomaticComplexMethod",
    "FunctionNaming", // Public Compose entry points follow the project's screen naming convention.
) // One fixed layout pass keeps the Android map host in one composition slot.
internal fun MapToolScaffold(
    presentation: MapToolScaffoldState,
    actions: MapToolScaffoldActions,
    mapContent: @Composable () -> Unit,
    panelContent: @Composable (MapTool, MapToolContentMode, MapToolFeatureSettingsSection) -> Unit,
    headerContent: @Composable (MapTool) -> Unit = {},
) {
    val state = presentation.panel
    val isWide = LocalCompanionLayoutContext.current.widthClass != CompanionWidthClass.COMPACT
    var availableSize by remember { mutableStateOf(IntSize.Zero) }
    val axisSize = if (isWide) availableSize.width else availableSize.height
    val panelOpen = state.activeTool != null && state.mode != MapToolPanelMode.CLOSED
    // Portrait panels dock under the bar (split) or below it at the top (full), and the bar carries the handle.
    val docked = !isWide && panelOpen && presentation.toolbarVisible && !presentation.fullScreenPage
    val dockedAtTop = docked && state.mode == MapToolPanelMode.EXPANDED
    val toolbarHeight = if (docked) mapToolDockedLauncherHeight else mapToolLauncherHeight
    val launcherHeight = with(LocalDensity.current) { toolbarHeight.roundToPx() }
    val minPanelSize =
        with(LocalDensity.current) {
            (if (isWide) 200.dp else mapToolDockedLauncherHeight + 48.dp).roundToPx()
        }
    val minMapSize = with(LocalDensity.current) { (if (isWide) 240.dp else 0.dp).roundToPx() }
    val fractionRange = mapToolPanelFractionRange(axisSize, minPanelSize, minMapSize)
    val resizeModifier = mapToolPanelResizeModifier(state, isWide, axisSize, fractionRange, actions)
    val chrome =
        MapToolPanelChrome(
            resizeModifier = resizeModifier,
            fullScreenPage = presentation.fullScreenPage,
            dockedToToolbar = docked,
        )
    Layout(
        modifier = Modifier.fillMaxSize().onSizeChanged { availableSize = it },
        content = {
            // Keep this slot unconditional: Android map views retain their composition identity as panels resize.
            CompositionLocalProvider(
                LocalMapToolbarHeight provides if (presentation.toolbarVisible) toolbarHeight else 0.dp,
            ) {
                mapToolMapSurface(
                    presentation = presentation,
                    actions = actions,
                    modifier = Modifier,
                    mapContent = mapContent,
                )
            }
            Box {
                if (state.activeTool != null && state.mode != MapToolPanelMode.CLOSED) {
                    mapToolPanelSurface(
                        state = state,
                        chrome = chrome,
                        actions = actions,
                        content = panelContent,
                        headerContent = headerContent,
                    )
                }
            }
            Box {
                if (presentation.toolbarVisible && !presentation.fullScreenPage) {
                    mapToolLauncher(
                        presentation = presentation,
                        actions = actions,
                        resizeHandle = mapToolBarResizeHandleSlot(state, chrome, actions),
                        atTop = dockedAtTop,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
    ) { measurables, constraints ->
        val map = measurables[0]
        val panel = measurables[1]
        val toolbar = measurables[2]
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val range = mapToolPanelFractionRange(if (isWide) width else height, minPanelSize, minMapSize)
        val panelFraction = state.normalizedSizing().splitFraction.coerceIn(range)
        // Portrait split fractions include the toolbar, which overlays the bottom of the map.
        val portraitPanelHeight =
            ((height * panelFraction).roundToInt() - launcherHeight.coerceAtMost(height)).coerceAtLeast(0)
        val mapWidth =
            if (panelOpen && state.mode == MapToolPanelMode.SPLIT && isWide) {
                width - (width * panelFraction).roundToInt()
            } else {
                width
            }
        val mapHeight =
            if (panelOpen && state.mode == MapToolPanelMode.SPLIT && !isWide) {
                height - portraitPanelHeight
            } else {
                height
            }
        val mapPlaceable = map.measure(Constraints.fixed(mapWidth, mapHeight))
        // A full panel keeps the map at full size underneath; when docked it starts below the top bar.
        val panelTop =
            when {
                state.mode == MapToolPanelMode.SPLIT && !isWide -> mapHeight
                dockedAtTop -> launcherHeight.coerceAtMost(height)
                else -> 0
            }
        val panelPlaceable =
            panel.measure(
                Constraints.fixed(
                    if (panelOpen && state.mode == MapToolPanelMode.SPLIT && isWide) width - mapWidth else width,
                    height - panelTop,
                ),
            )
        val toolbarPlaceable = toolbar.measure(Constraints(mapWidth, mapWidth, 0, height))
        val toolbarTop = if (dockedAtTop) 0 else mapHeight - toolbarPlaceable.height
        // Only an undocked full panel (wide layouts) still covers the toolbar.
        val toolbarCovered = panelOpen && state.mode == MapToolPanelMode.EXPANDED && !dockedAtTop

        layout(width, height) {
            mapPlaceable.placeRelative(0, 0)
            if (toolbarCovered) toolbarPlaceable.placeRelative(0, toolbarTop)
            if (panelOpen) {
                panelPlaceable.placeRelative(
                    if (state.mode == MapToolPanelMode.SPLIT && isWide) mapWidth else 0,
                    panelTop,
                )
            }
            if (!toolbarCovered) toolbarPlaceable.placeRelative(0, toolbarTop)
        }
    }
}

@Composable
private fun mapToolMapSurface(
    presentation: MapToolScaffoldState,
    actions: MapToolScaffoldActions,
    modifier: Modifier,
    mapContent: @Composable () -> Unit,
) {
    var guidanceQuickControlExpanded by remember { mutableStateOf(false) }
    val toolbarHeight = LocalMapToolbarHeight.current
    Column(modifier = modifier) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            mapContent()
            if (!presentation.fullScreenPage) {
                Row(
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .widthIn(max = 360.dp)
                            .fillMaxWidth()
                            .padding(bottom = toolbarHeight + 8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Box(modifier = Modifier.weight(1f).padding(start = 8.dp)) {
                        PhoneGuidanceQuickControl(
                            expanded = guidanceQuickControlExpanded,
                            onExpandedChange = { expanded ->
                                guidanceQuickControlExpanded = expanded
                            },
                        )
                    }
                    // Keep the recenter button's 48dp touch target and an 8dp gap on each side clear.
                    Spacer(Modifier.width(64.dp))
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                    ) {
                        PhoneRecordingQuickControl(
                            onOpenSettings = actions.onOpenRecording,
                        )
                    }
                }
            }
        }
    }
}

/** Panel chrome inputs shared by the panel header and the docked toolbar handle. */
private data class MapToolPanelChrome(
    val resizeModifier: Modifier,
    val fullScreenPage: Boolean,
    val dockedToToolbar: Boolean,
)

@Composable
private fun mapToolPanelSurface(
    state: MapToolPanelState,
    chrome: MapToolPanelChrome,
    actions: MapToolScaffoldActions,
    content: @Composable (MapTool, MapToolContentMode, MapToolFeatureSettingsSection) -> Unit,
    headerContent: @Composable (MapTool) -> Unit,
) {
    val tool = state.activeTool ?: return
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            mapToolPanelHeader(
                state = state,
                chrome = chrome,
                actions = actions,
                headerContent = headerContent,
            )
            HorizontalDivider()
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                content(tool, state.contentMode, state.featureSettingsSection)
            }
        }
    }
}

@Composable
private fun mapToolPanelHeader(
    state: MapToolPanelState,
    chrome: MapToolPanelChrome,
    actions: MapToolScaffoldActions,
    headerContent: @Composable (MapTool) -> Unit,
) {
    val isExpanded = state.mode == MapToolPanelMode.EXPANDED
    val fullScreenPage = chrome.fullScreenPage
    // Docked panels resize from the toolbar handle instead of this header button.
    val dockedToToolbar = chrome.dockedToToolbar
    val tool = state.activeTool ?: return
    val libraryTabs = tool == MapTool.LIBRARY && state.contentMode == MapToolContentMode.MAIN
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compactRecording = tool == MapTool.REC && maxWidth < 320.dp
        Column {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .padding(start = if (libraryTabs) 4.dp else 16.dp)
                        .testTag("map-tool-panel-header"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (fullScreenPage || state.hasFeatureSettingsBack) {
                    IconButton(onClick = actions.onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_action_back),
                        )
                    }
                }
                mapToolHeaderTitle(
                    state = state,
                    tool = tool,
                    onFeatureSettings = actions.onFeatureSettings,
                    headerContent = { currentTool -> if (!compactRecording) headerContent(currentTool) },
                )
                val nextSizeDescription = mapToolNextSizeDescription(state)
                if (!fullScreenPage && !dockedToToolbar) {
                    IconButton(onClick = actions.onCycleSize, modifier = chrome.resizeModifier) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Filled.UnfoldLess else Icons.Filled.UnfoldMore,
                            contentDescription =
                                nextSizeDescription + ". " + stringResource(R.string.map_tool_resize_hint),
                        )
                    }
                }
                IconButton(onClick = actions.onClose) {
                    Icon(
                        imageVector = if (dockedToToolbar) Icons.Filled.KeyboardArrowDown else Icons.Filled.Close,
                        contentDescription = stringResource(R.string.common_action_close),
                    )
                }
            }
            if (compactRecording) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    headerContent(tool)
                }
            }
        }
    }
}

/** The toolbar handle replaces the header resize button only while a portrait split panel sits under it. */
@Composable
private fun mapToolBarResizeHandleSlot(
    state: MapToolPanelState,
    chrome: MapToolPanelChrome,
    actions: MapToolScaffoldActions,
): (@Composable () -> Unit)? {
    if (!chrome.dockedToToolbar) return null
    val description = mapToolNextSizeDescription(state) + ". " + stringResource(R.string.map_tool_resize_hint)
    return { mapToolBarResizeHandle(description, chrome.resizeModifier, actions.onCycleSize) }
}

@Composable
private fun mapToolNextSizeDescription(state: MapToolPanelState): String =
    when (state.nextSizeTarget) {
        MapToolPanelSizeTarget.FULL -> stringResource(R.string.map_tool_action_expand_content_description)
        MapToolPanelSizeTarget.DEFAULT ->
            stringResource(
                R.string.map_tool_action_default_size,
                (DEFAULT_MAP_TOOL_PANEL_FRACTION * 100).roundToInt(),
            )
        MapToolPanelSizeTarget.CUSTOM ->
            stringResource(
                R.string.map_tool_action_custom_size,
                (requireNotNull(state.customSplitFraction) * 100).roundToInt(),
            )
    }

@Composable
private fun RowScope.mapToolHeaderTitle(
    state: MapToolPanelState,
    tool: MapTool,
    onFeatureSettings: () -> Unit,
    headerContent: @Composable (MapTool) -> Unit,
) {
    Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (tool != MapTool.LIBRARY || state.contentMode != MapToolContentMode.MAIN) {
            Text(
                text =
                    stringResource(
                        if (state.contentMode == MapToolContentMode.FEATURE_SETTINGS) {
                            state.featureSettingsSection.titleResource(tool)
                        } else {
                            tool.titleResource(state.contentMode)
                        },
                    ),
                modifier = Modifier.weight(1f, fill = false),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        headerContent(tool)
        if (!state.hasFeatureSettingsBack && tool in setOf(MapTool.POI, MapTool.GPX, MapTool.MAPS)) {
            IconButton(onClick = onFeatureSettings) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = stringResource(R.string.map_tool_action_settings_content_description),
                )
            }
        }
    }
}

internal fun MapTool.icon(): ImageVector =
    when (this) {
        MapTool.POI -> Icons.Filled.Place
        MapTool.REC -> Icons.Filled.FiberManualRecord
        MapTool.GPX, MapTool.GPX_TOOLS -> Icons.Filled.Route
        MapTool.MAPS -> Icons.Filled.Map
        MapTool.LAYER -> Icons.Filled.Layers
        MapTool.LIBRARY -> Icons.Filled.FolderOpen
        MapTool.HIKE -> Icons.Filled.Today
        MapTool.SETTINGS -> Icons.Filled.Settings
    }

@StringRes
internal fun MapTool.titleResource(): Int =
    when (this) {
        MapTool.POI -> R.string.map_tool_poi_title
        MapTool.REC -> R.string.map_tool_rec_title
        MapTool.GPX -> R.string.map_tool_gpx_title
        MapTool.GPX_TOOLS -> R.string.map_tool_gpx_tools_title
        MapTool.MAPS -> R.string.map_tool_maps_title
        MapTool.LAYER -> R.string.map_tool_layer_title
        MapTool.LIBRARY -> R.string.library_title
        MapTool.HIKE -> R.string.menu_today_hike
        MapTool.SETTINGS -> R.string.map_tool_settings_title
    }

@StringRes
internal fun MapTool.titleResource(contentMode: MapToolContentMode): Int =
    if (contentMode == MapToolContentMode.FEATURE_SETTINGS) {
        when (this) {
            MapTool.POI -> R.string.map_tool_poi_settings_title
            MapTool.REC -> titleResource()
            MapTool.GPX -> R.string.map_tool_gpx_settings_title
            MapTool.MAPS -> R.string.map_tool_maps_settings_title
            MapTool.GPX_TOOLS,
            MapTool.LAYER,
            MapTool.LIBRARY,
            MapTool.HIKE,
            MapTool.SETTINGS,
            -> titleResource()
        }
    } else {
        titleResource()
    }
