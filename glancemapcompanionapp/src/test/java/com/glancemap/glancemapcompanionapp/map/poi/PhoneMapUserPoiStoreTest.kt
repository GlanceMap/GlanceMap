package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.glancemapcompanionapp.refuges.PoiSqlitePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PhoneMapUserPoiStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file get() = File(folder.root, PhoneMapUserPoiStore.USER_POI_FILE_NAME)
    private val point =
        PoiSqlitePoint(
            lat = 45.0,
            lon = 6.0,
            categoryName = "Saved places",
            tags = mapOf("name" to "A"),
        )

    @Test
    fun deletingTheLastPlaceRemovesTheFile() {
        file.writeText("one place")

        replaceUserPoiFile(file, emptyList()) { error("An empty POI file cannot be written.") }

        assertFalse(file.exists())
    }

    @Test
    fun newPlacesReplaceTheOldOnesAndLeaveNoTemporaryFile() {
        file.writeText("old places")

        replaceUserPoiFile(file, listOf(point)) { it.writeText("new places") }

        assertEquals("new places", file.readText())
        assertEquals(
            listOf(file.name),
            folder.root
                .list()
                .orEmpty()
                .toList(),
        )
    }

    @Test
    fun aFailedWriteKeepsTheOldPlaces() {
        file.writeText("old places")

        assertThrows(IllegalStateException::class.java) {
            replaceUserPoiFile(file, listOf(point)) {
                it.writeText("half")
                error("disk full")
            }
        }

        assertEquals("old places", file.readText())
        assertEquals(
            listOf(file.name),
            folder.root
                .list()
                .orEmpty()
                .toList(),
        )
    }

    @Test
    fun blankNameFallsBackToPoint() {
        assertEquals("Point", normalizePhoneUserPoiName("   "))
    }

    @Test
    fun nameIsTrimmedAndBounded() {
        val normalized = normalizePhoneUserPoiName("  ${"x".repeat(100)}  ")

        assertEquals(80, normalized.length)
        assertEquals("x".repeat(80), normalized)
    }

    @Test
    fun settingsResetKeepsMyCreationVisible() {
        val hidden = phoneMapPoiFilesHiddenByReset(listOf("my-places.poi", "refuges.poi", "alps.poi", "refuges.poi"))

        assertEquals(setOf("refuges.poi", "alps.poi"), hidden)
    }
}
