package com.glancemap.glancemapcompanionapp.map.offline

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class MbtilesBundleTest {
    @Test
    fun extractsStyledVectorBundleAndRejectsTraversal() {
        val root =
            kotlin.io.path
                .createTempDirectory("mbtiles-bundle")
                .toFile()
        try {
            val style = """{"version":8,"sources":{"map":{"type":"vector"}},"layers":[]}"""
            val files = mapOf("map.mbtiles" to "tile data", "style.json" to style)
            val inspector: (File) -> MbtilesMetadata? = { MbtilesMetadata(MbtilesFormat.VECTOR, null) }
            val extracted = extractMbtilesBundle(zip(files), File(root, "good"), inspector)
            assertNotNull(extracted)
            assertNotNull(extracted?.styleJson)
            val rejected = File(root, "bad")
            assertNull(extractMbtilesBundle(zip(files + ("../escape" to "bad")), rejected, inspector))
            assertFalse(rejected.exists())
            assertFalse(File(root, "escape").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    private fun zip(files: Map<String, String>): ByteArrayInputStream {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            files.forEach { (name, value) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(value.toByteArray())
                zip.closeEntry()
            }
        }
        return ByteArrayInputStream(bytes.toByteArray())
    }
}
