package com.glancemap.glancemapcompanionapp.map.tools

import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapCameraCommand
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFollowMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapOrientation
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapError
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.trailcore.map.MapContentVisibility

/** The shared phone-map tools; each uses the same panel scaffold. */
internal enum class MapTool {
    POI,
    REC,
    GPX,
    GPX_TOOLS,
    MAPS,
    LAYER,
    LIBRARY,
    HIKE,
    SETTINGS,
}

/** Content tools with dedicated settings and existing management pages. */
internal val libraryMapTools = listOf(MapTool.GPX, MapTool.POI, MapTool.MAPS)

internal enum class MapToolPanelMode {
    CLOSED,
    SPLIT,
    EXPANDED,
}

internal enum class MapToolContentMode {
    MAIN,
    FEATURE_SETTINGS,
}

internal enum class MapToolFeatureSettingsSection {
    ROOT,
    MAP_DATA,
    MAP_ONLINE,
    MAP_DISPLAY,
    MAP_LEGEND,
    MAP_TERRAIN,
    MAP_3D,
    GPX_SOURCES,
    GPX_TOOLS,
    GPX_APPEARANCE,
    POI_SOURCES,
    GENERAL_DATA,
    GENERAL_ACTIVITY,
    GENERAL_RECORDING,
    GENERAL_RECORDING_DASHBOARD,
    GENERAL_RECORDING_SOURCE,
    GENERAL_RECORDING_ADVANCED,
    GENERAL_ADVANCED,
    GUIDANCE_ADVANCED,
    HIKE_BEST_START,
    GPX_ELEVATION_FILTER,
    GPX_ROUTING_ADVANCED,
    GENERAL_TURN_BY_TURN,
    GENERAL_GPS,
    GENERAL_COMPASS,
    GENERAL_WEATHER,
    GENERAL_HEALTH_CONNECT,
    GENERAL_SEARCH,
}

/** Pure panel navigation state, deliberately separate from map renderer and content state. */
internal data class MapToolPanelState(
    val activeTool: MapTool? = null,
    val mode: MapToolPanelMode = MapToolPanelMode.CLOSED,
    val contentMode: MapToolContentMode = MapToolContentMode.MAIN,
    val featureSettingsSection: MapToolFeatureSettingsSection = MapToolFeatureSettingsSection.ROOT,
    val splitFraction: Float = DEFAULT_MAP_TOOL_PANEL_FRACTION,
    /** Content settings (Routes, POI or Maps) shown inside the Library panel, like Layers' settings. */
    val librarySettingsTool: MapTool? = null,
    /** Opened straight on its settings, so Back returns to the map instead of a panel that was never shown. */
    val openedOnSettings: Boolean = false,
    /** The settings page it was opened on; Back from that page returns to the map. */
    val openedOnSection: MapToolFeatureSettingsSection = MapToolFeatureSettingsSection.ROOT,
    /** Opened from the settings search, so Back from [openedOnSection] returns to the results. */
    val openedFromSearch: Boolean = false,
    /** Opened from the REC panel's gear or the Record card's Settings: Back from [openedOnSection] shows REC. */
    val returnsToRecording: Boolean = false,
    /** While no panel is open, the one closed last, as it was: a tap on the bar's end grip opens it again. */
    val lastClosed: MapToolPanelState? = null,
) {
    val isOpen: Boolean
        get() = activeTool != null && mode != MapToolPanelMode.CLOSED

    val hasFeatureSettingsBack: Boolean
        get() = contentMode == MapToolContentMode.FEATURE_SETTINGS

    /** Tool whose settings the panel shows: the Library's content tool, otherwise the active tool. */
    val settingsTool: MapTool?
        get() = librarySettingsTool ?: activeTool

    fun select(tool: MapTool): MapToolPanelState {
        if (activeTool == tool && isOpen) return close()
        return when {
            // Switching tools from the toolbar keeps a full panel full.
            tool == MapTool.HIKE || tool == MapTool.LIBRARY ->
                copy(
                    activeTool = tool,
                    mode = if (mode == MapToolPanelMode.EXPANDED) mode else MapToolPanelMode.SPLIT,
                    contentMode = MapToolContentMode.MAIN,
                    librarySettingsTool = null,
                )
            mode == MapToolPanelMode.CLOSED -> copy(activeTool = tool, mode = MapToolPanelMode.SPLIT)
            else -> copy(activeTool = tool, contentMode = MapToolContentMode.MAIN, librarySettingsTool = null)
        }.copy(
            openedOnSettings = false,
            openedFromSearch = false,
            returnsToRecording = false,
            lastClosed = null,
        )
    }

    fun showFeatureSettings(): MapToolPanelState =
        takeIf { activeTool in featureSettingsTools }
            ?.copy(
                contentMode = MapToolContentMode.FEATURE_SETTINGS,
                featureSettingsSection =
                    if (activeTool == MapTool.LAYER) {
                        MapToolFeatureSettingsSection.MAP_DISPLAY
                    } else {
                        MapToolFeatureSettingsSection.ROOT
                    },
            )
            ?: this

    /** Opens a Library content tool's settings inside the Library panel. */
    fun showLibrarySettings(tool: MapTool): MapToolPanelState =
        takeIf { activeTool == MapTool.LIBRARY && tool in libraryContentSettingsTools }
            ?.copy(
                contentMode = MapToolContentMode.FEATURE_SETTINGS,
                featureSettingsSection = MapToolFeatureSettingsSection.ROOT,
                librarySettingsTool = tool,
            )
            ?: this

    fun showFeatureSettingsSection(section: MapToolFeatureSettingsSection): MapToolPanelState =
        takeIf {
            settingsTool in featureSettingsTools &&
                settingsTool?.let { tool -> sectionBelongsToTool(section, tool) } == true
        }?.copy(
            contentMode = MapToolContentMode.FEATURE_SETTINGS,
            featureSettingsSection = section,
        )
            ?: this

    fun showMainContent(): MapToolPanelState =
        copy(
            contentMode = MapToolContentMode.MAIN,
            featureSettingsSection = MapToolFeatureSettingsSection.ROOT,
            librarySettingsTool = null,
        )

    fun expand(): MapToolPanelState =
        takeIf { mode == MapToolPanelMode.SPLIT }
            ?.copy(mode = MapToolPanelMode.EXPANDED)
            ?: this

    fun collapse(): MapToolPanelState =
        takeIf { mode == MapToolPanelMode.EXPANDED }
            ?.copy(mode = MapToolPanelMode.SPLIT)
            ?: this

    fun back(): MapToolPanelState =
        if (contentMode == MapToolContentMode.FEATURE_SETTINGS) {
            featureSettingsBack()
        } else {
            when (mode) {
                MapToolPanelMode.EXPANDED -> collapse()
                MapToolPanelMode.SPLIT -> close()
                MapToolPanelMode.CLOSED -> this
            }
        }

    fun close(): MapToolPanelState =
        MapToolPanelState(
            splitFraction = splitFraction,
            // Leaving the route tools ends them, so there is nothing to come back to.
            lastClosed = if (isOpen) takeIf { activeTool != MapTool.GPX_TOOLS } else lastClosed,
        )

    private fun sectionBelongsToTool(
        section: MapToolFeatureSettingsSection,
        tool: MapTool,
    ): Boolean =
        when (tool) {
            MapTool.MAPS -> section in mapFeatureSettingsSections
            MapTool.GPX -> section in gpxFeatureSettingsSections
            MapTool.POI -> section in poiFeatureSettingsSections
            MapTool.LAYER -> section in layerFeatureSettingsSections
            MapTool.HIKE -> section in hikeFeatureSettingsSections
            MapTool.LIBRARY,
            MapTool.REC,
            MapTool.GPX_TOOLS,
            -> false
            MapTool.SETTINGS -> section in generalFeatureSettingsSections
        }

    private companion object {
        val featureSettingsTools =
            setOf(MapTool.POI, MapTool.GPX, MapTool.MAPS, MapTool.LAYER, MapTool.HIKE, MapTool.SETTINGS)
        val libraryContentSettingsTools = setOf(MapTool.GPX, MapTool.POI, MapTool.MAPS)
        val layerFeatureSettingsSections =
            setOf(MapToolFeatureSettingsSection.MAP_DISPLAY, MapToolFeatureSettingsSection.MAP_LEGEND)
        val hikeFeatureSettingsSections =
            setOf(
                MapToolFeatureSettingsSection.ROOT,
                MapToolFeatureSettingsSection.GUIDANCE_ADVANCED,
                MapToolFeatureSettingsSection.HIKE_BEST_START,
            )
        val mapFeatureSettingsSections =
            setOf(
                MapToolFeatureSettingsSection.ROOT,
                MapToolFeatureSettingsSection.MAP_DATA,
                MapToolFeatureSettingsSection.MAP_ONLINE,
                MapToolFeatureSettingsSection.MAP_DISPLAY,
                MapToolFeatureSettingsSection.MAP_TERRAIN,
                MapToolFeatureSettingsSection.MAP_3D,
            )
        val gpxFeatureSettingsSections =
            setOf(
                MapToolFeatureSettingsSection.ROOT,
                MapToolFeatureSettingsSection.GPX_SOURCES,
                MapToolFeatureSettingsSection.GPX_APPEARANCE,
                MapToolFeatureSettingsSection.GPX_TOOLS,
                MapToolFeatureSettingsSection.GPX_ELEVATION_FILTER,
                MapToolFeatureSettingsSection.GPX_ROUTING_ADVANCED,
            )
        val poiFeatureSettingsSections =
            setOf(
                MapToolFeatureSettingsSection.ROOT,
                MapToolFeatureSettingsSection.POI_SOURCES,
            )
        val generalFeatureSettingsSections =
            setOf(
                MapToolFeatureSettingsSection.ROOT,
                MapToolFeatureSettingsSection.GENERAL_DATA,
                MapToolFeatureSettingsSection.GENERAL_ACTIVITY,
                MapToolFeatureSettingsSection.GENERAL_RECORDING,
                MapToolFeatureSettingsSection.GENERAL_RECORDING_DASHBOARD,
                MapToolFeatureSettingsSection.GENERAL_RECORDING_SOURCE,
                MapToolFeatureSettingsSection.GENERAL_RECORDING_ADVANCED,
                MapToolFeatureSettingsSection.GENERAL_ADVANCED,
                MapToolFeatureSettingsSection.GUIDANCE_ADVANCED,
                MapToolFeatureSettingsSection.HIKE_BEST_START,
                MapToolFeatureSettingsSection.GENERAL_TURN_BY_TURN,
                MapToolFeatureSettingsSection.GENERAL_GPS,
                MapToolFeatureSettingsSection.GENERAL_COMPASS,
                MapToolFeatureSettingsSection.GENERAL_WEATHER,
                MapToolFeatureSettingsSection.GENERAL_HEALTH_CONNECT,
                MapToolFeatureSettingsSection.GENERAL_SEARCH,
            )
    }
}

/**
 * A panel's own settings pages (Library, Layers, Activity and the other tool settings) show a shortcut to
 * General settings, as the watch does, and so do REC settings opened from REC, whose Back returns to REC.
 * General settings itself and the Layers legend do not, nor do the full-screen pages opened from the left
 * menu's settings, where Back already returns to General settings.
 */
internal fun MapToolPanelState.showsGeneralSettingsShortcut(fullScreenPage: Boolean): Boolean {
    val outsideGeneralSettings = activeTool != MapTool.SETTINGS || returnsToRecording
    return !fullScreenPage &&
        contentMode == MapToolContentMode.FEATURE_SETTINGS &&
        outsideGeneralSettings &&
        featureSettingsSection != MapToolFeatureSettingsSection.MAP_LEGEND
}

/**
 * The settings-page shortcut opens General settings at the panel's current height (split size or full),
 * unlike the menu's General settings page, which opens full. The hiker can still resize it.
 */
internal fun PhoneMapUiState.openGeneralSettingsAtCurrentSize(): PhoneMapUiState {
    val general = closeTool().selectTool(MapTool.SETTINGS).copy(toolLauncherExpanded = false)
    return if (toolPanel.mode == MapToolPanelMode.EXPANDED) general.expandTool() else general
}

/**
 * The REC header's gear, or the Record card's Settings: General settings > REC settings at the panel's current
 * height. Back from that page shows the REC panel, also from the Record card, which stays open meanwhile so a
 * recording can still start from it; the header's General settings shortcut reaches General settings.
 */
internal fun PhoneMapUiState.openRecordingSettingsAtCurrentSize(): PhoneMapUiState {
    val fromRecording = toolPanel.showsRecordingPanel() || recordingStartOpen
    val general = openGeneralSettingsAtCurrentSize()
    val recording = general.toolPanel.showFeatureSettingsSection(MapToolFeatureSettingsSection.GENERAL_RECORDING)
    if (!fromRecording) return general.copy(toolPanel = recording)
    val returning =
        recording.copy(
            returnsToRecording = true,
            openedOnSection = MapToolFeatureSettingsSection.GENERAL_RECORDING,
        )
    return general.copy(toolPanel = returning)
}

/** Back from the REC settings opened by the REC panel's gear: the REC panel again, at the same height. */
private fun MapToolPanelState.reopenRecordingPanel(): MapToolPanelState {
    val recording = close().select(MapTool.REC)
    return if (mode == MapToolPanelMode.EXPANDED) recording.expand() else recording
}

/** The REC panel is on screen, so the map's recording chip would only repeat its header. */
internal fun MapToolPanelState.showsRecordingPanel(): Boolean {
    val open = mode != MapToolPanelMode.CLOSED
    return activeTool == MapTool.REC && open
}

/** Back from a feature-settings page: parent folder, settings root, then the panel or map. */
private fun MapToolPanelState.featureSettingsBack(): MapToolPanelState =
    when {
        backReturnsToSettingsSearch -> showSettingsSearch()
        activeTool == MapTool.LAYER -> showMainContent()
        parentSettingsSection() != null -> copy(featureSettingsSection = checkNotNull(parentSettingsSection()))
        returnsToRecording && featureSettingsSection == openedOnSection -> reopenRecordingPanel()
        // The general settings root is the SETTINGS main page; returning there (not to a
        // feature-settings copy of it) restores that page's saved scroll position.
        activeTool == MapTool.SETTINGS -> showMainContent()
        openedOnSettings && featureSettingsSection == openedOnSection -> close()
        featureSettingsSection != MapToolFeatureSettingsSection.ROOT ->
            copy(featureSettingsSection = MapToolFeatureSettingsSection.ROOT)
        openedOnSettings -> close()
        else -> showMainContent()
    }

/** Folder opened from another settings page (not the root); Back returns to that page. */
private fun MapToolPanelState.parentSettingsSection(): MapToolFeatureSettingsSection? =
    when (featureSettingsSection) {
        MapToolFeatureSettingsSection.GENERAL_RECORDING_DASHBOARD,
        MapToolFeatureSettingsSection.GENERAL_RECORDING_SOURCE,
        MapToolFeatureSettingsSection.GENERAL_RECORDING_ADVANCED,
        -> MapToolFeatureSettingsSection.GENERAL_RECORDING
        MapToolFeatureSettingsSection.GENERAL_DATA -> MapToolFeatureSettingsSection.GENERAL_ADVANCED
        MapToolFeatureSettingsSection.GPX_ROUTING_ADVANCED -> MapToolFeatureSettingsSection.GPX_TOOLS
        MapToolFeatureSettingsSection.GUIDANCE_ADVANCED,
        MapToolFeatureSettingsSection.HIKE_BEST_START,
        -> MapToolFeatureSettingsSection.GENERAL_TURN_BY_TURN.takeIf { settingsTool == MapTool.SETTINGS }
        else -> null
    }

/** The optional upper map source used to compare online and offline coverage. */
internal sealed interface PhoneMapComparisonLayer {
    data class Online(
        val source: PhoneOnlineMapSource,
    ) : PhoneMapComparisonLayer

    data class Offline(
        val map: PhoneOfflineMap,
    ) : PhoneMapComparisonLayer
}

/** Keeps comparison presentation separate from the selected base map and its saved preference. */
internal data class PhoneMapComparisonState(
    val layer: PhoneMapComparisonLayer? = null,
    val transparencyPercent: Float = DEFAULT_PHONE_MAP_COMPARISON_TRANSPARENCY_PERCENT,
    val selectionGeneration: Long = 0L,
    val validationRequestGeneration: Long = 0L,
    /** Set by the panel or the blend bar; the map screen runs the swap and clears it. Not saved. */
    val swapRequested: Boolean = false,
) {
    @Suppress("MaxLineLength") // Keep this compact immutable state helper readable at its call sites.
    fun withTransparency(percent: Float): PhoneMapComparisonState = copy(transparencyPercent = percent.coerceIn(0f, 100f))

    fun isAvailableFor(
        base: PhoneMapSource,
        offlineMaps: List<PhoneOfflineMap>,
    ): Boolean =
        // No map has nothing to compare against, so choosing it turns Compare off.
        when (val selectedLayer = layer) {
            null -> true
            is PhoneMapComparisonLayer.Online ->
                base is PhoneMapSource.Online || base is PhoneMapSource.Offline
            is PhoneMapComparisonLayer.Offline ->
                base != PhoneMapSource.NoMap && selectedLayer.map in offlineMaps
        }
}

internal const val DEFAULT_PHONE_MAP_COMPARISON_TRANSPARENCY_PERCENT = 50f

internal data class PhoneMapComparisonSelectionCompletion(
    val state: PhoneMapUiState,
    val validationError: PhoneOfflineMapError? = null,
)

/** Map selection and semantic content visibility remain untouched when a tool panel changes. */
@Suppress("TooManyFunctions") // State transitions stay beside the immutable map-tool state they update.
internal data class PhoneMapUiState(
    val source: PhoneMapSource = PhoneMapSource.Online,
    val comparison: PhoneMapComparisonState = PhoneMapComparisonState(),
    val contentVisibility: MapContentVisibility = MapContentVisibility(),
    val toolPanel: MapToolPanelState = MapToolPanelState(),
    val toolLauncherExpanded: Boolean = false,
    /** The Record card opened from the New menu; not saved, so it never comes back after a restart. */
    val recordingStartOpen: Boolean = false,
    val mapMode: PhoneMapMode = PhoneMapMode(),
    val cameraCommand: PhoneMapCameraCommand? = null,
    val nextCameraCommandId: Long = 1L,
) {
    fun selectTool(tool: MapTool): PhoneMapUiState = copy(toolPanel = toolPanel.select(tool))

    fun openToolPage(
        tool: MapTool,
        featureSettings: Boolean,
    ): PhoneMapUiState {
        if (toolPanel.alreadyShowsFromSearch(tool, featureSettings)) return this
        val selected = closeTool().selectTool(tool).copy(toolLauncherExpanded = false)
        val content = if (featureSettings) selected.showFeatureSettings() else selected
        return if (featureSettings || tool == MapTool.SETTINGS) content.expandTool() else content
    }

    fun toggleToolLauncher(): PhoneMapUiState = copy(toolLauncherExpanded = !toolLauncherExpanded)

    fun expandTool(): PhoneMapUiState = copy(toolPanel = toolPanel.expand())

    fun collapseTool(): PhoneMapUiState = copy(toolPanel = toolPanel.collapse())

    fun closeTool(): PhoneMapUiState = copy(toolPanel = toolPanel.close())

    /** The Layers header legend button: the legend opens inside the Layers panel. */
    fun showMapLegend(): PhoneMapUiState {
        val legend = toolPanel.showFeatureSettingsSection(MapToolFeatureSettingsSection.MAP_LEGEND)
        return copy(toolPanel = legend)
    }

    /**
     * Back from a settings page's root. A content page opened from General settings (Maps,
     * Routes, POI) returns there, so General opens in the same frame. Closing the panel first left
     * a frame with no page while the host switched back, seen as a dark blink.
     */
    fun leaveSettingsPage(
        returnsToGeneral: Boolean,
    ): PhoneMapUiState {
        if (!returnsToGeneral) return closeSettingsPage()
        return openToolPage(MapTool.SETTINGS, featureSettings = false)
    }

    /** Drag-to-close passes through tiny sizes; keep the sizing the panel had before the drag. */
    fun closeToolAfterDrag(beforeDrag: MapToolPanelState): PhoneMapUiState = copy(toolPanel = beforeDrag.close())

    /** Settings opened from outside their panel, such as GPX creation from the route builder's gear. */
    fun openFeatureSettings(
        tool: MapTool,
        section: MapToolFeatureSettingsSection = MapToolFeatureSettingsSection.ROOT,
    ): PhoneMapUiState {
        val settings = closeTool().selectTool(tool).showFeatureSettings()
        val page = settings.toolPanel.showFeatureSettingsSection(section)
        return settings.copy(
            toolPanel = page.copy(openedOnSettings = true, openedOnSection = page.featureSettingsSection),
            toolLauncherExpanded = false,
        )
    }

    fun showFeatureSettings(): PhoneMapUiState = copy(toolPanel = toolPanel.showFeatureSettings())

    /** Content settings open inside the Library when it is the open panel, else in their own tool. */
    fun openContentSettings(tool: MapTool): PhoneMapUiState =
        if (toolPanel.activeTool == MapTool.LIBRARY) {
            copy(toolPanel = toolPanel.showLibrarySettings(tool))
        } else {
            openFeatureSettings(tool)
        }

    fun nextComparisonSelectionRequest(): PhoneMapUiState =
        copy(
            comparison =
                comparison.copy(
                    validationRequestGeneration = comparison.validationRequestGeneration + 1L,
                ),
        )

    fun changeBaseSource(source: PhoneMapSource): PhoneMapUiState =
        if (this.source == source) {
            this
        } else {
            copy(source = source).nextComparisonSelectionRequest()
        }

    fun completeOfflineComparisonSelection(
        requestGeneration: Long,
        layer: PhoneMapComparisonLayer.Offline,
        validationError: PhoneOfflineMapError?,
        offlineMaps: List<PhoneOfflineMap>,
    ): PhoneMapComparisonSelectionCompletion {
        if (
            comparison.validationRequestGeneration != requestGeneration ||
            !comparison.copy(layer = layer).isAvailableFor(source, offlineMaps)
        ) {
            return PhoneMapComparisonSelectionCompletion(this)
        }
        return if (validationError == null) {
            PhoneMapComparisonSelectionCompletion(selectComparisonLayer(layer))
        } else {
            PhoneMapComparisonSelectionCompletion(this, validationError)
        }
    }

    fun selectComparisonLayer(layer: PhoneMapComparisonLayer?): PhoneMapUiState =
        copy(
            comparison =
                comparison.copy(
                    layer = layer,
                    selectionGeneration = comparison.selectionGeneration + 1L,
                ),
        )

    fun clearFailedOfflineComparison(
        layer: PhoneMapComparisonLayer.Offline,
        selectionGeneration: Long,
    ): PhoneMapUiState =
        if (comparison.layer == layer && comparison.selectionGeneration == selectionGeneration) {
            selectComparisonLayer(null)
        } else {
            this
        }

    @Suppress("MaxLineLength") // Keep this immutable state transition beside the other tool actions.
    fun setComparisonTransparency(percent: Float): PhoneMapUiState = copy(comparison = comparison.withTransparency(percent))

    fun clearUnavailableComparison(offlineMaps: List<PhoneOfflineMap>): PhoneMapUiState =
        takeIf { !comparison.isAvailableFor(source, offlineMaps) }
            ?.selectComparisonLayer(null) ?: this

    fun requestZoom(delta: Int): PhoneMapUiState =
        copy(
            cameraCommand =
                PhoneMapCameraCommand(
                    id = nextCameraCommandId,
                    zoomDelta = delta,
                ),
            nextCameraCommandId = nextCameraCommandId + 1L,
        )

    fun requestSearchTarget(
        target: PhoneMapCoordinate,
        currentBearingDegrees: Float? = null,
    ): PhoneMapUiState =
        copy(
            mapMode = mapMode.detachFromLocation(currentBearingDegrees),
            cameraCommand = PhoneMapCameraCommand(id = nextCameraCommandId, target = target),
            nextCameraCommandId = nextCameraCommandId + 1L,
        )

    /**
     * Shows [target] in the middle of the visible map, above [bottomInsetPx] of covering bar, whatever the
     * location-marker anchor. [keepZoom] lets a following cursor keep the user's zoom.
     */
    fun requestVisibleCenterTarget(
        target: PhoneMapCoordinate,
        bottomInsetPx: Int,
        keepZoom: Boolean,
        currentBearingDegrees: Float? = null,
    ): PhoneMapUiState =
        copy(
            mapMode = mapMode.detachFromLocation(currentBearingDegrees),
            cameraCommand =
                PhoneMapCameraCommand(
                    id = nextCameraCommandId,
                    target = target,
                    keepZoom = keepZoom,
                    visibleCenterBottomInsetPx = bottomInsetPx.coerceAtLeast(0),
                ),
            nextCameraCommandId = nextCameraCommandId + 1L,
        )

    /** Frames an opened GPX: the map leaves the location and takes a zoom that fits the track. */
    fun requestTrackTarget(
        target: PhoneMapCoordinate,
        zoom: Double,
        currentBearingDegrees: Float? = null,
    ): PhoneMapUiState =
        copy(
            mapMode = mapMode.detachFromLocation(currentBearingDegrees),
            cameraCommand = PhoneMapCameraCommand(id = nextCameraCommandId, target = target, restoredZoom = zoom),
            nextCameraCommandId = nextCameraCommandId + 1L,
        )

    /** Startup centering keeps follow mode and zoom; only user camera actions detach. */
    fun requestStartCenter(
        target: PhoneMapCoordinate,
        zoom: Double? = null,
    ): PhoneMapUiState =
        copy(
            cameraCommand =
                PhoneMapCameraCommand(id = nextCameraCommandId, target = target, keepZoom = true, restoredZoom = zoom),
            nextCameraCommandId = nextCameraCommandId + 1L,
        )

    /** Keeps the visible map in place while a tool panel resizes it; follow mode is not changed. */
    fun requestPanelViewportCenter(target: PhoneMapCoordinate): PhoneMapUiState =
        copy(
            cameraCommand =
                PhoneMapCameraCommand(id = nextCameraCommandId, target = target, keepZoom = true, instant = true),
            nextCameraCommandId = nextCameraCommandId + 1L,
        )

    fun consumeCommand(id: Long): PhoneMapUiState = if (cameraCommand?.id == id) copy(cameraCommand = null) else this

    fun toggleMapOrientation(): PhoneMapUiState = copy(mapMode = mapMode.toggleOrientation())

    /**
     * The north indicator's tap. Online free mode leaves the camera where the user put it, so a turned free map
     * also gets a north-up camera command; following and offline maps take the bearing from the mode.
     */
    fun faceNorth(): PhoneMapUiState {
        val freeMapTurned =
            !mapMode.isOffline &&
                mapMode.follow == PhoneMapFollowMode.FREE &&
                (mapMode.manualBearingDegrees != null || mapMode.orientation == PhoneMapOrientation.HEADING_UP)
        val northMode = copy(mapMode = mapMode.faceNorth())
        if (!freeMapTurned) return northMode
        return northMode.copy(
            cameraCommand = PhoneMapCameraCommand(id = nextCameraCommandId, northUp = true),
            nextCameraCommandId = nextCameraCommandId + 1L,
        )
    }

    fun onMapBack(): PhoneMapUiState {
        val panelAfterBack = toolPanel.back()
        return when {
            toolLauncherExpanded -> copy(toolLauncherExpanded = false)
            panelAfterBack != toolPanel -> copy(toolPanel = panelAfterBack)
            else -> this
        }
    }
}
