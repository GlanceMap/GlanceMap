package com.glancemap.glancemapcompanionapp.map.poi

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.file.Files

class PhoneMapPoiFileContentsCacheTest {
    private val directory = Files.createTempDirectory("poi-contents-cache").toFile()
    private val cache = PhoneMapPoiFileContentsCache()
    private val reads = mutableListOf<String>()
    private var reused = 0

    @After
    fun deleteDirectory() {
        directory.deleteRecursively()
    }

    private fun read(file: java.io.File): PhoneMapPoiFileContents {
        reads += file.name
        return PhoneMapPoiFileContents(isReadable = true, poiCount = file.length().toInt(), categories = emptyList())
    }

    private fun contents(file: java.io.File) = cache.contents(file, { reused += 1 }, ::read)

    @Test
    fun anUnchangedFileIsReadOnce() {
        val file = directory.resolve("alps.poi").apply { writeText("abc") }

        val first = contents(file)
        val second = contents(file)

        assertEquals(listOf("alps.poi"), reads)
        assertEquals(1, reused)
        assertEquals(first, second)
    }

    @Test
    fun aFileThatGrewOrWasTouchedIsReadAgain() {
        val file = directory.resolve("alps.poi").apply { writeText("abc") }
        contents(file)

        file.appendText("d")
        assertEquals(4, contents(file).poiCount)
        file.setLastModified(file.lastModified() + 60_000)
        contents(file)

        assertEquals(listOf("alps.poi", "alps.poi", "alps.poi"), reads)
        assertEquals(0, reused)
    }

    @Test
    fun aFileKnownToHaveChangedIsReadAgainWhateverItsStamp() {
        val file = directory.resolve("my-places.poi").apply { writeText("abc") }
        contents(file)

        cache.refreshed(file, ::read)
        contents(file)

        assertEquals(listOf("my-places.poi", "my-places.poi"), reads)
        assertEquals(1, reused)
    }

    @Test
    fun aRenamedOrDeletedFileIsForgotten() {
        val kept = directory.resolve("a.poi").apply { writeText("abc") }
        val gone = directory.resolve("b.poi").apply { writeText("abc") }
        contents(kept)
        contents(gone)

        cache.keepOnly(directory, listOf(kept))
        contents(kept)
        contents(gone)

        assertEquals(listOf("a.poi", "b.poi", "b.poi"), reads)
    }

    @Test
    fun anotherDirectoryKeepsItsFiles() {
        val other = Files.createTempDirectory("poi-contents-other").toFile()
        try {
            val file = other.resolve("a.poi").apply { writeText("abc") }
            contents(file)

            cache.keepOnly(directory, emptyList())
            contents(file)

            assertEquals(1, reads.size)
        } finally {
            other.deleteRecursively()
        }
    }
}
