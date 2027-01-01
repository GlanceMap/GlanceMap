package com.glancemap.glancemapcompanionapp.discovery.bavaria

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** One row and shape of a made-up layer. */
internal class TestPiece(
    val id: String,
    val name: String,
    val line: PlanarLine,
    val region: String = "Gemeinde Beispiel",
)

internal fun planar(vararg points: Pair<Int, Int>) =
    PlanarLine(
        DoubleArray(points.size) { 600_000.0 + points[it].first },
        DoubleArray(points.size) { 5_300_000.0 + points[it].second },
    )

/** Writes a small ZIP laid out as the published one. */
internal fun bavariaArchive(
    file: File,
    longDistance: List<TestPiece> = emptyList(),
    regional: List<TestPiece> = emptyList(),
    local: List<TestPiece> = emptyList(),
    change: (name: String, bytes: ByteArray) -> ByteArray? = { _, bytes -> bytes },
): File {
    val layers = mapOf("Fernwanderwege" to longDistance, "Wanderwege" to regional, "Oertliche_Wanderwege" to local)
    val entries =
        layers.flatMap { (layer, pieces) ->
            val region = listOf("Region" to 40).filter { layer != "Fernwanderwege" }
            val fields = listOf("ID" to 18) + region + listOf("Name" to 60)
            listOf(
                "$layer/$layer.cpg" to "UTF-8".toByteArray(),
                "$layer/$layer.prj" to """PROJCS["ETRS_1989_UTM_Zone_32N"]""".toByteArray(),
                "$layer/$layer.dbf" to table(fields, pieces),
                "$layer/$layer.shp" to shapes(pieces.map { it.line }),
            )
        }
    ZipOutputStream(file.outputStream()).use { zip ->
        for ((name, bytes) in entries) {
            val changed = change(name, bytes) ?: continue
            zip.putNextEntry(ZipEntry(name))
            zip.write(changed)
        }
    }
    return file
}

internal fun table(
    fields: List<Pair<String, Int>>,
    pieces: List<TestPiece>,
): ByteArray {
    val rowBytes = 1 + fields.sumOf { it.second }
    val headBytes = 33 + 32 * fields.size
    val output = ByteArrayOutputStream()
    val sizes = little(32) { putInt(4, pieces.size).putShort(8, headBytes.toShort()).putShort(10, rowBytes.toShort()) }
    output.write(sizes)
    fields.forEach { (name, size) ->
        val column = name.toByteArray().copyOf(32)
        column[11] = 'C'.code.toByte()
        column[16] = size.toByte()
        output.write(column)
    }
    output.write(13)
    pieces.forEach { piece ->
        val values = mapOf("ID" to piece.id, "Region" to piece.region, "Name" to piece.name)
        output.write(' '.code)
        fields.forEach { (name, size) ->
            val text = values.getValue(name).toByteArray()
            output.write(text + ByteArray(size - text.size) { ' '.code.toByte() })
        }
    }
    return output.toByteArray()
}

internal fun shapes(lines: List<PlanarLine>): ByteArray {
    val output = ByteArrayOutputStream()
    output.write(little(100) { putInt(32, 3).order(ByteOrder.BIG_ENDIAN).putInt(0, 9994) })
    lines.forEachIndexed { index, line ->
        val content = 48 + 16 * line.size
        output.write(
            ByteBuffer
                .allocate(8)
                .putInt(index + 1)
                .putInt(content / 2)
                .array(),
        )
        output.write(
            little(content) {
                putInt(0, 3).putInt(36, 1).putInt(40, line.size)
                for (at in 0 until line.size) {
                    putDouble(48 + 16 * at, line.easts[at]).putDouble(56 + 16 * at, line.norths[at])
                }
            },
        )
    }
    return output.toByteArray()
}

private fun little(
    bytes: Int,
    fill: ByteBuffer.() -> Unit,
): ByteArray =
    ByteBuffer
        .allocate(bytes)
        .order(ByteOrder.LITTLE_ENDIAN)
        .apply(fill)
        .array()
