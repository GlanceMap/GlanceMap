package com.glancemap.trailcore.recording

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GpxFileStemTest {
    @Test
    fun anOrdinaryNameIsKept() {
        assertEquals("Étang de Łódź", "Étang de Łódź".limitedToGpxFileStem())
    }

    @Test
    fun aLongNameFitsAFileNameInAnyLanguage() {
        listOf("a", "é", "山", "𠮷").forEach { letter ->
            val stem = letter.repeat(300).limitedToGpxFileStem()
            assertEquals(200 / letter.encodeToByteArray().size, stem.codePointCount(0, stem.length))
            assertTrue(stem.encodeToByteArray().size <= 200)
        }
    }

    @Test
    fun aRecordingWithALongTitleKeepsItsEnding() {
        val name = buildRecordingFileNameFromTitle("山".repeat(300))
        assertTrue(name.endsWith("山.gpx"))
        assertTrue(name.encodeToByteArray().size <= 255)
    }
}
