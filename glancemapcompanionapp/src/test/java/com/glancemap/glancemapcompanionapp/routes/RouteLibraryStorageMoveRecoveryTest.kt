package com.glancemap.glancemapcompanionapp.routes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RouteLibraryStorageMoveRecoveryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val routes: File
        get() = File(folder.root, "route-library").apply { mkdirs() }

    @Test
    fun setAsideFilesComeBackForRoutesStillInTheIndex() {
        val kept = setAside("move-source-1111", "a.gpx", "track a")
        val deleted = setAside("move-source-2222", "deleted.gpx", "track deleted")

        assertEquals(1, restoreRoutesSetAsideByStorageMove(routes, listOf("a.gpx", "gone.gpx")))

        assertEquals("track a", File(routes, "a.gpx").readText())
        assertFalse(kept.parentFile!!.exists())
        assertTrue(deleted.isFile)
    }

    @Test
    fun aFileStillInTheLibraryIsNeverReplaced() {
        File(routes, "a.gpx").writeText("current")
        val old = setAside("move-target-1111", "a.gpx", "old")

        assertEquals(0, restoreRoutesSetAsideByStorageMove(routes, listOf("a.gpx")))

        assertEquals("current", File(routes, "a.gpx").readText())
        assertTrue(old.isFile)
    }

    private fun setAside(
        directory: String,
        name: String,
        text: String,
    ): File =
        File(folder.root, "migration-conflicts/route-library/$directory/$name").apply {
            parentFile!!.mkdirs()
            writeText(text)
        }
}
