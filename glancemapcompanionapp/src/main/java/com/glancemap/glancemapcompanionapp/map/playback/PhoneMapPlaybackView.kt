package com.glancemap.glancemapcompanionapp.map.playback

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.glancemap.glancemapcompanionapp.hike.ActivityPlaybackController
import com.glancemap.glancemapcompanionapp.hike.ActivityPlaybackMapArea
import com.glancemap.glancemapcompanionapp.hike.ActivityPlaybackSavedView
import com.glancemap.glancemapcompanionapp.hike.ActivityPlaybackTimeline
import com.glancemap.glancemapcompanionapp.hike.ActivityPlaybackView
import com.glancemap.glancemapcompanionapp.hike.passesThrough
import com.glancemap.glancemapcompanionapp.library.readLibraryMapBounds
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraState
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapCameraCommand
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFollowMode
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.readPhoneMbtilesDeclaredBounds
import com.glancemap.glancemapcompanionapp.map.offline.supportsTerrain3d
import com.glancemap.glancemapcompanionapp.map.render.OnlineMapProvider
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapTerrainPanelSlots
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapTerrainPreviewCurrentValues
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapTerrainPreviewInputs
import com.glancemap.glancemapcompanionapp.map.terrain.refreshPhoneMapTerrainPreview
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.glancemapcompanionapp.map.worldwind.PHONE_WORLDWIND_DEFAULT_TILT_DEGREES
import com.glancemap.glancemapcompanionapp.map.worldwind.phoneWorldWindZoomForRange
import com.glancemap.trailcore.geo.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The 3D view draws Mapsforge maps, raster MBTiles maps and online raster tiles; it has no renderer for vector
 * MBTiles maps or online vector styles.
 */
internal fun phoneMapSupports3d(
    source: PhoneMapSource,
    onlineProvider: OnlineMapProvider,
): Boolean =
    if (source is PhoneMapSource.Offline) {
        source.map.supportsTerrain3d()
    } else {
        onlineProvider.rasterTileUrlTemplate.isNotBlank()
    }

/** Opens, closes and restores the map's 2D and 3D views for Activity playback, through the screen's own state. */
internal class PhoneMapPlaybackView(
    private val ui: MutableState<PhoneMapUiState>,
    private val camera: MutableState<PhoneMapCameraState>,
    private val terrain: PhoneMapTerrainPanelSlots,
    /** Both are replaced whenever the screen changes, so 3D opens with the map, theme and terrain shown now. */
    var current: PhoneMapTerrainPreviewCurrentValues,
    inputs: PhoneMapTerrainPreviewInputs,
    private val showOnlineMap: () -> Unit = {},
) : ActivityPlaybackView {
    var inputs by mutableStateOf(inputs)

    override val is3d: Boolean get() = terrain.preview.value != null

    override val supports3d: Boolean get() = phoneMapSupports3d(inputs.source, inputs.onlineProvider)

    /** The offline map last read and the area it gives; null while it is read or when it is unknown. */
    var offlineArea: Pair<PhoneOfflineMap, ActivityPlaybackMapArea?>? = null

    /**
     * Online maps are drawn as before; an offline map must have part of the track in its area: a Mapsforge map's
     * header, or the bounds an MBTiles file declares. An MBTiles file that declares none is drawn as before.
     */
    override fun covers(timeline: ActivityPlaybackTimeline): Boolean {
        val map = (inputs.source as? PhoneMapSource.Offline)?.map
        val area = offlineArea?.takeIf { map != null && it.first == map }?.second
        return area == null || timeline.passesThrough(area)
    }

    override fun useOnlineMap() = showOnlineMap()

    override fun save() = ActivityPlaybackSavedView(is3d, camera.value.camera, terrain.tilt[0], ui.value.mapMode)

    override fun show(
        in3d: Boolean,
        center: GeoPoint?,
        rangeMeters: Double,
    ) {
        val shown = camera.value.camera
        val place =
            if (center == null) {
                shown
            } else {
                shown.copy(
                    latitude = center.latitude,
                    longitude = center.longitude,
                    zoom = if (in3d) phoneWorldWindZoomForRange(center.latitude, rangeMeters) else shown.zoom,
                    groundResolutionMetersPerPixel = null,
                )
            }
        if (in3d) open3d(place, PHONE_WORLDWIND_DEFAULT_TILT_DEGREES) else open2d(place)
    }

    override fun restore(saved: ActivityPlaybackSavedView) {
        val was3d = is3d
        // The base map can have been changed to one without 3D meanwhile.
        val to3d = saved.is3d && supports3d
        // Live location taking over the map during playback is a newer wish than the earlier view.
        if (isFollowingLocation()) {
            when {
                was3d == to3d -> Unit
                to3d -> open3d(camera.value.camera, saved.tiltDegrees)
                else -> close3d()
            }
            return
        }
        ui.value = ui.value.copy(mapMode = saved.mapMode)
        when {
            to3d -> if (!was3d) open3d(saved.camera, saved.tiltDegrees)
            was3d -> open2d(saved.camera)
            else -> ui.value = ui.value.withCamera(saved.camera)
        }
    }

    override fun detachFromLocation() {
        ui.value = ui.value.copy(mapMode = ui.value.mapMode.detachFromLocation(camera.value.camera.bearingDegrees))
    }

    private fun isFollowingLocation(): Boolean {
        val mode = ui.value.mapMode
        return !mode.isOffline && mode.follow == PhoneMapFollowMode.FOLLOW_LOCATION
    }

    private fun open3d(
        from: PhoneMapCameraSnapshot,
        tiltDegrees: Double,
    ) {
        terrain.requested.value = true
        terrain.center[0] = GeoPoint(from.latitude, from.longitude)
        terrain.tilt[0] = tiltDegrees
        refreshPhoneMapTerrainPreview(inputs.copy(camera = { from }), terrain, current)
    }

    private fun open2d(at: PhoneMapCameraSnapshot) {
        close3d()
        // The 2D map starts from the screen's camera.
        camera.value = PhoneMapCameraState(at)
    }

    private fun close3d() {
        terrain.requested.value = false
        terrain.preview.value = null
    }
}

private fun PhoneMapUiState.withCamera(camera: PhoneMapCameraSnapshot): PhoneMapUiState =
    copy(
        cameraCommand =
            PhoneMapCameraCommand(
                id = nextCameraCommandId,
                target = PhoneMapCoordinate(camera.latitude, camera.longitude),
                restoredZoom = camera.zoom,
                instant = true,
            ),
        nextCameraCommandId = nextCameraCommandId + 1L,
    )

internal data class PhoneMapPlaybackViewSlots(
    val ui: MutableState<PhoneMapUiState>,
    val camera: MutableState<PhoneMapCameraState>,
    val terrain: PhoneMapTerrainPanelSlots,
    /** Returns to the online map, as its chip in the Maps panel does. */
    val showOnlineMap: () -> Unit = {},
)

/** Connects Activity playback to the map screen while that is shown. */
@Composable
internal fun PhoneMapPlaybackViewEffect(
    playback: ActivityPlaybackController?,
    isRouteOnMap: Boolean,
    slots: PhoneMapPlaybackViewSlots,
    inputs: PhoneMapTerrainPreviewInputs,
    current: PhoneMapTerrainPreviewCurrentValues,
) {
    if (playback == null) return
    val view =
        remember(playback) {
            PhoneMapPlaybackView(slots.ui, slots.camera, slots.terrain, current, inputs, slots.showOnlineMap)
        }
    val offlineMap = (inputs.source as? PhoneMapSource.Offline)?.map
    val offlineArea by produceState<Pair<PhoneOfflineMap, ActivityPlaybackMapArea?>?>(null, offlineMap) {
        value = offlineMap?.let { it to withContext(Dispatchers.IO) { phoneOfflineMapArea(it) } }
    }
    SideEffect {
        view.offlineArea = offlineArea
        view.inputs = inputs
        view.current = current
        playback.isRouteOnMap = isRouteOnMap
    }
    DisposableEffect(playback, view) {
        playback.view = view
        onDispose { if (playback.view === view) playback.view = null }
    }
    LaunchedEffect(view, inputs.source, offlineArea) { playback.onMapChanged() }
    val supports3d = view.supports3d
    LaunchedEffect(view, supports3d) {
        // The base map can be changed to one without 3D during playback, also while 3D is still loading.
        if (!supports3d && playback.run != null) playback.show(in3d = false)
    }
    val command = slots.ui.value.cameraCommand
    LaunchedEffect(playback, command?.id) {
        // A search result, or another place to show, is where the user wants to look now.
        if (command?.target != null) playback.stopFollowing()
    }
    val mapMode = slots.ui.value.mapMode
    LaunchedEffect(playback, mapMode.follow) {
        // The location button asks the map to leave the flyover.
        if (!mapMode.isOffline && mapMode.follow == PhoneMapFollowMode.FOLLOW_LOCATION) playback.stopFollowing()
    }
}

/**
 * The area in a Mapsforge map's header or an MBTiles file's declared bounds, or null when it cannot be read;
 * reading it opens only the header or the metadata.
 */
private fun phoneOfflineMapArea(map: PhoneOfflineMap): ActivityPlaybackMapArea? =
    if (map.isMbtiles) {
        readPhoneMbtilesDeclaredBounds(map.file)?.let { ActivityPlaybackMapArea(it.south, it.west, it.north, it.east) }
    } else {
        readLibraryMapBounds(map)?.let {
            ActivityPlaybackMapArea(it.minLatitude, it.minLongitude, it.maxLatitude, it.maxLongitude)
        }
    }
