package com.glancemap.glancemapcompanionapp.routes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TripProfileInteractionTest {
    private val total = 100_000.0
    private val night =
        MissionNightHandle(
            dayId = "d1",
            dayNumber = 1,
            nextDayNumber = 2,
            tripMeters = 40_000.0,
            gpxEndMeters = 40_000.0,
            dayStartTripMeters = 0.0,
            nextDayEndTripMeters = total,
        )

    @Test
    fun holdingANightAtTheEdgePansTheViewAndCarriesTheNight() {
        val interaction = zoomedOnTheNight()
        interaction.dragStart(interaction.window.fractionOf(night.tripMeters).toFloat(), reachFraction = 0.05f)
        val startBefore = interaction.window.startMeters

        interaction.edge.track(1f)
        interaction.edge.step(1.0)

        val moved = interaction.window.startMeters - startBefore
        assertTrue(moved > 0.0)
        assertEquals(night.tripMeters + moved, interaction.drag!!.draggedTripMeters, 0.001)
    }

    @Test
    fun releasingStopsThePush() {
        val interaction = zoomedOnTheNight()
        interaction.dragStart(interaction.window.fractionOf(night.tripMeters).toFloat(), reachFraction = 0.05f)
        interaction.edge.track(1f)

        interaction.dragCancel()

        assertEquals(0f, interaction.edge.speed, 0f)
    }

    private fun zoomedOnTheNight() =
        TripProfileInteraction(total).apply {
            handles = listOf(night)
            pinch(fraction = 0.4f, zoom = 4.0)
        }
}
