package com.glancemap.glancemapcompanionapp.map.offline

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class MbtilesVectorTileTest {
    @Test
    fun acceptsValidLayersAndRejectsBrokenProtobuf() {
        val layer = byteArrayOf(0x1a, 5, 0x0a, 1, 'x'.code.toByte(), 0x78, 2)
        assertTrue(validMbtilesVectorTile(layer))
        val gzip = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(layer) } }.toByteArray()
        assertTrue(validMbtilesVectorTile(gzip))
        assertFalse(validMbtilesVectorTile(byteArrayOf(1)))
        assertFalse(validMbtilesVectorTile(layer.copyOf(layer.size - 1)))
        assertFalse(validMbtilesVectorTile(gzip.copyOf(gzip.size - 2)))
        val brokenFeature = byteArrayOf(0x1a, 8, 0x0a, 1, 'x'.code.toByte(), 0x12, 1, 1, 0x78, 2)
        assertFalse(validMbtilesVectorTile(brokenFeature))
    }
}
