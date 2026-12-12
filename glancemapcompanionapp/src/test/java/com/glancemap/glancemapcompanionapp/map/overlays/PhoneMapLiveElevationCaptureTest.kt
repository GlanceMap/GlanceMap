package com.glancemap.glancemapcompanionapp.map.overlays

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapLiveElevationCaptureTest {
    private var clock = 0L
    private val lines = mutableListOf<String>()
    private var active = true
    private val sink = PhoneMapLiveElevationCaptureSink({ active }, { clock }, { lines += it })

    @Test
    fun `a found online height logs its wait`() =
        runBlocking {
            val height =
                phoneMapLiveElevationReading(PhoneMapLiveElevationSource.ONLINE_DEM, sink) {
                    clock += 1_800L
                    1_234.0
                }

            assertEquals(1_234.0, height!!, 0.0)
            assertEquals(listOf("event=live_elevation source=online_dem outcome=found wait_ms=1800"), lines)
        }

    @Test
    fun `an empty online reading logs the wait before the point is asked again`() =
        runBlocking {
            phoneMapLiveElevationReading(PhoneMapLiveElevationSource.ONLINE_DEM, sink) {
                clock += 20_000L
                null
            }

            assertEquals(
                "event=live_elevation source=online_dem outcome=none wait_ms=20000 retry_in_ms=30000",
                lines.single(),
            )
        }

    @Test
    fun `a reading cancelled by the map moving on is logged as cancelled`() {
        assertThrows(CancellationException::class.java) {
            runBlocking {
                phoneMapLiveElevationReading(PhoneMapLiveElevationSource.ONLINE_DEM, sink) {
                    clock += 700L
                    throw CancellationException("moved")
                }
            }
        }
        assertEquals("event=live_elevation source=online_dem outcome=cancelled wait_ms=700", lines.single())
    }

    @Test
    fun `an online reading logs the DEM zoom it read`() =
        runBlocking {
            phoneMapLiveElevationReading(PhoneMapLiveElevationSource.ONLINE_DEM, sink, demZoom = 9) {
                clock += 40L
                812.0
            }

            assertEquals(
                "event=live_elevation source=online_dem outcome=found wait_ms=40 dem_zoom=9",
                lines.single(),
            )
        }

    @Test
    fun `nothing is logged without a capture`() =
        runBlocking {
            active = false
            phoneMapLiveElevationReading(PhoneMapLiveElevationSource.OFFLINE_DEM, sink) { 10.0 }

            assertTrue(lines.isEmpty())
        }
}
