package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrailPlacePickTest {
    private val place = GeoPoint(46.0, 7.0)
    private val pick = TrailPlacePick()

    @Test
    fun onlyTheFirstTapWhilePickingIsTaken() {
        assertFalse(pick.take(place))
        assertNull(pick.ended)
        pick.start()
        assertTrue(pick.take(place))
        assertEquals(place, pick.ended?.place)
        assertFalse(pick.take(place))
        pick.handled()
        assertNull(pick.ended)
    }

    @Test
    fun cancellingBringsThePanelBackWithoutAPlaceButAnotherToolDoesNot() {
        pick.start()
        pick.cancel()
        assertFalse(pick.picking)
        assertNotNull(pick.ended)
        assertNull(pick.ended?.place)

        pick.start()
        assertNull(pick.ended)
        pick.abandon()
        assertFalse(pick.picking)
        assertNull(pick.ended)
        pick.cancel()
        assertNull(pick.ended)
    }
}
