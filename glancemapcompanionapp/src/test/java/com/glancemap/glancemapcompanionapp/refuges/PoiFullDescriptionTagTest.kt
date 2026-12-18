package com.glancemap.glancemapcompanionapp.refuges

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class PoiFullDescriptionTagTest {
    @Test
    fun lineBreaksAreStoredWithoutBreakingTagData() {
        val stored = encodePoiFullDescription("Sleeps 6\r\n  Stove   inside \n\n\n\nOwner: valley")

        assertEquals("Sleeps 6\u2028Stove inside\u2028\u2028Owner: valley", stored)
        assertFalse(stored.orEmpty().any { it == '\n' || it == '\r' })
        assertEquals("Sleeps 6\nStove inside\n\nOwner: valley", decodePoiFullDescription(stored))
    }

    @Test
    fun storedTagSurvivesTheCodecTagData() {
        val stored = encodePoiFullDescription("Line one\nLine two").orEmpty()
        val tagData = PoiSqliteCodec.buildTagData(mapOf("name" to "Hut", POI_FULL_DESCRIPTION_TAG to stored))

        assertEquals("name=Hut\r$POI_FULL_DESCRIPTION_TAG=Line one\u2028Line two", tagData)
    }

    @Test
    fun blankTextIsNotStored() {
        assertNull(encodePoiFullDescription(null))
        assertNull(encodePoiFullDescription(" \n "))
        assertNull(decodePoiFullDescription(" "))
    }

    @Test
    fun veryLongTextIsCapped() {
        val stored = encodePoiFullDescription("a".repeat(5000)).orEmpty()

        assertEquals(4000, stored.length)
    }
}
