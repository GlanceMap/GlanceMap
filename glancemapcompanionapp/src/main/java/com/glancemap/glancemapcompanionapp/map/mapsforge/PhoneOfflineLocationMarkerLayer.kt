package com.glancemap.glancemapcompanionapp.map.mapsforge

import android.content.Context
import com.glancemap.glancemapcompanionapp.map.layers.PhoneMapLayerMutationCoordinator
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapMarkerStyle
import org.mapsforge.core.model.LatLong
import org.mapsforge.map.layer.Layers

/**
 * Owns the offline map's location marker layer. Layer changes may be deferred while a gesture holds
 * Mapsforge's layers, so a replaced marker is removed by the next mutation that runs.
 */
internal class PhoneOfflineLocationMarkerLayer(
    private val context: Context,
    private val mapView: PhoneOfflineMapsforgeMapView,
    private val onFirstDrawCall: (PhoneOfflineLocationMarker) -> Unit,
) {
    var marker: PhoneOfflineLocationMarker? = null
        private set
    private var pendingRemoval: PhoneOfflineLocationMarker? = null

    /** Latest marker coordinate remains available while layer mutations are deferred during gestures. */
    var latestPosition: LatLong? = null
        private set

    /** [heading] is read when the deferred layer change runs, so it uses the latest compass state. */
    fun show(
        latLong: LatLong,
        markerStyle: PhoneMapMarkerStyle,
        compassConeTrustworthy: Boolean,
        locationMarkerFresh: Boolean,
        heading: () -> Float,
    ) {
        latestPosition = latLong
        PhoneMapLayerMutationCoordinator.mutateLayers(mapView, LOCATION_MUTATION_KEY) { layers ->
            pendingRemoval?.let { previous ->
                layers.remove(previous)
                previous.onDestroy()
                pendingRemoval = null
            }
            val current = currentMarker(layers, latLong, markerStyle)
            current.updateAppearance(compassConeTrustworthy, locationMarkerFresh)
            if (current.latLong != latLong) current.latLong = latLong
            current.heading = heading()
        }
    }

    private fun currentMarker(
        layers: Layers,
        latLong: LatLong,
        markerStyle: PhoneMapMarkerStyle,
    ): PhoneOfflineLocationMarker =
        if (marker?.markerStyle != markerStyle) {
            marker?.let { previous ->
                layers.remove(previous)
                previous.onDestroy()
            }
            null
        } else {
            marker
        } ?: PhoneOfflineLocationMarker(
            latLong,
            markerStyle,
            context,
            mapViewPosition = mapView.model.mapViewPosition,
            displayFrameOwner = mapView,
            onFirstDrawCall = onFirstDrawCall,
        ).also { created ->
            marker = created
            layers.add(created)
        }

    fun hide() {
        latestPosition = null
        val current = marker ?: return
        marker = null
        pendingRemoval = current
        val remove = { layers: Layers ->
            if (pendingRemoval === current) {
                layers.remove(current)
                current.onDestroy()
                pendingRemoval = null
            }
        }
        PhoneMapLayerMutationCoordinator.mutateLayers(mapView, LOCATION_MUTATION_KEY, remove)
    }

    fun dispose() {
        val markers = listOfNotNull(marker, pendingRemoval).distinct()
        latestPosition = null
        if (markers.isEmpty()) return
        marker = null
        pendingRemoval = null
        PhoneMapLayerMutationCoordinator.mutateLayersImmediately(mapView) { layers ->
            markers.forEach { current ->
                layers.remove(current)
                current.onDestroy()
            }
        }
    }

    private companion object {
        const val LOCATION_MUTATION_KEY = "phone_mapsforge_location"
    }
}
