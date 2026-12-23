package com.glancemap.glancemapcompanionapp.discovery.bavaria

import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** One record of a Shapefile's table: its fields by name. */
internal typealias ShapeRow = Map<String, String>

/** Reads a dBASE table of text in UTF-8. The file is untrusted, so every size in it is checked before it is used. */
internal fun readShapeTable(
    input: InputStream,
    fields: Set<String>,
): List<ShapeRow> {
    val head = input.exactly(TABLE_HEAD_BYTES)
    val count = head.getInt(4)
    val headBytes = head.getShort(8).toInt() and 0xFFFF
    val rowBytes = head.getShort(10).toInt() and 0xFFFF
    checkFile(count in 0..MAX_RECORDS && rowBytes in 1..MAX_ROW_BYTES) { "table size" }
    checkFile(headBytes > TABLE_HEAD_BYTES) { "table head" }
    val columns = tableColumns(input.exactly(headBytes - TABLE_HEAD_BYTES), rowBytes)
    checkFile(columns.map { it.name }.containsAll(fields)) { "table fields" }
    val wanted = columns.filter { it.name in fields }
    return List(count) {
        val row = input.exactly(rowBytes).array()
        wanted.associate { it.name to String(row, it.at, it.bytes, Charsets.UTF_8).trim() }
    }
}

private class TableColumn(
    val name: String,
    val at: Int,
    val bytes: Int,
)

private fun tableColumns(
    head: ByteBuffer,
    rowBytes: Int,
): List<TableColumn> {
    var at = 1
    val columns = mutableListOf<TableColumn>()
    while (head.remaining() >= COLUMN_BYTES && head.get(head.position()) != COLUMNS_END) {
        val column = ByteArray(COLUMN_BYTES).also(head::get)
        val name = String(column, 0, COLUMN_NAME_BYTES, Charsets.US_ASCII).substringBefore('\u0000')
        val bytes = column[COLUMN_LENGTH_AT].toInt() and 0xFF
        checkFile(at + bytes <= rowBytes) { "table column" }
        columns += TableColumn(name, at, bytes)
        at += bytes
    }
    return columns
}

/** Reads the lines of a polyline Shapefile one record at a time, in the order of the table's rows. */
internal class ShapeLineReader(
    private val input: InputStream,
) {
    init {
        val head = input.exactly(SHAPE_HEAD_BYTES)
        checkFile(head.order(ByteOrder.BIG_ENDIAN).getInt(0) == SHAPE_FILE_CODE) { "shape file" }
        checkFile(head.order(ByteOrder.LITTLE_ENDIAN).getInt(SHAPE_TYPE_AT) == POLYLINE) { "shape type" }
    }

    /** Skips the next record without reading its points. */
    fun skip() {
        var left = nextSize().toLong()
        while (left > 0) {
            val skipped = input.skip(left)
            // A stream may skip nothing before its end, so one byte is read to tell.
            if (skipped <= 0) input.exactly(1)
            left -= skipped.coerceAtLeast(1)
        }
    }

    /** The lines of the next record; none for an empty shape. */
    fun next(): List<PlanarLine> {
        val record = input.exactly(nextSize())
        val type = record.getInt(0)
        if (type == EMPTY_SHAPE) return emptyList()
        checkFile(type == POLYLINE && record.limit() >= POLYLINE_HEAD_BYTES) { "record type" }
        val parts = record.getInt(PART_COUNT_AT)
        val points = record.getInt(PART_COUNT_AT + Int.SIZE_BYTES)
        checkFile(parts in 1..MAX_PARTS && points in 2..MAX_POINTS) { "record counts" }
        val pointsAt = POLYLINE_HEAD_BYTES + Int.SIZE_BYTES * parts
        checkFile(record.limit().toLong() >= pointsAt + POINT_BYTES.toLong() * points) { "record length" }
        val starts = List(parts) { record.getInt(POLYLINE_HEAD_BYTES + Int.SIZE_BYTES * it) } + points
        checkFile(starts.first() == 0 && starts.zipWithNext().all { (from, to) -> to - from >= 2 }) { "record parts" }
        return starts.zipWithNext { from, to -> record.line(pointsAt + POINT_BYTES * from, to - from) }
    }

    private fun nextSize(): Int {
        val words = input.exactly(RECORD_HEAD_BYTES).order(ByteOrder.BIG_ENDIAN).getInt(Int.SIZE_BYTES)
        checkFile(words in 2..MAX_RECORD_BYTES / 2) { "record size" }
        return words * 2
    }
}

private fun ByteBuffer.line(
    at: Int,
    count: Int,
): PlanarLine {
    val easts = DoubleArray(count) { getDouble(at + POINT_BYTES * it) }
    val norths = DoubleArray(count) { getDouble(at + POINT_BYTES * it + Double.SIZE_BYTES) }
    checkFile(easts.all { it in GRID_EASTS } && norths.all { it in GRID_NORTHS }) { "coordinates" }
    return PlanarLine(easts, norths)
}

private fun InputStream.exactly(count: Int): ByteBuffer {
    val bytes = ByteArray(count)
    var read = 0
    while (read < count) {
        val more = read(bytes, read, count - read)
        checkFile(more > 0) { "early end" }
        read += more
    }
    return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
}

/** The file is not what it should be. [part] never holds anything read from it. */
internal class BavariaFileException(
    part: String,
) : IOException("Unexpected trail file: $part")

internal inline fun checkFile(
    good: Boolean,
    part: () -> String,
) {
    if (!good) throw BavariaFileException(part())
}

private const val TABLE_HEAD_BYTES = 32
private const val COLUMN_BYTES = 32
private const val COLUMN_NAME_BYTES = 11
private const val COLUMN_LENGTH_AT = 16
private const val COLUMNS_END: Byte = 13
private const val MAX_RECORDS = 200_000
private const val MAX_ROW_BYTES = 4_000

private const val SHAPE_HEAD_BYTES = 100
private const val SHAPE_FILE_CODE = 9994
private const val SHAPE_TYPE_AT = 32
private const val EMPTY_SHAPE = 0
private const val POLYLINE = 3
private const val RECORD_HEAD_BYTES = 8
private const val POLYLINE_HEAD_BYTES = 44
private const val PART_COUNT_AT = 36
private const val POINT_BYTES = 16
private const val MAX_PARTS = 10_000
private const val MAX_POINTS = 500_000
private const val MAX_RECORD_BYTES = 9_000_000

/** Generously around Bavaria, in metres of the grid. Also refuses values that are not numbers. */
private val GRID_EASTS = 300_000.0..1_100_000.0
private val GRID_NORTHS = 5_000_000.0..5_800_000.0
