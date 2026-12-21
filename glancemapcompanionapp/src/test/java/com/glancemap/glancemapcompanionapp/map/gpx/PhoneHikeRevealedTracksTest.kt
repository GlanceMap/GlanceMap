package com.glancemap.glancemapcompanionapp.map.gpx

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneHikeRevealedTracksTest {
    @Test
    fun aTrackTheActivityTurnedOnIsTurnedOffWhenItCloses() {
        val opened = PhoneHikeRevealedTracks().revealed("route-a", "ridge", wasShown = false)

        val (hide, kept) = opened.closed(openRouteIds = emptySet())

        assertEquals(setOf("ridge"), hide)
        assertEquals(PhoneHikeRevealedTracks(), kept)
    }

    @Test
    fun aTrackAlreadyShownStaysShownWhenTheActivityCloses() {
        val opened = PhoneHikeRevealedTracks().revealed("route-a", "ridge", wasShown = true)

        val (hide, _) = opened.closed(openRouteIds = emptySet())

        assertEquals(emptySet<String>(), hide)
    }

    @Test
    fun theTrackStaysOnWhileAnotherTabThatShowedItIsOpen() {
        val both =
            PhoneHikeRevealedTracks()
                .revealed("day-1", "ridge", wasShown = false)
                .revealed("day-2", "ridge", wasShown = true)

        val (first, left) = both.closed(openRouteIds = setOf("day-2"))
        assertEquals(emptySet<String>(), first)

        val (second, _) = left.closed(openRouteIds = emptySet())
        assertEquals(setOf("ridge"), second)
    }

    @Test
    fun onlyTheClosedTabsTracksAreTurnedOff() {
        val open =
            PhoneHikeRevealedTracks()
                .revealed("route-a", "ridge", wasShown = false)
                .revealed("route-b", "lake", wasShown = false)

        val (hide, kept) = open.closed(openRouteIds = setOf("route-b"))

        assertEquals(setOf("ridge"), hide)
        assertEquals(mapOf("route-b" to "lake"), kept.byRoute)
    }
}
