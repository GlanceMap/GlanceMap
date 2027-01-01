package com.glancemap.glancemapcompanionapp.transfer

import com.glancemap.trailcore.recording.buildRecordingTitle
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileNotFoundException

class WatchGpxExportReceiptTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    // FAT and exFAT, the usual SD card file systems, refuse these in a name with EINVAL.
    private val fatRefused = Regex("[\\u0000-\\u001F\\\\/:*?\"<>|]")

    @Test
    fun `a recording title stores under a name an SD card accepts`() {
        // Recording titles end with start and end times, "yyyy-MM-dd HH:mm HH:mm".
        val title = buildRecordingTitle(startedAtMillis = 1_764_427_800_000L, endedAtMillis = 1_764_435_900_000L)

        val name = portableGpxFileName("$title.gpx")

        assertFalse(fatRefused.containsMatchIn(name))
        assertEquals(title.replace(':', '-') + ".gpx", name)
    }

    @Test
    fun `other refused characters, trailing dots and blank names are made portable`() {
        assertEquals("Col du -Lac- - 2-3.gpx", portableGpxFileName("Col du \"Lac\" * 2?3.GPX"))
        assertEquals("Tour.gpx", portableGpxFileName("Tour. .gpx"))
        assertEquals("watch-track.gpx", portableGpxFileName(".gpx"))
        assertEquals("Plain name.gpx", portableGpxFileName("Plain name"))
    }

    @Test
    fun `failure reason keeps the errno and drops the path`() {
        val error =
            FileNotFoundException(
                "/storage/1234-5678/Android/data/app/files/GlanceMap/watch-gpx-exports/2026-11-29 14:30 16:45.gpx: " +
                    "open failed: EINVAL (Invalid argument)",
            )

        assertEquals("EINVAL (Invalid argument)", watchGpxFailureReason(error))
        assertEquals(
            "export failed FileNotFoundException stage=store storage=EXTERNAL reason=EINVAL (Invalid argument)",
            watchGpxExportFailureLine(error, WatchGpxReceiveStage.STORE, "EXTERNAL"),
        )
        assertNull(watchGpxFailureReason(IllegalStateException("Checksum did not match")))
        assertNull(watchGpxFailureReason(FileNotFoundException()))
        assertNull(watchGpxErrorMessage(error))
        assertEquals("Checksum did not match", watchGpxErrorMessage(IllegalStateException("Checksum did not match")))
    }

    @Test
    fun `a failed save reaches listeners as a lower-case checksum`() =
        runTest(UnconfinedTestDispatcher()) {
            val received = async { WatchGpxExportFailures.failures.first() }

            WatchGpxExportFailures.notifyFailed("ABCDEF")

            assertEquals("abcdef", received.await())
        }

    @Test
    fun `a retried recording reuses its kept copy instead of adding another`() {
        val dir = temporaryFolder.newFolder("watch-gpx-exports")
        val name = portableGpxFileName("2026-11-29 14:30 16:45.gpx")
        val kept = File(dir, name).apply { writeText("<gpx>same</gpx>") }

        val again = watchGpxDestination(dir, portableGpxFileName("2026-11-29 14:30 16:45.gpx"), kept.watchGpxSha256())

        assertEquals(kept, again)
    }

    @Test
    fun `different content under the same name gets the next free name`() {
        val dir = temporaryFolder.newFolder("watch-gpx-exports")
        File(dir, "Tour.gpx").writeText("<gpx>first</gpx>")
        val second = File(dir, "Tour-2.gpx").apply { writeText("<gpx>second</gpx>") }

        assertEquals(File(dir, "Tour-3.gpx"), watchGpxDestination(dir, "Tour.gpx", "0".repeat(64)))
        assertEquals(second, watchGpxDestination(dir, "Tour.gpx", second.watchGpxSha256().uppercase()))
        assertEquals(File(dir, "New.gpx"), watchGpxDestination(dir, "New.gpx", "0".repeat(64)))
    }
}
