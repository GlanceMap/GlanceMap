package com.glancemap.glancemapcompanionapp.map.online

import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneOnlineMapPreviewTest {
    private val catalog = PhoneMapRendererCatalog

    private fun provider(source: PhoneOnlineMapSource) = requireNotNull(catalog.providerForOnlineSource(source))

    @Test
    fun tileMathMatchesTheSlippyMapScheme() {
        assertEquals(PhoneMapPreviewTile(0, 0, 0), phoneMapPreviewTileAt(45.0, 6.0, 0))
        // Chamonix at zoom 12.
        assertEquals(PhoneMapPreviewTile(12, 2126, 1458), phoneMapPreviewTileAt(45.9237, 6.8694, 12))
        // Edges stay inside the tile grid.
        assertEquals(PhoneMapPreviewTile(2, 3, 3), phoneMapPreviewTileAt(-89.0, 180.0, 2))
    }

    @Test
    fun previewUrlFillsEachProvidersOwnPlaceholderOrder() {
        assertEquals(
            "https://tile.openstreetmap.org/12/2126/1458.png",
            phoneOnlineMapPreviewUrl(provider(PhoneOnlineMapSource.OPEN_STREET_MAP)),
        )
        // Esri orders the row before the column.
        assertEquals(
            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/12/1458/2126",
            phoneOnlineMapPreviewUrl(provider(PhoneOnlineMapSource.ESRI_WORLD_IMAGERY)),
        )
    }

    @Test
    fun vectorStylesHaveNoTilePreview() {
        assertNull(phoneOnlineMapPreviewUrl(provider(PhoneOnlineMapSource.OPEN_FREE_MAP)))
    }

    @Test
    fun regionalProvidersPreviewASpotInsideTheirArea() {
        val swiss = provider(PhoneOnlineMapSource.SWISS_TOPO)
        val bounds = requireNotNull(swiss.bounds)
        val swissTile = requireNotNull(phoneOnlineMapPreviewTile(swiss))
        val westTile = phoneMapPreviewTileAt(bounds[3], bounds[0], swissTile.zoom)
        val eastTile = phoneMapPreviewTileAt(bounds[1], bounds[2], swissTile.zoom)
        assertTrue(swissTile.x in westTile.x..eastTile.x && swissTile.y in westTile.y..eastTile.y)

        val usgs = requireNotNull(phoneOnlineMapPreviewTile(provider(PhoneOnlineMapSource.USGS_TOPO)))
        assertEquals(phoneMapPreviewTileAt(37.7459, -119.5332, 12), usgs)
    }

    @Test
    fun everyRasterProviderGetsAPreviewWithinItsZoomRange() {
        PhoneOnlineMapSource.entries.mapNotNull(PhoneMapRendererCatalog::providerForOnlineSource).forEach { provider ->
            val tile = phoneOnlineMapPreviewTile(provider) ?: return@forEach
            assertTrue(provider.id, tile.zoom in provider.minimumZoom..provider.maximumZoom)
            assertTrue(provider.id, phoneOnlineMapPreviewUrl(provider)?.contains('{') == false)
        }
    }
}
