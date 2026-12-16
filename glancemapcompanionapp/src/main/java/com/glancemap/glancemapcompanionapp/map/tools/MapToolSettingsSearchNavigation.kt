package com.glancemap.glancemapcompanionapp.map.tools

/** The panel state that shows this page, as if it was opened from its own settings. */
internal fun MapToolSettingsPage.panelState(): MapToolPanelState =
    MapToolPanelState(
        activeTool = tool,
        mode = MapToolPanelMode.EXPANDED,
        contentMode = MapToolContentMode.FEATURE_SETTINGS,
        featureSettingsSection = section,
    )

/** Titles of the pages from General settings to this one, following the same parents as Back. */
internal fun MapToolSettingsPage.titleTrail(): List<Int> =
    generateSequence(panelState()) { page -> page.back().takeIf { it.hasFeatureSettingsBack } }
        .map { page -> page.featureSettingsSection.titleResource(tool) }
        .toList()
        .reversed()

/** Back from the page a search result opened returns to the results. */
internal val MapToolPanelState.backReturnsToSettingsSearch: Boolean
    get() = openedFromSearch && hasFeatureSettingsBack && featureSettingsSection == openedOnSection

/** General settings' search page, whichever tool's page the panel shows now. */
internal fun MapToolPanelState.showSettingsSearch(): MapToolPanelState =
    copy(
        activeTool = MapTool.SETTINGS,
        contentMode = MapToolContentMode.FEATURE_SETTINGS,
        featureSettingsSection = MapToolFeatureSettingsSection.GENERAL_SEARCH,
        librarySettingsTool = null,
        openedOnSettings = false,
        openedFromSearch = false,
        openedOnSection = MapToolFeatureSettingsSection.ROOT,
    )

/** The search opens at full height, so the keyboard does not cover the field and the results. */
internal fun PhoneMapUiState.openSettingsSearch(): PhoneMapUiState {
    val search = toolPanel.expand().showSettingsSearch()
    return copy(toolPanel = search)
}

internal fun PhoneMapUiState.openSettingsSearchResult(page: MapToolSettingsPage): PhoneMapUiState =
    copy(
        toolPanel =
            toolPanel.copy(
                activeTool = page.tool,
                contentMode = MapToolContentMode.FEATURE_SETTINGS,
                featureSettingsSection = page.section,
                openedFromSearch = true,
                openedOnSection = page.section,
            ),
        toolLauncherExpanded = false,
    )

/**
 * Going from the search to a Maps, GPX or POI result and back also changes the page the settings host shows.
 * The panel is already there, so the host's change must not reset it to that tool's first page.
 */
internal fun MapToolPanelState.alreadyShowsFromSearch(
    tool: MapTool,
    featureSettings: Boolean,
): Boolean {
    if (activeTool != tool || mode != MapToolPanelMode.EXPANDED || !hasFeatureSettingsBack) return false
    return if (featureSettings) {
        openedFromSearch
    } else {
        featureSettingsSection == MapToolFeatureSettingsSection.GENERAL_SEARCH
    }
}
