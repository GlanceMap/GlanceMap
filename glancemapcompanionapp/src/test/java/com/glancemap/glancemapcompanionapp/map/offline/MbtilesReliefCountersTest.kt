package com.glancemap.glancemapcompanionapp.map.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MbtilesReliefCountersTest {
    @Test
    fun lineSumsTheWorkSinceTheLastLineAndHoldsNoPlace() {
        val counters = MbtilesReliefCounters()
        counters.contourTraced(12)
        counters.contourTraced(8)
        counters.contourHit()

        val line = counters.line(MbtilesHillshadePass(generated = 3, cached = 9, needsRefresh = true), 140, true)

        assertEquals(
            "contours traced=2 hits=1 ms=20 hillshade generated=3 cached=9 ms=140 refreshed=true",
            line,
        )
        assertEquals(
            "contours traced=0 hits=0 ms=0 hillshade generated=1 cached=0 ms=5 refreshed=false",
            counters.line(MbtilesHillshadePass(generated = 1, cached = 0, needsRefresh = false), 5, false),
        )
    }

    @Test
    fun nothingDoneWritesNoLine() {
        val idle = MbtilesHillshadePass(generated = 0, cached = 12, needsRefresh = false)

        assertNull(MbtilesReliefCounters().line(idle, 3, refreshed = false))
    }
}
