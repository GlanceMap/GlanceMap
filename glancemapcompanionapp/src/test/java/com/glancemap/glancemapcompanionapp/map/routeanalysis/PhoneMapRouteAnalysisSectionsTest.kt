package com.glancemap.glancemapcompanionapp.map.routeanalysis

import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisMark.END
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisMark.POINT_A
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisMark.POINT_B
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisMark.START
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisMark.YOU
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneMapRouteAnalysisSectionsTest {
    // A 10 km track: A at 4 km, B (when set) at 7 km.
    private val total = leg(10_000.0, 800.0, 600.0, 14_400.0)
    private val startToA = leg(4_000.0, 300.0, 100.0, 5_400.0)
    private val aToB = leg(3_000.0, 400.0, 200.0, 4_800.0)
    private val bToEnd = leg(3_000.0, 100.0, 300.0, 4_200.0)

    @Test
    fun aOnlyGivesStartToAAndAToEnd() {
        val sections = phoneMapRouteAnalysisSections(analysis())

        assertEquals(listOf(START to POINT_A, POINT_A to END), sections.marks())
        assertLeg(startToA, sections[0].leg)
        assertLeg(leg(6_000.0, 500.0, 500.0, 9_000.0), sections[1].leg)
        assertEquals(1, phoneMapRouteAnalysisHighlightIndex(sections))
    }

    @Test
    fun aAndBGiveThreeSectionsAndHighlightAToB() {
        val sections = phoneMapRouteAnalysisSections(analysis(withB = true))

        assertEquals(listOf(START to POINT_A, POINT_A to POINT_B, POINT_B to END), sections.marks())
        assertLeg(aToB, sections[1].leg)
        assertLeg(bToEnd, sections[2].leg)
        assertEquals(1, phoneMapRouteAnalysisHighlightIndex(sections))
    }

    @Test
    fun youBeforeAComesFirstAndItsSectionIsHighlighted() {
        val you = leg(1_500.0, 100.0, 20.0, 2_000.0)
        val sections = phoneMapRouteAnalysisSections(analysis(), you)

        assertEquals(listOf(START to YOU, YOU to POINT_A, POINT_A to END), sections.marks())
        assertLeg(you, sections[0].leg)
        assertLeg(leg(2_500.0, 200.0, 80.0, 3_400.0), sections[1].leg)
        assertEquals(1, phoneMapRouteAnalysisHighlightIndex(sections))
    }

    @Test
    fun youPastAComesAfterA() {
        val sections = phoneMapRouteAnalysisSections(analysis(), leg(5_000.0, 400.0, 150.0, 7_000.0))

        assertEquals(listOf(START to POINT_A, POINT_A to YOU, YOU to END), sections.marks())
        assertLeg(leg(1_000.0, 100.0, 50.0, 1_600.0), sections[1].leg)
        assertLeg(leg(5_000.0, 400.0, 450.0, 7_400.0), sections[2].leg)
        assertEquals(2, phoneMapRouteAnalysisHighlightIndex(sections))
    }

    @Test
    fun youWithBTakesItsPlaceInTrackOrder() {
        val beforeA = phoneMapRouteAnalysisSections(analysis(withB = true), leg(1_000.0, 0.0, 0.0, 900.0))
        val betweenAAndB = phoneMapRouteAnalysisSections(analysis(withB = true), leg(5_000.0, 0.0, 0.0, 7_000.0))
        val pastB = phoneMapRouteAnalysisSections(analysis(withB = true), leg(8_000.0, 0.0, 0.0, 11_000.0))

        assertEquals(
            listOf(START to YOU, YOU to POINT_A, POINT_A to POINT_B, POINT_B to END),
            beforeA.marks(),
        )
        assertEquals(1, phoneMapRouteAnalysisHighlightIndex(beforeA))
        assertEquals(
            listOf(START to POINT_A, POINT_A to YOU, YOU to POINT_B, POINT_B to END),
            betweenAAndB.marks(),
        )
        assertEquals(2, phoneMapRouteAnalysisHighlightIndex(betweenAAndB))
        assertEquals(
            listOf(START to POINT_A, POINT_A to POINT_B, POINT_B to YOU, YOU to END),
            pastB.marks(),
        )
        assertEquals(3, phoneMapRouteAnalysisHighlightIndex(pastB))
    }

    @Test
    fun bBeforeAIsOrderedAlongTheTrackAndStillHighlighted() {
        // B placed at 1 km, before A at 4 km: the legacy A→B leg is the reverse trip, B→E is from B.
        val reversed =
            analysis().copy(
                pointB = PhoneMapCoordinate(46.0, 6.0),
                pointBPosition = PhoneMapRouteAnalysisPosition(0, 0.1),
                aToB = leg(3_000.0, 50.0, 250.0, 4_000.0),
                bToEnd = leg(9_000.0, 750.0, 550.0, 13_000.0),
            )
        val sections = phoneMapRouteAnalysisSections(reversed)

        assertEquals(listOf(START to POINT_B, POINT_B to POINT_A, POINT_A to END), sections.marks())
        assertLeg(leg(1_000.0, 50.0, 50.0, 1_400.0), sections[0].leg)
        assertEquals(1, phoneMapRouteAnalysisHighlightIndex(sections))
    }

    @Test
    fun labelsUseLocalisedStartAndEndAndYourPosition() {
        val sections = phoneMapRouteAnalysisSections(analysis(withB = true), leg(5_000.0, 0.0, 0.0, 7_000.0))

        assertEquals(
            listOf("S → A", "A → You", "You → B", "B → E"),
            sections.map { phoneMapRouteAnalysisSectionLabel(it, "S", "E", "You") },
        )
        assertEquals("D → A", phoneMapRouteAnalysisSectionLabel(sections[0], "D", "F", "Vous"))
        assertEquals("B → F", phoneMapRouteAnalysisSectionLabel(sections[3], "D", "F", "Vous"))
        assertEquals(null, YOU.letter("S", "E"))
    }

    @Test
    fun durationIsHoursAndMinutes() {
        assertEquals("1:49", formatPhoneMapRouteAnalysisDuration(109 * 60.0))
        assertEquals("0:25", formatPhoneMapRouteAnalysisDuration(25 * 60.0 + 10.0))
        assertEquals("0:00", formatPhoneMapRouteAnalysisDuration(0.0))
        assertEquals("2:00", formatPhoneMapRouteAnalysisDuration(119 * 60.0 + 45.0))
        assertEquals("12:05", formatPhoneMapRouteAnalysisDuration(725 * 60.0))
        assertEquals("—", formatPhoneMapRouteAnalysisDuration(Double.NaN))
    }

    @Test
    fun climbIsABareNumberInMetresOrFeet() {
        assertEquals("420", formatPhoneMapRouteAnalysisClimb(419.6, isMetric = true))
        assertEquals("1378", formatPhoneMapRouteAnalysisClimb(420.0, isMetric = false))
        assertEquals("—", formatPhoneMapRouteAnalysisClimb(Double.NaN, isMetric = true))
    }

    private fun analysis(withB: Boolean = false): PhoneMapRouteAnalysis =
        PhoneMapRouteAnalysis(
            trackId = "route",
            displayName = "Route",
            pointA = PhoneMapCoordinate(46.0, 6.0),
            pointAPosition = PhoneMapRouteAnalysisPosition(0, 0.4),
            pointB = PhoneMapCoordinate(46.0, 6.01).takeIf { withB },
            pointBPosition = PhoneMapRouteAnalysisPosition(0, 0.7).takeIf { withB },
            startToA = startToA,
            aToEnd = leg(total.distanceMeters - 4_000.0, 500.0, 500.0, 9_000.0),
            aToB = aToB.takeIf { withB },
            bToEnd = bToEnd.takeIf { withB },
        )

    private fun List<PhoneMapRouteAnalysisSection>.marks() = map { it.from to it.to }

    private fun assertLeg(
        expected: PhoneMapRouteAnalysisLeg,
        actual: PhoneMapRouteAnalysisLeg,
    ) {
        assertEquals(expected.distanceMeters, actual.distanceMeters, 1e-6)
        assertEquals(expected.ascentMeters, actual.ascentMeters, 1e-6)
        assertEquals(expected.descentMeters, actual.descentMeters, 1e-6)
        assertEquals(expected.durationSeconds, actual.durationSeconds, 1e-6)
    }

    private fun leg(
        distance: Double,
        ascent: Double,
        descent: Double,
        seconds: Double,
    ) = PhoneMapRouteAnalysisLeg(distance, ascent, descent, seconds)
}
