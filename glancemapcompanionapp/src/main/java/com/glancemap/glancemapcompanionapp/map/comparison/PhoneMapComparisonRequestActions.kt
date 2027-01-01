package com.glancemap.glancemapcompanionapp.map.comparison

import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapError
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeConfig
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal data class PhoneMapComparisonRequestActions(
    val currentState: () -> PhoneMapUiState,
    val setState: (PhoneMapUiState) -> Unit,
    val persistOfflineTheme: () -> Unit,
    val validateOffline: suspend (PhoneOfflineMap) -> PhoneOfflineMapError?,
    val currentOfflineMaps: () -> List<PhoneOfflineMap>,
    val onValidationError: (PhoneOfflineMapError) -> Unit,
)

internal fun requestPhoneMapComparisonSelection(
    scope: CoroutineScope,
    layer: PhoneMapComparisonLayer?,
    actions: PhoneMapComparisonRequestActions,
) {
    val offlineLayer = layer as? PhoneMapComparisonLayer.Offline
    if (offlineLayer != null) actions.persistOfflineTheme()
    val request = actions.currentState().nextComparisonSelectionRequest()
    actions.setState(request)
    if (offlineLayer == null) {
        actions.setState(actions.currentState().selectComparisonLayer(layer))
    } else {
        val generation = request.comparison.validationRequestGeneration
        scope.launch {
            val error = actions.validateOffline(offlineLayer.map)
            val completion =
                actions.currentState().completeOfflineComparisonSelection(
                    requestGeneration = generation,
                    layer = offlineLayer,
                    validationError = error,
                    offlineMaps = actions.currentOfflineMaps(),
                )
            actions.setState(completion.state)
            completion.validationError?.let(actions.onValidationError)
        }
    }
}

internal data class PhoneMapComparisonSwapActions(
    val currentState: () -> PhoneMapUiState,
    val setState: (PhoneMapUiState) -> Unit,
    val validateOffline: suspend (PhoneOfflineMap) -> PhoneOfflineMapError?,
    val onValidationError: (PhoneOfflineMapError) -> Unit,
    val currentBaseTheme: () -> PhoneOfflineThemeConfig,
    val currentComparisonTheme: () -> PhoneOfflineThemeConfig,
    val currentOnlineSource: () -> PhoneOnlineMapSource,
    val selectOnline: (PhoneOnlineMapSource) -> Unit,
    val selectOffline: (PhoneOfflineMap) -> Unit,
    val changeBaseTheme: (PhoneOfflineThemeConfig) -> Unit,
    val saveComparisonTheme: (PhoneOfflineThemeConfig) -> Unit,
)

internal fun requestPhoneMapComparisonSwap(
    scope: CoroutineScope,
    actions: PhoneMapComparisonSwapActions,
) {
    val state = actions.currentState()
    if (!state.comparison.swapRequested) return
    actions.setState(state.copy(comparison = state.comparison.copy(swapRequested = false)))
    val upper = actions.currentState().comparison.layer ?: return
    val request = actions.currentState().nextComparisonSelectionRequest()
    actions.setState(request)
    scope.launch {
        val error = if (upper is PhoneMapComparisonLayer.Offline) actions.validateOffline(upper.map) else null
        val current = actions.currentState()
        val selectionIsCurrent =
            current.comparison.validationRequestGeneration == request.comparison.validationRequestGeneration &&
                current.comparison.layer == upper &&
                current.source == request.source
        if (selectionIsCurrent) {
            if (error != null) {
                actions.onValidationError(error)
            } else {
                val oldBaseTheme = actions.currentBaseTheme()
                val oldComparisonTheme = actions.currentComparisonTheme()
                val swapped = actions.currentState().swapComparison(actions.currentOnlineSource())
                when (upper) {
                    is PhoneMapComparisonLayer.Online -> actions.selectOnline(upper.source)
                    is PhoneMapComparisonLayer.Offline -> actions.selectOffline(upper.map)
                }
                actions.setState(swapped)
                actions.changeBaseTheme(oldComparisonTheme)
                actions.saveComparisonTheme(oldBaseTheme)
            }
        }
    }
}
