package com.glancemap.glancemapcompanionapp.map.gpx

import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.RouteLibrarySummary
import com.glancemap.glancemapcompanionapp.routes.TripOverviewMapStage
import com.glancemap.glancemapcompanionapp.routes.TripPlanDay
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapGpxTrackCardModelTest {
    private val route =
        RouteLibraryRoute(
            id = "ridge",
            displayName = "Ridge",
            storedFileName = "ridge.gpx",
            importedAtMillis = 1L,
            summary = RouteLibrarySummary(12_300.0, 845.4, 620.6, 15_000.0, 0, 1_100.0, 0.0),
        )
    private val stage =
        TripOverviewMapStage(
            tripName = "Tour du lac",
            day = TripPlanDay(id = "d2", dayNumber = 2, routeId = "ridge"),
            route = route,
            section = TrailWindow(1_000.0, 6_000.0, 5_000.0, 320.4, 210.0, 7_200.0),
            profile = listOf(0.0 to 1_000.0, 2_000.0 to 1_200.0),
        )
    private val line = listOf(GeoPoint(45.0, 6.0), GeoPoint(45.0, 6.01))

    private val tapped = GeoPoint(45.0, 6.005)

    private fun hit(elevation: Double? = null) = PhoneMapGpxTrackHit("ridge", tapped, 1_000.0, elevation, 3.0)

    private fun selection(
        source: PhoneMapGpxTrackSource,
        elevation: Double? = null,
    ) = PhoneMapGpxTrackSelection(source, "Ridge", 0xFF2196F3.toInt(), hit(elevation))

    @Test
    fun overlaysResolveToLibraryTracksTripDaysOrNothing() {
        val ids = setOf("ridge", "lake")
        val stages = mapOf("trip/d2" to stage)

        assertEquals(PhoneMapGpxTrackSource.TripStage(stage), phoneMapGpxTrackSource("trip/d2", ids, null, stages))
        assertEquals(PhoneMapGpxTrackSource.Library("lake"), phoneMapGpxTrackSource("lake", ids, null, stages))
        // The Activity's route stands for the Library track it was opened from.
        assertEquals(
            PhoneMapGpxTrackSource.Library("ridge"),
            phoneMapGpxTrackSource("hike/abc", ids, "ridge", stages),
        )
        assertNull(phoneMapGpxTrackSource("hike/abc", ids, null, stages))
        assertNull(phoneMapGpxTrackSource("phone-recording", ids, null, stages))
        assertNull(phoneMapGpxTrackSource("discovery/1", ids, null, stages))
    }

    @Test
    fun theToleranceIsSixteenDpBeyondHalfTheLineWidth() {
        val thin = PhoneMapGpxOverlay("ridge", "Ridge", listOf(PhoneMapRouteSegment(line)))
        val targets =
            PhoneMapGpxTapTargets(listOf(thin), setOf("ridge"), null, emptyMap(), PhoneMapGpxSettings(trackWidth = 4f))
        // At 1 m per dp a 4 dp line reaches 18 m; 0.0001° of latitude is about 11 m.
        assertEquals("ridge", targets.selectionAt(GeoPoint(45.0001, 6.005), 1.0)?.hit?.overlayId)
        assertNull(targets.selectionAt(GeoPoint(45.0002, 6.005), 1.0))
        val wide = targets.copy(general = PhoneMapGpxSettings(trackWidth = 20f))
        assertEquals("ridge", wide.selectionAt(GeoPoint(45.0002, 6.005), 1.0)?.hit?.overlayId)
        assertNull(targets.selectionAt(GeoPoint(45.0001, 6.005), Double.NaN))
    }

    @Test
    fun linesThatAreNotSavedTracksCannotBeTapped() {
        val recording = PhoneMapGpxOverlay("phone-recording", "Recording", listOf(PhoneMapRouteSegment(line)))
        val far =
            PhoneMapGpxOverlay(
                "ridge",
                "Ridge",
                listOf(PhoneMapRouteSegment(listOf(GeoPoint(45.0001, 6.0), GeoPoint(45.0001, 6.01)))),
            )
        val targets =
            PhoneMapGpxTapTargets(listOf(far, recording), setOf("ridge"), null, emptyMap(), PhoneMapGpxSettings())

        val selected = targets.selectionAt(GeoPoint(45.0, 6.005), 1.0)

        assertEquals("ridge", selected?.hit?.overlayId)
        assertEquals("Ridge", selected?.title)
    }

    @Test
    fun aTripDayShowsItsTripAndDayItsSectionFiguresAndItsProfileElevation() {
        val model = phoneMapGpxTrackCardModel(selection(PhoneMapGpxTrackSource.TripStage(stage)), null, true)

        assertEquals(PhoneMapGpxTripLabel("Tour du lac", 2), model.trip)
        assertEquals(5_000.0, model.stats?.distanceMeters)
        assertEquals(320, model.stats?.ascentMeters)
        assertEquals(7_200.0, model.stats?.durationSeconds)
        // 1 km into the day, halfway up the profile's first rise.
        assertEquals(1_100, model.elevationMeters)
        assertTrue(model.showSendToWatch)
    }

    @Test
    fun aLibraryTrackHasNoSubtitleAndTheLibraryFigures() {
        val item = PhoneLibraryItem.Gpx(route)
        val model = phoneMapGpxTrackCardModel(selection(PhoneMapGpxTrackSource.Library("ridge"), 312.4), item, true)

        assertNull(model.trip)
        assertEquals(12_300.0, model.stats?.distanceMeters)
        assertEquals(845, model.stats?.ascentMeters)
        assertEquals(621, model.stats?.descentMeters)
        assertEquals(312, model.elevationMeters)
        assertTrue(model.showSendToWatch)
    }

    @Test
    fun theElevationChipIsLeftOutWhereTheTrackHasNoElevation() {
        val model =
            phoneMapGpxTrackCardModel(
                selection(PhoneMapGpxTrackSource.Library("ridge")),
                PhoneLibraryItem.Gpx(route),
                true,
            )

        assertNull(model.elevationMeters)
    }

    @Test
    fun sendToWatchIsHiddenWithoutAWatchOrForATrackTheWatchCannotGet() {
        val saved = PhoneLibraryItem.Gpx(route)
        val library = selection(PhoneMapGpxTrackSource.Library("ridge"))
        val tripDay = selection(PhoneMapGpxTrackSource.TripStage(stage))

        assertFalse(phoneMapGpxTrackCardModel(library, saved, watchAvailable = false).showSendToWatch)
        assertFalse(phoneMapGpxTrackCardModel(tripDay, null, watchAvailable = false).showSendToWatch)
        assertFalse(phoneMapGpxTrackCardModel(library, null, watchAvailable = true).showSendToWatch)
    }

    @Test
    fun theTappedTrackGetsAWhiteCasingJustBelowIt() {
        val a = PhoneMapGpxOverlay("a", "A", listOf(PhoneMapRouteSegment(line)))
        val b = PhoneMapGpxOverlay("b", "B", listOf(PhoneMapRouteSegment(line)))
        val general = PhoneMapGpxSettings(trackWidth = 4f, directionArrowsEnabled = true)

        val drawn = phoneMapGpxHighlightedOverlays(listOf(a, b), "b", general)

        assertEquals(listOf("a", "highlight/b", "b"), drawn.map { it.id })
        val casing = requireNotNull(drawn[1].settings)
        assertEquals(0xFFFFFFFF.toInt(), casing.trackColorArgb)
        assertTrue(casing.trackWidth > general.trackWidth)
        assertFalse(casing.directionArrowsEnabled)
        assertEquals(listOf(a, b), phoneMapGpxHighlightedOverlays(listOf(a, b), null, general))
        // Only the track itself keeps its S and E.
        assertEquals(2, phoneMapGpxEndpointMarkers(drawn.drop(1)).size)
    }
}
