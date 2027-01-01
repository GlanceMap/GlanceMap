package com.glancemap.glancemapcompanionapp.map.conditions

import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.DataFormatException
import java.util.zip.Inflater

/** The whole composite at one resolution, cut into square blocks that can be read on their own. */
internal class OperaRadarLevel(
    val width: Int,
    val height: Int,
    val blockSize: Int,
    val samples: Int,
    private val offsets: LongArray,
    private val lengths: LongArray,
) {
    val metersPerCell: Double get() = OperaRadarGrid.WIDTH_METERS / width
    private val blocksAcross = (width + blockSize - 1) / blockSize

    fun blockAt(
        column: Int,
        row: Int,
    ): Int = row / blockSize * blocksAcross + column / blockSize

    /** The bytes of the file that hold [block]; null for one the file leaves out as empty. */
    fun bytesOf(block: Int): LongRange? {
        val start = offsets[block]
        return lengths[block].takeIf { it > 0L }?.let { start until start + it }
    }
}

/**
 * Reads the layout of the composite, a cloud-optimised GeoTIFF: its first [OPERA_HEADER_BYTES] bytes list every
 * resolution, finest first, and where each block is. Anything but the layout OPERA publishes is refused.
 */
internal fun parseOperaRadarLevels(header: ByteArray): List<OperaRadarLevel> =
    runCatching {
        val file = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        requireOpera(file.getShort(0).toInt() == LITTLE_ENDIAN_MARK && file.getShort(2).toInt() == TIFF_VERSION)
        val levels = mutableListOf<OperaRadarLevel>()
        var directory = file.getInt(4)
        while (directory != 0) {
            requireOpera(levels.size < MAX_LEVELS)
            val entries = file.getShort(directory).toInt()
            levels += operaLevel(TiffDirectory(file, directory + 2, entries))
            directory = file.getInt(directory + 2 + entries * TIFF_ENTRY_BYTES)
        }
        requireOpera(levels.isNotEmpty())
        levels
    }.getOrElse { throw IOException("Unknown radar file layout", it) }

private fun operaLevel(tags: TiffDirectory): OperaRadarLevel {
    val width = tags.number(TAG_WIDTH)
    val height = tags.number(TAG_HEIGHT)
    val block = tags.number(TAG_BLOCK_WIDTH)
    val samples = tags.number(TAG_SAMPLES)
    requireOpera(width in 1..MAX_CELLS && height in 1..MAX_CELLS && block in 1..MAX_BLOCK_CELLS && samples in 1..4)
    requireOpera(tags.number(TAG_BLOCK_HEIGHT) == block && tags.number(TAG_PLANES) == 1)
    requireOpera(tags.number(TAG_COMPRESSION) == DEFLATE && tags.number(TAG_PREDICTOR, default = 1) == 1)
    requireOpera(tags.number(TAG_BITS) == Float.SIZE_BITS && tags.number(TAG_FORMAT) == FLOATING_POINT)
    val offsets = tags.numbers(TAG_BLOCK_OFFSETS)
    val lengths = tags.numbers(TAG_BLOCK_LENGTHS)
    val blocks = ((width + block - 1) / block) * ((height + block - 1) / block)
    requireOpera(offsets.size == blocks && lengths.size == blocks && lengths.all { it <= MAX_BLOCK_BYTES })
    return OperaRadarLevel(width, height, block, samples, offsets, lengths)
}

private class TiffDirectory(
    private val file: ByteBuffer,
    start: Int,
    count: Int,
) {
    private val entries = (0 until count).map { start + it * TIFF_ENTRY_BYTES }.associateBy { short(it) }

    private fun short(at: Int): Int = file.getShort(at).toInt() and 0xFFFF

    fun number(
        tag: Int,
        default: Int? = null,
    ): Int {
        if (tag !in entries && default != null) return default
        return numbers(tag).firstOrNull()?.toInt() ?: throw IOException("Unknown radar file layout")
    }

    fun numbers(tag: Int): LongArray {
        val entry = entries[tag] ?: throw IOException("Unknown radar file layout")
        val bytes =
            when (short(entry + 2)) {
                TYPE_SHORT -> Short.SIZE_BYTES
                TYPE_LONG -> Int.SIZE_BYTES
                else -> throw IOException("Unknown radar file layout")
            }
        val count = file.getInt(entry + 4)
        requireOpera(count in 1..MAX_BLOCKS)
        val start = if (count * bytes <= Int.SIZE_BYTES) entry + 8 else file.getInt(entry + 8)
        return LongArray(count) { index ->
            val at = start + index * bytes
            if (bytes == Short.SIZE_BYTES) short(at).toLong() else file.getInt(at).toLong() and 0xFFFF_FFFFL
        }
    }
}

/**
 * One block as a byte per cell: [RADAR_NONE] where no radar sees, [RADAR_DRY] where one sees no rain, otherwise the
 * echo in dBZ. The file's second value, a quality estimate, is left out.
 */
internal fun decodeOperaRadarBlock(
    compressed: ByteArray,
    level: OperaRadarLevel,
): ByteArray {
    val cellBytes = level.samples * Float.SIZE_BYTES
    val values = ByteArray(level.blockSize * level.blockSize * cellBytes)
    val inflater = Inflater()
    try {
        inflater.setInput(compressed)
        var filled = 0
        while (filled < values.size && !inflater.finished()) {
            val count = inflater.inflate(values, filled, values.size - filled)
            if (count == 0) break
            filled += count
        }
        requireOpera(filled == values.size)
    } catch (error: DataFormatException) {
        throw IOException("Unreadable radar block", error)
    } finally {
        inflater.end()
    }
    val floats = ByteBuffer.wrap(values).order(ByteOrder.LITTLE_ENDIAN)
    return ByteArray(level.blockSize * level.blockSize) { radarCell(floats.getFloat(it * cellBytes)) }
}

internal fun radarCell(dbz: Float): Byte =
    when {
        // The file marks a dry cell with NaN, and one that no radar sees with a very large negative number.
        dbz.isNaN() -> RADAR_DRY
        dbz <= NO_RADAR_BELOW -> RADAR_NONE
        dbz < MIN_SHOWN_DBZ -> RADAR_DRY
        else -> dbz.toInt().coerceAtMost(Byte.MAX_VALUE.toInt()).toByte()
    }

internal const val RADAR_NONE: Byte = 0
internal const val RADAR_DRY: Byte = 1

/** Fainter echoes are mostly not rain: insects, dust and the ground. */
internal const val MIN_SHOWN_DBZ = 10f
private const val NO_RADAR_BELOW = -1_000f

/** The lists of blocks end within the first 6 KB. */
internal const val OPERA_HEADER_BYTES = 16_384

private fun requireOpera(known: Boolean) {
    if (!known) throw IOException("Unknown radar file layout")
}

private const val LITTLE_ENDIAN_MARK = 0x4949
private const val TIFF_VERSION = 42
private const val TIFF_ENTRY_BYTES = 12
private const val TYPE_SHORT = 3
private const val TYPE_LONG = 4
private const val TAG_WIDTH = 256
private const val TAG_HEIGHT = 257
private const val TAG_BITS = 258
private const val TAG_COMPRESSION = 259
private const val TAG_SAMPLES = 277
private const val TAG_PLANES = 284
private const val TAG_PREDICTOR = 317
private const val TAG_BLOCK_WIDTH = 322
private const val TAG_BLOCK_HEIGHT = 323
private const val TAG_BLOCK_OFFSETS = 324
private const val TAG_BLOCK_LENGTHS = 325
private const val TAG_FORMAT = 339
private const val DEFLATE = 8
private const val FLOATING_POINT = 3
private const val MAX_LEVELS = 8
private const val MAX_CELLS = 10_000
private const val MAX_BLOCK_CELLS = 1_024
private const val MAX_BLOCKS = 1_024
private const val MAX_BLOCK_BYTES = 4L * 1024 * 1024
