package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class TrailFiltersTest {
    private val trail = testTrail("a")
    private val walk =
        TrailSummary(
            distanceMeters = 8_000.0,
            difficulty = TrailDifficulty.MOUNTAIN,
            climb = TrailClimb(ascentMeters = 400.0, seconds = 9_000.0),
            heightsRead = true,
        )

    @Test
    fun everyFilterThatIsOnHasToFitWithItsEndsIncluded() {
        val filters =
            TrailFilters(
                distanceMeters = TrailRange(5_000.0, 8_000.0),
                seconds = TrailRange(max = 10_800.0),
                ascentMeters = TrailRange(min = 400.0),
                hardest = TrailDifficulty.MOUNTAIN,
            )
        assertEquals(true, filters.fits(trail, walk))
        assertEquals(false, filters.copy(distanceMeters = TrailRange(max = 7_000.0)).fits(trail, walk))
        assertEquals(false, filters.copy(hardest = TrailDifficulty.HIKING).fits(trail, walk))
        assertEquals(true, TrailFilters().fits(trail, null))
        assertFalse(TrailFilters().isActive)
    }

    @Test
    fun anUnknownValueIsNotAMatchUnlessAnotherOneAlreadyRulesTheTrailOut() {
        val ungraded = walk.copy(difficulty = null)
        assertNull(TrailFilters(hardest = TrailDifficulty.HIKING).fits(trail, ungraded))
        val short = TrailRange(max = 5_000.0)
        assertEquals(false, TrailFilters(short, hardest = TrailDifficulty.HIKING).fits(trail, ungraded))
    }

    @Test
    fun aLongDistanceTrailIsLongerThanAnyLimitWithoutBeingRead() {
        val far = trail.copy(longDistance = true)
        val short = TrailFilters(distanceMeters = TrailRange(max = 29_000.0))
        assertEquals(false, short.fits(far, null))
        assertEquals(false, short.fits(trail, TrailSummary(tooLong = true)))
        assertEquals(true, TrailFilters(distanceMeters = TrailRange(min = 20_000.0)).fits(far, null))
        assertNull(TrailFilters(hardest = TrailDifficulty.HIKING).reading(far, null))
        val graded = TrailFilters(hardest = TrailDifficulty.HIKING, seconds = TrailRange(min = 3_600.0))
        assertNull(graded.reading(trail, TrailSummary(tooLong = true)))
    }

    @Test
    fun heightsAreReadOnlyWhenTheLineAloneDoesNotSettleIt() {
        val both = TrailFilters(distanceMeters = TrailRange(max = 5_000.0), seconds = TrailRange(max = 7_200.0))
        assertEquals(TrailReading(trail, heights = false), both.reading(trail, null))
        assertNull(both.reading(trail, TrailSummary(distanceMeters = 9_000.0)))
        assertEquals(TrailReading(trail, heights = true), both.reading(trail, TrailSummary(distanceMeters = 4_000.0)))
        val timeOnly = both.copy(distanceMeters = TrailRange())
        assertEquals(TrailReading(trail, heights = true), timeOnly.reading(trail, null))
    }

    @Test
    fun theSliderLeavesItsEndsOpenAndKeepsAtLeastOneStep() {
        val scale = TrailFilterScale(unit = 1_000.0, steps = 30)
        assertEquals(TrailRange(), scale.range(0f..30f))
        assertEquals(TrailRange(5_000.0, 12_000.0), scale.range(5f..12f))
        assertEquals(TrailRange(5_000.0, 6_000.0), scale.range(5f..5f))
        assertEquals(TrailRange(29_000.0, null), scale.range(30f..30f))
        assertEquals(5f..12f, scale.thumbs(TrailRange(5_000.0, 12_000.0)))
        assertEquals(0f..30f, scale.thumbs(TrailRange()))
    }

    @Test
    fun filtersAreKeptAsTheyWereLeft() {
        val stored = InMemorySharedPreferences()
        val filters =
            TrailFilters(
                distanceMeters = TrailRange(5_000.0, 12_000.0),
                ascentMeters = TrailRange(max = 600.0),
                hardest = TrailDifficulty.DEMANDING,
            )
        TrailFilterPreferences(stored).save(filters)
        assertEquals(filters, TrailFilterPreferences(stored).load())
        TrailFilterPreferences(stored).save(TrailFilters())
        assertEquals(TrailFilters(), TrailFilterPreferences(stored).load())
    }
}
