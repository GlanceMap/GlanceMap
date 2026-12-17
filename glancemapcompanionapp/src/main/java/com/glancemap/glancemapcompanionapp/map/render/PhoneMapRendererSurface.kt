package com.glancemap.glancemapcompanionapp.map.render

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.glancemap.glancemapcompanionapp.map.comparison.PhoneMapLibreSurfaceMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.maplibre.MapRuntime
import com.glancemap.glancemapcompanionapp.map.maplibre.OnlineMapUnsupportedMessage
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreActiveSource
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreErrorCategory
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRenderError
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRenderErrorSource
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRenderErrorState
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRenderFailure
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRendererRef
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRendererRole
import com.glancemap.glancemapcompanionapp.map.maplibre.canDrawOnlineMap
import com.glancemap.glancemapcompanionapp.map.maplibre.mapSurface
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot

internal data class PhoneMapRendererSurfaceState(
    val role: PhoneMapLibreRendererRole,
    val mapMode: PhoneMapMode,
    val camera: PhoneMapCameraSnapshot,
    val source: PhoneOnlineMapSource,
    val provider: OnlineMapProvider,
    val attribution: String?,
    val active: Boolean,
    val visible: Boolean,
    val measurement: PhoneMapDistanceMeasurement?,
    val activeSource: PhoneMapLibreActiveSource,
)

internal data class PhoneMapRendererSurfaceActions(
    val runtime: () -> MapRuntime,
    val setRuntime: (MapRuntime) -> Unit,
    val errors: () -> PhoneMapLibreRenderErrorState,
    val setErrors: (PhoneMapLibreRenderErrorState) -> Unit,
    val measurementEnabled: () -> Boolean,
    val onTap: (PhoneMapCoordinate) -> Unit,
    val onLongPress: (PhoneMapCoordinate) -> Unit,
    val onTwoFingerTap: (PhoneMapCoordinate, PhoneMapCoordinate) -> Unit,
    val onMeasurementPointMoved: (Int, PhoneMapCoordinate) -> Unit,
    val onMeasurementDragChanged: (Int?) -> Unit,
)

@Composable
internal fun PhoneMapRendererSurface(
    state: PhoneMapRendererSurfaceState,
    actions: PhoneMapRendererSurfaceActions,
) {
    val context = LocalContext.current
    if (!remember(context) { context.canDrawOnlineMap() }) {
        // A comparison lies over the base map, so only the base explains itself.
        if (state.role == PhoneMapLibreRendererRole.BASE) OnlineMapUnsupportedMessage()
        return
    }
    mapSurface(
        mapMode = state.mapMode,
        initialCamera = state.camera,
        onlineSource = state.source,
        surfaceMode =
            if (state.role == PhoneMapLibreRendererRole.BASE) {
                PhoneMapLibreSurfaceMode.PRIMARY
            } else {
                PhoneMapLibreSurfaceMode.COMPARISON
            },
        additionalAttribution = state.attribution,
        isInteractive = state.active,
        onlineProvider = state.provider,
        onMapTap = actions.onTap,
        onMapLongPress = actions.onLongPress,
        onTwoFingerTap = actions.onTwoFingerTap,
        onMeasurementPointMoved = actions.onMeasurementPointMoved,
        onMeasurementDragChanged = actions.onMeasurementDragChanged,
        isMeasurementEnabled = actions.measurementEnabled,
        distanceMeasurement = state.measurement,
        onMapViewCreated = { createdMapView ->
            val runtime = actions.runtime().beginMapView(createdMapView, state.provider.id)
            actions.setRuntime(runtime)
            runtime.generation.renderer
        },
        currentGeneration = { actions.runtime().generation.renderer },
        onStyleReplacementRequested = { renderer, _, provider ->
            val nextRuntime = actions.runtime().beginStyleReplacement(renderer.mapView, provider.id)
            if (nextRuntime.generation.renderer == renderer.generation) {
                null
            } else {
                actions.setRuntime(nextRuntime)
                nextRuntime.generation.renderer
            }
        },
        isRendererCurrent = { renderer ->
            renderer.isCurrentIn(actions.runtime(), state.activeSource, state.role)
        },
        onMapReady = { callbackMapView, callbackMap ->
            actions.setRuntime(actions.runtime().acceptMapReady(callbackMapView, callbackMap))
        },
        onStyleReady = { callbackGeneration, callbackMapView, callbackMap ->
            actions.setRuntime(actions.runtime().acceptStyleReady(callbackGeneration, callbackMapView, callbackMap))
        },
        onRendererFailure = { failure -> recordRendererFailure(failure, state.role, state.activeSource, actions) },
        onRendererRecovered = { renderer, category ->
            recordRendererRecovery(renderer, category, state.role, state.activeSource, actions)
        },
        modifier = Modifier.fillMaxSize(),
        isVisible = state.visible,
    )
}

private fun recordRendererFailure(
    failure: PhoneMapLibreRenderFailure,
    role: PhoneMapLibreRendererRole,
    activeSource: PhoneMapLibreActiveSource,
    actions: PhoneMapRendererSurfaceActions,
) {
    val renderer = failure.renderer
    val nextErrors =
        actions.errors().recordFailureIfCurrent(
            error =
                PhoneMapLibreRenderError(
                    providerId = renderer.providerId,
                    source = renderer.source,
                    role = role,
                    generation = renderer.generation,
                    category = failure.category,
                ),
            rendererIsCurrent = actions.runtime().acceptsRendererCallback(renderer.generation, renderer.mapView),
            activeSource = activeSource,
        )
    if (nextErrors != null) actions.setErrors(nextErrors)
}

private fun recordRendererRecovery(
    renderer: PhoneMapLibreRendererRef,
    category: PhoneMapLibreErrorCategory,
    role: PhoneMapLibreRendererRole,
    activeSource: PhoneMapLibreActiveSource,
    actions: PhoneMapRendererSurfaceActions,
) {
    actions
        .errors()
        .clearAfterRecoveryIfCurrent(
            source = PhoneMapLibreRenderErrorSource(renderer.source, renderer.providerId),
            role = role,
            rendererIsCurrent = actions.runtime().acceptsRendererCallback(renderer.generation, renderer.mapView),
            activeSource = activeSource,
            recoveryCategory = category,
        )?.let(actions.setErrors)
}
