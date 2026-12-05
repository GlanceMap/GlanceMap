package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.map.comparison.PhoneMapComparisonRequestActions
import com.glancemap.glancemapcompanionapp.map.comparison.requestPhoneMapComparisonSelection
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapError
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeConfig
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import kotlinx.coroutines.CoroutineScope

internal data class PhoneMapLayerPanelDependencies(
    val ui: MutableState<PhoneMapUiState>,
    val comparisonTheme: MutableState<PhoneOfflineThemeConfig>,
    val saveComparisonTheme: (PhoneOfflineThemeConfig) -> PhoneOfflineThemeConfig,
    val validateOffline: suspend (PhoneOfflineMap) -> PhoneOfflineMapError?,
    val currentOfflineMaps: () -> List<PhoneOfflineMap>,
    val onValidationError: (PhoneOfflineMapError) -> Unit,
    val selectOnline: (PhoneOnlineMapSource) -> Unit,
    val selectOffline: (PhoneOfflineMap) -> Unit,
)

internal class PhoneMapLayerPanelActions(
    private val scope: CoroutineScope,
    private val dependencies: PhoneMapLayerPanelDependencies,
) {
    fun selectBase(layer: PhoneMapComparisonLayer) {
        when (layer) {
            is PhoneMapComparisonLayer.Online -> dependencies.selectOnline(layer.source)
            is PhoneMapComparisonLayer.Offline -> dependencies.selectOffline(layer.map)
        }
    }

    fun changeComparisonTheme(config: PhoneOfflineThemeConfig) {
        dependencies.comparisonTheme.value = dependencies.saveComparisonTheme(config)
    }

    fun requestSwap() {
        dependencies.ui.value =
            dependencies.ui.value.copy(
                comparison =
                    dependencies.ui.value.comparison
                        .copy(swapRequested = true),
            )
    }

    fun selectComparison(layer: PhoneMapComparisonLayer?) {
        requestPhoneMapComparisonSelection(
            scope = scope,
            layer = layer,
            actions =
                PhoneMapComparisonRequestActions(
                    currentState = { dependencies.ui.value },
                    setState = { dependencies.ui.value = it },
                    persistOfflineTheme = {
                        dependencies.comparisonTheme.value =
                            dependencies.saveComparisonTheme(dependencies.comparisonTheme.value)
                    },
                    validateOffline = dependencies.validateOffline,
                    currentOfflineMaps = dependencies.currentOfflineMaps,
                    onValidationError = dependencies.onValidationError,
                ),
        )
    }

    fun setTransparency(percent: Float) {
        dependencies.ui.value = dependencies.ui.value.setComparisonTransparency(percent)
    }
}
