package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisState
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchResult
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolContentMode
import com.glancemap.glancemapcompanionapp.map.tools.MapToolFeatureSettingsSection
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelMode
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.glancemapcompanionapp.map.tools.backReturnsToSettingsSearch

internal data class PhoneMapBackInputs(
    val weatherSelection: Boolean = false,
    val hikePickingCheckpoint: Boolean = false,
    val settingsPage: Boolean = false,
    val initialToolSettings: Boolean = false,
    val routeBuilderVisible: Boolean = false,
    val isVisible: Boolean = true,
)

internal data class PhoneMapBackSlots(
    val ui: MutableState<PhoneMapUiState>,
    val searchOpen: MutableState<Boolean>,
    val searchSelection: MutableState<PhoneMapSearchResult?>,
    val analysis: PhoneMapRouteAnalysisState,
    val poiActive: MutableState<Boolean>,
    val poiDialog: MutableState<Boolean>,
    val poiBusy: MutableState<Boolean>,
    val poiPoint: MutableState<PhoneMapCoordinate?>,
    val poiError: MutableState<Boolean>,
)

internal data class PhoneMapBackActions(
    val cancelWeather: () -> Unit,
    val cancelCheckpoint: () -> Unit,
    val cancelSearch: () -> Unit,
    val closeRouteBuilder: () -> Unit,
    /** Leaves the trail open in the Find trails tab for its list; true when there was one. */
    val closeTrail: () -> Boolean,
    val openMenu: () -> Unit,
)

internal class PhoneMapBackNavigation(
    private val inputs: PhoneMapBackInputs,
    private val slots: PhoneMapBackSlots,
    private val actions: PhoneMapBackActions,
) {
    fun onToolPanelBack() {
        val ui = slots.ui.value
        if (ui.toolPanel.backReturnsToSettingsSearch) {
            slots.ui.value = ui.onMapBack()
            // A Maps, GPX or POI page is the host's own page: it goes back to General settings as well.
            if (inputs.initialToolSettings) actions.openMenu()
        } else if (inputs.settingsPage && ui.toolPanel.featureSettingsSection == MapToolFeatureSettingsSection.ROOT) {
            slots.ui.value = ui.leaveSettingsPage(returnsToGeneral = inputs.initialToolSettings)
            actions.openMenu()
        } else if (!backClosesTrail(ui) || !actions.closeTrail()) {
            slots.ui.value = ui.onMapBack()
        }
    }

    fun onBack() {
        when {
            inputs.weatherSelection -> actions.cancelWeather()
            inputs.settingsPage -> onToolPanelBack()
            inputs.hikePickingCheckpoint -> actions.cancelCheckpoint()
            slots.searchOpen.value -> {
                slots.searchOpen.value = false
                actions.cancelSearch()
            }
            slots.searchSelection.value != null -> slots.searchSelection.value = null
            slots.analysis.hasSelection() -> slots.analysis.clear()
            handlePoiBack() -> Unit
            inputs.routeBuilderVisible &&
                slots.ui.value.toolPanel.mode == MapToolPanelMode.CLOSED &&
                !slots.ui.value.toolLauncherExpanded -> actions.closeRouteBuilder()
            else -> onToolPanelBack()
        }
    }

    fun isEnabled(): Boolean =
        inputs.weatherSelection ||
            inputs.hikePickingCheckpoint ||
            slots.searchOpen.value ||
            slots.searchSelection.value != null ||
            slots.ui.value.toolPanel.mode != MapToolPanelMode.CLOSED ||
            slots.ui.value.toolLauncherExpanded ||
            slots.poiActive.value ||
            slots.poiDialog.value ||
            slots.poiPoint.value != null ||
            (inputs.isVisible && inputs.routeBuilderVisible) ||
            slots.analysis.hasSelection()

    /** A full panel shrinks first, as for every tool; then Back goes from the trail to the list. */
    private fun backClosesTrail(ui: PhoneMapUiState): Boolean =
        ui.toolPanel.activeTool == MapTool.HIKE &&
            ui.toolPanel.contentMode == MapToolContentMode.MAIN &&
            ui.toolPanel.mode == MapToolPanelMode.SPLIT &&
            !ui.toolLauncherExpanded

    private fun handlePoiBack(): Boolean =
        when {
            slots.poiDialog.value -> {
                if (!slots.poiBusy.value) {
                    slots.poiDialog.value = false
                    slots.poiPoint.value = null
                    slots.poiError.value = false
                }
                true
            }
            slots.poiPoint.value != null -> {
                slots.poiPoint.value = null
                slots.poiDialog.value = false
                slots.poiError.value = false
                true
            }
            slots.poiActive.value -> {
                slots.poiActive.value = false
                true
            }
            else -> false
        }
}
