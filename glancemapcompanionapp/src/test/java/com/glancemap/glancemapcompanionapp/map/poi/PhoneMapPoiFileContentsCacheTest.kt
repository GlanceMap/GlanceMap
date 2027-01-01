package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.glancemapcompanionapp.map.storage.PhoneRebuildableCacheFile
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteCategory
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteFiledIds
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun theNextStartReadsOnlyNewAndChangedFiles() {
        val unchanged = settledFile("alps.poi", "abc")
        val changed = settledFile("jura.poi", "abc")
        val category = PoiSqliteCategory(id = 3, name = "Fontaine d’eau", parentId = 1, directCount = 2)
        val root = PoiSqliteCategory(id = 1, name = "root", parentId = null, directCount = 0)
        val contents = PhoneMapPoiFileContents(isReadable = true, poiCount = 2, categories = listOf(root, category))
        val region = settledFile("region.osm.poi", "abc")
        savedCache().run {
            contents(unchanged) { contents }
            contents(changed) { contents }
            contents(region) { OamPoiFixture.contents }
            save()
        }

        changed.appendText("d")
        val next = savedCache()

        assertEquals(contents, next.contents(unchanged, read = ::read))
        assertEquals(OamPoiFixture.contents, next.contents(region, read = ::read))
        assertEquals(4, next.contents(changed, read = ::read).poiCount)
        assertEquals(listOf("jura.poi"), reads)
    }

    @Test
    fun theNextStartStillKnowsThePoisOfSmallFolders() {
        val file = settledFile("alps.poi", "abc")
        val category = PoiSqliteCategory(id = 4, name = "Huts", parentId = null, directCount = 3)
        val filedIds =
            PoiSqliteFiledIds(mapOf(setOf(2, 4) to longArrayOf(9, 5), setOf(4) to longArrayOf(7), setOf(6) to null))
        savedCache().run {
            assertNull(kept(file))
            contents(file) { PhoneMapPoiFileContents(true, 3, listOf(category), filedIds = filedIds) }
            save()
        }

        val next = savedCache()
        val known = checkNotNull(next.kept(file)?.filedIds)

        assertEquals(listOf(5L, 7L, 9L), known.idsIn(setOf(4)))
        assertEquals(listOf(5L, 9L), known.idsIn(setOf(2)))
        // One folder is too large to be kept, so the file has to be searched; one the file does not use is empty.
        assertNull(known.idsIn(setOf(2, 6)))
        assertEquals(emptyList<Long>(), known.idsIn(setOf(8)))
        file.appendText("d")
        assertNull(next.kept(file))
    }

    @Test
    fun aDamagedSavedCacheOrOneFromAnotherVersionIsReadAgain() {
        val file = settledFile("alps.poi", "")
        savedCache().run {
            contents(file, read = ::read)
            save()
        }
        val saved = directory.resolve("saved.bin")
        val good = saved.readBytes()

        savedCache(stamp = 2L).contents(file, read = ::read)
        saved.writeBytes(good.copyOf(good.size - 3))
        savedCache().contents(file, read = ::read)
        saved.writeBytes(good.copyOf().also { it[good.size - 1] = 9 })
        savedCache().contents(file, read = ::read)
        saved.writeBytes(good)
        savedCache().contents(file, read = ::read)

        assertEquals(4, reads.size)
    }

    @Test
    fun aFileThatDidNotOpenOrWasJustWrittenIsNotKeptForTheNextStart() {
        val unreadable = settledFile("broken.poi", "abc")
        val justWritten = directory.resolve("my-places.poi").apply { writeText("") }
        savedCache().run {
            contents(unreadable) {
                PhoneMapPoiFileContents(isReadable = false, poiCount = null, categories = emptyList())
            }
            contents(justWritten) { read(it) }
            save()
        }
        reads.clear()

        val next = savedCache()
        next.contents(unreadable, read = ::read)
        next.contents(justWritten, read = ::read)

        assertEquals(listOf("broken.poi", "my-places.poi"), reads)
    }

    private fun settledFile(
        name: String,
        text: String,
    ) = directory.resolve(name).apply {
        writeText(text)
        setLastModified(lastModified() - 60_000)
    }

    private fun savedCache(stamp: Long = 1L): PhoneMapPoiFileContentsCache {
        val saved = PhoneRebuildableCacheFile(directory.resolve("saved.bin"), stamp)
        return PhoneMapPoiFileContentsCache(saved)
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
