package com.glancemap.glancemapcompanionapp.map.settings

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.util.Locale

class PhoneClockFormatTest {
    private val savedLocale = Locale.getDefault()

    @After
    fun restore() {
        PhoneClockFormat.apply(PhoneTimeFormat.SYSTEM, systemIs24Hour = true)
        Locale.setDefault(savedLocale)
    }

    @Test
    fun systemFollowsThePhoneAndExplicitChoicesOverrideIt() {
        assertTrue(phoneClockIs24Hour(PhoneTimeFormat.SYSTEM, systemIs24Hour = true))
        assertFalse(phoneClockIs24Hour(PhoneTimeFormat.SYSTEM, systemIs24Hour = false))
        assertTrue(phoneClockIs24Hour(PhoneTimeFormat.H24, systemIs24Hour = false))
        assertFalse(phoneClockIs24Hour(PhoneTimeFormat.H12, systemIs24Hour = true))
    }

    @Test
    fun unknownOrMissingStorageFallsBackToSystem() {
        assertEquals(PhoneTimeFormat.SYSTEM, PhoneTimeFormat.fromStorageValue(null))
        assertEquals(PhoneTimeFormat.SYSTEM, PhoneTimeFormat.fromStorageValue("nonsense"))
        assertEquals(PhoneTimeFormat.H12, PhoneTimeFormat.fromStorageValue("12h"))
        assertEquals(PhoneTimeFormat.SYSTEM, PhoneGeneralSettings().timeFormat)
    }

    @Test
    fun displayedTimesUseTheChosenStyle() {
        Locale.setDefault(Locale.US)
        val afternoon = LocalDateTime.of(2026, 11, 22, 14, 5)

        PhoneClockFormat.apply(PhoneTimeFormat.H24, systemIs24Hour = false)
        assertEquals("14:05", afternoon.format(PhoneClockFormat.time))
        assertEquals("Nov 22, 14:05", afternoon.format(PhoneClockFormat.withDate("MMM d, ")))

        PhoneClockFormat.apply(PhoneTimeFormat.H12, systemIs24Hour = true)
        assertEquals("2:05 PM", afternoon.format(PhoneClockFormat.time))
        assertEquals("Nov 22, 2:05 PM", afternoon.format(PhoneClockFormat.withDate("MMM d, ")))
    }

    @Test
    fun storedTimesStayHhMmButDisplayInTheChosenStyle() {
        Locale.setDefault(Locale.US)
        PhoneClockFormat.apply(PhoneTimeFormat.H12, systemIs24Hour = true)

        assertEquals("8:30 AM", PhoneClockFormat.displayLocalTime("08:30"))
        assertEquals("soon", PhoneClockFormat.displayLocalTime("soon"))
    }
}
