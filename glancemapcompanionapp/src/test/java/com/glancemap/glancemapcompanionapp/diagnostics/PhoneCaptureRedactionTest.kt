package com.glancemap.glancemapcompanionapp.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.FileNotFoundException

class PhoneCaptureRedactionTest {
    @Test
    fun fileKeepsExtensionAndStableReferenceButNotTheName() {
        val reference = captureFileRef("La Roche du Lac.gpx")

        assertTrue(reference, reference.matches(Regex("gpx#[0-9a-f]{4}")))
        assertFalse(reference.contains("Roche"))
        assertEquals(reference, captureFileRef("La Roche du Lac.gpx"))
        assertNotEquals(reference, captureFileRef("Other walk.gpx"))
    }

    @Test
    fun fileWithoutUsableExtensionOrNameGivesOnlyAReference() {
        assertTrue(captureFileRef("README").matches(Regex("#[0-9a-f]{4}")))
        assertTrue(captureFileRef("a.b c").matches(Regex("#[0-9a-f]{4}")))
        assertEquals("na", captureFileRef(null))
        assertEquals("na", captureFileRef(" "))
    }

    @Test
    fun watchShowsOnlyTheStartOfTheNodeId() {
        assertEquals("76afc71d", captureWatchRef("76afc71d0123"))
        assertEquals("na", captureWatchRef(null))
    }

    @Test
    fun bboxBecomesItsSizeOnly() {
        assertEquals("0.50x0.25deg", captureBboxSize("5.5,45.0,6.0,45.25"))
        assertEquals("na", captureBboxSize("5.5,45.0,6.0"))
        assertEquals("na", captureBboxSize("5.5,x,6.0,45.25"))
        assertEquals("na", captureBboxSize("5.5,NaN,6.0,45.25"))
    }

    @Test
    fun reasonKeepsTheCodeBeforeTheDetail() {
        assertEquals("HTTP_PAUSED", captureReason("HTTP_PAUSED: file=Walk.gpx"))
        assertEquals("fresh_http_retry", captureReason("fresh_http_retry:Walk.gpx"))
        assertEquals("na", captureReason(null))
    }

    @Test
    fun errorIsOnlyTheExceptionClass() {
        assertEquals(
            "FileNotFoundException",
            captureErrorClass(FileNotFoundException("/storage/emulated/0/Walk.gpx")),
        )
    }
}
