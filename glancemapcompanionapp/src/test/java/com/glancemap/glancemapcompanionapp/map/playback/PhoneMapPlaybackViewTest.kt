package com.glancemap.glancemapcompanionapp.map.playback

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraState
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFollowMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMbtilesKind
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMbtilesKinds
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.render.OnlineMapProvider
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapTerrainPanelSlots
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapTerrainPreviewCurrentValues
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapTerrainPreviewInputs
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PhoneMapPlaybackViewTest {
    private val earlier = PhoneMapCameraSnapshot(45.0, 6.0, 12.0, bearingDegrees = 30f)
    private val mode = PhoneMapMode(follow = PhoneMapFollowMode.FREE, manualBearingDegrees = 30f)
    private val ui = mutableStateOf(PhoneMapUiState(source = PhoneMapSource.Online, mapMode = mode))
    private val camera = mutableStateOf(PhoneMapCameraState(earlier))
    private val terrain =
        PhoneMapTerrainPanelSlots(mutableStateOf(null), mutableStateOf(false), arrayOfNulls(1), doubleArrayOf(20.0))
    private val view =
        PhoneMapPlaybackView(
            ui,
            camera,
            terrain,
            PhoneMapTerrainPreviewCurrentValues(
                source = { ui.value.source },
                settings = { PhoneMapSettings() },
                theme = { PhoneOfflineThemeCatalog.defaultConfig },
                terrainDataVersion = { 0L },
            ),
            PhoneMapTerrainPreviewInputs(
                source = PhoneMapSource.Online,
                onlineSource = PhoneOnlineMapSource.OPEN_TOPO,
                onlineProvider = PhoneMapRendererCatalog.mainOnlineRasterProvider,
                theme = PhoneOfflineThemeCatalog.defaultConfig,
                settings = PhoneMapSettings(),
                terrainDataVersion = 0L,
                camera = { earlier },
            ),
        )
    private val marker = GeoPoint(46.5, 7.5)
    private val mbtiles = PhoneMapSource.Offline(PhoneOfflineMap(File("playback-vector.mbtiles")))
    private val rasterMbtiles = PhoneMapSource.Offline(PhoneOfflineMap(File("playback-raster.mbtiles")))

    init {
        PhoneMbtilesKinds.record(mbtiles.map.file, PhoneMbtilesKind.VECTOR)
        PhoneMbtilesKinds.record(rasterMbtiles.map.file, PhoneMbtilesKind.RASTER)
    }

    @Test
    fun `online vector styles and vector MBTiles have no 3D`() {
        val raster = PhoneMapRendererCatalog.mainOnlineRasterProvider
        val vector = OnlineMapProvider("v", "Vector", "Someone", styleUrl = "https://example.com/style.json")

        assertTrue(phoneMapSupports3d(PhoneMapSource.Online, raster))
        assertFalse(phoneMapSupports3d(PhoneMapSource.Online, vector))
        assertTrue(phoneMapSupports3d(PhoneMapSource.Offline(PhoneOfflineMap(File("a.map"))), vector))
        // The online map last used must not decide for an offline one.
        assertFalse(phoneMapSupports3d(mbtiles, raster))
        assertTrue(phoneMapSupports3d(rasterMbtiles, vector))
    }

    @Test
    fun `a raster MBTiles map opens in 3D with its own imagery`() {
        ui.value = ui.value.copy(source = rasterMbtiles)
        view.inputs = view.inputs.copy(source = rasterMbtiles)
        view.show(in3d = true, center = marker, rangeMeters = 3_000.0)

        assertTrue(view.supports3d)
        val preview = requireNotNull(terrain.preview.value)
        assertEquals(rasterMbtiles.map, preview.map)
        assertNull(preview.onlineProvider)
    }

    @Test
    fun `on a vector MBTiles map 3D does not open and an earlier 3D view comes back in 2D`() {
        view.show(in3d = true, center = null, rangeMeters = 0.0)
        val saved = view.save()
        assertTrue(saved.is3d)
        ui.value = ui.value.copy(source = mbtiles)
        view.inputs = view.inputs.copy(source = mbtiles)
        view.show(in3d = false, center = marker, rangeMeters = 3_000.0)

        view.show(in3d = true, center = marker, rangeMeters = 3_000.0)
        assertFalse(view.supports3d)
        assertFalse(view.is3d)

        view.restore(saved)
        assertFalse(view.is3d)
        val command = requireNotNull(ui.value.cameraCommand)
        assertEquals(earlier.latitude, requireNotNull(command.target).latitude, 0.0)
        assertEquals(earlier.zoom, requireNotNull(command.restoredZoom), 0.0)
    }

    @Test
    fun `3D opens tilted at the marker and 2D continues there`() {
        view.show(in3d = true, center = marker, rangeMeters = 3_000.0)
        val preview = requireNotNull(terrain.preview.value)
        assertEquals(marker.latitude, preview.camera.latitude, 0.0)
        assertEquals(marker.longitude, preview.camera.longitude, 0.0)
        assertTrue(preview.camera.zoom > earlier.zoom)
        assertEquals(55.0, preview.tiltDegrees, 0.0)

        view.show(in3d = false, center = marker, rangeMeters = 3_000.0)
        assertNull(terrain.preview.value)
        assertFalse(terrain.requested.value)
        assertEquals(marker.latitude, camera.value.camera.latitude, 0.0)
        assertEquals(earlier.zoom, camera.value.camera.zoom, 0.0)
    }

    @Test
    fun `an earlier 2D view comes back from 3D and from 2D`() {
        val saved = view.save()
        view.show(in3d = true, center = marker, rangeMeters = 3_000.0)
        camera.value = PhoneMapCameraState(earlier.copy(latitude = 46.5, longitude = 7.5))
        view.restore(saved)
        assertFalse(view.is3d)
        assertEquals(earlier, camera.value.camera)
        assertNull(ui.value.cameraCommand)

        view.restore(saved)
        val command = requireNotNull(ui.value.cameraCommand)
        assertEquals(earlier.latitude, requireNotNull(command.target).latitude, 0.0)
        assertEquals(earlier.zoom, requireNotNull(command.restoredZoom), 0.0)
        assertEquals(mode, ui.value.mapMode)
    }

    @Test
    fun `an earlier 3D view comes back with its tilt after a switch to 2D`() {
        view.show(in3d = true, center = null, rangeMeters = 0.0)
        terrain.tilt[0] = 70.0
        val saved = view.save()
        view.show(in3d = false, center = marker, rangeMeters = 3_000.0)
        view.restore(saved)

        val preview = requireNotNull(terrain.preview.value)
        assertEquals(earlier.latitude, preview.camera.latitude, 0.0)
        assertEquals(earlier.zoom, preview.camera.zoom, 0.0)
        assertEquals(70.0, preview.tiltDegrees, 0.0)
    }

    @Test
    fun `live following is paused for playback and comes back`() {
        ui.value = ui.value.copy(mapMode = PhoneMapMode(follow = PhoneMapFollowMode.FOLLOW_LOCATION))
        val saved = view.save()
        view.detachFromLocation()
        assertEquals(PhoneMapFollowMode.FREE, ui.value.mapMode.follow)
        view.restore(saved)
        assertEquals(PhoneMapFollowMode.FOLLOW_LOCATION, ui.value.mapMode.follow)
    }

    @Test
    fun `a location button pressed during playback keeps the map on the location`() {
        val saved = view.save()
        view.show(in3d = true, center = marker, rangeMeters = 3_000.0)
        ui.value = ui.value.copy(mapMode = ui.value.mapMode.recenterOnLocation())
        view.restore(saved)

        assertFalse(view.is3d)
        assertEquals(PhoneMapFollowMode.FOLLOW_LOCATION, ui.value.mapMode.follow)
        assertNull(ui.value.cameraCommand)
    }
}
