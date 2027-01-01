package com.glancemap.glancemapcompanionapp.map.render

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.glancemap.glancemapcompanionapp.map.magnifier.PhoneMapMagnifierState
import com.glancemap.glancemapcompanionapp.map.magnifier.phoneMapMagnifierGesture
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer

internal data class PhoneMap2DRendererState(
    val source: PhoneMapSource,
    val hidden: Boolean,
    val onlineComparison: PhoneMapComparisonLayer.Online?,
    val offlineComparison: PhoneMapComparisonLayer.Offline?,
)

internal data class PhoneMap2DRendererSlots(
    val onlineBase: @Composable () -> Unit,
    /** A null map is No map: the same offline surface, kept across the switch, with no map file. */
    val offlineBase: @Composable (PhoneOfflineMap?) -> Unit,
    val onlineComparison: @Composable (PhoneMapComparisonLayer.Online, Boolean) -> Unit,
    val offlineComparison: @Composable (PhoneMapComparisonLayer.Offline) -> Unit,
)

@Composable
internal fun PhoneMap2DRendererLayers(
    state: PhoneMap2DRendererState,
    slots: PhoneMap2DRendererSlots,
    magnifier: PhoneMapMagnifierState,
) {
    if (state.hidden) {
        Box(modifier = Modifier.fillMaxSize())
    } else {
        Box(Modifier.fillMaxSize().phoneMapMagnifierGesture(magnifier)) { PhoneMap2DRenderers(state, slots) }
    }
}

@Composable
private fun PhoneMap2DRenderers(
    state: PhoneMap2DRendererState,
    slots: PhoneMap2DRendererSlots,
) {
    when (val source = state.source) {
        PhoneMapSource.Online -> {
            slots.onlineBase()
            state.onlineComparison?.let { slots.onlineComparison(it, true) }
        }
        is PhoneMapSource.Offline, PhoneMapSource.NoMap -> {
            slots.offlineBase((source as? PhoneMapSource.Offline)?.map)
            state.onlineComparison?.let { slots.onlineComparison(it, false) }
        }
    }
    state.offlineComparison?.let { slots.offlineComparison(it) }
}
