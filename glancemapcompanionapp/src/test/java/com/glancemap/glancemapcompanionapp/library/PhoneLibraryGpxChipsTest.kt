package com.glancemap.glancemapcompanionapp.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneLibraryGpxChipsTest {
    @Test
    fun counterChipComesFirstAndMissionsLast() {
        val chips = phoneLibraryGpxChips(missionsAvailable = true)

        assertEquals(PhoneLibraryGpxChip.OnMap, chips.first())
        assertEquals(PhoneLibraryGpxChip.Missions, chips.last())
        assertEquals(
            listOf(
                PhoneLibraryGpxChip.OnMap,
                PhoneLibraryGpxChip.Kind(PhoneLibraryGpxKind.ROUTE),
                PhoneLibraryGpxChip.Kind(PhoneLibraryGpxKind.RECORDING),
                PhoneLibraryGpxChip.Activity(PhoneLibraryActivity.HIKE),
                PhoneLibraryGpxChip.Activity(PhoneLibraryActivity.BIKE),
                PhoneLibraryGpxChip.Missions,
            ),
            chips,
        )
        assertFalse(PhoneLibraryGpxChip.Missions in phoneLibraryGpxChips(missionsAvailable = false))
    }

    @Test
    fun missionsTogglesOnAndOffLikeTheOtherChips() {
        val on = PhoneLibraryBrowseState().toggled(PhoneLibraryGpxChip.Missions)
        assertTrue(on.isSelected(PhoneLibraryGpxChip.Missions))

        val off = on.toggled(PhoneLibraryGpxChip.Missions)
        assertFalse(off.isSelected(PhoneLibraryGpxChip.Missions))
        assertEquals(PhoneLibraryBrowseState(), off)
    }

    @Test
    fun fileChipsToggleTheirFilter() {
        val bike = PhoneLibraryGpxChip.Activity(PhoneLibraryActivity.BIKE)
        val recorded = PhoneLibraryGpxChip.Kind(PhoneLibraryGpxKind.RECORDING)

        val filtered = PhoneLibraryBrowseState().toggled(bike).toggled(recorded).toggled(PhoneLibraryGpxChip.OnMap)
        assertEquals(PhoneLibraryActivity.BIKE, filtered.activity)
        assertEquals(PhoneLibraryGpxKind.RECORDING, filtered.kind)
        assertTrue(filtered.onMapOnly)

        val cleared = filtered.toggled(bike).toggled(recorded).toggled(PhoneLibraryGpxChip.OnMap)
        assertEquals(PhoneLibraryBrowseState(), cleared)
    }

    @Test
    fun aFileChipLeavesTheMissionListAndTurnsItsFilterOn() {
        val hike = PhoneLibraryGpxChip.Activity(PhoneLibraryActivity.HIKE)
        // Hike was already on before Missions; the mission list shows it off, and tapping it shows hikes.
        val inMissions = PhoneLibraryBrowseState(activity = PhoneLibraryActivity.HIKE, missions = true)
        assertFalse(inMissions.isSelected(hike))

        val tapped = inMissions.toggled(hike)
        assertFalse(tapped.missions)
        assertEquals(PhoneLibraryActivity.HIKE, tapped.activity)
        assertNull(PhoneLibraryBrowseState(missions = true).toggled(PhoneLibraryGpxChip.OnMap).kind)
        assertTrue(PhoneLibraryBrowseState(missions = true).toggled(PhoneLibraryGpxChip.OnMap).onMapOnly)
    }
}
