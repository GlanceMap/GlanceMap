package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxColorMode
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.layers.PHONE_TILE_OVERLAY_BBOX
import com.glancemap.glancemapcompanionapp.map.layers.PhoneMapBox
import com.glancemap.glancemapcompanionapp.map.layers.PhoneTileOverlay
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.Tile

class PhoneOfflineMapsforgeOverlayLayersTest {
    @Test
    fun seamarkTilesUseTransparentHttpsSource() {
        val source = phoneTileOverlaySource(PhoneTileOverlay.SEAMARKS.sources.single(), OkHttpClient())
        assertEquals(
            "https://tiles.openseamap.org/seamark/5/3/4.png",
            source.getTileUrl(Tile(3, 4, 5, 256)).toString(),
        )
        assertTrue(source.hasAlpha())
        assertEquals(OverlayTileCrop(128, 0, 256, 128), overlayTileCrop(Tile(5, 6, 19, 256), 18))
        assertEquals(OverlayTileCrop(64, 128, 128, 192), overlayTileCrop(Tile(5, 6, 20, 256), 18))
        assertEquals(OverlayTileCrop(2, 3, 3, 4), overlayTileCrop(Tile(5, 6, 27, 256), 18))
    }

    @Test
    fun wmsOverlaysAskForTheTilesWebMercatorBox() {
        // Zoom 1, tile (1, 0): the north-east quarter of the world.
        val url = phoneTileOverlayUrl("https://example.org/wms?BBOX=$PHONE_TILE_OVERLAY_BBOX&W=256", Tile(1, 0, 1, 256))
        assertEquals("https://example.org/wms?BBOX=0.000,0.000,20037508.343,20037508.343&W=256", url)
        val source = phoneTileOverlaySource(PhoneTileOverlay.QUIET_ZONES.sources.first(), OkHttpClient())
        val tileUrl = source.getTileUrl(Tile(2135, 1446, 12, 256)).toString()
        assertTrue(tileUrl.startsWith("https://wms.geo.admin.ch/?SERVICE=WMS"))
        assertTrue(tileUrl.contains("BBOX=851202.747,5880147.712,860986.687,5889931.652"))
    }

    @Test
    fun aNationalServiceIsAskedOnlyForItsPartOfTheView() {
        val alps = BoundingBox(45.0, 5.0, 48.0, 12.0)
        val area = PhoneMapBox(south = 45.8, north = 49.0, west = 5.9, east = 10.5)
        assertEquals(BoundingBox(45.8, 5.9, 48.0, 10.5), overlayPartInView(alps, area))
        assertEquals(alps, overlayPartInView(alps, area = null))
        assertNull(overlayPartInView(BoundingBox(40.0, 5.0, 45.0, 12.0), area))
    }

    private val solid = PhoneMapGpxSettings(colorMode = PhoneMapGpxColorMode.SOLID, directionArrowsEnabled = false)
    private val previous = liveOverlay(revision = 4L, baseRevision = 3L)
    private val next = liveOverlay(revision = 5L, baseRevision = 4L)

    private fun liveOverlay(
        revision: Long?,
        baseRevision: Long?,
    ) = PhoneMapGpxOverlay(
        id = "live",
        displayName = "Recording",
        segments = emptyList(),
        renderRevision = revision,
        renderBaseRevision = baseRevision,
    )

    private fun canAppend(
        overlay: PhoneMapGpxOverlay = next,
        previousOverlay: PhoneMapGpxOverlay? = previous,
        appliedSettings: PhoneMapGpxSettings = solid,
        currentSettings: PhoneMapGpxSettings = solid,
        layerCountMatchesSegments: Boolean = true,
    ) = canAppendPhoneLiveGpxTail(overlay, previousOverlay, appliedSettings, currentSettings, layerCountMatchesSegments)

    @Test
    fun liveTailFollowingTheAppliedRevisionIsAppended() {
        assertTrue(canAppend())
    }

    @Test
    fun overlayWithoutRevisionIsRebuilt() {
        assertFalse(canAppend(overlay = liveOverlay(revision = null, baseRevision = 4L)))
    }

    @Test
    fun skippedRevisionIsRebuilt() {
        assertFalse(canAppend(previousOverlay = liveOverlay(revision = 3L, baseRevision = 2L)))
        assertFalse(canAppend(previousOverlay = null))
    }

    @Test
    fun changedOrStyledAppearanceIsRebuilt() {
        assertFalse(canAppend(appliedSettings = solid.copy(trackWidth = solid.trackWidth + 1f)))
        val elevation = solid.copy(colorMode = PhoneMapGpxColorMode.ELEVATION)
        assertFalse(canAppend(appliedSettings = elevation, currentSettings = elevation))
    }

    @Test
    fun directionArrowsDrawnOnTheirOwnLayerKeepTheLiveTailAppend() {
        val arrows = solid.copy(directionArrowsEnabled = true)
        assertTrue(canAppend(appliedSettings = arrows, currentSettings = arrows))
    }

    @Test
    fun liveRecordingGoesAboveTheOtherTracksAndUnderTheMarkers() {
        // Base map at 0, two tracks at 1 and 2, markers from 3; -1 is the recording's own layer, not added yet.
        assertEquals(1, phoneGpxInsertionIndex(baseIndex = 0, layerCount = 5))
        assertEquals(2, phoneGpxInsertionIndex(baseIndex = phoneGpxBaseIndex(0, 1), layerCount = 5))
        assertEquals(1, phoneGpxInsertionIndex(baseIndex = phoneGpxBaseIndex(0, -1), layerCount = 5))
        assertEquals(3, phoneGpxInsertionIndex(baseIndex = 0, layerCount = 5, belowIndices = listOf(1, 2, -1)))
        assertEquals(1, phoneGpxInsertionIndex(baseIndex = 0, layerCount = 3, belowIndices = listOf(-1)))
        assertEquals(5, phoneGpxInsertionIndex(baseIndex = -1, layerCount = 5, belowIndices = listOf(1, 2)))
    }

    @Test
    fun changedSegmentCountIsRebuilt() {
        assertFalse(canAppend(layerCountMatchesSegments = false))
    }

    @Test
    fun theForecastGoesAboveTheBaseMapAndUnderTracks() {
        val blank = PhoneMapsforgeBlankLayer()
        val radar = PhoneConditionsTileLayer { error("no download") }

        assertEquals(0, phoneWeatherLayerIndex(emptyList()))
        assertEquals(1, phoneWeatherLayerIndex(listOf(blank, radar)))
        // A track must stay above the forecast wherever that was put.
        assertEquals(3, phoneGpxInsertionIndex(baseIndex = phoneGpxBaseIndex(0, 2), layerCount = 5))
    }
}
