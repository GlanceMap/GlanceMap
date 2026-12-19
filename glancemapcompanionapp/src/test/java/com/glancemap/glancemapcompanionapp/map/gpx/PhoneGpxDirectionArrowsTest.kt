package com.glancemap.glancemapcompanionapp.map.gpx

import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneGpxDirectionArrowsTest {
    private data class Arrow(
        val x: Double,
        val y: Double,
        val unitX: Double,
        val unitY: Double,
    )

    private fun arrows(
        xs: DoubleArray,
        ys: DoubleArray,
        placement: PhoneGpxArrowPlacement,
    ): List<Arrow> {
        val result = mutableListOf<Arrow>()
        forEachPhoneGpxArrow(xs, ys, xs.size, placement) { x, y, unitX, unitY -> result += Arrow(x, y, unitX, unitY) }
        return result
    }

    @Test
    fun arrowsAreSpacedByScreenDistanceStartingHalfASpacingIn() {
        // A 1000 px line in three uneven steps.
        val placed =
            arrows(
                doubleArrayOf(0.0, 130.0, 610.0, 1000.0),
                doubleArrayOf(0.0, 0.0, 0.0, 0.0),
                PhoneGpxArrowPlacement(spacingPx = 200.0),
            )

        assertArrayEquals(doubleArrayOf(100.0, 300.0, 500.0, 700.0, 900.0), placed.map(Arrow::x).toDoubleArray(), 1e-9)
    }

    @Test
    fun eachArrowPointsAlongTheRunInItsOrder() {
        // East 100 px, then south (screen y grows downwards) 100 px, then back west.
        val placed =
            arrows(
                doubleArrayOf(0.0, 100.0, 100.0, 0.0),
                doubleArrayOf(0.0, 0.0, 100.0, 100.0),
                PhoneGpxArrowPlacement(spacingPx = 100.0),
            )

        assertEquals(3, placed.size)
        assertEquals(Arrow(50.0, 0.0, 1.0, 0.0), placed[0])
        assertEquals(Arrow(100.0, 50.0, 0.0, 1.0), placed[1])
        assertEquals(Arrow(50.0, 100.0, -1.0, 0.0), placed[2])
    }

    @Test
    fun runTooShortOnScreenGetsNoArrow() {
        val placement = PhoneGpxArrowPlacement(spacingPx = 180.0, endMarginPx = 12.0)

        assertTrue(arrows(doubleArrayOf(0.0, 60.0), doubleArrayOf(0.0, 40.0), placement).isEmpty())
        // Just long enough for the first arrow and its tip.
        assertEquals(1, arrows(doubleArrayOf(0.0, 102.0), doubleArrayOf(0.0, 0.0), placement).size)
        assertTrue(arrows(doubleArrayOf(5.0), doubleArrayOf(5.0), placement).isEmpty())
    }

    @Test
    fun longRunGetsArrowsAlongItsWholeLength() {
        // A 50,000 px run of 5,000 steps, far beyond the old cap of 36 arrows.
        val xs = DoubleArray(5_001) { index -> index * 10.0 }
        val ys = DoubleArray(5_001)
        val placed = arrows(xs, ys, PhoneGpxArrowPlacement(spacingPx = 100.0))

        assertEquals(500, placed.size)
        assertEquals(49_950.0, placed.last().x, 1e-6)
    }

    @Test
    fun repeatedPointsDoNotStopOrTurnTheArrows() {
        val placed =
            arrows(
                doubleArrayOf(0.0, 100.0, 100.0, 300.0),
                doubleArrayOf(0.0, 0.0, 0.0, 0.0),
                PhoneGpxArrowPlacement(spacingPx = 100.0),
            )

        assertEquals(listOf(50.0, 150.0, 250.0), placed.map(Arrow::x))
        assertTrue(placed.all { it.unitX == 1.0 })
    }

    @Test
    fun compactingMergesPointsWithinAStepAndKeepsTheEnds() {
        // A zoomed-out track: a jittery cluster near the start, then a long step.
        val xs = doubleArrayOf(0.0, 1.0, 0.5, 2.0, 6.0, 7.0, 40.0, 41.0)
        val ys = doubleArrayOf(0.0, 1.0, -1.0, 0.0, 0.0, 0.0, 0.0, 0.0)

        val count = compactPhoneGpxScreenRun(xs, ys, xs.size, minStepPx = 5.0)

        assertEquals(3, count)
        assertArrayEquals(doubleArrayOf(0.0, 6.0, 41.0), xs.copyOf(count), 0.0)
    }

    @Test
    fun compactingKeepsBothEndsOfAShortRun() {
        val xs = doubleArrayOf(0.0, 1.0, 2.0)
        val ys = doubleArrayOf(0.0, 0.0, 0.0)

        val count = compactPhoneGpxScreenRun(xs, ys, xs.size, minStepPx = 5.0)

        assertEquals(2, count)
        assertArrayEquals(doubleArrayOf(0.0, 2.0), xs.copyOf(count), 0.0)
    }

    @Test
    fun arrowRunsSkipGapsAndFollowTheSetting() {
        val track = PhoneMapRouteSegment(points = listOf(GeoPoint(46.0, 6.0), GeoPoint(46.0, 6.01)))
        val gap = PhoneMapRouteSegment(points = listOf(GeoPoint(46.0, 6.01), GeoPoint(46.0, 6.02)), isGap = true)
        val lone = PhoneMapRouteSegment(points = listOf(GeoPoint(46.0, 6.03)))
        val segments = listOf(track, gap, lone)

        val on = PhoneMapGpxSettings(directionArrowsEnabled = true)
        val off = on.copy(directionArrowsEnabled = false)

        assertEquals(listOf(track.points), segments.phoneGpxDirectionArrowRuns(on))
        assertTrue(segments.phoneGpxDirectionArrowRuns(off).isEmpty())
    }

    @Test
    fun chevronGrowsWithTheLineAndStaysInsideIt() {
        val default = phoneGpxArrowStyle(DEFAULT_PHONE_GPX_TRACK_WIDTH)
        val thick = phoneGpxArrowStyle(MAX_PHONE_GPX_TRACK_WIDTH)
        val thin = phoneGpxArrowStyle(MIN_PHONE_GPX_TRACK_WIDTH)

        assertEquals(DEFAULT_PHONE_GPX_TRACK_WIDTH, default.widthDp, 0f)
        assertTrue(thick.widthDp in default.widthDp..MAX_PHONE_GPX_TRACK_WIDTH)
        assertEquals(PHONE_GPX_ARROW_MAX_WIDTH_DP, thick.widthDp, 0f)
        // A thin line still gets a readable chevron.
        assertEquals(PHONE_GPX_ARROW_MIN_WIDTH_DP, thin.widthDp, 0f)
        // The stroke's outer edge reaches the chevron width, no further.
        assertEquals(default.widthDp, 2f * default.armHalfSpanDp + default.strokeDp, 1e-5f)
    }
}
