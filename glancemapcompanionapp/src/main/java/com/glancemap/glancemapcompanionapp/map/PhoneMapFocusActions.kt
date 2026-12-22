package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.gpxopen.PhoneGpxMapFocus
import com.glancemap.glancemapcompanionapp.hike.PhoneHikePanKind
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState

internal class PhoneMapFocusActions(
    private val ui: MutableState<PhoneMapUiState>,
    private val hasFittedGpx: MutableState<Boolean>,
    private val bearingDegrees: () -> Float,
    private val comparisonOwns: Boolean,
    private val onBaseCameraInput: () -> Unit,
    private val onComparisonCameraInput: () -> Unit,
) {
    fun onTripFocus(point: PhoneMapCoordinate) {
        claimCamera()
        ui.value = ui.value.requestSearchTarget(point, bearingDegrees())
    }

    /** Plan on map: the whole trip fills the map, with the GPX and POI layers on so its days and nights show. */
    fun onTripFit(
        target: PhoneMapCoordinate,
        zoom: Double,
    ) {
        claimCamera()
        val shown = ui.value.contentVisibility
        ui.value =
            ui.value
                .copy(contentVisibility = shown.copy(gpxTracks = true, pois = true))
                .requestTrackTarget(target, zoom, bearingDegrees())
    }

    /** Frames a trail found with Find trails, whose lines show whatever the GPX layer does. */
    fun onTrailFit(
        target: PhoneMapCoordinate,
        zoom: Double,
    ) {
        claimCamera()
        ui.value = ui.value.requestTrackTarget(target, zoom, bearingDegrees())
    }

    /** Keeps a dragged Trip night in the middle of the visible map at the user's zoom. */
    fun onTripFollow(
        point: PhoneMapCoordinate,
        bottomInsetPx: Int,
    ) = onHikePan(point, PhoneHikePanKind.FOLLOW, bottomInsetPx)

    fun onGpxOpen(
        focus: PhoneGpxMapFocus,
        camera: Pair<PhoneMapCoordinate, Double>?,
    ) {
        if (camera != null) claimCamera()
        val shown = ui.value.contentVisibility
        ui.value =
            ui.value
                .closeTool()
                .copy(
                    contentVisibility =
                        shown.copy(
                            gpxTracks = shown.gpxTracks || focus.showTracks,
                            pois = shown.pois || focus.showPois,
                        ),
                ).let { shownState ->
                    camera?.let { (target, zoom) ->
                        shownState.requestTrackTarget(target, zoom, bearingDegrees())
                    } ?: shownState
                }
    }

    fun onHikePan(
        point: PhoneMapCoordinate,
        kind: PhoneHikePanKind,
        bottomInsetPx: Int,
    ) {
        claimCamera()
        ui.value =
            when (kind) {
                PhoneHikePanKind.ROUTE -> ui.value.requestSearchTarget(point, bearingDegrees())
                PhoneHikePanKind.CURSOR, PhoneHikePanKind.FOLLOW ->
                    ui.value.requestVisibleCenterTarget(
                        target = point,
                        bottomInsetPx = bottomInsetPx,
                        keepZoom = kind == PhoneHikePanKind.FOLLOW,
                        currentBearingDegrees = bearingDegrees(),
                    )
            }
    }

    fun onReturnToLive() {
        ui.value = ui.value.copy(mapMode = ui.value.mapMode.recenterOnLocation())
    }

    private fun claimCamera() {
        hasFittedGpx.value = true
        if (comparisonOwns) onComparisonCameraInput() else onBaseCameraInput()
    }
}
