package com.glancemap.glancemapcompanionapp.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneLibraryGpxChipsTest {
    @Test
    fun counterChipComesFirstThenWatchJustBeforeTripsLast() {
        val chips = phoneLibraryGpxChips(tripsAvailable = true)

        assertEquals(PhoneLibraryGpxChip.OnMap, chips.first())
        assertEquals(PhoneLibraryGpxChip.Trips, chips.last())
        assertEquals(
            listOf(
                PhoneLibraryGpxChip.OnMap,
                PhoneLibraryGpxChip.Kind(PhoneLibraryGpxKind.ROUTE),
                PhoneLibraryGpxChip.Kind(PhoneLibraryGpxKind.RECORDING),
                PhoneLibraryGpxChip.Activity(PhoneLibraryActivity.HIKE),
                PhoneLibraryGpxChip.Activity(PhoneLibraryActivity.BIKE),
                PhoneLibraryGpxChip.OnWatch,
                PhoneLibraryGpxChip.Trips,
            ),
            chips,
        )
        assertFalse(PhoneLibraryGpxChip.Trips in phoneLibraryGpxChips(tripsAvailable = false))
    }

    @Test
    fun tripsTogglesOnAndOffLikeTheOtherChips() {
        val on = PhoneLibraryBrowseState().toggled(PhoneLibraryGpxChip.Trips)
        assertTrue(on.isSelected(PhoneLibraryGpxChip.Trips))

        val off = on.toggled(PhoneLibraryGpxChip.Trips)
        assertFalse(off.isSelected(PhoneLibraryGpxChip.Trips))
        assertEquals(PhoneLibraryBrowseState(), off)
    }

    @Test
    fun fileChipsToggleTheirFilter() {
        val bike = PhoneLibraryGpxChip.Activity(PhoneLibraryActivity.BIKE)
        val recorded = PhoneLibraryGpxChip.Kind(PhoneLibraryGpxKind.RECORDING)

        val filtered = PhoneLibraryBrowseState().toggled(bike).toggled(recorded)
        assertEquals(PhoneLibraryActivity.BIKE, filtered.activity)
        assertEquals(PhoneLibraryGpxKind.RECORDING, filtered.kind)

        val cleared = filtered.toggled(bike).toggled(recorded)
        assertEquals(PhoneLibraryBrowseState(), cleared)
    }

    @Test
    fun onMapClearsTheOtherFileChipsAndTheyClearIt() {
        val bike = PhoneLibraryGpxChip.Activity(PhoneLibraryActivity.BIKE)
        val recorded = PhoneLibraryGpxChip.Kind(PhoneLibraryGpxKind.RECORDING)
        val filtered =
            PhoneLibraryBrowseState().toggled(bike).toggled(recorded).toggled(PhoneLibraryGpxChip.OnWatch)

        val onMap = filtered.toggled(PhoneLibraryGpxChip.OnMap)
        assertEquals(PhoneLibraryBrowseState(onMapOnly = true), onMap)

        val back = onMap.toggled(bike)
        assertEquals(PhoneLibraryBrowseState(activity = PhoneLibraryActivity.BIKE), back)
        assertEquals(PhoneLibraryBrowseState(), onMap.toggled(PhoneLibraryGpxChip.OnMap))
    }

    @Test
    fun watchTogglesWithTheOtherFileChipsAndLeavesTheTripList() {
        val hike = PhoneLibraryGpxChip.Activity(PhoneLibraryActivity.HIKE)
        val filtered = PhoneLibraryBrowseState(trips = true).toggled(PhoneLibraryGpxChip.OnWatch).toggled(hike)

        assertEquals(PhoneLibraryBrowseState(activity = PhoneLibraryActivity.HIKE, onWatchOnly = true), filtered)
        assertTrue(filtered.isSelected(PhoneLibraryGpxChip.OnWatch))
        assertFalse(filtered.toggled(PhoneLibraryGpxChip.OnWatch).onWatchOnly)
    }

    @Test
    fun aFileChipLeavesTheTripListAndTurnsItsFilterOn() {
        val hike = PhoneLibraryGpxChip.Activity(PhoneLibraryActivity.HIKE)
        // Hike was already on before Trips; the trip list shows it off, and tapping it shows hikes.
        val inTrips = PhoneLibraryBrowseState(activity = PhoneLibraryActivity.HIKE, trips = true)
        assertFalse(inTrips.isSelected(hike))

        val tapped = inTrips.toggled(hike)
        assertFalse(tapped.trips)
        assertEquals(PhoneLibraryActivity.HIKE, tapped.activity)
        assertNull(PhoneLibraryBrowseState(trips = true).toggled(PhoneLibraryGpxChip.OnMap).kind)
        assertTrue(PhoneLibraryBrowseState(trips = true).toggled(PhoneLibraryGpxChip.OnMap).onMapOnly)
    }
}
