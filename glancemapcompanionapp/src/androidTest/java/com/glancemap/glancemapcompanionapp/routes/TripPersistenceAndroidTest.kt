package com.glancemap.glancemapcompanionapp.routes

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class TripPersistenceAndroidTest {
    @Test
    fun creatingTripSelectingGpxAndPlanningStagesSurviveReload() =
        runBlocking {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val directory = File(context.cacheDir, "trip-persistence-${System.nanoTime()}")
            val plans = TripPlanRepository(directory, "Legacy")
            val routes = RouteLibraryRepository(context)
            val routeId =
                requireNotNull(routes.saveGpxRoute("Trip persistence test", gpx.toByteArray()).selectedRouteId)
            try {
                val created =
                    plans.saveTrip(
                        null,
                        TripUpdate("Trip", "2026-10-18", "2026-10-19", 2, "Trip notes"),
                    )
                val tripId = requireNotNull(created.selectedTripId)
                val day = created.days.first()
                plans.editDay(day.id) { it.toUpdate().copy(lunch = TripMeal.PACK, notes = "Keep this") }
                plans.assignRoute(day.id, routeId)
                val details = requireNotNull(routes.routeDetails(routeId))
                val source = TripRouteStageSource(details, plans.load().days)
                assertEquals(tripId, plans.load().selectedTripId)
                assertEquals(routeId, source.days.first().routeId)
                assertTrue(details.profile.totalDistanceMeters > 0)
                plans.planStages(
                    tripId,
                    routeId,
                    source.days.map { it.id },
                    details.profile.suggestStageStops(2),
                    details.profile.totalDistanceMeters,
                )
                val restored = TripPlanRepository(directory, "Legacy").load()
                assertEquals("Trip notes", restored.selectedTrip?.notes)
                assertEquals("Keep this", restored.days.first().notes)
                assertEquals(TripMeal.PACK, restored.days.first().lunch)
                assertEquals(restored.days.first().endDistanceMeters, restored.days.last().startDistanceMeters)
                val saved = JsonParser.parseString(File(directory, "trip-plan.json").readText()).asJsonObject
                assertTrue(saved.has("days"))
                assertTrue(saved.getAsJsonArray("days")[0].asJsonObject.has("routeId"))
            } finally {
                routes.deleteRoute(routeId)
                directory.deleteRecursively()
            }
        }

    private val gpx = """<gpx version="1.1"><trk><name>Test trail</name><trkseg>
        <trkpt lat="46.0" lon="11.0"><ele>1000</ele></trkpt>
        <trkpt lat="46.01" lon="11.01"><ele>1100</ele></trkpt>
        <trkpt lat="46.02" lon="11.02"><ele>1050</ele></trkpt>
        <trkpt lat="46.03" lon="11.03"><ele>1200</ele></trkpt>
        </trkseg></trk></gpx>"""
}
