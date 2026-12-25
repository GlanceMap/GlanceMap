package com.glancemap.glancemapcompanionapp.map.maplibre

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import com.glancemap.glancemapcompanionapp.hike.drive
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.playback.PhoneMapPlaybackInput
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarkerKind
import com.glancemap.glancemapcompanionapp.map.poi.createPhoneMapPointSelectionMarkerBitmap
import com.glancemap.glancemapcompanionapp.map.tools.LocalMapToolbarHeight
import com.glancemap.trailcore.geo.GeoPoint
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNot
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.layers.TransitionOptions
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

private const val PLAYBACK_ID = "companion-activity-playback"

/** Moves the playback marker, and the camera that follows it, on every frame without recomposing anything. */
@Composable
internal fun DriveOnlinePlayback(
    runtime: MapRuntime,
    input: PhoneMapPlaybackInput?,
    onCameraInput: () -> Unit,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    val currentOnCameraInput by rememberUpdatedState(onCameraInput)
    val toolbarPx = with(LocalDensity.current) { LocalMapToolbarHeight.current.roundToPx() }
    LaunchedEffect(runtime.map, runtime.generation.styleReplayKey, input, toolbarPx) {
        val activeMap = runtime.map ?: return@LaunchedEffect
        val playback = input?.controller ?: return@LaunchedEffect
        var marker: GeoJsonSource? = null
        var restoreFades: () -> Unit = {}
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { _, _, style ->
            marker = style.playbackMarkerSource()
            restoreFades = style.pausePlacementFades(runtime) { currentRuntime }
        }
        var isMoving = false
        try {
            playback.drive { frame ->
                val location = frame?.position?.location
                marker?.showPlaybackMarker(location.takeIf { input.showsMarker })
                val follows = input.movesCamera && frame?.isFollowing == true && location != null
                if (follows && !isMoving) currentOnCameraInput()
                isMoving = follows
                if (follows) {
                    val target = LatLng(location.latitude, location.longitude)
                    val zoom = activeMap.cameraPosition.zoom
                    val center = activeMap.visibleCenterTarget(target, zoom, toolbarPx, currentRuntime.mapView)
                    activeMap.moveCamera(CameraUpdateFactory.newLatLng(center))
                }
                false
            }
        } finally {
            restoreFades()
        }
    }
}

/**
 * MapLibre keeps a symbol's fade only while it moves less than about 12 pixels between updates; farther, it takes it
 * for a new one that waits for the next placement, up to 300 ms, and fades in. A flyover moving the marker faster
 * than that, as on a long route, made it blink. While playback is open, labels appear at once instead of fading.
 * Returns what puts the fades back, on this style only.
 */
private fun Style.pausePlacementFades(
    runtime: MapRuntime,
    latestRuntime: () -> MapRuntime,
): () -> Unit {
    val earlier = transition
    transition = earlier.withoutPlacementFades()
    return {
        runtime.withCurrentLoadedStyle(latestRuntime) { _, _, current ->
            if (current === this) current.transition = earlier
        }
    }
}

internal fun TransitionOptions.withoutPlacementFades(): TransitionOptions = TransitionOptions(duration, delay, false)

/** Reports where a followed flyover left the camera when it pauses. Closing it restores the earlier view instead. */
@Composable
internal fun PublishOnlineCameraAfterPlayback(
    runtime: MapRuntime,
    input: PhoneMapPlaybackInput?,
    onCameraChanged: (PhoneMapCameraSnapshot) -> Unit,
) {
    val currentOnCameraChanged by rememberUpdatedState(onCameraChanged)
    LaunchedEffect(runtime.map, input) {
        val activeMap = runtime.map ?: return@LaunchedEffect
        if (input == null) return@LaunchedEffect
        snapshotFlow { input.hidesCamera }.drop(1).filterNot { it }.collect {
            if (input.controller.run != null) {
                activeMap
                    .cameraSnapshotOrNull(runtime.mapView?.pixelRatio?.toDouble() ?: 1.0)
                    ?.let(currentOnCameraChanged)
            }
        }
    }
}

/**
 * MapLibre normally prepares a source's new data on background threads, so the marker came a varying number of frames
 * after the camera that follows it, and trembled around the middle of the map. Updated synchronously, both reach the
 * screen in the same frame.
 */
internal fun playbackMarkerSourceOptions(): GeoJsonOptions = GeoJsonOptions().withSynchronousUpdate(true)

private fun Style.playbackMarkerSource(): GeoJsonSource {
    if (getImage(PLAYBACK_ID) == null) {
        addImage(
            PLAYBACK_ID,
            createPhoneMapPointSelectionMarkerBitmap(PhoneMapPointSelectionMarkerKind.HIKE_INSPECTION),
        )
    }
    val source =
        getSourceAs(PLAYBACK_ID) ?: GeoJsonSource(PLAYBACK_ID, playbackMarkerSourceOptions()).also(::addSource)
    if (getLayer(PLAYBACK_ID) == null) {
        addLayer(
            SymbolLayer(PLAYBACK_ID, PLAYBACK_ID).withProperties(
                iconImage(PLAYBACK_ID),
                iconAllowOverlap(true),
                iconIgnorePlacement(true),
            ),
        )
    }
    return source
}

private fun GeoJsonSource.showPlaybackMarker(location: GeoPoint?) {
    if (location == null) {
        setGeoJson(FeatureCollection.fromFeatures(emptyList()))
    } else {
        setGeoJson(Point.fromLngLat(location.longitude, location.latitude))
    }
}
