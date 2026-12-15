package com.glancemap.glancemapcompanionapp.map.online

import com.glancemap.glancemapcompanionapp.map.render.OnlineMapProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneOnlineMapPreviewTilesTest {
    private val worldwide =
        OnlineMapProvider(
            id = "test",
            displayName = "Test",
            attribution = "Test",
            rasterTileUrlTemplate = "https://tiles.example/{z}/{x}/{y}.png",
        )

    @Test
    fun previewUsesTheZoom12TileUnderTheMapCentre() {
        val tile = onlineMapPreviewTile(worldwide, latitude = 45.9237, longitude = 6.8694)

        assertEquals(PhoneOnlineMapPreviewTile(12, 2126, 1458), tile)
        assertEquals("https://tiles.example/12/2126/1458.png", worldwide.previewTileUrl(tile))
    }

    @Test
    fun regionalProviderOutsideItsAreaPreviewsItsAreaCentre() {
        val swiss = worldwide.copy(bounds = listOf(5.140242, 45.398181, 11.47757, 48.230651))

        assertEquals(PhoneOnlineMapPreviewTile(12, 2142, 1443), onlineMapPreviewTile(swiss, 40.0, -3.7))
    }

    @Test
    fun previewZoomStaysWithinTheProviderRange() {
        val shallow = worldwide.copy(maximumZoom = 10)

        assertEquals(10, onlineMapPreviewTile(shallow, 45.9237, 6.8694).zoom)
    }

    @Test
    fun vectorStyleProvidersHaveNoPreviewTile() {
        val vector =
            OnlineMapProvider(id = "v", displayName = "V", attribution = "V", styleUrl = "https://style.example")

        assertNull(vector.previewTileUrl(PhoneOnlineMapPreviewTile(12, 1, 1)))
    }
}
