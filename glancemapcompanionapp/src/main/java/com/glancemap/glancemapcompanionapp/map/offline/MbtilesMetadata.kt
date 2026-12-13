package com.glancemap.glancemapcompanionapp.map.offline

import com.google.gson.JsonParser
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile

internal enum class MbtilesFormat {
    RASTER,
    VECTOR,
}

internal fun mbtilesFormat(value: String?): MbtilesFormat? =
    when (value?.lowercase()) {
        "png", "jpg", "jpeg", "webp" -> MbtilesFormat.RASTER
        "pbf" -> MbtilesFormat.VECTOR
        else -> null
    }

internal data class MbtilesMetadata(
    val format: MbtilesFormat,
    val attribution: String?,
    val tileSize: Int = 256,
    val bounds: MbtilesBounds? = null,
)

internal data class MbtilesBounds(
    val west: Double,
    val south: Double,
    val east: Double,
    val north: Double,
)

internal fun mbtilesMetadata(values: Map<String, String>): MbtilesMetadata? {
    val format = mbtilesFormat(values["format"]) ?: return null
    val bounds = values["bounds"]?.split(',')?.map { it.toDoubleOrNull() }
    val zoomAndScaleValid = validMbtilesZoomRange(values["minzoom"], values["maxzoom"]) && validScale(values["scale"])
    val boundsValid = bounds == null || validMbtilesBounds(bounds)
    return if (zoomAndScaleValid && boundsValid) {
        val coordinates = bounds?.map { requireNotNull(it) }
        val mapBounds = coordinates?.let { MbtilesBounds(it[0], it[1], it[2], it[3]) }
        MbtilesMetadata(format, values["attribution"], bounds = mapBounds)
    } else {
        null
    }
}

private fun validZoom(value: String?): Boolean = value == null || value.toIntOrNull()?.let { it in 0..30 } == true

internal fun validMbtilesZoomRange(
    minimum: String?,
    maximum: String?,
): Boolean {
    if (!validZoom(minimum) || !validZoom(maximum)) return false
    return minimum == null || maximum == null || minimum.toInt() <= maximum.toInt()
}

private fun validScale(value: String?): Boolean = value == null || value.toDoubleOrNull()?.let(::positiveFinite) == true

private fun positiveFinite(value: Double): Boolean = value.isFinite() && value > 0

private fun validMbtilesBounds(bounds: List<Double?>): Boolean {
    if (bounds.size != 4 || bounds.any { it == null || !it.isFinite() }) return false
    val coordinates = bounds.map { requireNotNull(it) }
    val longitudeValid = coordinates[0] in -180.0..180.0 && coordinates[2] in coordinates[0]..180.0
    val latitudeValid = coordinates[1] in -90.0..90.0 && coordinates[3] in coordinates[1]..90.0
    return longitudeValid && latitudeValid
}

internal fun mbtilesStyleCenter(styleJson: String): MbtilesBounds? =
    runCatching {
        val center = JsonParser.parseString(styleJson).asJsonObject.getAsJsonArray("center")
        require(center.size() >= 2)
        val longitude = center[0].asDouble
        val latitude = center[1].asDouble
        require(longitude in -180.0..180.0 && latitude in -90.0..90.0)
        MbtilesBounds(longitude, latitude, longitude, latitude)
    }.getOrNull()

internal fun readMbtilesStartBounds(file: File): MbtilesBounds? =
    if (file.name.endsWith(".zip", true)) {
        runCatching {
            ZipFile(file).use { zip ->
                val entry = requireNotNull(zip.getEntry("style.json"))
                require(entry.size in 1..MAX_STYLE_CENTER_BYTES)
                zip.getInputStream(entry).use { input ->
                    val content = readLimitedMbtilesBytes(input, MAX_STYLE_CENTER_BYTES.toInt())
                    mbtilesStyleCenter(content.toString(Charsets.UTF_8))
                }
            }
        }.getOrNull()
    } else {
        readMbtilesMetadata(file)?.bounds
    }

internal fun readLimitedMbtilesBytes(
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

private const val MAX_STYLE_CENTER_BYTES = 1_048_576L
