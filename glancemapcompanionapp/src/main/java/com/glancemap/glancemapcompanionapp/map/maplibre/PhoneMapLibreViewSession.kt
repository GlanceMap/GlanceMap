package com.glancemap.glancemapcompanionapp.map.maplibre

import android.view.View
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapPanelCover
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapVisibleArea
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.diagnostics.PhoneMapViewportTelemetry
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapTouchDetectorCleanup
import com.glancemap.glancemapcompanionapp.map.maplibre.mapLibreOnlineStyle
import com.glancemap.glancemapcompanionapp.map.maplibre.prepareOnlineAttribution
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.render.OnlineMapProvider
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

internal data class PhoneMapViewCallbacks(
    val onTwoFingerTap: (PhoneMapCoordinate, PhoneMapCoordinate) -> Unit,
    val onMeasurementPointMoved: (Int, PhoneMapCoordinate) -> Unit = { _, _ -> },
    val onMeasurementDragChanged: (Int?) -> Unit = {},
    val onMapTap: (PhoneMapCoordinate) -> Unit,
    val onMapLongPress: (PhoneMapCoordinate) -> Unit,
    val onCreated: (MapView) -> Long,
    val currentGeneration: () -> Long,
    val onStyleReplacementRequested: (
        PhoneMapLibreRendererRef,
        PhoneOnlineMapSource,
        OnlineMapProvider,
    ) -> Long?,
    val isRendererCurrent: (PhoneMapLibreRendererRef) -> Boolean,
    val onMapReady: (MapView, MapLibreMap) -> Unit,
    val onStyleReady: (Long, MapView, MapLibreMap) -> Unit,
    val onRendererFailure: (PhoneMapLibreRenderFailure) -> Unit,
    val onRendererRecovered: (PhoneMapLibreRendererRef, PhoneMapLibreErrorCategory) -> Unit,
)

internal data class PhoneMapViewRendererCallbacks(
    val isCurrent: (PhoneMapLibreRendererRef) -> Boolean,
    val onStyleReplacementRequested: (
        PhoneMapLibreRendererRef,
        PhoneOnlineMapSource,
        OnlineMapProvider,
    ) -> Long?,
    val onFailure: (PhoneMapLibreRenderFailure) -> Unit,
    val onRecovered: (PhoneMapLibreRendererRef, PhoneMapLibreErrorCategory) -> Unit,
)

internal data class PhoneMapViewGestures(
    val onTwoFingerTap: (PhoneMapCoordinate, PhoneMapCoordinate) -> Unit,
    val onMeasurementPointMoved: (Int, PhoneMapCoordinate) -> Unit,
    val onMeasurementDragChanged: (Int?) -> Unit,
    val onMapTap: (PhoneMapCoordinate) -> Unit,
    val onMapLongPress: (PhoneMapCoordinate) -> Unit,
)

internal data class PhoneMapViewLatestState(
    val mapMode: PhoneMapMode,
    val distanceMeasurement: PhoneMapDistanceMeasurement?,
    val isMeasurementEnabled: () -> Boolean,
    val gestures: PhoneMapViewGestures,
    val rendererCallbacks: PhoneMapViewRendererCallbacks,
)

internal data class PhoneMapLibreStyleKey(
    val source: PhoneOnlineMapSource,
    val provider: OnlineMapProvider,
    val additionalAttribution: String?,
)

internal class PhoneMapLibreViewSession(
    initialRenderer: PhoneMapLibreRendererRef,
    private val cleanup: PhoneMapTouchDetectorCleanup,
    private val callbacks: PhoneMapViewCallbacks,
    private val onRendererChanged: (PhoneMapLibreRendererRef) -> Unit,
    initialStyle: PhoneMapLibreStyleKey,
    initialCamera: PhoneMapCameraSnapshot,
) {
    val mapView = initialRenderer.mapView
    var renderer = initialRenderer
        private set
    private var desiredStyle = initialStyle
    private var requestedStyle: PhoneMapLibreStyleKey? = null
    private var map: MapLibreMap? = null
    private var initialCameraApplied = false
    private var currentInitialCamera = initialCamera
    private var styleRequestId = 0L
    private var disposed = false

    fun resetMeasurementGesture() = cleanup.resetMeasurementGesture()

    fun updateStyle(
        style: PhoneMapLibreStyleKey,
        initialCamera: PhoneMapCameraSnapshot,
    ) {
        if (disposed || mapView.isDestroyed) return
        currentInitialCamera = initialCamera
        if (style != desiredStyle && !replaceStyle(style)) return
        applyRequestedStyle()
    }

    private fun replaceStyle(style: PhoneMapLibreStyleKey): Boolean {
        val previous = renderer
        val nextGeneration =
            callbacks.onStyleReplacementRequested(previous, style.source, style.provider) ?: return false
        mapView
            .phoneMapLibreRendererBoundary(previous, nextGeneration, style.provider.id)
            .log("renderer_replacement_requested")
        val disposalBoundary =
            mapView.phoneMapLibreRendererBoundary(
                previous,
                nextGeneration,
                detail = "reason=provider_style_replaced renderer=${previous.identity.rendererId}",
            )
        PhoneMapLibreRenderDiagnostics.rendererDisposalBegin(disposalBoundary)
        PhoneMapLibreRenderDiagnostics.rendererDisposalComplete(previous.identity, disposalBoundary)
        val identity =
            PhoneMapLibreRenderDiagnostics.rendererCreated(
                role = previous.identity.role,
                generation = nextGeneration,
                source = style.source,
                providerId = style.provider.id,
                boundary =
                    mapView.phoneMapLibreRendererBoundary(
                        previous,
                        nextGeneration,
                        style.provider.id,
                        "reason=provider_style_replaced",
                    ),
            )
        renderer =
            PhoneMapLibreRendererRef(
                identity = identity,
                generation = nextGeneration,
                mapView = mapView,
                source = style.source,
                providerId = style.provider.id,
            )
        onRendererChanged(renderer)
        desiredStyle = style
        requestedStyle = null
        return true
    }

    fun mapReady(activeMap: MapLibreMap) {
        if (disposed || mapView.isDestroyed || !callbacks.isRendererCurrent(renderer)) return
        map = activeMap
        activeMap.phoneMapVisibleBottomInsetPx = panelCover.bottomInsetPx
        activeMap.phoneMapVisibleSideInsets = panelCover.sideInsets
        activeMap.removeOnCameraMoveListener(viewportCameraListener)
        activeMap.addOnCameraMoveListener(viewportCameraListener)
        mapView.removeOnLayoutChangeListener(viewportLayoutListener)
        mapView.addOnLayoutChangeListener(viewportLayoutListener)
        callbacks.onMapReady(mapView, activeMap)
        applyRequestedStyle()
    }

    private var panelCover = PhoneMapPanelCover()
    private val viewportTelemetry = PhoneMapViewportTelemetry { "maplibre_${renderer.identity.rendererId}" }
    private var lastViewportCamera: List<Any?>? = null

    // Padding updates for the visible area also report camera moves; count only real camera changes.
    private val viewportCameraListener =
        MapLibreMap.OnCameraMoveListener {
            val camera = map?.cameraPosition ?: return@OnCameraMoveListener
            val key = listOf(camera.target, camera.zoom, camera.bearing, camera.tilt)
            if (key != lastViewportCamera) {
                lastViewportCamera = key
                viewportTelemetry.onCameraMoved()
            }
        }
    private val viewportLayoutListener =
        View.OnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
            viewportTelemetry.onRendererSize(view.width, view.height, panelCover.bottomInsetPx)
        }

    /**
     * The docked panel covers the bottom of the full-height map, or a half-screen panel one side of the
     * window-wide map (see [PhoneMapVisibleArea]). A map being browsed stays where it is on screen.
     */
    fun updateVisibleArea(cover: PhoneMapPanelCover) {
        val previous = panelCover
        if (cover == previous) return
        panelCover = cover
        val activeMap = map?.takeUnless { disposed || mapView.isDestroyed } ?: return
        activeMap.phoneMapVisibleBottomInsetPx = cover.bottomInsetPx
        activeMap.phoneMapVisibleSideInsets = cover.sideInsets
        var paddingChanged = false
        viewportTelemetry.ownCameraMove {
            paddingChanged = activeMap.phoneMapLastMarkerAnchor?.let(activeMap::applyPhoneMapMarkerAnchor) == true
            if (paddingChanged && cover.isPanelResizeOf(previous)) activeMap.keepBrowsedMapInPlace()
        }
        if (cover.bottomInsetPx != previous.bottomInsetPx) {
            viewportTelemetry.onInsetApplied(cover.bottomInsetPx, paddingChanged)
        }
    }

    fun disposeListeners() {
        if (disposed) return
        disposed = true
        map?.removeOnCameraMoveListener(viewportCameraListener)
        mapView.removeOnLayoutChangeListener(viewportLayoutListener)
        viewportTelemetry.dispose()
        cleanup.dispose()
    }

    fun rendererDisposalBegin(reason: String) {
        PhoneMapLibreRenderDiagnostics.rendererDisposalBegin(
            boundary =
                mapView.phoneMapLibreRendererBoundary(
                    renderer,
                    renderer.generation + 1L,
                    detail = "reason=$reason renderer=${renderer.identity.rendererId}",
                ),
        )
    }

    fun rendererDisposalComplete(reason: String) {
        PhoneMapLibreRenderDiagnostics.rendererDisposalComplete(
            identity = renderer.identity,
            boundary =
                mapView.phoneMapLibreRendererBoundary(
                    renderer,
                    renderer.generation + 1L,
                    detail = "reason=$reason renderer=${renderer.identity.rendererId}",
                ),
        )
    }

    private fun applyRequestedStyle() {
        val activeMap = map ?: return
        if (disposed || mapView.isDestroyed || requestedStyle == desiredStyle) return
        val style = desiredStyle
        val rendererGeneration = renderer.generation
        val rendererIdentity = renderer.identity
        val requestId = ++styleRequestId
        requestedStyle = style
        PhoneMapLibreRenderDiagnostics.styleLoadStarted(
            identity = rendererIdentity,
            boundary =
                mapView.phoneMapLibreRendererBoundary(
                    renderer,
                    rendererGeneration,
                    rendererIdentity.providerId,
                    "renderer=${rendererIdentity.rendererId}",
                ),
        )
        activeMap.setStyle(style.provider.mapLibreOnlineStyle(style.additionalAttribution)) { loadedStyle ->
            if (
                !lifecycleIsAlive ||
                !isStyleRequestCurrent(requestId, rendererGeneration, rendererIdentity) ||
                !isActiveLoadedStyle(map, activeMap, loadedStyle)
            ) {
                mapView.logStaleStyleCallback(
                    StaleStyleCallback(rendererIdentity, rendererGeneration, requestId, styleRequestId),
                    renderer,
                )
                return@setStyle
            }
            loadedStyle.prepareOnlineAttribution(style.provider, style.additionalAttribution)
            if (!initialCameraApplied) {
                activeMap.moveCamera(
                    currentInitialCamera.toMapLibreCameraUpdate(
                        activeMap = activeMap,
                        pixelRatio = mapView.pixelRatio.toDouble(),
                    ),
                )
                initialCameraApplied = true
            }
            PhoneMapLibreRenderDiagnostics.styleLoadCompleted(rendererIdentity)
            callbacks.onStyleReady(rendererGeneration, mapView, activeMap)
            PhoneMapLibreStyleReplayDiagnostics.started(
                rendererIdentity,
                mapView.phoneMapLibreRendererBoundary(renderer, rendererGeneration, rendererIdentity.providerId),
            )
            callbacks.onRendererRecovered(renderer, PhoneMapLibreErrorCategory.MAP_LOAD)
        }
    }

    private val lifecycleIsAlive: Boolean
        get() = !disposed && !mapView.isDestroyed

    private fun isStyleRequestCurrent(
        requestId: Long,
        generation: Long,
        identity: PhoneMapLibreRendererIdentity,
    ): Boolean =
        requestId == styleRequestId &&
            renderer.generation == generation &&
            renderer.identity == identity &&
            callbacks.isRendererCurrent(renderer)
}

private fun MapView.phoneMapLibreRendererBoundary(
    sourceRenderer: PhoneMapLibreRendererRef,
    nextGeneration: Long,
    nextProviderId: String? = null,
    detail: String? = null,
): PhoneMapLibreRenderBoundary =
    PhoneMapLibreRenderBoundary(
        context = context,
        role = sourceRenderer.identity.role,
        transition =
            PhoneMapLibreRendererTransition(
                oldGeneration = sourceRenderer.generation,
                newGeneration = nextGeneration,
                oldProviderId = sourceRenderer.providerId,
                newProviderId = nextProviderId,
            ),
        mapView = this,
        detail = detail,
    )

/** A style load callback that arrived after a newer request or renderer replaced it. */
private data class StaleStyleCallback(
    val requestedIdentity: PhoneMapLibreRendererIdentity,
    val requestedGeneration: Long,
    val requestId: Long,
    val currentRequestId: Long,
)

private fun MapView.logStaleStyleCallback(
    stale: StaleStyleCallback,
    currentRenderer: PhoneMapLibreRendererRef,
) {
    PhoneMapLibreStyleReplayDiagnostics.skippedStaleGeneration(
        PhoneMapLibreRenderBoundary(
            context = context,
            role = stale.requestedIdentity.role,
            transition =
                PhoneMapLibreRendererTransition(
                    oldGeneration = stale.requestedGeneration,
                    newGeneration = currentRenderer.generation,
                    oldProviderId = stale.requestedIdentity.providerId,
                    newProviderId = currentRenderer.identity.providerId,
                ),
            mapView = this,
            detail =
                "reason=style_callback_stale styleRequestId=${stale.requestId} " +
                    "currentStyleRequestId=${stale.currentRequestId} renderer=${stale.requestedIdentity.rendererId}",
        ),
    )
}

private fun isActiveLoadedStyle(
    currentMap: MapLibreMap?,
    activeMap: MapLibreMap,
    loadedStyle: Style,
): Boolean = currentMap === activeMap && activeMap.style === loadedStyle && loadedStyle.isFullyLoaded
