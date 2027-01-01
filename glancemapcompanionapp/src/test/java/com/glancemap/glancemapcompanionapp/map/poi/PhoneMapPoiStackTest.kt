package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.poi.PoiType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneMapPoiStackTest {
    @Test
    fun poisAtTheSamePlaceShareOneStackInFileThenIdOrder() {
        val hutB = poi("b.poi#7", "b.poi", 46.0, 7.0)
        val hutA = poi("a.poi#3", "a.poi", 46.0, 7.0)
        val spring = poi("a.poi#9", "a.poi", 46.0 + metersNorth(1.0), 7.0)

        val stacks = listOf(hutB, spring, hutA).phoneMapPoiStacks()

        assertEquals(listOf(listOf(hutA, spring, hutB)), stacks.map(PhoneMapPoiStack::pois))
        assertEquals(hutA, stacks.single().top)
    }

    @Test
    fun theOrderDoesNotDependOnTheQueryOrder() {
        val pois = (1..5).map { poi("f.poi#$it", "f.poi", 46.0, 7.0) } + poi("g.poi#1", "g.poi", 45.0, 6.0)

        assertEquals(pois.phoneMapPoiStacks(), pois.reversed().phoneMapPoiStacks())
        assertEquals(pois.phoneMapPoiStacks(), pois.shuffled(java.util.Random(4)).phoneMapPoiStacks())
    }

    @Test
    fun poisMoreThanTwoMetresApartStayApart() {
        val north = poi("a#1", "a", 46.0, 7.0)
        val furtherNorth = poi("a#2", "a", 46.0 + metersNorth(2.5), 7.0)
        // About 2.5 m east at this latitude.
        val east = poi("a#3", "a", 46.0, 7.0 + metersNorth(2.5) / kotlin.math.cos(Math.toRadians(46.0)))

        val stacks = listOf(north, furtherNorth, east).phoneMapPoiStacks()

        assertEquals(listOf(1, 1, 1), stacks.map { it.pois.size })
    }

    @Test
    fun aLonePoiIsAStackOfOneWithoutABadge() {
        val lone = poi("a#1", "a", 46.0, 7.0)

        val stack = listOf(lone).phoneMapPoiStacks().single()

        assertEquals(listOf(lone), stack.pois)
        assertNull(stack.badgeText)
    }

    @Test
    fun stackOfFindsThePoiByIdOrStandsAlone() {
        val first = poi("a#1", "a", 46.0, 7.0)
        val second = poi("a#2", "a", 46.0, 7.0)
        val stacks = listOf(first, second).phoneMapPoiStacks()

        assertEquals(listOf(first, second), stacks.stackOf(second.copy(label = "Renamed")).pois)
        val gone = poi("z#1", "z", 10.0, 10.0)
        assertEquals(listOf(gone), stacks.stackOf(gone).pois)
    }

    @Test
    fun stepFromWrapsRoundAndLeavesAPoiOutsideTheStackAlone() {
        val stack = (1..3).map { poi("a#$it", "a", 46.0, 7.0) }.phoneMapPoiStacks().single()
        val (first, second, third) = stack.pois

        assertEquals(second, stack.stepFrom(first, 1))
        assertEquals(third, stack.stepFrom(first, -1))
        assertEquals(first, stack.stepFrom(third, 1))
        val outside = poi("z#1", "z", 46.0, 7.0)
        assertEquals(outside, stack.stepFrom(outside, 1))
    }

    @Test
    fun badgeTextCountsUpToNineThenNinePlus() {
        assertNull(phoneMapPoiStackBadgeText(0))
        assertNull(phoneMapPoiStackBadgeText(1))
        assertEquals("2", phoneMapPoiStackBadgeText(2))
        assertEquals("9", phoneMapPoiStackBadgeText(9))
        assertEquals("9+", phoneMapPoiStackBadgeText(10))
        assertEquals("9+", phoneMapPoiStackBadgeText(180))
    }

    private fun metersNorth(meters: Double): Double = meters / 111_320.0

    private fun poi(
        id: String,
        source: String,
        latitude: Double,
        longitude: Double,
    ) = PhoneMapPoi(id, source, GeoPoint(latitude, longitude), PoiType.HUT, id, null)
}
