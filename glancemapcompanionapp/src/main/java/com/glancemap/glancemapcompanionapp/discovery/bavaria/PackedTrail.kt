package com.glancemap.glancemapcompanionapp.discovery.bavaria

import java.io.ByteArrayOutputStream

/** A trail as the bytes that are written to the file: whole metres, as the steps from point to point. */
internal class PackedTrail(
    trail: BavariaTrail,
) {
    val area: GridBox = trail.lines.map { it.area() }.reduce(GridBox::around)
    val isLong = maxOf(area.east - area.west, area.north - area.south) > LONG_TRAIL_METERS

    /** Neighbours in this order are mostly neighbours on the ground: the bits of both coordinates take turns. */
    val place: Long =
        run {
            val column = (area.west + area.east) / 2 / PLACE_METERS
            val row = (area.south + area.north) / 2 / PLACE_METERS
            (0 until PLACE_BITS).sumOf { bit ->
                (((column shr bit) and 1).toLong() shl (2 * bit)) + (((row shr bit) and 1).toLong() shl (2 * bit + 1))
            }
        }
    val bytes: ByteArray = PackedWriter().apply { trail(trail, area) }.sized()
}

private fun PlanarLine.area() =
    GridBox(
        easts.min().toInt(),
        norths.min().toInt(),
        easts.max().toInt() + 1,
        norths.max().toInt() + 1,
    )

private class PackedWriter {
    private val output = ByteArrayOutputStream()

    fun trail(
        trail: BavariaTrail,
        area: GridBox,
    ) {
        listOf(area.west, area.south, area.east - area.west, area.north - area.south).forEach(::number)
        number(trail.id)
        number(if (trail.longDistance) 1 else 0)
        number(trail.lengthMeters)
        text(trail.name)
        text(trail.region)
        number(trail.lines.size)
        trail.lines.forEach(::line)
    }

    /** The bytes after their count, so that a reader can step over them. */
    fun sized(): ByteArray {
        val trail = output.toByteArray()
        output.reset()
        number(trail.size)
        output.write(trail)
        return output.toByteArray()
    }

    private fun line(line: PlanarLine) {
        number(line.size)
        var east = 0
        var north = 0
        for (index in 0 until line.size) {
            val nextEast = Math.round(line.easts[index]).toInt()
            val nextNorth = Math.round(line.norths[index]).toInt()
            signed(nextEast - east)
            signed(nextNorth - north)
            east = nextEast
            north = nextNorth
        }
    }

    private fun text(text: String) {
        val bytes = text.toByteArray()
        number(bytes.size)
        output.write(bytes)
    }

    private fun signed(value: Int) = number((value shl 1) xor (value shr SIGN_SHIFT))

    private fun number(value: Int) {
        var left = value
        while (left and NUMBER_BITS.inv() != 0) {
            output.write((left and NUMBER_BITS) or MORE)
            left = left ushr BITS_PER_BYTE
        }
        output.write(left)
    }
}

/** Reads trails from an unpacked block. A damaged block fails as an index out of its bytes. */
internal class PackedReader(
    private val bytes: ByteArray,
) {
    private var at = 0
    val hasMore get() = at < bytes.size

    /** The next trail, or null when its area is not [wanted]. */
    fun trail(wanted: (GridBox) -> Boolean): BavariaTrail? {
        val end = number() + at
        val west = number()
        val south = number()
        val area = GridBox(west, south, west + number(), south + number())
        val trail = if (wanted(area)) trail() else null
        at = end
        return trail
    }

    private fun trail() =
        BavariaTrail(
            id = number(),
            longDistance = number() == 1,
            lengthMeters = number(),
            name = text(),
            region = text(),
            lines = List(number()) { line() },
        )

    private fun line(): PlanarLine {
        val size = number()
        val easts = DoubleArray(size)
        val norths = DoubleArray(size)
        var east = 0
        var north = 0
        for (index in 0 until size) {
            east += signed()
            north += signed()
            easts[index] = east.toDouble()
            norths[index] = north.toDouble()
        }
        return PlanarLine(easts, norths)
    }

    private fun text(): String {
        val size = number()
        return String(bytes, at, size).also { at += size }
    }

    private fun signed(): Int = number().let { (it ushr 1) xor -(it and 1) }

    private fun number(): Int {
        var value = 0
        var shift = 0
        while (true) {
            val next = bytes[at++].toInt()
            value = value or ((next and NUMBER_BITS) shl shift)
            if (next >= 0) return value
            shift += BITS_PER_BYTE
        }
    }
}

private const val LONG_TRAIL_METERS = 25_000
private const val PLACE_METERS = 2_000
private const val PLACE_BITS = 12
private const val SIGN_SHIFT = 31
private const val NUMBER_BITS = 0x7F
private const val MORE = 0x80
private const val BITS_PER_BYTE = 7
