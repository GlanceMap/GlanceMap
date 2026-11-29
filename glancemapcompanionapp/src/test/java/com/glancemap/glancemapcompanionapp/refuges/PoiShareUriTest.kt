package com.glancemap.glancemapcompanionapp.refuges

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PoiShareUriTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test
    fun unsupportedStorageIsCopiedToCacheWithItsOriginalName() {
        val source = temporary.newFile("refuges.poi").apply { writeText("poi data") }
        val cache = temporary.newFolder("cache")
        val shared =
            poiFileUriWithCacheFallback(source, cache) { file ->
                require(file != source) { "No configured root" }
                file
            }
        assertEquals(source.name, shared.name)
        assertEquals("poi data", shared.readText())
        assertTrue(shared.canonicalPath.startsWith(cache.canonicalPath + File.separator))
        val another =
            poiFileUriWithCacheFallback(source, cache) { file ->
                require(file != source) { "No configured root" }
                file
            }
        assertNotEquals(shared.parentFile, another.parentFile)
    }

    @Test
    fun supportedStorageUsesOriginalFile() {
        val source = temporary.newFile("source.poi")
        val cache = temporary.newFolder("cache")
        assertEquals(source, poiFileUriWithCacheFallback(source, cache) { it })
        assertTrue(cache.listFiles().orEmpty().isEmpty())
    }
}
