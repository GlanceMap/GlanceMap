package com.glancemap.glancemapcompanionapp.brouter

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.routing.BRouterMissingRoutingDataException
import com.glancemap.trailcore.routing.BRouterRouteRequest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class PhoneRoutingSourceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val wuerzburg = BRouterRouteRequest(origin = GeoPoint(49.79, 9.93), destination = GeoPoint(49.83, 9.88))

    @Test
    fun spansEveryFileOfTheWaypointsBox() {
        assertEquals(listOf("E5_N45.rd5"), phoneRoutingFileNames(wuerzburg))
        val acrossFour =
            BRouterRouteRequest(
                origin = GeoPoint(49.9, 9.9),
                destination = GeoPoint(50.1, 10.1),
                viaPoints = listOf(GeoPoint(50.0, 10.0)),
            )
        assertEquals(
            setOf("E5_N45.rd5", "E10_N45.rd5", "E5_N50.rd5", "E10_N50.rd5"),
            phoneRoutingFileNames(acrossFour).toSet(),
        )
    }

    @Test
    fun coversOnlyWithEveryFileOnThePhoneAndNotEmpty() {
        val routing = folder.newFolder("routing-segments")
        assertFalse(phoneRoutingFilesCover(wuerzburg, routing))
        routing.resolve("E5_N45.rd5").createNewFile()
        assertFalse(phoneRoutingFilesCover(wuerzburg, routing))
        routing.resolve("E5_N45.rd5").writeBytes(byteArrayOf(1))
        assertTrue(phoneRoutingFilesCover(wuerzburg, routing))
    }

    @Test
    fun offlineFirstAsksOnlineOnlyWhenOfflineFails() =
        runBlocking {
            var onlineCalls = 0
            val offline = routePhoneOfflineFirst({ "offline" }, { onlineCalls++.let { "online" } })
            assertEquals("offline" to PhoneRoutingSource.OFFLINE, offline)
            assertEquals(0, onlineCalls)

            val fallback =
                routePhoneOfflineFirst<String>(
                    { throw BRouterMissingRoutingDataException("outside the files") },
                    { "online" },
                )
            assertEquals("online" to PhoneRoutingSource.OFFLINE_THEN_ONLINE, fallback)
        }

    @Test(expected = IOException::class)
    fun bothFailingKeepsTheOnlineError() {
        runBlocking {
            routePhoneOfflineFirst<String>({ error("no route") }, { throw IOException("BRouter returned HTTP 400.") })
        }
    }
}
