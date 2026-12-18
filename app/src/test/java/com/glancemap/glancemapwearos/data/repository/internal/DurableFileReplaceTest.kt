package com.glancemap.glancemapwearos.data.repository.internal

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DurableFileReplaceTest {
    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("durable-file-replace").toFile()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun replacingAnExistingFileLeavesOnlyTheNewContent() {
        val target = File(dir, "store.json").apply { writeText("old") }
        val temp = File(dir, "store.json.tmp")

        temp.writeBytesDurably("new".toByteArray())
        temp.replaceAtomically(target)

        assertEquals("new", target.readText())
        assertEquals(listOf("store.json"), dir.list()?.sorted())
    }

    @Test
    fun writingOverAStaleTempFileReplacesAllOfIt() {
        val temp = File(dir, "store.json.tmp").apply { writeText("a much longer stale temp file") }

        temp.writeBytesDurably("short".toByteArray())

        assertEquals("short", temp.readText())
    }

    @Test
    fun failedMoveLeavesTheExistingFileUntouched() {
        val target = File(dir, "store.json").apply { writeText("old") }
        val missingTemp = File(dir, "store.json.tmp")

        val failure = runCatching { missingTemp.replaceAtomically(target) }.exceptionOrNull()

        assertTrue(failure is java.io.IOException)
        assertEquals("old", target.readText())
        assertFalse(missingTemp.exists())
    }

    @Test
    fun fallbackReadPrefersAParsingTargetOverAStaleTemp() {
        val target = File(dir, "store.json").apply { writeText("newer") }
        val temp = File(dir, "store.json.tmp").apply { writeText("stale") }

        assertEquals("newer", readWithTempFallback(target, temp, ::parseValid))
        assertTrue(temp.exists())
    }

    @Test
    fun fallbackReadRecoversAndPromotesAParsingTempWhenTargetIsMissingOrBroken() {
        val target = File(dir, "store.json")
        val temp = File(dir, "store.json.tmp").apply { writeText("recovered") }

        assertEquals("recovered", readWithTempFallback(target, temp, ::parseValid))
        assertEquals("recovered", target.readText())
        assertFalse(temp.exists())

        target.writeText("broken")
        temp.writeText("second")
        assertEquals("second", readWithTempFallback(target, temp, ::parseValid))
    }

    @Test
    fun fallbackReadReturnsNullWhenNeitherFileParses() {
        val target = File(dir, "store.json")
        val temp = File(dir, "store.json.tmp").apply { writeText("broken") }

        assertEquals(null, readWithTempFallback(target, temp, ::parseValid))
        assertFalse(target.exists())
        assertTrue(temp.exists())
    }

    private fun parseValid(file: File): String = file.readText().also { require(it != "broken") }
}
