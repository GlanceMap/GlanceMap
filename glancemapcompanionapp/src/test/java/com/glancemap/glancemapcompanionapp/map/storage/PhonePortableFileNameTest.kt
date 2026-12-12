package com.glancemap.glancemapcompanionapp.map.storage

import org.junit.Assert.assertEquals
import org.junit.Test

class PhonePortableFileNameTest {
    @Test
    fun sdCardRejectedCharactersBecomeDashes() {
        assertEquals("Alps 14-30 - -a-b-.map", portablePhoneFileName("Alps 14:30 * ?a<b>.map", fallback = "map"))
        assertEquals("N45E006 -1-.hgt", portablePhoneFileName("N45E006 |1\".hgt", fallback = "dem.hgt"))
    }

    @Test
    fun trailingDotsAndBlankNamesFallBack() {
        assertEquals("Tour", portablePhoneFileName("Tour. . ", fallback = "x"))
        assertEquals("map", portablePhoneFileName(" . ", fallback = "map"))
    }
}
