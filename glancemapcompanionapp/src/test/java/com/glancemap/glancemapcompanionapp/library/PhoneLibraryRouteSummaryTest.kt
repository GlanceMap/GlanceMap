package com.glancemap.glancemapcompanionapp.library

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneLibraryRouteSummaryTest {
    @Test
    fun shortTimesShowMinutesAndLongTimesStayCompact() {
        assertEquals("1 min", libraryCompactDuration(10.0))
        assertEquals("21 min", libraryCompactDuration(21 * 60.0))
        assertEquals("1 h 00", libraryCompactDuration(3600.0))
        assertEquals("6 h 10", libraryCompactDuration(6 * 3600.0 + 10 * 60.0))
    }
}
