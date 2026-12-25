package com.glancemap.glancemapcompanionapp.map.mapsforge

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import com.glancemap.glancemapcompanionapp.hike.drive
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.playback.PhoneMapPlaybackInput
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarkerKind
import com.glancemap.glancemapcompanionapp.map.poi.createPhoneMapPointSelectionMarkerBitmap
import com.glancemap.glancemapcompanionapp.map.tools.LocalMapToolbarHeight
import com.glancemap.trailcore.geo.GeoPoint
import org.mapsforge.core.model.LatLong
import org.mapsforge.map.android.graphics.AndroidBitmap

/**
 * Activity playback on one offline map. Its marker is drawn with the displayed frame, so moving it on every frame
 * changes no map layer and never waits for tiles being drawn.
 */
internal class PhoneOfflinePlayback(
    private val mapView: PhoneOfflineMapsforgeMapView,
) {
    private var marker: PhoneOfflineScreenMarker? = null

    /** Set while a followed flyover moves the camera, which is then not worth reporting every frame. */
    var hidesCamera = false

    /** While playback keeps its marker centred, two fingers zoom around it and only one finger drags away. */
    var isFollowing = false

    fun showMarker(location: GeoPoint?) {
        if (location == null) {
            marker?.let(mapView::removeScreenMarker)
            marker = null
            return
        }
        val place = LatLong(location.latitude, location.longitude)
        val shown = marker ?: createMarker(place).also { marker = it }
        shown.place = place
        mapView.addScreenMarker(shown)
    }

    /** Puts [location] in the middle of the visible map, above the panel and [toolbarPx], at the current zoom. */
    fun center(
        location: GeoPoint,
        toolbarPx: Int,
    ) {
        val zoom = mapView.model.mapViewPosition.zoom
        val target = PhoneMapCoordinate(location.latitude, location.longitude)
        val center = mapView.phoneVisibleCenterFor(target, zoom, toolbarPx)
        mapView.setCenter(LatLong(center.latitude, center.longitude))
    }

    fun reportCamera() = mapView.model.mapViewPosition.notifyObservers()

    private fun createMarker(place: LatLong) =
        PhoneOfflineScreenMarker(
            place = place,
            bitmap =
                AndroidBitmap(
                    createPhoneMapPointSelectionMarkerBitmap(PhoneMapPointSelectionMarkerKind.HIKE_INSPECTION),
                ),
            mapViewPosition = mapView.model.mapViewPosition,
            displayFrameOwner = mapView,
            outlivesFrame = true,
        ).also { it.setDisplayModel(mapView.model.displayModel) }
}

@Composable
internal fun DriveOfflinePlayback(
    holder: PhoneOfflineMapsforgeView?,
    input: PhoneMapPlaybackInput?,
    renderActive: Boolean,
) {
    val toolbarPx = with(LocalDensity.current) { LocalMapToolbarHeight.current.roundToPx() }
    LaunchedEffect(holder, input, renderActive, toolbarPx) {
        val map = holder?.playback ?: return@LaunchedEffect
        if (input == null || !renderActive) {
            map.showMarker(null)
            return@LaunchedEffect
        }
        input.controller.drive { frame ->
            val location = frame?.position?.location
            map.showMarker(location.takeIf { input.showsMarker })
            if (input.movesCamera && frame?.isFollowing == true && location != null) map.center(location, toolbarPx)
            false
        }
    }
    LaunchedEffect(holder, input) {
        val map = holder?.playback ?: return@LaunchedEffect
        try {
            snapshotFlow { Pair(input?.follows == true, input?.hidesCamera == true) }.collect { (follows, hides) ->
                val wasHidden = map.hidesCamera
                map.isFollowing = follows
                map.hidesCamera = hides
                // Closing playback restores the earlier view, so only a pause reports where the flyover is.
                if (wasHidden && !hides && input?.controller?.run != null) map.reportCamera()
            }
        } finally {
            map.isFollowing = false
            map.hidesCamera = false
        }
    }
}
