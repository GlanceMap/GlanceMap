package com.glancemap.glancemapcompanionapp.routes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class RouteGpxStorageTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun aCompleteRouteTakesItsNameAndIsReturnedParsed() {
        val destination = File(temporaryFolder.root, "route.gpx")

        val parsed = storeRouteGpx(destination, UNREADABLE) { output -> output.write(ROUTE.toByteArray()) }

        assertEquals(2, parsed.points.size)
        assertEquals(ROUTE, destination.readText())
        assertEquals(listOf("route.gpx"), storedNames())
    }

    @Test
    fun aRouteThatStopsHalfWayLeavesNothingBehind() {
        val destination = File(temporaryFolder.root, "route.gpx")

        assertThrows(IOException::class.java) {
            storeRouteGpx(destination, UNREADABLE) { output ->
                output.write(ROUTE.toByteArray(), 0, 40)
                throw IOException("Storage went away")
            }
        }

        assertEquals(emptyList<String>(), storedNames())
    }

    @Test
    fun anUnreadableReplacementLeavesTheStoredRouteAsItWas() {
        val destination = File(temporaryFolder.root, "route.gpx").apply { writeText(ROUTE) }

        listOf("", "not a gpx", ROUTE.dropLast(60)).forEach { damaged ->
            assertThrows(IllegalArgumentException::class.java) {
                storeRouteGpx(destination, UNREADABLE) { output -> output.write(damaged.toByteArray()) }
            }
        }

        assertEquals(ROUTE, destination.readText())
        assertEquals(listOf("route.gpx"), storedNames())
    }

    private fun storedNames(): List<String> =
        temporaryFolder.root
            .list()
            .orEmpty()
            .toList()

    private companion object {
        const val UNREADABLE = "Could not read the GPX route"
        const val ROUTE =
            """<gpx version="1.1"><trk><trkseg><trkpt lat="45.0" lon="6.0"/><trkpt lat="45.1" lon="6.1"/>""" +
                "</trkseg></trk></gpx>"
    }
}
