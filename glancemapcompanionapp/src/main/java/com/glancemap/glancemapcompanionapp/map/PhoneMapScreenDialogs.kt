package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.offline.OfflineThemeSelector
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeConfig
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleDialog
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleUiState
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleViewModel
import com.glancemap.glancemapcompanionapp.map.offline.bundle.phoneOfflineBundleSuggestedAreas
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapPreferences
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings

/** The map screen state the offline theme and bundle download dialogs read and change. */
internal data class PhoneMapScreenDialogSlots(
    val showThemeSelector: MutableState<Boolean>,
    val offlineTheme: MutableState<PhoneOfflineThemeConfig>,
    val comparisonTheme: MutableState<PhoneOfflineThemeConfig>,
    val showBundleDownload: MutableState<Boolean>,
    val bundleAreaId: MutableState<String?>,
    val mapSettings: MutableState<PhoneMapSettings>,
)

internal data class PhoneMapScreenDialogInputs(
    val visible: Boolean,
    val preferences: PhoneMapPreferences,
    val slots: PhoneMapScreenDialogSlots,
    val bundles: PhoneOfflineBundleViewModel,
    val bundleUiState: PhoneOfflineBundleUiState,
    /** The map's current location, used to suggest the bundle covering it; null without a fix or permission. */
    val location: PhoneMapLocation? = null,
)

/** The dialogs the map opens over its page: the offline map theme and the map data download. */
@Composable
internal fun PhoneMapScreenDialogs(inputs: PhoneMapScreenDialogInputs) {
    val slots = inputs.slots
    val themePreferences = inputs.preferences.offlineTheme
    if (inputs.visible && slots.showThemeSelector.value) {
        OfflineThemeSelector(
            config = slots.offlineTheme.value,
            onDismiss = { slots.showThemeSelector.value = false },
            onChange = { config -> slots.offlineTheme.value = themePreferences.save(config) },
            onCatalogChanged = {
                slots.offlineTheme.value = themePreferences.load()
                slots.comparisonTheme.value = themePreferences.loadComparison()
            },
        )
    }
    if (inputs.visible && slots.showBundleDownload.value) {
        PhoneMapBundleDownloadDialog(inputs)
    }
}

@Composable
private fun PhoneMapBundleDownloadDialog(inputs: PhoneMapScreenDialogInputs) {
    val slots = inputs.slots
    val bundles = inputs.bundles
    val areaId = slots.bundleAreaId.value
    val latitude = inputs.location?.latitude
    val longitude = inputs.location?.longitude
    val suggestedAreas = remember(latitude, longitude) { phoneOfflineBundleSuggestedAreas(latitude, longitude) }
    PhoneOfflineBundleDialog(
        uiState = inputs.bundleUiState,
        onDismiss = {
            slots.showBundleDownload.value = false
            slots.bundleAreaId.value = null
        },
        onStart = { selection ->
            slots.mapSettings.value =
                inputs.preferences.map.save(slots.mapSettings.value.copy(demSource = selection.demSource))
            bundles.start(selection)
        },
        onPause = bundles::pause,
        onStop = bundles::stop,
        onCancel = bundles::cancel,
        onResume = bundles::resume,
        onUpdatePausedSelection = bundles::updatePausedSelection,
        onCheckForUpdates = bundles::checkForUpdates,
        onRefreshSelected = bundles::refreshSelected,
        onToggleRefreshSelection = bundles::toggleRefreshSelection,
        onClearUpdateChecks = bundles::clearUpdateChecks,
        initialDemSource = slots.mapSettings.value.demSource,
        initialAreaId = areaId,
        initialIncludeRouting = areaId == null,
        suggestedAreas = suggestedAreas,
    )
}
