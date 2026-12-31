package com.glancemap.glancemapcompanionapp.map.worldwind

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PhoneWorldWindNamePlacementTest {
    private fun box(
        left: Double,
        bottom: Double,
    ) = PhoneWorldWindNameBox(left, bottom, left + 100, bottom + 30)

    private fun name(
        text: String,
        lineMeters: Double = 0.0,
    ) = PhoneWorldWindName(layer = 0, rank = 0, text, latitude = 47.0, longitude = 11.0, lineMeters)

    @Test
    fun aPlaceHasTheZoomOfA2dMapThatShowsItAtTheSameSize() {
        // At zoom 12 the 2D map's world is 512 * 4096 dp wide.
        val metersPerDp = 40_075_016.686 * 0.5 / (512 * 4096)
        assertEquals(12.0, phoneWorldWindNameZoom(60.0, metersPerDp / 3, density = 3f), 1e-6)
        assertEquals(11.0, phoneWorldWindNameZoom(60.0, 2 * metersPerDp / 3, density = 3f), 1e-6)
    }

    @Test
    fun aNameNeedsFreeSpaceWithAGapAroundIt() {
        val space = PhoneWorldWindNameSpace(gap = 10.0, repeatDistance = 500.0)
        assertTrue(space.hasRoom(name("A"), box(0.0, 0.0)))
        space.take(name("A"), box(0.0, 0.0))
        assertFalse(space.hasRoom(name("B"), box(50.0, 10.0)))
        assertFalse(space.hasRoom(name("B"), box(105.0, 0.0)))
        assertTrue(space.hasRoom(name("B"), box(111.0, 0.0)))
        assertTrue(space.hasRoom(name("B"), box(0.0, 41.0)))
    }

    @Test
    fun aRiverIsNamedAgainOnlyFarAwayButTwoVillagesMayShareAName() {
        val space = PhoneWorldWindNameSpace(gap = 10.0, repeatDistance = 500.0)
        space.take(name("Bach", lineMeters = 900.0), box(0.0, 0.0))
        assertFalse(space.hasRoom(name("Bach", lineMeters = 900.0), box(400.0, 0.0)))
        assertTrue(space.hasRoom(name("Bach", lineMeters = 900.0), box(601.0, 0.0)))
        assertTrue(space.hasRoom(name("Fluss", lineMeters = 900.0), box(400.0, 0.0)))
        assertTrue(space.hasRoom(name("Bach"), box(400.0, 0.0)))
    }

    /** A ridge from north to south at 11° east, 1,500 m above a valley floor at 500 m, with slopes of 30 degrees. */
    private fun ridge(
        latitude: Double,
        longitude: Double,
    ): Double {
        val meters = abs(longitude - 11.0) * 111_320 * Math.cos(Math.toRadians(latitude))
        return 500 + (1500 - meters * 0.577).coerceAtLeast(0.0)
    }

    private val eye = PhoneWorldWindSightPoint(47.0, 10.9, 2000.0)

    private fun seenFrom(
        camera: PhoneWorldWindSightPoint,
        longitude: Double,
    ) = phoneWorldWindSees(camera, PhoneWorldWindSightPoint(47.0, longitude, ridge(47.0, longitude)), ::ridge)

    @Test
    fun aMountainHidesTheNamesBehindIt() {
        assertTrue(seenFrom(eye, 10.95))
        assertTrue("the slope towards the camera", seenFrom(eye, 10.99))
        assertTrue("the top itself", seenFrom(eye, 11.0))
        assertFalse("the far slope", seenFrom(eye, 11.02))
        assertFalse("the valley behind", seenFrom(eye, 11.05))
        assertFalse("far behind", seenFrom(eye, 11.4))
        val highAbove = eye.copy(longitude = 11.05, altitude = 9000.0)
        assertTrue("the valley behind, from high above", seenFrom(highAbove, 11.05))
        assertTrue("over the ridge", seenFrom(eye.copy(altitude = 9000.0), 11.05))
    }

    @Test
    fun aThinRidgeCloseToTheLineOfSightIsNotSteppedOver() {
        // The camera is just above the ridge's height, so the line first runs far above the valley floor.
        (0..40).forEach { step ->
            val target = 11.03 + step * 0.002
            assertFalse("behind the ridge at $target", seenFrom(eye.copy(altitude = 2050.0), target))
        }
    }

    @Test
    fun theGroundCurvesAwayUnderALongLineOfSight() {
        val sea = { _: Double, _: Double -> 0.0 }
        val beach = PhoneWorldWindSightPoint(47.0, 10.0, 100.0)
        assertTrue(phoneWorldWindSees(beach, PhoneWorldWindSightPoint(47.0, 10.2, 0.0), sea))
        assertFalse(phoneWorldWindSees(beach, PhoneWorldWindSightPoint(47.0, 13.0, 0.0), sea))
        assertTrue(phoneWorldWindSees(beach.copy(altitude = 9000.0), PhoneWorldWindSightPoint(47.0, 13.0, 0.0), sea))
    }

    @Test
    fun aLineOfSightAcrossTheDateLineTakesTheShortWay() {
        val wall = { _: Double, longitude: Double -> if (abs(longitude) < 170.0) 9000.0 else 0.0 }
        val west = PhoneWorldWindSightPoint(0.0, 179.95, 3000.0)
        assertTrue(phoneWorldWindSees(west, PhoneWorldWindSightPoint(0.0, -179.95, 0.0), wall))
        assertTrue(phoneWorldWindSees(west.copy(longitude = -179.95), PhoneWorldWindSightPoint(0.0, 179.95, 0.0), wall))
    }
}
