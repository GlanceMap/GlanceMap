package com.glancemap.glancemapcompanionapp.map.measure

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

class PhoneMapMeasureSlopeTest {
    private val savedLocale = Locale.getDefault()

    @Before
    fun useEnglishNumbers() = Locale.setDefault(Locale.US)

    @After
    fun restoreLocale() = Locale.setDefault(savedLocale)

    @Test
    fun aClimbShowsAPlusAndBothSlopeUnits() {
        val texts = PhoneMapMeasureSlope(1_240.0, 1_527.0, 1_713.0).texts(isMetric = true)

        assertEquals("+186 m", texts.difference)
        assertEquals("15%", texts.percent)
        assertEquals("8.5°", texts.degrees)
        assertEquals(PhoneMapMeasureShape.Slope(PhoneMapMeasureStep.MARKED, climbs = true), texts.shape)
    }

    @Test
    fun aDescentShowsAMinusAndTheSameUnsignedSlope() {
        val texts = PhoneMapMeasureSlope(1_240.0, 1_713.0, 1_527.0).texts(isMetric = true)

        assertEquals("−186 m", texts.difference)
        assertEquals("15%", texts.percent)
        assertEquals("8.5°", texts.degrees)
        assertEquals(PhoneMapMeasureShape.Slope(PhoneMapMeasureStep.MARKED, climbs = false), texts.shape)
    }

    @Test
    fun levelPointsShowZeroWithoutASign() {
        val texts = PhoneMapMeasureSlope(549.0, 527.0, 527.0).texts(isMetric = true)

        assertEquals("0 m", texts.difference)
        assertEquals("0%", texts.percent)
        assertEquals("0.0°", texts.degrees)
        assertEquals(PhoneMapMeasureShape.Level, texts.shape)
    }

    @Test
    fun theDifferenceMatchesTheRoundedHeightsOnTheCard() {
        val metric = PhoneMapMeasureSlope(1_000.0, 100.4, 200.6).texts(isMetric = true)
        assertEquals(listOf("100 m", "201 m", "+101 m"), listOf(metric.first, metric.second, metric.difference))

        val feet = PhoneMapMeasureSlope(1_000.0, 100.0, 200.0).texts(isMetric = false)
        assertEquals(listOf("328 ft", "656 ft", "+328 ft"), listOf(feet.first, feet.second, feet.difference))
        assertEquals("10%", feet.percent)
    }

    @Test
    fun anUnknownHeightLeavesOnlyTheDistance() {
        listOf(
            PhoneMapMeasureSlope(500.0, null, 200.0),
            PhoneMapMeasureSlope(500.0, 200.0, null),
            PhoneMapMeasureSlope(500.0, null, null),
        ).forEach { slope ->
            val texts = slope.texts(isMetric = true)
            assertEquals("500 m", texts.distance)
            assertEquals(listOf("—", "—", "—"), listOf(texts.difference, texts.percent, texts.degrees))
            assertEquals(PhoneMapMeasureShape.Unknown, texts.shape)
        }
    }

    @Test
    fun pointsTooCloseTogetherKeepTheDifferenceButHaveNoSlope() {
        assertNull(PhoneMapMeasureSlope(29.9, 100.0, 110.0).ratio)
        assertNull(PhoneMapMeasureSlope(0.0, 100.0, 100.0).ratio)
        assertEquals("+10 m", PhoneMapMeasureSlope(29.9, 100.0, 110.0).texts(isMetric = true).difference)
        assertEquals("33%", PhoneMapMeasureSlope(MIN_SLOPE_DISTANCE_METERS, 100.0, 110.0).texts(true).percent)
    }

    @Test
    fun aSlopeShownAsZeroPercentIsDrawnLevelWhateverTheDifference() {
        val texts = PhoneMapMeasureSlope(5_456.0, 702.0, 698.0).texts(isMetric = true)

        assertEquals("−4 m", texts.difference)
        assertEquals("0%", texts.percent)
        assertEquals(PhoneMapMeasureShape.Level, texts.shape)
    }

    @Test
    fun steeperSlopesNeverLookLessSteep() {
        fun step(percent: Int): PhoneMapMeasureStep? {
            val shape = PhoneMapMeasureSlope(1_000.0, 0.0, percent * 10.0).shape()
            return (shape as? PhoneMapMeasureShape.Slope)?.step
        }

        assertNull(step(0))
        PhoneMapMeasureStep.entries.forEach { assertEquals(it, step(it.fromPercent)) }
        assertEquals(PhoneMapMeasureStep.BARELY, step(2))
        assertEquals(PhoneMapMeasureStep.WALL, step(400))
        PhoneMapMeasureStep.entries.zipWithNext { flatter, steeper ->
            assertTrue(steeper.heightPart / steeper.widthPart > flatter.heightPart / flatter.widthPart)
        }
    }

    @Test
    fun degreesUseTheDeviceDecimalSeparator() {
        Locale.setDefault(Locale.FRANCE)

        assertEquals("8,5°", PhoneMapMeasureSlope(1_240.0, 1_527.0, 1_713.0).texts(isMetric = true).degrees)
    }
}
