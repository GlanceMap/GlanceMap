package com.glancemap.glancemapwearos.presentation.features.maps.online

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OnlineViewTimerTest {
    @Test
    fun aViewIsReportedOnceWhenItsLastTileArrives() {
        var now = 1_000L
        val timer = OnlineViewTimer { now }
        assertNull(timer.update(missingTiles = 6))
        now += 700
        assertNull(timer.update(missingTiles = 1))
        now += 300
        assertEquals(1_000L, timer.update(missingTiles = 0))
        assertNull(timer.update(missingTiles = 0))
    }
}
