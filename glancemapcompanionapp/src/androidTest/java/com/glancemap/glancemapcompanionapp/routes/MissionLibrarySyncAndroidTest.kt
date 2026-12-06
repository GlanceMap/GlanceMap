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

/** The mission Library sync against the real route, POI, organization and link stores. */
@RunWith(AndroidJUnit4::class)
class MissionLibrarySyncAndroidTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val routes = RouteLibraryRepository(context)
    private val sync = MissionLibrarySync(context)
    private val poiDirectory = PhoneOfflineStorage(context).poiDirectory()

    @Test
    fun aMissionNamedLikeAnExistingPoiFileLeavesThatFileAlone() =
        runBlocking<Unit> {
            val name = "Alps ${System.nanoTime()}"
            val userFile = File(poiDirectory.apply { mkdirs() }, "$name.poi").apply { writeText("user data") }
            val source = savedRoute()
            val adventure = MissionAdventure(id = "test-${UUID.randomUUID()}", name = "$name.poi")
            try {
                sync.sync(listOf(adventure), listOf(hike(adventure, source, overnight = "Refuge")))

                assertEquals("user data", userFile.readText())
                assertEquals("$name (2).poi", link(adventure).poiFileName)
                assertTrue(File(poiDirectory, "$name (2).poi").isFile)
            } finally {
                cleanUp(adventure, source)
                userFile.delete()
            }
        }

    @Test
    fun removingTheLastRoutedDayRemovesItsFileAndShowsTheSourceAgain() =
        runBlocking<Unit> {
            val source = savedRoute()
            val adventure = MissionAdventure(id = "test-${UUID.randomUUID()}", name = "Rest ${System.nanoTime()}")
            try {
                sync.sync(listOf(adventure), listOf(hike(adventure, source)))
                val dayRoute =
                    link(adventure)
                        .days.values
                        .single()
                        .routeId
                assertTrue(routes.load().routes.any { it.id == dayRoute })

                val rest = hike(adventure, null).copy(id = "rest", isRestDay = true)
                val changes = sync.sync(listOf(adventure), listOf(rest))

                assertFalse(routes.load().routes.any { it.id == dayRoute })
                assertTrue(link(adventure).days.isEmpty())
                assertTrue(source in changes.show)
            } finally {
                cleanUp(adventure, source)
            }
        }

    @Test
    fun anotherPlanUsingAMissionDayGetsACopyThatSurvivesTheDay() =
        runBlocking<Unit> {
            val source = savedRoute()
            val adventure = MissionAdventure(id = "test-${UUID.randomUUID()}", name = "Copy ${System.nanoTime()}")
            var copy: String? = null
            try {
                sync.sync(listOf(adventure), listOf(hike(adventure, source)))
                val dayRoute =
                    link(adventure)
                        .days.values
                        .single()
                        .routeId

                assertEquals(source, routes.missionInputRouteId(source, setOf(dayRoute)) { "unused" })
                copy = routes.missionInputRouteId(dayRoute, setOf(dayRoute)) { "Mission copy" }
                assertNotEquals(dayRoute, copy)

                sync.sync(listOf(adventure), emptyList())

                assertFalse(routes.load().routes.any { it.id == dayRoute })
                assertEquals(
                    "Mission copy",
                    routes
                        .load()
                        .routes
                        .single { it.id == copy }
                        .displayName,
                )
            } finally {
                copy?.let { routes.deleteRoute(it) }
                cleanUp(adventure, source)
            }
        }

    private suspend fun savedRoute(): String {
        val id = UUID.randomUUID().toString()
        routes.saveGpxRoute("Source", PLANNED_ROUTE.toByteArray(), replace = RouteLibraryReplacement(id))
        return id
    }

    private fun hike(
        adventure: MissionAdventure,
        routeId: String?,
        overnight: String? = null,
    ) = MissionPlanDay(
        id = "day-1",
        dayNumber = 1,
        routeId = routeId,
        adventureId = adventure.id,
        overnight = overnight,
    )

    private fun link(adventure: MissionAdventure): MissionLibraryLink = MissionLibraryLinkStore(context).load().getValue(adventure.id)

    private suspend fun cleanUp(
        adventure: MissionAdventure,
        source: String,
    ) {
        sync.release(setOf(adventure.id), mapOf(adventure.id to MissionLibraryDeletion(true, true)))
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
