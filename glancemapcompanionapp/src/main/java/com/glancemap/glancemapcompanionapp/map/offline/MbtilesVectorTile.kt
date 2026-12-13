package com.glancemap.glancemapcompanionapp.map.offline

import java.io.ByteArrayInputStream
import java.util.zip.GZIPInputStream

/** Check the vector-tile envelope and required layer fields before handing a sample to native code. */
internal fun validMbtilesVectorTile(bytes: ByteArray): Boolean =
    runCatching {
        val decoded =
            if (bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) {
                GZIPInputStream(ByteArrayInputStream(bytes)).use { readLimitedMbtilesBytes(it, MAX_VECTOR_BYTES) }
            } else {
                bytes
            }
        if (decoded.isEmpty()) return@runCatching true
        val reader = MbtilesProtoReader(decoded, 0, decoded.size)
        var layers = 0
        while (reader.hasRemaining()) {
            val field = reader.next()
            if (field.number == 3) {
                require(field.wire == 2 && validMbtilesLayer(decoded, field.start, field.end))
                layers++
            }
        }
        layers > 0
    }.getOrDefault(false)

private fun validMbtilesLayer(
    bytes: ByteArray,
    start: Int,
    end: Int,
): Boolean {
    val reader = MbtilesProtoReader(bytes, start, end)
    var hasName = false
    var hasVersion = false
    while (reader.hasRemaining()) {
        val field = reader.next()
        when (field.number) {
            1 -> {
                require(field.wire == 2)
                hasName = bytes.copyOfRange(field.start, field.end).toString(Charsets.UTF_8).isNotBlank()
            }
            15 -> {
                require(field.wire == 0)
                hasVersion = field.integer == 1L || field.integer == 2L
            }
            2, 4 -> {
                require(field.wire == 2)
                val nested = MbtilesProtoReader(bytes, field.start, field.end)
                while (nested.hasRemaining()) {
                    nested.next()
                }
            }
        }
    }
    return hasName && hasVersion
}

internal data class MbtilesProtoField(
    val number: Int,
    val wire: Int,
    val start: Int,
    val end: Int,
    val integer: Long? = null,
)

internal class MbtilesProtoReader(
    private val bytes: ByteArray,
    private var position: Int,
    private val limit: Int,
) {
    fun hasRemaining(): Boolean = position < limit

    fun next(): MbtilesProtoField {
        val key = readVarint()
        require(key in 1..0xffff_ffffL && key ushr 3 != 0L)
        val number = (key ushr 3).toInt()
        val wire = (key and 7).toInt()
        val start = position
        val integer = if (wire == 0) readVarint() else null
        val length =
            when (wire) {
                0 -> 0
                1 -> 8
                2 -> readVarint().also { require(it <= Int.MAX_VALUE) }.toInt()
                5 -> 4
                else -> error("Unsupported protobuf wire type")
            }
        val payloadStart = if (wire == 2) position else start
        require(length >= 0 && length <= limit - position)
        position += length
        return MbtilesProtoField(number, wire, payloadStart, position, integer)
    }

    private fun readVarint(): Long {
        var value = 0L
        for (index in 0 until 10) {
            require(position < limit)
            val next = bytes[position++].toInt() and 0xff
            require(index != 9 || next <= 1)
            value = value or ((next and 0x7f).toLong() shl (index * 7))
            if (next and 0x80 == 0) return value
        }
        error("Invalid protobuf varint")
    }
}

private const val MAX_VECTOR_BYTES = 16 * 1024 * 1024
