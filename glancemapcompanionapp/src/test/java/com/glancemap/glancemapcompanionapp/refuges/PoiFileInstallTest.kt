package com.glancemap.glancemapcompanionapp.refuges

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class PoiFileInstallTest {
    @get:Rule val folder = TemporaryFolder()

    private lateinit var target: File

    @Before
    fun saveEarlierPlaces() {
        target = folder.newFile("refuges.poi").apply { writeText("earlier places") }
    }

    @Test
    fun theEarlierFileStaysReadableUntilTheNewOneIsComplete() {
        val points =
            installPoiFile(target) { temporary ->
                temporary.writeText(target.readText() + " and new ones")
                assertEquals("earlier places", target.readText())
                2
            }

        assertEquals(2, points)
        assertEquals("earlier places and new ones", target.readText())
        assertOnlyTheTargetIsLeft()
    }

    @Test
    fun aFailedImportKeepsTheEarlierFile() {
        assertThrows(IOException::class.java) {
            installPoiFile(target) { temporary ->
                temporary.writeText("half")
                File(temporary.path + "-journal").writeText("half")
                throw IOException("network lost")
            }
        }

        assertEquals("earlier places", target.readText())
        assertOnlyTheTargetIsLeft()
    }

    private fun assertOnlyTheTargetIsLeft() {
        assertTrue(folder.root.list().contentEquals(arrayOf("refuges.poi")))
    }
}
