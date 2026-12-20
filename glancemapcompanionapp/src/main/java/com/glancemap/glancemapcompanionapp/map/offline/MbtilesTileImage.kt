package com.glancemap.glancemapcompanionapp.map.offline

import android.graphics.BitmapFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream

/** The tile size, or null when [bytes], possibly gzipped, is not a square image the map can show. */
internal fun rasterTileSize(bytes: ByteArray): Int? {
    val decoded =
        if (bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) {
            GZIPInputStream(ByteArrayInputStream(bytes)).use { readLimitedBytes(it, MAX_SAMPLE_BYTES) }
        } else {
            bytes
        }
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(decoded, 0, decoded.size, options)
    return options.outWidth.takeIf {
        options.outMimeType in SUPPORTED_IMAGE_TYPES && it == options.outHeight && it in SUPPORTED_TILE_SIZES
    }
}

private fun readLimitedBytes(
    input: InputStream,
    limit: Int,
): ByteArray {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        require(output.size() + count <= limit)
        output.write(buffer, 0, count)
    }
    return output.toByteArray()
}

private val SUPPORTED_TILE_SIZES = setOf(256, 512)
private val SUPPORTED_IMAGE_TYPES = setOf("image/png", "image/jpeg", "image/webp")
