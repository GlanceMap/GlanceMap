package com.glancemap.glancemapcompanionapp.map.gpx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream

class PhoneGpxSkipReasonTest {
    private val source =
        requireNotNull(phoneGpxFolderFile("Private trip name.gpx", isFile = true, documentUri = "content://p/doc/1"))

    @Test
    fun aTrackLoadsWithoutASkipReason() {
        val load = load { bytes(TRACK) }

        assertNotNull(load.item)
        assertNull(load.skipReason)
    }

    @Test
    fun eachSkippedFileSaysWhyWithoutItsNameOrPath() {
        assertEquals("unavailable", load { null }.skipReason)
        assertEquals("no_track:IllegalArgumentException", load { bytes(WAYPOINTS_ONLY) }.skipReason)
        assertTrue(load { bytes("not a GPX") }.skipReason!!.startsWith("parse_error:"))
        assertEquals("read_error:IOException", load { throw IOException("/storage/private/path.gpx") }.skipReason)
        listOf(WAYPOINTS_ONLY, "not a GPX").forEach { content ->
            val reason = load { bytes(content) }.skipReason.orEmpty()
            assertFalse(reason.contains("Private") || reason.contains("content://"))
        }
    }

    @Test
    fun theCachedMapPathClassifiesLikeTheDirectOne() {
        val cache = PhoneGpxContentCache()

        assertEquals("no_track:IllegalArgumentException", load(cache) { bytes(WAYPOINTS_ONLY) }.skipReason)
        assertNotNull(load(cache) { bytes(TRACK) }.item)
    }

    @Test
    fun theLoadLineListsSkippedSourcesByIndexAndReason() {
        val line =
            phoneMapGpxLoadDiagnosticLine(
                PhoneMapGpxLoadDiagnosticEvent.COMPLETED,
                generation = 1,
                durationMillis = 10,
                counts =
                    PhoneMapGpxLoadCounts(
                        folderTracks = 25,
                        skippedSources = 1,
                        points = 40,
                        skipped = listOf("folder7:no_track:IllegalArgumentException"),
                    ),
            )

        assertTrue(line, line.endsWith("skipped_sources=1 points=40 skipped=folder7:no_track:IllegalArgumentException"))
    }

    @Test
    fun theLoadLineIsUnchangedWhenNothingIsSkipped() {
        val line =
            phoneMapGpxLoadDiagnosticLine(
                PhoneMapGpxLoadDiagnosticEvent.COMPLETED,
                generation = 1,
                durationMillis = 10,
                counts = PhoneMapGpxLoadCounts(folderTracks = 2, points = 4),
            )

        assertFalse(line.contains("skipped="))
    }

    private fun load(
        cache: PhoneGpxContentCache? = null,
        open: () -> InputStream?,
    ) = phoneGpxFolderTrackLoad(source, cache) { open() }

    private fun bytes(text: String) = ByteArrayInputStream(text.toByteArray())

    private companion object {
        const val TRACK =
            """<gpx version="1.1"><trk><trkseg><trkpt lat="46.0" lon="11.0"/><trkpt lat="46.1" lon="11.1"/>""" +
                """</trkseg></trk></gpx>"""
        const val WAYPOINTS_ONLY =
            """<gpx version="1.1"><wpt lat="46.0" lon="11.0"><name>Hut</name></wpt></gpx>"""
    }
}
