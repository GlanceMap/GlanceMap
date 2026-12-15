package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneMapsforgeDemFolder
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationRepository
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.zip.GZIPOutputStream

class PhoneHillshadeDemCacheTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun hillshadeReusesTheUnpackedElevationTile() {
        val sourceDirectory = temporaryFolder.newFolder()
        val cache = temporaryFolder.newFolder()
        val bytes =
            ByteArrayOutputStream()
                .also { buffer ->
                    DataOutputStream(buffer).use { out -> repeat(9) { out.writeShort(it) } }
                }.toByteArray()
        GZIPOutputStream(sourceDirectory.resolve("N00E000.hgt.gz").outputStream()).use { it.write(bytes) }
        val repository = PhoneElevationRepository({ listOf(sourceDirectory) }, false, cache)
        repository.elevationAt(0.5, 0.5)
        val cachedFile = cache.listFiles()!!.single()
        val source = sourceDirectory.resolve("N00E000.hgt.gz")
        val modified = source.lastModified()
        source.writeBytes(ByteArray(source.length().toInt()))
        source.setLastModified(modified)
        val dem = PhoneMapsforgeDemFolder(listOf(sourceDirectory), setOf("N00E000"), cache).files().single()
        assertArrayEquals(bytes, dem.asStream().use { it.readBytes() })
        assertEquals(listOf(cachedFile), cache.listFiles()!!.toList())
    }

    @Test
    fun hillshadeFallsBackToArchiveWhenCacheUnavailable() {
        val sourceDirectory = temporaryFolder.newFolder()
        val cache = temporaryFolder.newFile()
        val bytes = ByteArray(18)
        GZIPOutputStream(sourceDirectory.resolve("N00E000.hgt.gz").outputStream()).use { it.write(bytes) }
        val dem = PhoneMapsforgeDemFolder(listOf(sourceDirectory), setOf("N00E000"), cache).files().single()
        assertArrayEquals(bytes, dem.asStream().use { it.readBytes() })
    }
}
