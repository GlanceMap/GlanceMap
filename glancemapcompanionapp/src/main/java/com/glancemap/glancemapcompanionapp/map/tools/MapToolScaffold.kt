@file:Suppress("MatchingDeclarationName") // The reusable callback contract belongs beside its scaffold.

package com.glancemap.glancemapcompanionapp.map.tools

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
import androidx.compose.material.icons.filled.Signpost
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.MapNewDismissArea
import com.glancemap.glancemapcompanionapp.map.camera.LocalPhoneMapVisibleArea
import com.glancemap.glancemapcompanionapp.map.camera.PHONE_MAP_FULL_HEIGHT_RENDERER_ENABLED
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapVisibleArea
import com.glancemap.glancemapcompanionapp.map.camera.mapToolPortraitPanelHeightPx
import com.glancemap.glancemapcompanionapp.map.gestures.LocalPhoneMapGuardedBounds
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapGuardedControl
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceQuickControl
import com.glancemap.glancemapcompanionapp.map.mapNewStripHeight
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingQuickControl
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingStartCard
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingStartCardInputs
import com.glancemap.glancemapcompanionapp.map.recording.phoneRecordingChipPlace
import com.glancemap.glancemapcompanionapp.map.settings.MapToolPanelCloseButton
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
    val onOpenTrails: () -> Unit = {},
    val onCycleSize: () -> Unit,
    val onResize: (Float) -> Unit,
    val onResizeFinished: () -> Unit,
    val onBack: () -> Unit,
    val onClose: () -> Unit,
    val onFeatureSettings: () -> Unit,
    /** Opens General settings from a panel's own settings pages. */
    val onOpenGeneralSettings: () -> Unit = {},
    /** The magnifying glass beside General settings' title. */
    val onSearchSettings: () -> Unit = {},
    /** The REC header's gear: General settings > REC settings. */
    val onOpenRecordingSettings: () -> Unit = {},
    /** Closes after dragging the handle fully down, restoring the sizing from before the drag. */
    val onDragClose: ((MapToolPanelState) -> Unit)? = null,
    /** Where each shown map button is, so a tap that just misses one does not reach the map. */
    val onGuardedBounds: (PhoneMapGuardedControl, Rect?) -> Unit = { _, _ -> },
    /** Record in the New menu opens this card; without it, Record starts at once. */
    val recordingStart: PhoneRecordingStartCardInputs? = null,
    val onOpenRecordingStart: () -> Unit = {},
)

@Composable
@Suppress(
    "LongMethod",
    "CyclomaticComplexMethod",
) // One fixed layout pass keeps the Android map host in one composition slot.
internal fun MapToolScaffold(
    presentation: MapToolScaffoldState,
    actions: MapToolScaffoldActions,
    mapContent: @Composable () -> Unit,
    panelContent: @Composable (MapTool, MapToolContentMode, MapToolFeatureSettingsSection) -> Unit,
    headerContent: @Composable (MapTool) -> Unit = {},
) {
    // Dragging a handle below the smallest size slides the panel down until it closes.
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
    // A wide window keeps the portrait bar and panels in its end half, over a map that fills the window.
    val halfScreen = mapToolsUseHalfScreen() && !presentation.fullScreenPage
    var availableSize by remember { mutableStateOf(IntSize.Zero) }
    val axisSize = availableSize.height
    val panelOpen = state.activeTool != null && state.mode != MapToolPanelMode.CLOSED
    // Panels dock under the bar (split) or below it at the top (full), and the bar carries the handle.
    val docked = panelOpen && presentation.toolbarVisible && !presentation.fullScreenPage
    val dockedAtTop = docked && state.mode == MapToolPanelMode.EXPANDED
    val iconsOnly = rememberMapToolBarIconsOnly()
    val toolbarHeight = mapToolBarHeight(iconsOnly)
    val launcherHeight = with(LocalDensity.current) { toolbarHeight.roundToPx() }
    val minPanelSize = with(LocalDensity.current) { (toolbarHeight + 48.dp).roundToPx() }
    val fractionRange = mapToolPanelFractionRange(axisSize, minPanelSize, 0)
    // Map buttons stay beside a half-screen panel; with none open the bottom-centre ones stay beside the bar.
    val halfScreenCover =
        mapToolHalfScreenCover(
            halfScreen = halfScreen,
            panelMode = state.mode.takeIf { panelOpen },
            toolbarVisible = presentation.toolbarVisible,
            windowWidthPx = availableSize.width,
        )
    val panelEndInset = halfScreenCover.endInset
    val mapAboveBarPx = availableSize.height * (1f - state.normalizedSizing().splitFraction.coerceIn(fractionRange))
    val newStripHeightPx = with(LocalDensity.current) { mapNewStripHeight.toPx() }
    val newStripBelow = dockedAtTop || (docked && mapAboveBarPx < newStripHeightPx)
    val mapViewport = remember { PhoneMapVisibleArea() }
    // Same sizing the layout below uses: the docked portrait panel covers this much of a full-height renderer.
    val portraitSplit = panelOpen && state.mode == MapToolPanelMode.SPLIT && !halfScreen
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
    SideEffect {
        mapViewport.bottomInsetPx = rendererBottomInsetPx
        mapViewport.panelBelow = portraitSplit
        mapViewport.sideInsets = halfScreenCover.rendererSides
    }
    val gripHint = rememberMapToolGripHint()
    val resizeModifier =
        mapToolPanelResizeModifier(
            state = state,
            axis = MapToolPanelResizeAxis(axisSize, fractionRange),
            handlers = MapToolPanelResizeHandlers(actions, onCloseOverscroll),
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
                    if (presentation.toolbarVisible && !halfScreenCover.barBesideMap) toolbarHeight else 0.dp,
                LocalMapToolPanelEndInset provides panelEndInset,
                LocalMapToolBarEndCover provides halfScreenCover.barEndCover,
                LocalPhoneMapVisibleArea provides mapViewport,
                LocalPhoneMapGuardedBounds provides actions.onGuardedBounds,
            ) {
                MapToolMapSurface(
                    presentation = presentation,
                    actions = actions,
                    modifier = Modifier,
                    mapContent = mapContent,
                )
            }
            Box {
                if (state.activeTool != null && state.mode != MapToolPanelMode.CLOSED) {
                    MapToolPanelSurface(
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
                    // Shown once, above a bar a split panel is docked to.
                    val showGripHint = gripHint.visible && !presentation.launcherExpanded
                    val pointsAtGrips = showGripHint && docked && !dockedAtTop
                    if (pointsAtGrips) MapToolGripHintCard(gripHint::dismiss)
                    CompositionLocalProvider(LocalMapToolGripHighlight provides pointsAtGrips) {
                        MapToolLauncher(
                            presentation = presentation,
                            actions = actions,
                            dock =
                                MapToolBarDock(
                                    resizeGrip = mapToolBarResizeGripSlot(state, chrome, actions),
                                    closeButton =
                                        if (docked) {
                                            { MapToolBarCloseGrip(chrome.resizeModifier, actions.onClose) }
                                        } else {
                                            null
                                        },
                                    atTop = dockedAtTop,
                                    stripBelow = newStripBelow,
                                ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            Box {
                // Only while the strip can be seen: a full page hides the menu.
                val stripVisible =
                    presentation.launcherExpanded &&
                        presentation.toolbarVisible &&
                        !presentation.fullScreenPage
                if (stripVisible) MapNewDismissArea(actions.onToggleLauncher)
            }
        },
    ) { measurables, constraints ->
        val map = measurables[0]
        val panel = measurables[1]
        val toolbar = measurables[2]
        val newDismissArea = measurables[3]
        val windowWidth = constraints.maxWidth
        // The bar and panels' column: the whole window, or its end half over a map that keeps its full size
        // (beside one that stops at a full panel).
        val width = mapToolColumnWidth(windowWidth, halfScreen)
        val columnStart = windowWidth - width
        val height = constraints.maxHeight
        val range = mapToolPanelFractionRange(height, minPanelSize, 0)
        val panelFraction = state.normalizedSizing().splitFraction.coerceIn(range)
        // Portrait split fractions include the toolbar, which overlays the bottom of the map.
        val portraitPanelHeight =
            mapToolPortraitPanelHeightPx(height, panelFraction, launcherHeight, closeOverscrollPx)
        val mapHeight =
            if (panelOpen && state.mode == MapToolPanelMode.SPLIT) {
                height - portraitPanelHeight
            } else {
                height
            }
        val mapWidth = mapToolMapWidth(windowWidth, width, halfScreenCover)
        val mapPlaceable = map.measure(Constraints.fixed(mapWidth, if (halfScreen) height else mapHeight))
        // A full panel keeps the map at full size underneath; when docked it starts below the top bar.
        val panelTop =
            when {
                state.mode == MapToolPanelMode.SPLIT -> mapHeight
                dockedAtTop -> launcherHeight.coerceAtMost(height)
                else -> 0
            }
        val panelPlaceable = panel.measure(Constraints.fixed(width, height - panelTop))
        val barTop = if (dockedAtTop) 0 else (mapHeight - launcherHeight).coerceAtLeast(0)
        val toolbarMaxHeight = if (newStripBelow) height - barTop else mapHeight.coerceAtLeast(launcherHeight)
        val toolbarPlaceable = toolbar.measure(Constraints(width, width, 0, toolbarMaxHeight))
        val newDismissPlaceable = newDismissArea.measure(Constraints.fixed(windowWidth, height))
        val toolbarTop =
            if (dockedAtTop || (newStripBelow && presentation.launcherExpanded)) {
                barTop
            } else {
                mapHeight - toolbarPlaceable.height
            }
        // Only an undocked full panel (a full page, or one with the bar hidden) still covers the toolbar.
        val toolbarCovered = panelOpen && state.mode == MapToolPanelMode.EXPANDED && !dockedAtTop

        layout(windowWidth, height) {
            mapPlaceable.placeRelative(0, 0)
            if (toolbarCovered) toolbarPlaceable.placeRelative(columnStart, toolbarTop)
            if (panelOpen) {
                panelPlaceable.placeRelative(columnStart, panelTop)
            }
            newDismissPlaceable.placeRelative(0, 0)
            if (!toolbarCovered) toolbarPlaceable.placeRelative(columnStart, toolbarTop)
        }
    }
}

@Composable
private fun MapToolMapSurface(
    presentation: MapToolScaffoldState,
    actions: MapToolScaffoldActions,
    modifier: Modifier,
    mapContent: @Composable () -> Unit,
) {
    MapToolPerformanceScreen(presentation.panel)
    var guidanceQuickControlExpanded by remember { mutableStateOf(false) }
    val barClearance = mapToolBarClearance(LocalMapToolbarHeight.current)
    Column(modifier = modifier) {
        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
        ) {
            mapContent()
            MapToolRecordingStartCard(actions.recordingStart, actions.onOpenRecordingSettings)
            if (!presentation.fullScreenPage) {
                // Beside a half-screen panel or bar, so its centre lines up with the centre button's.
                Box(Modifier.fillMaxSize().padding(end = LocalMapToolPanelEndInset.current + barClearance.end)) {
                    Row(
                        modifier =
                            Modifier
                                .align(Alignment.BottomCenter)
                                .widthIn(max = 360.dp)
                                .fillMaxWidth()
                                // The centre and full-screen buttons' anchor: clear of the navigation bar.
                                .then(
                                    if (LocalMapFullscreenActive.current) {
                                        Modifier.navigationBarsPadding()
                                    } else {
                                        Modifier
                                    },
                                ).padding(bottom = barClearance.bottom + 8.dp),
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
                        // A chip at the trailing edge; it moves above the full-screen button beside centre.
                        // The REC panel's header has the same controls, so the chip hides while that panel is open.
                        Box(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                            contentAlignment = Alignment.BottomEnd,
                        ) {
                            if (!presentation.panel.showsRecordingPanel()) {
                                PhoneRecordingQuickControl(
                                    onOpenRecording = actions.onOpenRecording,
                                    modifier = Modifier.phoneRecordingChipPlace(),
                                )
                            }
                        }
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
private fun MapToolPanelSurface(
    state: MapToolPanelState,
    chrome: MapToolPanelChrome,
    actions: MapToolScaffoldActions,
    content: @Composable (MapTool, MapToolContentMode, MapToolFeatureSettingsSection) -> Unit,
    headerContent: @Composable (MapTool) -> Unit,
) {
    val tool = state.activeTool ?: return
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            MapToolPanelHeader(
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
private fun MapToolPanelHeader(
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
                MapToolHeaderTitle(
                    state = state,
                    fullScreenPage = fullScreenPage,
                    actions = actions,
                    compactRecording = compactRecording,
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
                MapToolHeaderHelp(state)
                // A docked panel closes from the end of the toolbar instead.
                if (!dockedToToolbar) {
                    MapToolPanelCloseButton(fullScreenPage, actions.onClose)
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

/** The toolbar's start grip replaces the header resize button while a portrait panel is docked to the bar. */
@Composable
private fun mapToolBarResizeGripSlot(
    state: MapToolPanelState,
    chrome: MapToolPanelChrome,
    actions: MapToolScaffoldActions,
): (@Composable () -> Unit)? {
    if (!chrome.dockedToToolbar) return null
    val description = mapToolNextSizeDescription(state) + ". " + stringResource(R.string.map_tool_resize_hint)
    val tapGrows = state.nextSizeGrows()
    return { MapToolBarResizeGrip(description, chrome.resizeModifier, actions.onCycleSize, tapGrows) }
}

@Composable
private fun mapToolNextSizeDescription(state: MapToolPanelState): String =
    when (state.nextSizeTarget) {
        MapToolPanelSizeTarget.FULL -> stringResource(R.string.map_tool_action_expand_content_description)
        MapToolPanelSizeTarget.SPLIT ->
            stringResource(R.string.map_tool_action_split_size, (state.splitFraction * 100).roundToInt())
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
        MapTool.TRAILS -> Icons.Filled.Signpost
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
        MapTool.HIKE -> R.string.map_navigation_hike
        MapTool.TRAILS -> R.string.trails_title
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
            MapTool.TRAILS,
            MapTool.SETTINGS,
            -> titleResource()
            MapTool.HIKE -> R.string.hike_settings_title
        }
    } else {
        titleResource()
    }

/** The Record card from the New menu, beside a half-screen panel so a full panel's bar at the top does not cover it. */
@Composable
private fun MapToolRecordingStartCard(
    inputs: PhoneRecordingStartCardInputs?,
    onOpenSettings: () -> Unit,
) {
    if (inputs == null) return
    Box(Modifier.fillMaxSize().padding(end = LocalMapToolPanelEndInset.current)) {
        PhoneRecordingStartCard(inputs, onOpenSettings)
    }
}
