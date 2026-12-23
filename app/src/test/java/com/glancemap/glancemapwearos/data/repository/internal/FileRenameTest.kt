package com.glancemap.glancemapwearos.data.repository.internal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileRenameTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val alps by lazy { File(folder.root, "alps.map").apply { writeText("alps") } }

    @Test
    fun changingOnlyCapitalsIsAllowedAndRenamesTheFile() {
        val target = File(folder.root, "Alps.map")

        assertFalse(alps.wouldReplaceOnRenameTo(target))
        assertTrue(alps.renameTo(target))

        assertEquals(
            listOf("Alps.map"),
            folder.root
                .list()
                .orEmpty()
                .toList(),
        )
        assertEquals("alps", target.readText())
    }

    @Test
    fun anotherFileIsNeverReplaced() {
        val jura = File(folder.root, "jura.map").apply { writeText("jura") }

        assertTrue(alps.wouldReplaceOnRenameTo(jura))
        assertFalse(alps.isSameStoredFileAs(jura))
    }

    @Test
    fun theSameNameIsTheSameFile() {
        assertTrue(alps.isSameStoredFileAs(File(folder.root, "alps.map")))
        assertFalse(alps.wouldReplaceOnRenameTo(File(folder.root, "alps.map")))
    }

    /** After a copy under other capitals, the old file may go only when it is not the copy itself. */
    @Test
    fun theOldFileIsOnlyRemovedWhenTheNewNameIsAnotherFile() {
        val saved = File(folder.root, "Alps.map")
        alps.exists()
        saved.writeText("renamed")

        if (!alps.isSameStoredFileAs(saved)) alps.delete()

        assertEquals("renamed", saved.readText())
        assertEquals(
            1,
            folder.root
                .list()
                .orEmpty()
                .size,
        )
    }
}
