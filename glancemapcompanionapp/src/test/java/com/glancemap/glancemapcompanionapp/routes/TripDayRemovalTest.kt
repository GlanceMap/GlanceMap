package com.glancemap.glancemapcompanionapp.routes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TripDayRemovalTest {
    private val trip =
        listOf(
            stage("a", 1, 0.0, 10_000.0),
            stage("b", 2, 10_000.0, 20_000.0),
            TripPlanDay("off", 3, isRestDay = true),
            stage("c", 4, 20_000.0, 30_000.0),
        )

    @Test
    fun middleStageOffersBothNeighboursAndASplit() {
        assertEquals(
            listOf(TripDayRemoval.TO_PREVIOUS, TripDayRemoval.TO_NEXT, TripDayRemoval.SPLIT),
            trip.removalOptions("b"),
        )
    }

    @Test
    fun firstAndLastStagesCanShortenTheTrip() {
        assertEquals(listOf(TripDayRemoval.TO_NEXT, TripDayRemoval.SHORTEN), trip.removalOptions("a"))
        assertEquals(listOf(TripDayRemoval.TO_PREVIOUS, TripDayRemoval.SHORTEN), trip.removalOptions("c"))
    }

    @Test
    fun dayOffAndUnlinkedDaysAreSimplyRemoved() {
        assertEquals(listOf(TripDayRemoval.PLAIN), trip.removalOptions("off"))
        val own = TripPlanDay("own", 1, "other")
        assertEquals(listOf(TripDayRemoval.PLAIN), listOf(own).removalOptions("own"))
    }

    @Test
    fun doneNeighbourNeverTakesTheStretch() {
        val days = trip.map { if (it.id == "a") it.copy(completed = true) else it }
        assertEquals(listOf(TripDayRemoval.TO_NEXT), days.removalOptions("b"))
    }

    @Test
    fun givingToThePreviousDayMovesItsNightAndKeepsTheLink() {
        val withStay = trip.map { if (it.id == "a") it.copy(overnight = "Refuge") else it }

        val result = withStay.withoutDay("b", TripDayRemoval.TO_PREVIOUS)

        val a = result.single { it.id == "a" }
        assertEquals(20_000.0, a.endDistanceMeters!!, 0.0)
        assertTrue(a.stopReviewRequired)
        assertEquals(listOf("a", "off", "c"), result.map { it.id })
        assertTrue(result.filterNot { it.isRestDay }.all { it.stageGroupId == "g" })
    }

    @Test
    fun givingToTheNextDayMovesItsStart() {
        val result = trip.withoutDay("b", TripDayRemoval.TO_NEXT)

        assertEquals(10_000.0, result.single { it.id == "c" }.startDistanceMeters, 0.0)
        assertEquals(10_000.0, result.single { it.id == "a" }.endDistanceMeters!!, 0.0)
        assertFalse(result.single { it.id == "a" }.stopReviewRequired)
    }

    @Test
    fun splittingMeetsInTheMiddle() {
        val result = trip.withoutDay("b", TripDayRemoval.SPLIT)

        assertEquals(15_000.0, result.single { it.id == "a" }.endDistanceMeters!!, 0.0)
        assertEquals(15_000.0, result.single { it.id == "c" }.startDistanceMeters, 0.0)
    }

    @Test
    fun shorteningDropsTheStretchAndKeepsTheRestLinked() {
        val result = trip.withoutDay("a", TripDayRemoval.SHORTEN)

        assertEquals(10_000.0, result.single { it.id == "b" }.startDistanceMeters, 0.0)
        assertTrue(result.filterNot { it.isRestDay }.all { it.stageGroupId == "g" })
    }

    @Test(expected = IllegalArgumentException::class)
    fun aModeTheDayDoesNotOfferIsRefused() {
        trip.withoutDay("a", TripDayRemoval.TO_PREVIOUS)
    }

    private fun stage(
        id: String,
        number: Int,
        start: Double,
        end: Double,
    ) = TripPlanDay(
        id,
        number,
        "gpx",
        startDistanceMeters = start,
        endDistanceMeters = end,
        stageGroupId = "g",
    )
}
