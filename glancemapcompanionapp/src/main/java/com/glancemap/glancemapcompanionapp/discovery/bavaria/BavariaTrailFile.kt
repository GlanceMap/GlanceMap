package com.glancemap.glancemapcompanionapp.discovery.bavaria

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream

/** One trail as it is kept on the phone. */
internal class BavariaTrail(
    val id: Int,
    val name: String,
    val region: String,
    val longDistance: Boolean,
    /** Measured before the lines were simplified. */
    val lengthMeters: Int,
    /** One line when the trail is one walk. */
    val lines: List<PlanarLine>,
)

/** A box in metres of the grid. */
internal data class GridBox(
    val west: Int,
    val south: Int,
    val east: Int,
    val north: Int,
) {
    fun meets(other: GridBox) = west <= other.east && other.west <= east && south <= other.north && other.south <= north

    fun around(other: GridBox): GridBox {
        val low = minOf(west, other.west) to minOf(south, other.south)
        return GridBox(low.first, low.second, maxOf(east, other.east), maxOf(north, other.north))
    }
}

/**
 * The trails of Bavaria in one file: a table of blocks with the area of each, then the blocks, compressed on their own.
 * A search reads the table and the few blocks that touch its area.
 */
internal class BavariaTrailFile private constructor(
    private val file: File,
    private val blocks: List<Block>,
    val trailCount: Int,
    /** When the source last changed its file, in milliseconds. */
    val publishedAt: Long,
) {
    private class Block(
        val area: GridBox,
        val at: Long,
        val bytes: Int,
        val rawBytes: Int,
    )

    /** The trails whose surroundings meet [area]; the caller looks at their lines. */
    fun trailsNear(area: GridBox): List<BavariaTrail> {
        val near = blocks.filter { it.area.meets(area) }
        return near.flatMap { block -> readBlock(block) { it.meets(area) } }
    }

    fun trail(id: Int): BavariaTrail? =
        blocks.firstNotNullOfOrNull { block ->
            readBlock(block).firstOrNull { it.id == id }
        }

    private fun readBlock(
        block: Block,
        wanted: (GridBox) -> Boolean = { true },
    ): List<BavariaTrail> {
        val packed = ByteArray(block.bytes)
        RandomAccessFile(file, "r").use {
            it.seek(block.at)
            it.readFully(packed)
        }
        val raw = ByteArray(block.rawBytes)
        DataInputStream(InflaterInputStream(packed.inputStream())).use { it.readFully(raw) }
        val reader = PackedReader(raw)
        return buildList {
            while (reader.hasMore) reader.trail(wanted)?.let(::add)
        }
    }

    companion object {
        /** Null when there is no whole file of this version. */
        fun open(file: File): BavariaTrailFile? = runCatching { read(file) }.getOrNull()

        private fun read(file: File): BavariaTrailFile =
            DataInputStream(file.inputStream().buffered()).use { input ->
                check(input.readInt() == FILE_MARK && input.readInt() == FILE_VERSION)
                val table = ByteArray(input.readInt().also { check(it in 0..MAX_TABLE_BYTES) }).also(input::readFully)
                check(input.readLong() == table.checksum())
                val fields = DataInputStream(table.inputStream())
                val publishedAt = fields.readLong()
                val trailCount = fields.readInt()
                var at = HEAD_BYTES + table.size
                val blocks =
                    List(fields.readInt()) {
                        val area = GridBox(fields.readInt(), fields.readInt(), fields.readInt(), fields.readInt())
                        Block(area, at, fields.readInt(), fields.readInt()).also { block -> at += block.bytes }
                    }
                check(at == file.length())
                BavariaTrailFile(file, blocks, trailCount, publishedAt)
            }

        /** Writes the whole file. Nothing is in use before the caller has put it in its place. */
        fun write(
            file: File,
            trails: List<PackedTrail>,
            publishedAt: Long,
        ) {
            val blocks = trails.inBlocks()
            val packed = blocks.map { block -> block.packed() }
            val table = ByteArrayOutputStream()
            DataOutputStream(table).use { output ->
                output.writeLong(publishedAt)
                output.writeInt(trails.size)
                output.writeInt(blocks.size)
                blocks.zip(packed).forEach { (block, bytes) ->
                    val area = block.map { it.area }.reduce(GridBox::around)
                    listOf(area.west, area.south, area.east, area.north).forEach(output::writeInt)
                    output.writeInt(bytes.size)
                    output.writeInt(block.sumOf { it.bytes.size })
                }
            }
            FileOutputStream(file).use { stream ->
                val output = DataOutputStream(stream.buffered())
                output.writeInt(FILE_MARK)
                output.writeInt(FILE_VERSION)
                output.writeInt(table.size())
                output.write(table.toByteArray())
                output.writeLong(table.toByteArray().checksum())
                packed.forEach(output::write)
                output.flush()
                stream.fd.sync()
            }
        }

        /** Trails close to each other share a block. Long ones, which would widen every block, have their own. */
        private fun List<PackedTrail>.inBlocks(): List<List<PackedTrail>> {
            val blocks = mutableListOf<MutableList<PackedTrail>>()
            var bytes = 0
            sortedWith(compareBy({ it.isLong }, { it.place })).zipWithPrevious().forEach { (before, trail) ->
                if (before == null || before.isLong != trail.isLong || bytes >= BLOCK_BYTES) {
                    blocks += mutableListOf<PackedTrail>()
                    bytes = 0
                }
                blocks.last() += trail
                bytes += trail.bytes.size
            }
            return blocks
        }
    }
}

private fun List<PackedTrail>.zipWithPrevious() = mapIndexed { index, trail -> getOrNull(index - 1) to trail }

private fun List<PackedTrail>.packed(): ByteArray {
    val bytes = ByteArrayOutputStream()
    val deflater = Deflater(Deflater.BEST_COMPRESSION)
    DeflaterOutputStream(bytes, deflater).use { output -> forEach { output.write(it.bytes) } }
    deflater.end()
    return bytes.toByteArray()
}

private fun ByteArray.checksum() = CRC32().also { it.update(this) }.value

private const val FILE_MARK = 0x474D4254
private const val FILE_VERSION = 1

/** Mark, version, the table's size and its checksum. */
private const val HEAD_BYTES = 20L
private const val MAX_TABLE_BYTES = 4_000_000
private const val BLOCK_BYTES = 32_000
