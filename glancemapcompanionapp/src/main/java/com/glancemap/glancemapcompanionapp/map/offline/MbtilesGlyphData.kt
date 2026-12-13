package com.glancemap.glancemapcompanionapp.map.offline

import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.GZIPInputStream

internal fun validMbtilesGlyphFile(file: File): Boolean =
    runCatching {
        require(file.isFile && file.length() in 1..MAX_GLYPH_BYTES)
        val source = file.readBytes()
        val bytes =
            if (source.size >= 2 && source[0] == 0x1f.toByte() && source[1] == 0x8b.toByte()) {
                GZIPInputStream(ByteArrayInputStream(source)).use { readLimitedMbtilesBytes(it, MAX_GLYPH_BYTES) }
            } else {
                source
            }
        val reader = MbtilesProtoReader(bytes, 0, bytes.size)
        var glyphs = false
        while (reader.hasRemaining()) {
            val field = reader.next()
            if (field.number == 1) {
                require(field.wire == 2)
                glyphs = validMbtilesGlyphStack(bytes, field.start, field.end) || glyphs
            }
        }
        glyphs
    }.getOrDefault(false)

private fun validMbtilesGlyphStack(
    bytes: ByteArray,
    start: Int,
    end: Int,
): Boolean {
    val reader = MbtilesProtoReader(bytes, start, end)
    var found = false
    while (reader.hasRemaining()) {
        val field = reader.next()
        if (field.number == 3) {
            require(field.wire == 2)
            found = mbtilesGlyphHasLatinCode(bytes, field.start, field.end) || found
        }
    }
    return found
}

private fun mbtilesGlyphHasLatinCode(
    bytes: ByteArray,
    start: Int,
    end: Int,
): Boolean {
    val glyph = MbtilesProtoReader(bytes, start, end)
    val values = LongArray(8) { -1 }
    var bitmapSize = -1
    while (glyph.hasRemaining()) {
        val part = glyph.next()
        if (part.number in 1..7 && part.number != 2) {
            require(part.wire == 0)
            values[part.number] = requireNotNull(part.integer)
        } else if (part.number == 2) {
            require(part.wire == 2)
            bitmapSize = part.end - part.start
        }
    }
    val dimensionsValid = values[3] in 1..256 && values[4] in 1..256
    val metricsValid = values[1] in 0..255 && (5..7).all { values[it] >= 0 }
    val expectedSize = (values[3] + 6) * (values[4] + 6)
    return dimensionsValid && metricsValid && bitmapSize.toLong() == expectedSize
}

private const val MAX_GLYPH_BYTES = 4 * 1024 * 1024
