package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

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
    fun aGradeFilterCanStartAtAHarderGrade() {
        val demanding = TrailFilters().withGrades(2..3)
        assertEquals(TrailFilters(easiest = TrailDifficulty.DEMANDING), demanding)
        assertEquals(false, demanding.fits(trail, walk))
        assertEquals(true, demanding.fits(trail, walk.copy(difficulty = TrailDifficulty.ALPINE)))
        assertEquals(2..3, demanding.gradePieces())
        val hiking = TrailFilters().withGrades(0..0)
        assertEquals(TrailFilters(hardest = TrailDifficulty.HIKING), hiking)
        assertEquals(TrailFilters(), hiking.withGrades(IntRange.EMPTY))
        assertFalse(TrailFilters().withGrades(0..3).isActive)
    }

    @Test
    fun readyMadeRangesSideBySideCombine() {
        val presets = TrailFilterKind.DISTANCE.presets(isMetric = true)
        assertEquals(TrailRange(max = 5_000.0), presets.range(0..0))
        assertEquals(TrailRange(5_000.0, 20_000.0), presets.range(1..2))
        assertEquals(TrailRange(min = 20_000.0), presets.range(3..3))
        assertEquals(TrailRange(), presets.range(0..3))
        listOf(0..0, 1..2, 3..3, 0..2, IntRange.EMPTY).forEach { assertEquals(it, presets.pieces(presets.range(it))) }
    }

    @Test
    fun otherNumbersAreTheHikersOwn() {
        val presets = TrailFilterKind.DISTANCE.presets(isMetric = true)
        assertNull(presets.pieces(TrailRange(7_000.0, 15_000.0)))
        assertNull(presets.pieces(TrailRange(min = 7_000.0)))
        assertNull(presets.pieces(TrailRange(max = 28_000.0)))
        val miles = TrailFilterKind.DISTANCE.presets(isMetric = false)
        assertEquals(1..1, miles.pieces(TrailRange((3 * 1_609.344).toFloat().toDouble(), 6 * 1_609.344)))
        assertNull(miles.pieces(TrailRange(5_000.0, 10_000.0)))
    }

    @Test
    fun aTapAddsANeighbourTakesOffAnEndOrStartsOver() {
        assertEquals(1..1, IntRange.EMPTY.toggled(1))
        assertEquals(1..2, (1..1).toggled(2))
        assertEquals(0..1, (1..1).toggled(0))
        assertEquals(1..1, (1..2).toggled(2))
        assertEquals(2..2, (1..2).toggled(1))
        assertEquals(3..3, (1..1).toggled(3))
        assertEquals(1..1, (0..2).toggled(1))
        assertTrue((1..1).toggled(1).isEmpty())
    }

    @Test
    fun ownNumbersMayUseACommaAndLeaveAnEndOpen() {
        assertEquals(TrailRange(7_500.0, 15_000.0), ownTrailRange("7,5", "15", 1_000.0))
        assertEquals(TrailRange(max = 12_000.0), ownTrailRange("", "12", 1_000.0))
        assertEquals(TrailRange(min = 7_000.0), ownTrailRange("7.0", " ", 1_000.0))
        assertEquals(TrailRange(), ownTrailRange("", "", 1_000.0))
        assertEquals(TrailRange(max = 12_000.0), ownTrailRange("0", "12", 1_000.0))
        assertNull(ownTrailRange("15", "7", 1_000.0))
        assertNull(ownTrailRange("7", "7", 1_000.0))
        assertNull(ownTrailRange("7km", "9", 1_000.0))
        assertNull(ownTrailRange("-3", "9", 1_000.0))
        assertEquals("7,5", filterNumberText(7.5, Locale.GERMANY))
        assertEquals("1200", filterNumberText(1_200.0, Locale.US))
    }

    @Test
    fun whatTheFormerSlidersLeftIsDroppedOnce() {
        val stored = InMemorySharedPreferences()
        stored.edit().putFloat("distance_m_max", 28_000f).apply()
        assertEquals(TrailFilters(), TrailFilterPreferences(stored).load())
        val own = TrailFilters(distanceMeters = TrailRange(max = 28_000.0))
        TrailFilterPreferences(stored).save(own)
        assertEquals(own, TrailFilterPreferences(stored).load())
    }

    @Test
    fun filtersAreKeptAsTheyWereLeft() {
        val stored = InMemorySharedPreferences()
        val filters =
            TrailFilters(
                distanceMeters = TrailRange(5_000.0, 12_000.0),
                ascentMeters = TrailRange(max = 600.0),
                easiest = TrailDifficulty.MOUNTAIN,
                hardest = TrailDifficulty.DEMANDING,
            )
        TrailFilterPreferences(stored).save(filters)
        assertEquals(filters, TrailFilterPreferences(stored).load())
        TrailFilterPreferences(stored).save(TrailFilters())
        assertEquals(TrailFilters(), TrailFilterPreferences(stored).load())
    }
}
