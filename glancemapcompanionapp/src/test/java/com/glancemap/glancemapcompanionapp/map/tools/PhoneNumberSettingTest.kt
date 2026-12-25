package com.glancemap.glancemapcompanionapp.map.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneNumberSettingTest {
    private val weight = PhoneNumberSpec(unit = "kg", step = 1f, range = 35f..200f, decimals = 1)
    private val kcal = PhoneNumberSpec(unit = "kcal/day", step = 50f, range = 800f..4_000f)

    @Test
    fun typedValuesAcceptCommaAndDotAndRoundToShownDecimals() {
        assertEquals(72.5f, phoneNumberFromText("72.5", weight)!!, 0.0001f)
        assertEquals(72.5f, phoneNumberFromText(" 72,5 ", weight)!!, 0.0001f)
        assertEquals(72.6f, phoneNumberFromText("72.56", weight)!!, 0.0001f)
        assertEquals(1_651f, phoneNumberFromText("1650.7", kcal)!!, 0.0001f)
    }

    @Test
    fun typedValuesOutsideTheRangeOrNotNumbersAreRejected() {
        assertNull(phoneNumberFromText("", weight))
        assertNull(phoneNumberFromText("abc", weight))
        assertNull(phoneNumberFromText("NaN", weight))
        assertNull(phoneNumberFromText("20", weight))
        assertNull(phoneNumberFromText("4050", kcal))
    }

    @Test
    fun stepsMoveOneStepAndStayInsideTheRange() {
        assertEquals(73.5f, phoneNumberStepped(72.5f, weight, 1), 0.0001f)
        assertEquals(1_600f, phoneNumberStepped(1_650f, kcal, -1), 0.0001f)
        assertEquals(4_000f, phoneNumberStepped(3_980f, kcal, 1), 0.0001f)
        assertEquals(35f, phoneNumberStepped(35.4f, weight, -1), 0.0001f)
    }

    @Test
    fun shownTextUsesTheSpecDecimalsWithADot() {
        assertEquals("72.5", phoneNumberText(72.46f, weight))
        assertEquals("1650", phoneNumberText(1_650.2f, kcal))
    }

    @Test
    fun flatSpeedRoundTripsThroughTheShownUnit() {
        val metric = phoneFlatSpeedSpec(isMetric = true)
        val typed = phoneNumberFromText("4.5", metric)!!
        val stored = typed / phoneFlatSpeedFactor(isMetric = true)
        assertEquals(1.25f, stored, 0.0001f)
        assertEquals("4.5", phoneNumberText(stored * phoneFlatSpeedFactor(isMetric = true), metric))
        assertEquals("mph", phoneFlatSpeedSpec(isMetric = false).unit)
    }

    @Test
    fun flatSpeedStepsByOneTenth() {
        // The old slider coerced its 0.1 rounding unit, not the speed, so 4.5 km/h became 45 × 0.36 = 16.2 km/h.
        val metric = phoneFlatSpeedSpec(isMetric = true)
        assertEquals(4.6f, phoneNumberStepped(4.5f, metric, 1), 0.0001f)
        assertEquals(4.4f, phoneNumberStepped(4.5f, metric, -1), 0.0001f)
        assertEquals(3.4f, phoneNumberStepped(3.3f, phoneFlatSpeedSpec(isMetric = false), 1), 0.0001f)
    }

    @Test
    fun weightsStepByOneTenthOfAKilo() {
        val body = phoneWeightSpec(35f..200f, isMetric = true)
        assertEquals(72.6f, phoneNumberStepped(72.5f, body, 1), 0.0001f)
        assertEquals(72.4f, phoneNumberStepped(72.5f, body, -1), 0.0001f)
    }

    @Test
    fun weightsAndClimbingRatesFollowTheChosenUnits() {
        val body = phoneWeightSpec(35f..200f, isMetric = false)
        assertEquals("lb", body.unit)
        assertEquals("159.8", phoneNumberText(72.5f * phoneWeightFactor(isMetric = false), body))
        assertEquals(72.6f, phoneNumberFromText("160", body)!! / phoneWeightFactor(isMetric = false), 0.05f)

        val climb = phoneVerticalRateSpec(isMetric = false, maxMetersPerHour = 1_000f)
        assertEquals("ft/h", climb.unit)
        assertEquals("1969", phoneNumberText(600f * phoneVerticalRateFactor(isMetric = false), climb))
        assertEquals(3_280.84f, climb.range.endInclusive, 0.01f)
        assertEquals("m/h", phoneVerticalRateSpec(isMetric = true, maxMetersPerHour = 1_000f).unit)
    }
}
