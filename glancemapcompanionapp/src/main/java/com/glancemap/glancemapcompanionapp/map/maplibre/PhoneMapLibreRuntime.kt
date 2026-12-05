package com.glancemap.glancemapcompanionapp.map.maplibre

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.glancemap.glancemapcompanionapp.map.maplibre.MapLibreBasemapOpacity
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

internal data class MapRuntime(
    val generation: PhoneMapLibreGeneration = PhoneMapLibreGeneration(),
    val mapView: MapView? = null,
    val map: MapLibreMap? = null,
    val basemapOpacity: MapLibreBasemapOpacity? = null,
    val providerId: String? = null,
) {
    fun beginMapView(
        createdMapView: MapView,
        providerId: String,
    ): MapRuntime =
        MapRuntime(
            generation = generation.nextRenderer(),
            mapView = createdMapView,
            providerId = providerId,
        )

    fun acceptMapReady(
        callbackMapView: MapView,
        callbackMap: MapLibreMap,
    ): MapRuntime =
        if (mapView === callbackMapView && !callbackMapView.isDestroyed) {
            copy(map = callbackMap)
        } else {
            this
        }

    fun beginStyleReplacement(
        changedMapView: MapView,
        providerId: String,
    ): MapRuntime =
        if (mapView === changedMapView && !changedMapView.isDestroyed) {
            copy(generation = generation.nextRenderer(), map = null, basemapOpacity = null, providerId = providerId)
        } else {
            this
        }

    fun acceptStyleReady(
        callbackGeneration: Long,
        callbackMapView: MapView,
        callbackMap: MapLibreMap,
    ): MapRuntime =
        if (
            generation.accepts(callbackGeneration) &&
            mapView === callbackMapView &&
            !callbackMapView.isDestroyed
        ) {
            copy(
                generation = generation.onStyleReady(callbackGeneration),
                map = callbackMap,
                basemapOpacity = callbackMap.style?.let(::MapLibreBasemapOpacity),
            )
        } else {
            this
        }

    fun invalidate(disposedMapView: MapView? = null): MapRuntime =
        if (disposedMapView == null || mapView === disposedMapView) {
            MapRuntime(generation = generation.nextRenderer())
        } else {
            this
        }

    fun isCurrentIn(latestRuntime: MapRuntime): Boolean =
        generation == latestRuntime.generation &&
            mapView === latestRuntime.mapView &&
            map === latestRuntime.map

    fun isRendererCurrentIn(latestRuntime: MapRuntime): Boolean =
        generation.renderer == latestRuntime.generation.renderer &&
            mapView === latestRuntime.mapView &&
            map === latestRuntime.map

    fun acceptsRendererCallback(
        callbackGeneration: Long,
        callbackMapView: MapView,
    ): Boolean =
        phoneMapLibreRendererCallbackIsCurrent(
            callbackGeneration = callbackGeneration,
            currentGeneration = generation.renderer,
            callbackRenderer = callbackMapView,
            currentRenderer = mapView,
        )

    fun withCurrentLoadedStyle(
        latestRuntime: () -> MapRuntime,
        action: (MapLibreMap, MapView, Style) -> Unit,
    ) {
        val activeMap = map
        val activeMapView = mapView
        if (generation.styleRevision == 0L || activeMap == null || activeMapView == null) return
        activeMap.getStyle { currentStyle ->
            val latest = latestRuntime()
            val isCurrentLoadedStyle =
                !activeMapView.isDestroyed &&
                    activeMap === latest.map &&
                    activeMapView === latest.mapView &&
                    generation.renderer == latest.generation.renderer &&
                    isCurrentIn(latest) &&
                    currentStyle === activeMap.style &&
                    currentStyle.isFullyLoaded
            if (isCurrentLoadedStyle) {
                action(activeMap, activeMapView, currentStyle)
            } else if (!activeMapView.isDestroyed && generation.renderer != latest.generation.renderer) {
                val activeRenderer =
                    (activeMapView.tag as? PhoneMapLibreViewSession)?.renderer?.identity
                PhoneMapLibreStyleReplayDiagnostics.skippedStaleGeneration(
                    PhoneMapLibreRenderBoundary(
                        context = activeMapView.context,
                        role = activeRenderer?.role ?: PhoneMapLibreRendererRole.BASE,
                        transition =
                            PhoneMapLibreRendererTransition(
                                oldGeneration = generation.renderer,
                                newGeneration = latest.generation.renderer,
                                oldProviderId = providerId,
                                newProviderId = latest.providerId,
                            ),
                        mapView = activeMapView,
                        detail = "reason=loaded_style_callback_stale",
                    ),
                )
            }
        }
    }
}

internal data class PhoneMapLibreRendererRef(
    val identity: PhoneMapLibreRendererIdentity,
    val generation: Long,
    val mapView: MapView,
    val source: PhoneOnlineMapSource,
    val providerId: String,
) {
    fun isCurrentIn(
        runtime: MapRuntime,
        activeSource: PhoneMapLibreActiveSource,
        expectedRole: PhoneMapLibreRendererRole,
    ): Boolean =
        identity.role == expectedRole &&
            runtime.acceptsRendererCallback(generation, mapView) &&
            source == activeSource.source &&
            providerId == activeSource.providerId
}

internal data class PhoneMapLibreRenderFailure(
    val renderer: PhoneMapLibreRendererRef,
    val category: PhoneMapLibreErrorCategory,
)

internal fun MapRuntime.recordStyleReplayPartApplied(part: PhoneMapLibreStyleReplayPart) {
    val activeMapView = mapView ?: return
    val identity = (activeMapView.tag as? PhoneMapLibreViewSession)?.renderer?.identity
    if (activeMapView.isDestroyed || identity == null || identity.generation != generation.renderer) {
        val activeIdentity = identity
        PhoneMapLibreStyleReplayDiagnostics.skippedStaleGeneration(
            PhoneMapLibreRenderBoundary(
                context = activeMapView.context,
                role = activeIdentity?.role ?: PhoneMapLibreRendererRole.BASE,
                transition =
                    PhoneMapLibreRendererTransition(
                        oldGeneration = generation.renderer,
                        newGeneration = activeIdentity?.generation,
                        oldProviderId = providerId,
                        newProviderId = activeIdentity?.providerId,
                    ),
                mapView = activeMapView,
                detail = "type=${part.value} reason=renderer_identity_mismatch",
            ),
        )
        return
    }
    PhoneMapLibreStyleReplayDiagnostics.partApplied(
        identity,
        part,
        PhoneMapLibreRenderBoundary(
            context = activeMapView.context,
            role = identity.role,
            transition =
                PhoneMapLibreRendererTransition(
                    oldGeneration = identity.generation,
                    newGeneration = identity.generation,
                    oldProviderId = identity.providerId,
                    newProviderId = identity.providerId,
                ),
            mapView = activeMapView,
            detail = "renderer=${identity.rendererId}",
        ),
    )
}
