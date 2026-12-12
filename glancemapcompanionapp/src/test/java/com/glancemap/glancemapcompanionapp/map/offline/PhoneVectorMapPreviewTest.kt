package com.glancemap.glancemapcompanionapp.map.offline

import com.glancemap.glancemapcompanionapp.map.online.PhoneOnlineMapPreviewTile
import com.glancemap.glancemapcompanionapp.map.online.onlineMapPreviewTile
import com.glancemap.glancemapcompanionapp.map.render.OnlineMapProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneVectorMapPreviewTest {
    @Test
    fun snapshotCentreFallsInsideItsPreviewTile() {
        val provider =
            OnlineMapProvider(id = "v", displayName = "V", attribution = "V", styleUrl = "https://style.example")
        val tile = onlineMapPreviewTile(provider, latitude = 45.9237, longitude = 6.8694)
        val (latitude, longitude) = tile.centerLatLng()

        assertEquals(tile, onlineMapPreviewTile(provider, latitude, longitude))
    }

    @Test
    fun snapshotZoomShowsAboutOneRasterTileInTheCard() {
        val zoom = PhoneOnlineMapPreviewTile(12, 0, 0).vectorPreviewZoom()

        assertTrue(zoom in 9.5..10.0)
    }
}
