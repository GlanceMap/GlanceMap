package com.glancemap.glancemapcompanionapp.routes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/** The trip Library sync against the real route, POI, organization and link stores. */
@RunWith(AndroidJUnit4::class)
class TripLibrarySyncAndroidTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val routes = RouteLibraryRepository(context)
    private val sync = TripLibrarySync(context)
    private val poiDirectory = PhoneOfflineStorage(context).poiDirectory()

    @Test
    fun aTripNamedLikeAnExistingPoiFileLeavesThatFileAlone() =
        runBlocking<Unit> {
            val name = "Alps ${System.nanoTime()}"
            val userFile = File(poiDirectory.apply { mkdirs() }, "$name.poi").apply { writeText("user data") }
            val source = savedRoute()
            val trip = Trip(id = "test-${UUID.randomUUID()}", name = "$name.poi")
            try {
                sync.sync(listOf(trip), listOf(hike(trip, source, overnight = "Refuge")))

                assertEquals("user data", userFile.readText())
                assertEquals("$name (2).poi", link(trip).poiFileName)
                assertTrue(File(poiDirectory, "$name (2).poi").isFile)
            } finally {
                cleanUp(trip, source)
                userFile.delete()
            }
        }

    @Test
    fun aFileThatTookTheTripPoiNameIsNeitherOverwrittenNorDeleted() =
        runBlocking<Unit> {
            val source = savedRoute()
            val trip = Trip(id = "test-${UUID.randomUUID()}", name = "Taken ${System.nanoTime()}")
            var userFile: File? = null
            try {
                sync.sync(listOf(trip), listOf(hike(trip, source, overnight = "Refuge")))
                val firstName = checkNotNull(link(trip).poiFileName)
                userFile = File(poiDirectory, firstName).apply { writeText("user data") }

                sync.sync(listOf(trip), listOf(hike(trip, source, overnight = "Camp")))

                val secondName = checkNotNull(link(trip).poiFileName)
                assertNotEquals(firstName, secondName)
                assertEquals("user data", userFile.readText())
                assertTrue(File(poiDirectory, secondName).isFile)

                // The second file is replaced too, then the trip loses its nights and is deleted.
                File(poiDirectory, secondName).delete()
                assertTrue(userFile.renameTo(File(poiDirectory, secondName)))
                userFile = File(poiDirectory, secondName)
                sync.sync(listOf(trip), listOf(hike(trip, null).copy(id = "rest", isRestDay = true)))
                assertEquals("user data", userFile.readText())
                assertEquals(null, link(trip).poiFileName)
            } finally {
                cleanUp(trip, source)
                userFile?.delete()
            }
        }

    @Test
    fun deletingATripWithItsPoiFolderKeepsAFileThatTookThePoiName() =
        runBlocking<Unit> {
            val source = savedRoute()
            val trip = Trip(id = "test-${UUID.randomUUID()}", name = "Deleted ${System.nanoTime()}")
            var userFile: File? = null
            try {
                sync.sync(listOf(trip), listOf(hike(trip, source, overnight = "Refuge")))
                userFile = File(poiDirectory, checkNotNull(link(trip).poiFileName)).apply { writeText("user data") }

                sync.release(setOf(trip.id), mapOf(trip.id to TripLibraryDeletion(true, true)))

                assertEquals("user data", userFile.readText())
            } finally {
                cleanUp(trip, source)
                userFile?.delete()
            }
        }

    @Test
    fun aStoppedPoiWriteIsFinishedInTheSameFile() =
        runBlocking<Unit> {
            val source = savedRoute()
            val trip = Trip(id = "test-${UUID.randomUUID()}", name = "Stopped ${System.nanoTime()}")
            val links = TripLibraryLinkStore(context)
            try {
                val days = listOf(hike(trip, source, overnight = "Refuge"))
                sync.sync(listOf(trip), days)
                val saved = link(trip)
                links.save(links.load() + (trip.id to saved.copy(poiContentKey = null)))

                sync.sync(listOf(trip), days)

                assertEquals(saved, link(trip))
            } finally {
                cleanUp(trip, source)
            }
        }

    @Test
    fun removingTheLastRoutedDayRemovesItsFileAndShowsTheSourceAgain() =
        runBlocking<Unit> {
            val source = savedRoute()
            val trip = Trip(id = "test-${UUID.randomUUID()}", name = "Rest ${System.nanoTime()}")
            try {
                sync.sync(listOf(trip), listOf(hike(trip, source)))
                val dayRoute =
                    link(trip)
                        .days.values
                        .single()
                        .routeId
                assertTrue(routes.load().routes.any { it.id == dayRoute })

                val rest = hike(trip, null).copy(id = "rest", isRestDay = true)
                val changes = sync.sync(listOf(trip), listOf(rest))

                assertFalse(routes.load().routes.any { it.id == dayRoute })
                assertTrue(link(trip).days.isEmpty())
                assertTrue(source in changes.show)
            } finally {
                cleanUp(trip, source)
            }
        }

    @Test
    fun anotherPlanUsingATripDayGetsACopyThatSurvivesTheDay() =
        runBlocking<Unit> {
            val source = savedRoute()
            val trip = Trip(id = "test-${UUID.randomUUID()}", name = "Copy ${System.nanoTime()}")
            var copy: String? = null
            try {
                sync.sync(listOf(trip), listOf(hike(trip, source)))
                val dayRoute =
                    link(trip)
                        .days.values
                        .single()
                        .routeId

                assertEquals(source, routes.tripInputRouteId(source, setOf(dayRoute)) { "unused" })
                copy = routes.tripInputRouteId(dayRoute, setOf(dayRoute)) { "Trip copy" }
                assertNotEquals(dayRoute, copy)

                sync.sync(listOf(trip), emptyList())

                assertFalse(routes.load().routes.any { it.id == dayRoute })
                assertEquals(
                    "Trip copy",
                    routes
                        .load()
                        .routes
                        .single { it.id == copy }
                        .displayName,
                )
            } finally {
                copy?.let { routes.deleteRoute(it) }
                cleanUp(trip, source)
            }
        }

    private suspend fun savedRoute(): String {
        val id = UUID.randomUUID().toString()
        routes.saveGpxRoute("Source", PLANNED_ROUTE.toByteArray(), replace = RouteLibraryReplacement(id))
        return id
    }

    private fun hike(
        trip: Trip,
        routeId: String?,
        overnight: String? = null,
    ) = TripPlanDay(
        id = "day-1",
        dayNumber = 1,
        routeId = routeId,
        tripId = trip.id,
        overnight = overnight,
    )

    private fun link(trip: Trip): TripLibraryLink = TripLibraryLinkStore(context).load().getValue(trip.id)

    private suspend fun cleanUp(
        trip: Trip,
        source: String,
    ) {
        sync.release(setOf(trip.id), mapOf(trip.id to TripLibraryDeletion(true, true)))
        if (routes.load().routes.any { it.id == source }) routes.deleteRoute(source)
    }

    private companion object {
        const val PLANNED_ROUTE =
            """<?xml version="1.0" encoding="UTF-8"?>
<gpx version="1.1" creator="test" xmlns="http://www.topografix.com/GPX/1/1">
  <trk><name>Source</name><trkseg>
    <trkpt lat="45.9000" lon="6.8700"><ele>1200</ele></trkpt>
    <trkpt lat="45.9050" lon="6.8750"><ele>1250</ele></trkpt>
    <trkpt lat="45.9100" lon="6.8800"><ele>1300</ele></trkpt>
  </trkseg></trk>
</gpx>"""
    }
}
