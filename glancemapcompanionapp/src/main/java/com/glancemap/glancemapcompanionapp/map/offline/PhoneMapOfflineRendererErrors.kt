package com.glancemap.glancemapcompanionapp.map.offline

import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState

internal class PhoneMapOfflineRendererErrors(
    private val ui: MutableState<PhoneMapUiState>,
    private val error: MutableState<PhoneOfflineMapError?>,
    private val locationMessage: MutableState<Int?>,
    private val comparison: PhoneMapComparisonLayer.Offline?,
    private val comparisonSelectionGeneration: Long,
    private val switchToOnline: () -> Unit,
) {
    fun onBaseError(failure: PhoneOfflineMapError) {
        switchToOnline()
        error.value = failure
    }

    fun onComparisonError(failure: PhoneOfflineMapError) {
        comparison?.let { layer ->
            val recovered = ui.value.clearFailedOfflineComparison(layer, comparisonSelectionGeneration)
            if (recovered != ui.value) {
                error.value = failure
                ui.value = recovered
            }
        }
    }

    fun onFollowUnavailable() {
        ui.value = ui.value.copy(mapMode = ui.value.mapMode.detachFromLocation())
        locationMessage.value = R.string.map_location_outside_offline_map
    }
}
