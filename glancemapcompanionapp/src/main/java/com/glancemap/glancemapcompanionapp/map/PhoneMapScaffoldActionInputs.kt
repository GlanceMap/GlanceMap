package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.MutableState
import androidx.compose.ui.geometry.Rect
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapGuardedControl
import com.glancemap.glancemapcompanionapp.map.offline.bundle.fraction
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingStartCardInputs
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelState
import com.glancemap.glancemapcompanionapp.map.tools.MapToolScaffoldActions
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.glancemapcompanionapp.map.tools.closeSettingsPage
import com.glancemap.glancemapcompanionapp.map.tools.cycleSize
import com.glancemap.glancemapcompanionapp.map.tools.openGeneralSettingsAtCurrentSize
import com.glancemap.glancemapcompanionapp.map.tools.openRecordingSettingsAtCurrentSize
import com.glancemap.glancemapcompanionapp.map.tools.openSettingsSearch
import com.glancemap.glancemapcompanionapp.map.tools.reopenLastTool
import com.glancemap.glancemapcompanionapp.map.tools.resize

internal data class PhoneMapScaffoldActionInputs(
    val ui: MutableState<PhoneMapUiState>,
    val settingsPage: Boolean,
    val savePanelSizing: (MapToolPanelState) -> Unit,
    val onAddPoi: () -> Unit,
    val onGuardedBounds: (PhoneMapGuardedControl, Rect?) -> Unit,
    val onOpenGpxTools: () -> Unit,
    val onBack: () -> Unit,
    val onOpenMenu: () -> Unit,
    /** The screen's general settings and how it saves them, for the Record card's Hike / Bike switch. */
    val general: MutableState<PhoneGeneralSettings>? = null,
    val saveGeneral: (PhoneGeneralSettings) -> PhoneGeneralSettings = { it },
)

internal fun phoneMapScaffoldActions(inputs: PhoneMapScaffoldActionInputs): MapToolScaffoldActions =
    MapToolScaffoldActions(
        onToolSelected = { tool -> inputs.ui.value = inputs.ui.value.selectTool(tool) },
        onToggleLauncher = { inputs.ui.value = inputs.ui.value.toggleToolLauncher() },
        onAddPoi = inputs.onAddPoi,
        onGuardedBounds = inputs.onGuardedBounds,
        onOpenRecording = { inputs.ui.value = inputs.ui.value.selectTool(MapTool.REC) },
        onOpenGpxTools = inputs.onOpenGpxTools,
        onCycleSize = {
            val current = inputs.ui.value
            inputs.ui.value = current.copy(toolPanel = current.toolPanel.cycleSize())
            inputs.savePanelSizing(inputs.ui.value.toolPanel)
        },
        onResize = { fraction ->
            val current = inputs.ui.value
            inputs.ui.value = current.copy(toolPanel = current.toolPanel.resize(fraction))
        },
        onResizeFinished = { inputs.savePanelSizing(inputs.ui.value.toolPanel) },
        onBack = inputs.onBack,
        onClose = {
            if (inputs.settingsPage) {
                inputs.ui.value = inputs.ui.value.closeSettingsPage()
                inputs.onOpenMenu()
            } else {
                inputs.ui.value = inputs.ui.value.closeTool()
            }
        },
        onReopen = { inputs.ui.value = inputs.ui.value.reopenLastTool() },
        onFeatureSettings = { inputs.ui.value = inputs.ui.value.showFeatureSettings() },
        onOpenGeneralSettings = { inputs.ui.value = inputs.ui.value.openGeneralSettingsAtCurrentSize() },
        onSearchSettings = { inputs.ui.value = inputs.ui.value.openSettingsSearch() },
        onOpenRecordingSettings = { inputs.ui.value = inputs.ui.value.openRecordingSettingsAtCurrentSize() },
        onDragClose = { beforeDrag -> inputs.ui.value = inputs.ui.value.closeToolAfterDrag(beforeDrag) },
        recordingStart =
            inputs.general?.let { general ->
                PhoneRecordingStartCardInputs(
                    isOpen = { inputs.ui.value.recordingStartOpen },
                    onDismiss = { inputs.ui.value = inputs.ui.value.copy(recordingStartOpen = false) },
                    settings = { general.value },
                    onSettingsChanged = { general.value = inputs.saveGeneral(it) },
                )
            },
        onOpenRecordingStart = { inputs.ui.value = inputs.ui.value.copy(recordingStartOpen = true) },
    )
