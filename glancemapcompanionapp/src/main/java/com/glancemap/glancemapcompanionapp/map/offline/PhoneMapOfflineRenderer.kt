package com.glancemap.glancemapcompanionapp.map.offline

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassSensorSource
import com.glancemap.glancemapcompanionapp.map.conditions.MaintainPhoneConditions
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapZoomHold
import com.glancemap.glancemapcompanionapp.map.mapsforge.OfflineMapSurface
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapSurfaceState
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapsforgeCallbacks

internal data class PhoneMapOfflineRendererInputs(
    val surfaceInputs: PhoneMapOfflineSurfaceInputs,
    val baseTheme: PhoneOfflineThemeConfig,
    val currentComparisonTheme: () -> PhoneOfflineThemeConfig,
    val ownership: PhoneMapOfflineCallbackOwnership,
    val actions: PhoneMapOfflineCallbackActions,
    val zoomHold: PhoneMapZoomHold,
    val visible: Boolean,
)

internal data class PhoneMapOfflineRendererPresentation(
    val state: PhoneOfflineMapSurfaceState,
    val callbacks: PhoneOfflineMapsforgeCallbacks,
    val zoomHold: PhoneMapZoomHold?,
    val visible: Boolean,
    val role: PhoneOfflineMapRendererRole,
)

internal fun phoneMapOfflineBaseRendererPresentation(
    map: PhoneOfflineMap?,
    inputs: PhoneMapOfflineRendererInputs,
): PhoneMapOfflineRendererPresentation {
    val visible = inputs.visible && inputs.surfaceInputs.handover.baseVisible
    val state = phoneMapOfflineBaseSurfaceState(map, inputs.baseTheme, inputs.surfaceInputs)
    val zoomHold = inputs.zoomHold.takeUnless { inputs.surfaceInputs.comparisonOwnsFollowAndCommands }
    val callbacks = phoneMapOfflineBaseCallbacks(inputs.ownership, inputs.actions)
    return PhoneMapOfflineRendererPresentation(state, callbacks, zoomHold, visible, PhoneOfflineMapRendererRole.BASE)
}

internal fun phoneMapOfflineComparisonRendererPresentation(
    map: PhoneOfflineMap,
    inputs: PhoneMapOfflineRendererInputs,
): PhoneMapOfflineRendererPresentation {
    val state = phoneMapOfflineComparisonSurfaceState(map, inputs.currentComparisonTheme(), inputs.surfaceInputs)
    val zoomHold = inputs.zoomHold.takeIf { inputs.surfaceInputs.comparisonOwnsFollowAndCommands }
    val callbacks = phoneMapOfflineComparisonCallbacks(inputs.ownership, inputs.actions)
    val visible = inputs.visible && inputs.surfaceInputs.handover.comparisonVisible
    return PhoneMapOfflineRendererPresentation(
        state,
        callbacks,
        zoomHold,
        visible,
        PhoneOfflineMapRendererRole.COMPARISON,
    )
}

@Composable
internal fun PhoneMapOfflineRenderer(
    presentation: PhoneMapOfflineRendererPresentation,
    compassSource: PhoneCompassSensorSource,
) {
    if (presentation.role == PhoneOfflineMapRendererRole.BASE) MaintainPhoneConditions(presentation.visible)
    // No map has no file, so it always takes the Mapsforge surface below.
    val mbtilesMap = presentation.state.map?.takeIf { it.isMbtiles }
    if (mbtilesMap != null) {
        MbtilesRenderer(presentation, mbtilesMap, compassSource)
        return
    }
    OfflineMapSurface(
        state = presentation.state,
        callbacks = presentation.callbacks,
        modifier = Modifier.fillMaxSize(),
        isVisible = presentation.visible,
        rendererRole = presentation.role,
        zoomHold = presentation.zoomHold,
    )
}
