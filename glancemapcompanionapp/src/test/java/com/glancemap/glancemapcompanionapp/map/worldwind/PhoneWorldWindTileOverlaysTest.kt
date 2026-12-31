package com.glancemap.glancemapcompanionapp.map.worldwind

import android.content.ContextWrapper
import com.glancemap.glancemapcompanionapp.map.layers.PARK_SOURCES
import com.glancemap.glancemapcompanionapp.map.layers.PhoneOverlaySource
import com.glancemap.glancemapcompanionapp.map.layers.PhoneTileOverlay
import com.glancemap.glancemapcompanionapp.map.layers.QUIET_ZONE_SOURCES
import earth.worldwind.layer.LayerList
import earth.worldwind.layer.RenderableLayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneWorldWindTileOverlaysTest {
    private val hiking = PhoneTileOverlay.HIKING_ROUTES.sources.single()
    private val winter = PhoneTileOverlay.WINTER_ROUTES.sources.single()

    @Test
    fun trailPicturesAreAskedForUpToTheServicesDeepestZoom() {
        assertEquals(
            "https://tile.waymarkedtrails.org/hiking/12/2130/1460.png",
            phoneWorldWindOverlayTileUrl(hiking, PhoneWorldWindTile(12, 2130, 1460)),
        )
        assertNotNull(phoneWorldWindOverlayTileUrl(hiking, PhoneWorldWindTile(18, 0, 0)))
        // Deeper levels do not exist: WorldWind enlarges level 18 there.
        assertNull(phoneWorldWindOverlayTileUrl(hiking, PhoneWorldWindTile(19, 0, 0)))
        assertNull(phoneWorldWindOverlayTileUrl(hiking, PhoneWorldWindTile(3, 8, 0)))
        assertNull(phoneWorldWindOverlayTileUrl(hiking, PhoneWorldWindTile(3, 0, -1)))
    }

    @Test
    fun aWmsServiceIsAskedForTheTilesBoxInsideItsCountryOnly() {
        val swissParks = PARK_SOURCES.first { it.id == "parks_ch" }
        val url = requireNotNull(phoneWorldWindOverlayTileUrl(swissParks, phoneWorldWindTile(46.8, 8.2, 10)))
        val box =
            url
                .substringAfter("BBOX=")
                .substringBefore('&')
                .split(',')
                .map(String::toDouble)
        assertEquals(4, box.size)
        assertEquals(40_075_016.686 / 1024, box[2] - box[0], 0.01)
        assertEquals(40_075_016.686 / 1024, box[3] - box[1], 0.01)
        assertTrue(!url.contains('{'))
        assertNull(phoneWorldWindOverlayTileUrl(swissParks, phoneWorldWindTile(38.7, -9.1, 10)))
    }

    @Test
    fun tyrolsZonesUseTheAddressTheAppAnswersItself() {
        val tyrol = QUIET_ZONE_SOURCES.first { it.id == "quiet_zones_tyrol" }
        val tile = phoneWorldWindTile(47.2, 11.4, 12)
        assertEquals(
            "https://quiet-zones-tyrol.glancemap.invalid/12/${tile.x}/${tile.y}.png",
            phoneWorldWindOverlayTileUrl(tyrol, tile),
        )
    }

    @Test
    fun overlaysStackAboveTheBaseMapAndUnderEverythingElse() {
        val map = RenderableLayer("map")
        val sky = RenderableLayer("sky")
        val tracks = RenderableLayer("tracks")
        val all = LayerList(listOf(RenderableLayer("relief"), map, sky, tracks))
        val overlays = PhoneWorldWindTileOverlays(ContextWrapper(null), PhoneWorldWindDiagnostics(started = 0L))

        fun show(vararg sources: PhoneOverlaySource): List<String?> {
            overlays.show(all, map, sources.toList())
            return all.map { it.displayName }
        }

        val none = listOf("relief", "map", "sky", "tracks")
        assertEquals(none, show())
        assertEquals(listOf("relief", "map", "winter_routes", "sky", "tracks"), show(winter))
        val first = all.getLayer(2)
        assertEquals(listOf("relief", "map", "hiking_routes", "winter_routes", "sky", "tracks"), show(hiking, winter))
        // The layer already shown stays, with its loaded tiles, also after having been off for a while.
        assertSame(first, all.getLayer(3))
        assertEquals(none, show())
        show(winter)
        assertSame(first, all.getLayer(2))
        overlays.close()
    }

    @Test
    fun aServicesOpacityIsKept() {
        val map = RenderableLayer("map")
        val all = LayerList(listOf(map, RenderableLayer("sky")))
        val overlays = PhoneWorldWindTileOverlays(ContextWrapper(null), PhoneWorldWindDiagnostics(started = 0L))
        overlays.show(all, map, listOf(PARK_SOURCES.first()))
        assertEquals(PARK_SOURCES.first().opacity, all.getLayer(1).opacity)
        overlays.close()
    }
}
