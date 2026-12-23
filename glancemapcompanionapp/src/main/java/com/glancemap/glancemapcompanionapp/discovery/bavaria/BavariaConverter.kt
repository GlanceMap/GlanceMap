package com.glancemap.glancemapcompanionapp.discovery.bavaria

import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.CRC32
import java.util.zip.CheckedInputStream
import java.util.zip.ZipFile

/** The three layers of the published file, with a table and a shape file each. */
private enum class BavariaLayer(
    val file: String,
    val longDistance: Boolean,
    val hasRegion: Boolean = true,
) {
    LONG_DISTANCE("Fernwanderwege", longDistance = true, hasRegion = false),
    REGIONAL("Wanderwege", longDistance = false),
    LOCAL("Oertliche_Wanderwege", longDistance = false),
}

/**
 * Turns the published ZIP into the file the app searches. The ZIP is read as a stream, one trail at a time, so only the
 * packed result is in memory. [checkpoint] is called often, with the share that is done, and may throw to stop.
 */
internal class BavariaConverter(
    private val checkpoint: (share: Float) -> Unit,
) {
    fun convert(
        archive: File,
        target: File,
        publishedAt: Long,
    ): Int {
        val trails =
            ZipFile(archive).use { zip ->
                val sizes = BavariaLayer.entries.map { zip.sizeOf(it.file + "/" + it.file + SHAPES) }
                BavariaLayer.entries.flatMapIndexed { index, layer ->
                    val before = sizes.take(index).sum().toFloat() / sizes.sum()
                    val share = sizes[index].toFloat() / sizes.sum()
                    zip.trailsOf(layer) { checkpoint(before + share * it) }
                }
            }
        checkFile(trails.isNotEmpty()) { "no trails" }
        BavariaTrailFile.write(target, trails, publishedAt)
        return trails.size
    }

    private fun ZipFile.trailsOf(
        layer: BavariaLayer,
        progress: (Float) -> Unit,
    ): List<PackedTrail> {
        val path = layer.file + "/" + layer.file
        checkFile(UTF_8 == text(path + ENCODING)) { "text encoding" }
        checkFile(GRID in text(path + PROJECTION)) { "projection" }
        val fields = listOfNotNull(ID, NAME, REGION.takeIf { layer.hasRegion }).toSet()
        val rows = read(path + TABLE) { readShapeTable(it.buffered(READ_BYTES), fields) }
        val lastRow = rows.withIndex().associate { (index, row) -> row.getValue(ID) to index }
        val pieces = mutableMapOf<String, MutableList<PlanarLine>>()
        val trails = mutableListOf<PackedTrail>()
        read(path + SHAPES) { input ->
            val shapes = ShapeLineReader(input.buffered(READ_BYTES))
            rows.forEachIndexed { index, row ->
                val id = row.getValue(ID)
                if (row.isNetwork()) shapes.skip() else pieces.getOrPut(id, ::mutableListOf) += shapes.next()
                val whole = if (lastRow[id] == index) pieces.remove(id) else null
                whole?.let { row.trail(layer, it) }?.let { trails += PackedTrail(it) }
                if (index % CHECK_EVERY == 0) progress(index.toFloat() / rows.size)
            }
        }
        return trails
    }

    private fun ShapeRow.trail(
        layer: BavariaLayer,
        pieces: List<PlanarLine>,
    ): BavariaTrail? {
        val number = getValue(ID).toIntOrNull()
        if (pieces.isEmpty() || number == null || number < 0) return null
        val walk = joinPieces(pieces)
        return BavariaTrail(
            id = number,
            name = getValue(NAME),
            region = this[REGION].orEmpty(),
            longDistance = layer.longDistance,
            lengthMeters = walk.lines.sumOf { it.lengthMeters }.toInt(),
            lines = walk.lines.map { it.simplified(KEPT_ERROR_METERS) },
        ).takeUnless { walk.isNetwork() || walk.lines.isEmpty() }
    }

    private fun ZipFile.sizeOf(name: String): Long {
        val size = getEntry(name)?.size ?: -1
        checkFile(size in 1..MAX_ENTRY_BYTES) { "entry" }
        return size
    }

    /** Stops at the size the entry says it has, so a ZIP cannot unpack without end, and checks the whole of it. */
    private fun <T> ZipFile.read(
        name: String,
        use: (InputStream) -> T,
    ): T {
        val size = sizeOf(name)
        val entry = getEntry(name)
        return CheckedInputStream(LimitedInput(getInputStream(entry), size), CRC32()).use { input ->
            val result = use(input)
            val rest = ByteArray(READ_BYTES)
            while (input.read(rest) > 0) Unit
            checkFile(input.checksum.value == entry.crc) { "checksum" }
            result
        }
    }

    private fun ZipFile.text(name: String): String {
        checkFile(sizeOf(name) <= MAX_TEXT_BYTES) { "text size" }
        return read(name) { it.readBytes().toString(Charsets.US_ASCII).trim() }
    }

    private companion object {
        const val SHAPES = ".shp"
        const val TABLE = ".dbf"
        const val ENCODING = ".cpg"
        const val PROJECTION = ".prj"
        const val UTF_8 = "UTF-8"
        const val GRID = "ETRS_1989_UTM_Zone_32N"
        const val ID = "ID"
        const val NAME = "Name"
        const val REGION = "Region"
        const val MAX_ENTRY_BYTES = 400_000_000L
        const val MAX_TEXT_BYTES = 10_000L
        const val READ_BYTES = 65_536
        const val CHECK_EVERY = 50
        const val KEPT_ERROR_METERS = 4.0
    }
}

/**
 * All paths of a region or a town as one entry, which is no walk. They are named after the word for a network; the
 * count of junctions finds one that is not.
 */
internal fun ShapeRow.isNetwork(): Boolean = getValue("Name").contains("wegenetz", ignoreCase = true)

internal fun JoinedWalk.isNetwork(): Boolean = junctions > MAX_WALK_JUNCTIONS

private const val MAX_WALK_JUNCTIONS = 40

private class LimitedInput(
    input: InputStream,
    private var left: Long,
) : FilterInputStream(input) {
    override fun read(): Int = if (left <= 0) -1 else super.read().also { if (it >= 0) left-- }

    override fun read(
        bytes: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        if (left <= 0) return if (length == 0) 0 else -1
        return super.read(bytes, offset, minOf(length.toLong(), left).toInt()).also { if (it > 0) left -= it }
    }

    override fun skip(count: Long): Long = super.skip(minOf(count, left)).also { left -= it }

    @Throws(IOException::class)
    override fun markSupported() = false
}
