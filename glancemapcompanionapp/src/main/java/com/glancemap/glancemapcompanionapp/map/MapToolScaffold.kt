@file:Suppress("MatchingDeclarationName") // The reusable callback contract belongs beside its scaffold.

package com.glancemap.glancemapcompanionapp.map

import androidx.annotation.StringRes
import androidx.compose.animation.core.animate
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.FolderOpen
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Tool bar height. It stays the same whether or not a panel is docked: the resize grips sit at its ends. */
internal val mapToolLauncherHeight = 50.dp

/** Height the tool bar currently covers at the bottom of the map, for map overlays that must clear it. */
internal val LocalMapToolbarHeight = staticCompositionLocalOf { mapToolLauncherHeight }

/** True while fullscreen mode hides the toolbar, so map overlays can hide the controls the user left out. */
internal val LocalMapFullscreenActive = staticCompositionLocalOf { false }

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
    /** Closes after dragging the handle fully down, restoring the sizing from before the drag. */
    val onDragClose: ((MapToolPanelState) -> Unit)? = null,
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
    var toolbarCollapsed by rememberSaveable { mutableStateOf(false) }
    // Dragging a handle below the smallest size slides the panel down until it closes. Set synchronously
    // during a drag so a panel opening from the closed bar never shows a frame at its smallest size.
    var closeOverscrollPx by remember { mutableFloatStateOf(0f) }
    var closeOverscrollSpring by remember { mutableStateOf<Job?>(null) }
    val coroutineScope = rememberCoroutineScope()
    val onCloseOverscroll: (Float, Boolean) -> Unit = { overscrollPx, springBack ->
        closeOverscrollSpring?.cancel()
        if (springBack && closeOverscrollPx != 0f) {
            closeOverscrollSpring =
                coroutineScope.launch {
                    animate(closeOverscrollPx, 0f) { value, _ -> closeOverscrollPx = value }
                }
        } else {
            closeOverscrollPx = if (springBack) 0f else overscrollPx
        }
    }
    val state = presentation.panel
    // The bar's grip reopens the last bar panel when no panel is open.
    var lastBarTool by rememberSaveable { mutableStateOf(MapTool.LIBRARY) }
    LaunchedEffect(state.activeTool) {
        val tool = state.activeTool ?: return@LaunchedEffect
        toolbarCollapsed = false
        if (tool in mapToolBarPanelTools) lastBarTool = tool
    }
    val isWide = LocalCompanionLayoutContext.current.widthClass != CompanionWidthClass.COMPACT
    var availableSize by remember { mutableStateOf(IntSize.Zero) }
    val axisSize = if (isWide) availableSize.width else availableSize.height
    val panelOpen = state.activeTool != null && state.mode != MapToolPanelMode.CLOSED
    // Portrait panels dock under the bar (split) or below it at the top (full), and the bar carries the handle.
    val docked = !isWide && panelOpen && presentation.toolbarVisible && !presentation.fullScreenPage
    val dockedAtTop = docked && state.mode == MapToolPanelMode.EXPANDED
    val toolbarHeight = mapToolLauncherHeight
    val launcherHeight = with(LocalDensity.current) { toolbarHeight.roundToPx() }
    val minPanelSize =
        with(LocalDensity.current) {
            (if (isWide) 200.dp else mapToolLauncherHeight + 48.dp).roundToPx()
        }
    val minMapSize = with(LocalDensity.current) { (if (isWide) 240.dp else 0.dp).roundToPx() }
    val fractionRange = mapToolPanelFractionRange(axisSize, minPanelSize, minMapSize)
    val mapTouchSignal = remember { PhoneMapTouchSignal() }
    val mapViewport = remember { PhoneMapVisibleArea() }
    // Same sizing the layout below uses: the docked portrait panel covers this much of a full-height renderer.
    val portraitSplit = panelOpen && state.mode == MapToolPanelMode.SPLIT && !isWide
    val rendererBottomInsetPx =
        if (PHONE_MAP_FULL_HEIGHT_RENDERER_ENABLED && portraitSplit) {
            mapToolPortraitPanelHeightPx(
                heightPx = availableSize.height,
                panelFraction = state.normalizedSizing().splitFraction.coerceIn(fractionRange),
                launcherHeightPx = launcherHeight,
                closeOverscrollPx = closeOverscrollPx,
            )
        } else {
            0
        }
    SideEffect { mapViewport.bottomInsetPx = rendererBottomInsetPx }
    val gripHint = rememberMapToolGripHint()
    // With no panel open, the bar's start grip reopens the last bar panel (tap, or hold and pull up).
    val openLastPanel: (() -> Unit)? =
        if (!isWide && !panelOpen) {
            {
                if (presentation.launcherExpanded) actions.onToggleLauncher()
                actions.onToolSelected(lastBarTool)
            }
        } else {
            null
        }
    val resizeModifier =
        mapToolPanelResizeModifier(
            state = state,
            axis = MapToolPanelResizeAxis(isWide, axisSize, fractionRange, launcherHeight),
            handlers = MapToolPanelResizeHandlers(actions, onCloseOverscroll, openLastPanel),
        )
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
                LocalMapFullscreenActive provides !presentation.toolbarVisible,
                LocalMapToolbarHeight provides
                    if (presentation.toolbarVisible) {
                        if (toolbarCollapsed) 24.dp else toolbarHeight
                    } else {
                        0.dp
                    },
                LocalPhoneMapTouchSignal provides mapTouchSignal,
                LocalPhoneMapVisibleArea provides mapViewport,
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
            Column {
                if (presentation.toolbarVisible && !presentation.fullScreenPage) {
                    if (toolbarCollapsed) {
                        mapToolReopenHandle { toolbarCollapsed = false }
                    } else {
                        // Shown once, above a bar a split panel is docked to.
                        if (gripHint.visible && docked && !dockedAtTop) mapToolGripHintCard(gripHint::dismiss)
                        mapToolLauncher(
                            presentation = presentation,
                            actions = actions,
                            dock =
                                MapToolBarDock(
                                    resizeGrip = mapToolBarResizeGripSlot(state, chrome, actions, openLastPanel),
                                    closeButton =
                                        if (docked) {
                                            { mapToolBarCloseGrip(chrome.resizeModifier, actions.onClose) }
                                        } else {
                                            null
                                        },
                                    atTop = dockedAtTop,
                                    onHideToolbar =
                                        if (!isWide && !panelOpen) {
                                            {
                                                if (presentation.launcherExpanded) actions.onToggleLauncher()
                                                toolbarCollapsed = true
                                            }
                                        } else {
                                            null
                                        },
                                ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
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
            mapToolPortraitPanelHeightPx(height, panelFraction, launcherHeight, closeOverscrollPx)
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
    val touchSignal = LocalPhoneMapTouchSignal.current
    Column(modifier = modifier) {
        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    // A tap on the map, not a pan, wakes faded zoom buttons.
                    .observePhoneMapTaps(touchSignal),
        ) {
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
                val contentTool =
                    if (state.hasFeatureSettingsBack) state.settingsTool ?: tool else tool
                content(contentTool, state.contentMode, state.featureSettingsSection)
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
                // A docked panel closes from the end of the toolbar instead.
                if (!dockedToToolbar) {
                    mapToolPanelCloseButton(fullScreenPage, actions.onClose)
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

/**
 * The toolbar's start grip: it replaces the header resize button while a portrait panel is docked to the
 * bar, and reopens the last bar panel when none is open.
 */
@Composable
private fun mapToolBarResizeGripSlot(
    state: MapToolPanelState,
    chrome: MapToolPanelChrome,
    actions: MapToolScaffoldActions,
    openPanel: (() -> Unit)?,
): (@Composable () -> Unit)? {
    val docked = chrome.dockedToToolbar
    if (!docked && openPanel == null) return null
    val action =
        if (docked) mapToolNextSizeDescription(state) else stringResource(R.string.map_tool_open_panel)
    val description = action + ". " + stringResource(R.string.map_tool_resize_hint)
    val onTap = if (docked) actions.onCycleSize else requireNotNull(openPanel)
    val next =
        if (docked) {
            MapToolGripNext(grows = state.nextSizeGrows(), dotRows = state.nextSizeDotRows())
        } else {
            MapToolGripNext(grows = true, dotRows = mapToolPanelSizeDotRows(state.splitFraction))
        }
    // One call site for the closed and docked grip, so a hold-and-pull from the closed bar keeps its gesture
    // when the panel opens under the finger.
    return { mapToolBarResizeGrip(description, chrome.resizeModifier, onTap, next) }
}

/** Tools on the bar whose panel the closed bar's grip can reopen. */
private val mapToolBarPanelTools = setOf(MapTool.LIBRARY, MapTool.LAYER, MapTool.HIKE)

@Composable
private fun mapToolNextSizeDescription(state: MapToolPanelState): String =
    when (state.nextSizeTarget) {
        MapToolPanelSizeTarget.FULL -> stringResource(R.string.map_tool_action_expand_content_description)
        MapToolPanelSizeTarget.SPLIT ->
            stringResource(R.string.map_tool_action_split_size, (state.splitFraction * 100).roundToInt())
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
        // Library and Hike draw their own first row (search/filter, hike tabs) in the main view.
        if (tool !in setOf(MapTool.LIBRARY, MapTool.HIKE) || state.contentMode != MapToolContentMode.MAIN) {
            Text(
                text =
                    stringResource(
                        if (state.contentMode == MapToolContentMode.FEATURE_SETTINGS) {
                            state.featureSettingsSection.titleResource(state.settingsTool ?: tool)
                        } else {
                            tool.titleResource(state.contentMode)
                        },
                    ),
                modifier = Modifier.weight(1f, fill = false),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (tool == MapTool.HIKE) {
            if (!state.hasFeatureSettingsBack) Box(Modifier.weight(1f)) { headerContent(tool) }
        } else {
            // Layers keeps its legend and settings buttons together at the trailing edge.
            if (tool == MapTool.LAYER) Spacer(Modifier.weight(1f))
            // Library's search/filter row belongs to its list, not to the settings opened inside it.
            if (tool != MapTool.LIBRARY || !state.hasFeatureSettingsBack) headerContent(tool)
        }
        if (!state.hasFeatureSettingsBack &&
            tool in setOf(MapTool.POI, MapTool.GPX, MapTool.MAPS, MapTool.LAYER, MapTool.HIKE)
        ) {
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
            MapTool.SETTINGS,
            -> titleResource()
            MapTool.HIKE -> R.string.hike_settings_title
        }
    } else {
        titleResource()
    }
