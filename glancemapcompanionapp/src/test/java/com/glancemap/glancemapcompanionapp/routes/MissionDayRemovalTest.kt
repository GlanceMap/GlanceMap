package com.glancemap.glancemapcompanionapp.routes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MissionDayRemovalTest {
    private val trip =
        listOf(
            stage("a", 1, 0.0, 10_000.0),
            stage("b", 2, 10_000.0, 20_000.0),
            MissionPlanDay("off", 3, isRestDay = true),
            stage("c", 4, 20_000.0, 30_000.0),
        )

    @Test
    fun middleStageOffersBothNeighboursAndASplit() {
        assertEquals(
            listOf(MissionDayRemoval.TO_PREVIOUS, MissionDayRemoval.TO_NEXT, MissionDayRemoval.SPLIT),
            trip.removalOptions("b"),
        )
    }

    @Test
    fun firstAndLastStagesCanShortenTheTrip() {
        assertEquals(listOf(MissionDayRemoval.TO_NEXT, MissionDayRemoval.SHORTEN), trip.removalOptions("a"))
        assertEquals(listOf(MissionDayRemoval.TO_PREVIOUS, MissionDayRemoval.SHORTEN), trip.removalOptions("c"))
    }

    @Test
    fun dayOffAndUnlinkedDaysAreSimplyRemoved() {
        assertEquals(listOf(MissionDayRemoval.PLAIN), trip.removalOptions("off"))
        val own = MissionPlanDay("own", 1, "other")
        assertEquals(listOf(MissionDayRemoval.PLAIN), listOf(own).removalOptions("own"))
    }

    @Test
    fun doneNeighbourNeverTakesTheStretch() {
        val days = trip.map { if (it.id == "a") it.copy(completed = true) else it }
        assertEquals(listOf(MissionDayRemoval.TO_NEXT), days.removalOptions("b"))
    }

    @Test
    fun givingToThePreviousDayMovesItsNightAndKeepsTheLink() {
        val withStay = trip.map { if (it.id == "a") it.copy(overnight = "Refuge") else it }

        val result = withStay.withoutDay("b", MissionDayRemoval.TO_PREVIOUS)

        val a = result.single { it.id == "a" }
        assertEquals(20_000.0, a.endDistanceMeters!!, 0.0)
        assertTrue(a.stopReviewRequired)
        assertEquals(listOf("a", "off", "c"), result.map { it.id })
        assertTrue(result.filterNot { it.isRestDay }.all { it.stageGroupId == "g" })
    }

    @Test
    fun givingToTheNextDayMovesItsStart() {
        val result = trip.withoutDay("b", MissionDayRemoval.TO_NEXT)

        assertEquals(10_000.0, result.single { it.id == "c" }.startDistanceMeters, 0.0)
        assertEquals(10_000.0, result.single { it.id == "a" }.endDistanceMeters!!, 0.0)
        assertFalse(result.single { it.id == "a" }.stopReviewRequired)
    }

    @Test
    fun splittingMeetsInTheMiddle() {
        val result = trip.withoutDay("b", MissionDayRemoval.SPLIT)

        assertEquals(15_000.0, result.single { it.id == "a" }.endDistanceMeters!!, 0.0)
        assertEquals(15_000.0, result.single { it.id == "c" }.startDistanceMeters, 0.0)
    }

    @Test
    fun shorteningDropsTheStretchAndKeepsTheRestLinked() {
        val result = trip.withoutDay("a", MissionDayRemoval.SHORTEN)

        assertEquals(10_000.0, result.single { it.id == "b" }.startDistanceMeters, 0.0)
        assertTrue(result.filterNot { it.isRestDay }.all { it.stageGroupId == "g" })
    }

    @Test(expected = IllegalArgumentException::class)
    fun aModeTheDayDoesNotOfferIsRefused() {
        trip.withoutDay("a", MissionDayRemoval.TO_PREVIOUS)
    }

    private fun stage(
        id: String,
        number: Int,
        start: Double,
        end: Double,
    ) = MissionPlanDay(
        id,
        number,
        "gpx",
        startDistanceMeters = start,
        endDistanceMeters = end,
        stageGroupId = "g",
    )
}
