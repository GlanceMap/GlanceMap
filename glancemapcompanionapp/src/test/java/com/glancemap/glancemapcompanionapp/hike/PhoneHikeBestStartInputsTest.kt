package com.glancemap.glancemapcompanionapp.hike

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** The Best start dialog searches again only when its inputs change by value, so equality decides when it does. */
class PhoneHikeBestStartInputsTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val model = PhoneHikeRouteModel(hikeRoute())
    private val plan = PhoneHikePlan(model.route.id)
    private val timeline = PhoneHikeTimeline(model, plan)
    private val lookup = PhoneHikeForecastLookup(model, plan, emptyList())
    private val departure = Instant.parse("2026-12-17T08:00:00Z")

    @Test
    fun inputsRebuiltFromTheSamePlanAreEqual() {
        val first = PhoneHikeBestStartInputs.forDeparture(timeline, lookup, zone, departure)
        val redrawn = PhoneHikeBestStartInputs.forDeparture(timeline, lookup, zone, departure)
        assertEquals(first, redrawn)
        assertEquals(first.hashCode(), redrawn.hashCode())
        assertEquals(LocalTime.of(9, 0), first.preferredStart)
    }

    @Test
    fun onlyTheDepartureTimeOfDayCounts() {
        val first = PhoneHikeBestStartInputs.forDeparture(timeline, lookup, zone, departure)
        val nextDay = PhoneHikeBestStartInputs.forDeparture(timeline, lookup, zone, departure.plusSeconds(86_400))
        val later = PhoneHikeBestStartInputs.forDeparture(timeline, lookup, zone, departure.plusSeconds(1_800))
        assertEquals(first, nextDay)
        assertNotEquals(first, later)
        assertNull(PhoneHikeBestStartInputs.forDeparture(timeline, lookup, zone, null).preferredStart)
    }

    @Test
    fun aNewTimelineForecastOrZoneIsARealChange() {
        val first = PhoneHikeBestStartInputs.forDeparture(timeline, lookup, zone, departure)
        val reloaded = PhoneHikeForecastLookup(model, plan, emptyList())
        assertNotEquals(first, first.copy(lookup = reloaded))
        assertNotEquals(first, first.copy(timeline = PhoneHikeTimeline(model, plan)))
        assertNotEquals(first, first.copy(zone = ZoneId.of("UTC")))
    }
}
