package com.glancemap.glancemapwearos.core.maps

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class MapImportFolderTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val plenty = Long.MAX_VALUE / 2

    // JUnit creates a fresh instance per test, so this starts empty each time.
    private val saved = mutableMapOf<String, String>()

    private fun importDir(vararg names: String): File =
        temp.newFolder("map-import").apply {
            names.forEach { File(this, it).writeText("map:$it") }
        }

    private fun run(
        dir: File,
        existing: Set<String> = emptySet(),
        valid: (File) -> Boolean = { true },
        usable: Long = plenty,
        failSave: Boolean = false,
    ): List<MapImportResult> =
        runBlocking {
            importMapsFromFolder(
                importDir = dir,
                mapExists = { it in existing },
                opensAsMap = valid,
                usableBytes = { usable },
                save = { name, input, size ->
                    if (failSave) throw IOException("INCOMPLETE_FILE")
                    val text = input.readBytes().decodeToString()
                    assertEquals(size, text.length.toLong())
                    saved[name] = text
                },
            )
        }

    @Test
    fun validMapIsCopiedThenPushedCopyIsDeleted() {
        val dir = importDir("alps.map")
        val results = run(dir)
        assertEquals(listOf(MapImportResult("alps.map", MapImportOutcome.IMPORTED)), results)
        assertEquals("map:alps.map", saved["alps.map"])
        assertFalse(File(dir, "alps.map").exists())
    }

    @Test
    fun existingMapIsNeverReplacedAndPushedCopyStays() {
        val dir = importDir("alps.map")
        val results = run(dir, existing = setOf("alps.map"))
        assertEquals(MapImportOutcome.SKIPPED_ALREADY_EXISTS, results.single().outcome)
        assertTrue(saved.isEmpty())
        assertTrue(File(dir, "alps.map").exists())
    }

    @Test
    fun incompleteOrInvalidFileStaysForNextTry() {
        val dir = importDir("partial.map")
        val results = run(dir, valid = { false })
        assertEquals(MapImportOutcome.SKIPPED_INCOMPLETE_OR_INVALID, results.single().outcome)
        assertTrue(File(dir, "partial.map").exists())
    }

    @Test
    fun notEnoughSpaceSkipsAndKeepsFile() {
        val dir = importDir("big.map")
        val results = run(dir, usable = MAP_IMPORT_FREE_SPACE_MARGIN_BYTES)
        assertEquals(MapImportOutcome.SKIPPED_NOT_ENOUGH_SPACE, results.single().outcome)
        assertTrue(File(dir, "big.map").exists())
    }

    @Test
    fun failedWriteKeepsPushedCopy() {
        val dir = importDir("alps.map")
        val results = run(dir, failSave = true)
        assertEquals(MapImportOutcome.FAILED, results.single().outcome)
        assertTrue(File(dir, "alps.map").exists())
    }

    @Test
    fun onlyMapFilesAreConsidered() {
        val dir = importDir("notes.txt", ".hidden.map", "b.MAP", "a.map")
        File(dir, "folder.map").mkdir()
        val results = run(dir)
        assertEquals(listOf("a.map", "b.MAP"), results.map { it.fileName })
        assertTrue(File(dir, "notes.txt").exists())
        assertTrue(File(dir, ".hidden.map").exists())
    }

    @Test
    fun importableNamesRejectPathsAndBareExtension() {
        assertTrue(isImportableMapFileName("alps.map"))
        assertFalse(isImportableMapFileName(".map"))
        assertFalse(isImportableMapFileName("../alps.map"))
        assertFalse(isImportableMapFileName("alps.map.part"))
    }

    @Test
    fun missingFolderImportsNothing() {
        assertTrue(run(File(temp.root, "absent")).isEmpty())
    }
}
