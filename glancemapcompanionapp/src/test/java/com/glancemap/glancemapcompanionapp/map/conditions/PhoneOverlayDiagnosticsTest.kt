package com.glancemap.glancemapcompanionapp.map.conditions

import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapViewport
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

class PhoneOverlayDiagnosticsTest {
    private val sydney = PhoneMapViewport(-34.0, -33.0, 151.0, 152.0, 14.0)
    private val kansas = PhoneMapViewport(38.0, 39.0, -98.0, -97.0, 8.0)

    @Before
    fun startCapture() {
        PhoneConditionsState.select(PhoneConditionsLayer.NONE)
        PhoneConditionsState.updateView(kansas)
        PhoneDebugCapture.start()
    }

    @After
    fun stopCapture() {
        PhoneConditionsState.select(PhoneConditionsLayer.NONE)
        PhoneOverlayKind.entries.forEach(PhoneOverlayTileTiming::flush)
        PhoneDebugCapture.stop()
    }

    private fun overlayLines(): List<String> {
        val lines = PhoneDebugCapture.snapshot().filter { "[PhoneOverlay]" in it }
        return lines.map { it.substringAfter("] ") }
    }

    @Test
    fun switchingOverlaysLogsOnAndOff() {
        PhoneConditionsState.select(PhoneConditionsLayer.RADAR)
        PhoneConditionsState.select(PhoneConditionsLayer.HOTSPOTS)
        PhoneConditionsState.select(PhoneConditionsLayer.NONE)

        assertEquals(
            listOf(
                "event=layer_on layer=radar",
                "event=layer_off layer=radar",
                "event=layer_on layer=hotspots",
                "event=layer_off layer=hotspots",
            ),
            overlayLines(),
        )
    }

    @Test
    fun radarLeavingItsAreaIsLoggedOnceEachWay() {
        PhoneConditionsState.select(PhoneConditionsLayer.RADAR)
        PhoneConditionsState.updateView(sydney)
        PhoneConditionsState.updateView(sydney.copy(zoom = 15.0))
        PhoneConditionsState.updateView(kansas)

        assertEquals(
            listOf("event=layer_on layer=radar", "event=radar_outside_coverage", "event=radar_inside_coverage"),
            overlayLines(),
        )
    }

    @Test
    fun choosingRadarOutsideItsAreaSaysSoAtOnce() {
        PhoneConditionsState.updateView(sydney)
        PhoneConditionsState.select(PhoneConditionsLayer.RADAR)

        assertEquals(listOf("event=layer_on layer=radar", "event=radar_outside_coverage"), overlayLines())
    }

    @Test
    fun aNewImageIsLoggedWithItsAgeOnce() {
        val now = Instant.now()
        val frame = requireNotNull(radarImage(now.minusSeconds(600), now))

        PhoneConditionsState.show(frame)
        PhoneConditionsState.show(frame)

        assertEquals(listOf("event=image_shown layer=radar age_min=10"), overlayLines())
    }

    @Test
    fun tilesAreSummedUpByOverlayWithoutAddresses() {
        repeat(19) { PhoneOverlayTileTiming.record("tiles.openseamap.org", 100L + it, null, nowMs = 1_000L) }
        PhoneOverlayTileTiming.record("tile.opentopomap.org", 5_000L, null, nowMs = 1_000L)
        assertTrue(overlayLines().isEmpty())
        PhoneOverlayTileTiming.record("tiles.openseamap.org", 400L, "http_503", nowMs = 2_000L)

        assertEquals(
            listOf("event=tiles layer=seamarks tiles=20 failed=1 avg_ms=123 slowest_ms=400 error=http_503"),
            overlayLines(),
        )
    }

    @Test
    fun aSlowTrickleOfTilesIsSummedUpEveryThirtySeconds() {
        PhoneOverlayTileTiming.record("gibs.earthdata.nasa.gov", 300L, null, nowMs = 0L)
        PhoneOverlayTileTiming.record("gibs.earthdata.nasa.gov", 500L, "SocketTimeoutException", nowMs = 30_000L)

        assertEquals(
            listOf(
                "event=tiles layer=hotspots tiles=2 failed=1 avg_ms=400 slowest_ms=500 " +
                    "error=SocketTimeoutException",
            ),
            overlayLines(),
        )
    }

    @Test
    fun switchingAnOverlayOffLogsItsLastTiles() {
        PhoneConditionsState.select(PhoneConditionsLayer.RADAR)
        PhoneOverlayTileTiming.record("opengeo.ncep.noaa.gov", 250L, null, nowMs = 0L)
        PhoneOverlayTileTiming.record(OPERA_RADAR_HOST, 150L, null, nowMs = 0L)
        PhoneConditionsState.select(PhoneConditionsLayer.NONE)

        assertEquals(
            listOf(
                "event=layer_on layer=radar",
                "event=tiles layer=radar tiles=2 failed=0 avg_ms=200 slowest_ms=250 error=none",
                "event=layer_off layer=radar",
            ),
            overlayLines(),
        )
    }
}
