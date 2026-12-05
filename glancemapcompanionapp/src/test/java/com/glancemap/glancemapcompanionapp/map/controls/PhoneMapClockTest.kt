package com.glancemap.glancemapcompanionapp.map.controls

import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

class PhoneMapClockTest {
    @Test
    fun clockUsesSelectedFormatAndLocalTimeZone() {
        val instant = Instant.parse("2025-01-15T23:05:00Z")
        val berlin = ZoneId.of("Europe/Berlin")
        assertEquals("00:05", formatPhoneMapClock(instant, berlin, true, Locale.US))
        assertEquals("12:05 AM", formatPhoneMapClock(instant, berlin, false, Locale.US))
    }

    @Test
    fun clockIsHiddenByDefault() {
        assertFalse(PhoneMapSettings().showTimeOnMap)
        assertTrue(PhoneMapSettings().mapTime24Hour)
        assertFalse(PhoneMapSettings().copy(mapTime24Hour = false).normalized().mapTime24Hour)
    }
}
