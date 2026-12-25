package com.glancemap.glancemapcompanionapp.map.conditions

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.util.zip.DataFormatException
import java.util.zip.Inflater
import kotlin.math.abs

/**
 * Reads one of NASA's snow tiles into [SNOW_UNSEEN], [SNOW_NONE], [SNOW_SEEN] or [SNOW_WATER] per pixel. Cloud, bare
 * ground and water are all fully transparent there and differ only in the colour behind it. Android's own decoder may
 * drop that colour, so the palette is read here. Any other kind of PNG is refused rather than guessed at.
 */
internal fun readSnowPicture(
    png: ByteArray,
    size: Int = 256,
): ByteArray =
    try {
        val chunks = pngChunks(png)
        val header = chunks.named("IHDR")
        val expected =
            ByteBuffer
                .allocate(HEADER_BYTES)
                .putInt(size)
                .putInt(size)
                .put(PALETTE_FORMAT)
        if (!header.contentEquals(expected.array())) throw IOException("Unknown snow tile format")
        val meanings = snowMeanings(chunks.named("PLTE"), chunks.named("tRNS"))
        val pixels = unfiltered(inflated(chunks.filter { it.first == "IDAT" }.map { it.second }, size), size)
        ByteArray(pixels.size) { index -> meanings[pixels[index].toInt() and 0xFF] }
    } catch (error: DataFormatException) {
        throw IOException("Damaged snow tile", error)
    }

private fun List<Pair<String, ByteArray>>.named(name: String): ByteArray {
    val chunk = firstOrNull { it.first == name } ?: throw IOException("Unknown snow tile format")
    return chunk.second
}

private fun pngChunks(png: ByteArray): List<Pair<String, ByteArray>> {
    val chunks = mutableListOf<Pair<String, ByteArray>>()
    var at = PNG_SIGNATURE_BYTES
    while (at + CHUNK_FRAME_BYTES <= png.size) {
        val length = ByteBuffer.wrap(png, at, Int.SIZE_BYTES).int
        val start = at + 2 * Int.SIZE_BYTES
        if (length < 0 || length > png.size - at - CHUNK_FRAME_BYTES) throw IOException("Damaged snow tile")
        chunks += String(png, at + Int.SIZE_BYTES, Int.SIZE_BYTES, Charsets.US_ASCII) to
            png.copyOfRange(start, start + length)
        at += length + CHUNK_FRAME_BYTES
    }
    return chunks
}

/** The meaning of each palette colour, after NASA's key for the "Normalized Difference Snow Index". */
private fun snowMeanings(
    palette: ByteArray,
    alpha: ByteArray,
): ByteArray =
    ByteArray(PALETTE_SIZE) { index ->
        val at = index * 3
        val color = if (at + 2 < palette.size) palette.rgb(at) else null
        when {
            color == null -> SNOW_UNSEEN
            // A colour without an alpha entry is opaque, and only snow is drawn.
            index >= alpha.size || alpha[index] != 0.toByte() -> SNOW_SEEN
            color == NO_SNOW -> SNOW_NONE
            color == INLAND_WATER || color == OCEAN -> SNOW_WATER
            // Cloud, night, no picture, or no decision.
            else -> SNOW_UNSEEN
        }
    }

private fun ByteArray.rgb(at: Int): Int {
    val parts = (at..at + 2).map { this[it].toInt() and 0xFF }
    return parts.reduce { sum, part -> (sum shl 8) or part }
}

private fun inflated(
    parts: List<ByteArray>,
    size: Int,
): ByteArray {
    val packed = ByteArrayOutputStream().apply { parts.forEach(::write) }.toByteArray()
    val rows = ByteArray(size * (size + 1))
    val inflater = Inflater()
    try {
        inflater.setInput(packed)
        var filled = 0
        while (filled < rows.size) {
            val count = inflater.inflate(rows, filled, rows.size - filled)
            if (count == 0) throw IOException("Damaged snow tile")
            filled += count
        }
    } finally {
        inflater.end()
    }
    return rows
}

/** Undoes PNG's row filters for one byte per pixel. */
private fun unfiltered(
    rows: ByteArray,
    size: Int,
): ByteArray {
    val pixels = ByteArray(size * size)
    for (row in 0 until size) {
        val filter = rows[row * (size + 1)].toInt()
        for (column in 0 until size) {
            val at = row * size + column
            val left = if (column > 0) pixels[at - 1].toInt() and 0xFF else 0
            val up = if (row > 0) pixels[at - size].toInt() and 0xFF else 0
            val corner = if (row > 0 && column > 0) pixels[at - size - 1].toInt() and 0xFF else 0
            pixels[at] = (rows[row * (size + 1) + column + 1] + predicted(filter, left, up, corner)).toByte()
        }
    }
    return pixels
}

private fun predicted(
    filter: Int,
    left: Int,
    up: Int,
    corner: Int,
): Int =
    when (filter) {
        0 -> 0
        1 -> left
        2 -> up
        3 -> (left + up) / 2
        4 -> {
            val estimate = left + up - corner
            listOf(left, up, corner).minBy { abs(estimate - it) }
        }
        else -> throw IOException("Damaged snow tile")
    }

private const val NO_SNOW = 0x00FF00
private const val INLAND_WATER = 0x0000FF
private const val OCEAN = 0x232375

/** 8 bits per pixel, colours from a palette, standard packing, not interlaced. */
private val PALETTE_FORMAT = byteArrayOf(8, 3, 0, 0, 0)
private const val HEADER_BYTES = 13
private const val PALETTE_SIZE = 256
private const val PNG_SIGNATURE_BYTES = 8

/** Length, name and checksum. */
private const val CHUNK_FRAME_BYTES = 12
