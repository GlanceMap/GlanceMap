package com.glancemap.glancemapcompanionapp.map.mapsforge

import org.junit.Assert.assertEquals
import org.junit.Test
import org.mapsforge.core.model.Point

/** A browsed offline map does not move on screen while the panel under it changes height. */
class PhoneMapsforgeKeepInPlaceTest {
    private val closed = PhoneMapsforgeViewCentre(centre = Point(540.0, 1_000.0), pivot = Point(540.0, 1_000.0))
    private val open = PhoneMapsforgeViewCentre(centre = Point(540.0, 600.0), pivot = Point(540.0, 600.0))

    @Test
    fun theCameraMovesByWhatThePanelTookFromTheCentre() {
        val shift = phoneMapsforgeShiftKeepingMap(closed, open, rotationDegrees = 0.0)

        assertEquals(0.0, shift.x, 1e-9)
        assertEquals(-400.0, shift.y, 1e-9)
    }

    @Test
    fun everyPlaceStaysWhereItWasAlsoOnATurnedMapAndWithALowerMarker() {
        val lowerClosed = closed.copy(centre = Point(540.0, 1_640.0))
        val lowerOpen = open.copy(centre = Point(540.0, 984.0))
        val camera = Point(50_000.0, 70_000.0)

        listOf(closed to open, open to closed, lowerClosed to lowerOpen).forEach { (from, to) ->
            listOf(0.0, 35.0, 180.0, 270.0).forEach { degrees ->
                val shift = phoneMapsforgeShiftKeepingMap(from, to, degrees)
                val moved = Point(camera.x + shift.x, camera.y + shift.y)
                listOf(camera, Point(49_700.0, 70_200.0), Point(50_310.0, 69_100.0)).forEach { place ->
                    val before = shownAt(place, camera, from, degrees)
                    val after = shownAt(place, moved, to, degrees)
                    assertEquals("across at $degrees", before.x, after.x, 0.01f)
                    assertEquals("down at $degrees", before.y, after.y, 0.01f)
                }
            }
        }
    }

    private fun shownAt(
        place: Point,
        camera: Point,
        view: PhoneMapsforgeViewCentre,
        degrees: Double,
    ) = phoneMapsforgeScreenPointForMapPoint(
        point = Point(view.centre.x + place.x - camera.x, view.centre.y + place.y - camera.y),
        pivot = view.pivot,
        rotationDegrees = degrees,
    )
}
