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
    fun parallelChecksRecordTheSameResultsAndSkipCachedFiles() =
        kotlinx.coroutines.runBlocking {
            val cache = PhoneOfflineDataCheckCache(folder.root.resolve("checks.json"))
            val cached = folder.newFile("N44E006.hgt.zip").apply { writeText("cached") }
            assertTrue(cache.isUsable(cached) { true })
            val tiles =
                (0 until 12).map { index ->
                    folder.newFile("N45E0${10 + index}.hgt.gz").apply { writeText("t$index") }
                }
            val checked = java.util.Collections.synchronizedList(mutableListOf<String>())

            cache.checkUncached((tiles + cached).map { it to "elevation" }, parallelism = 4) { file, _ ->
                checked += file.name
                file.name
                    .removePrefix("N45E0")
                    .substringBefore('.')
                    .toInt() % 2 == 0
            }

            assertEquals(tiles.map { it.name }.toSet(), checked.toSet())
            assertEquals(tiles.size, checked.size)
            tiles.forEach { tile ->
                val expected =
                    tile.name
                        .removePrefix("N45E0")
                        .substringBefore('.')
                        .toInt() % 2 == 0
                assertEquals(expected, cache.isUsable(tile) { error("${tile.name} should be cached") })
            }
            assertTrue(cache.isUsable(cached) { error("cached file should not be re-checked") })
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
