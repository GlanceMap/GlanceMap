package com.glancemap.glancemapcompanionapp.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PhoneOfflineDataCheckCacheTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun unchangedFileIsNotCheckedAgainAfterRestart() {
        val store = folder.root.resolve("checks.json")
        val tile = folder.newFile("N45E006.hgt.zip").apply { writeText("tile") }
        var checks = 0
        val check = { _: java.io.File ->
            checks++
            true
        }

        PhoneOfflineDataCheckCache(store).apply {
            assertTrue(isUsable(tile, check))
            save(setOf(tile.absolutePath))
        }
        assertTrue(PhoneOfflineDataCheckCache(store).isUsable(tile, check))

        assertEquals(1, checks)
    }

    @Test
    fun changedFileIsCheckedAgain() {
        val cache = PhoneOfflineDataCheckCache(folder.root.resolve("checks.json"))
        val tile = folder.newFile("E5_N45.rd5").apply { writeText("old") }
        assertTrue(cache.isUsable(tile) { true })

        tile.writeText("a longer replacement")

        assertFalse(cache.isUsable(tile) { false })
    }

    @Test
    fun removedFilesAreForgotten() {
        val store = folder.root.resolve("checks.json")
        val tile = folder.newFile("N46E007.hgt").apply { writeText("tile") }
        PhoneOfflineDataCheckCache(store).apply {
            isUsable(tile) { true }
            save(emptySet())
        }
        var checked = false

        PhoneOfflineDataCheckCache(store).isUsable(tile) {
            checked = true
            true
        }

        assertTrue(checked)
    }

    @Test
    fun unreadableStoreOnlyMeansCheckingAgain() {
        val store = folder.root.resolve("checks.json").apply { writeText("not json") }
        val tile = folder.newFile("N47E008.hgt").apply { writeText("tile") }

        assertTrue(PhoneOfflineDataCheckCache(store).isUsable(tile) { true })
    }
}
