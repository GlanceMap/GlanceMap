package com.glancemap.glancemapcompanionapp.map.offline

import java.io.File

/** What an `.mbtiles` file holds, as far as the app can show it. */
internal sealed interface MbtilesContent {
    data class Raster(
        val metadata: MbtilesMetadata,
    ) : MbtilesContent

    /** Vector tiles, drawn with a bundled style chosen from the file's [layers]. */
    data class Vector(
        val metadata: MbtilesMetadata,
        val layers: List<String>,
    ) : MbtilesContent {
        val scheme: MbtilesVectorScheme
            get() = mbtilesVectorScheme(layers)
    }

    data object Invalid : MbtilesContent
}

internal data class MbtilesMetadata(
    val attribution: String?,
    val tileSize: Int = 256,
    val bounds: MbtilesBounds? = null,
    val minZoom: Int = 0,
) {
    /** The map zoom from which MapLibre, which counts in 512-pixel tiles, shows this file. */
    val minCameraZoom: Double
        get() = (minZoom - if (tileSize == 256) 1.0 else 0.0).coerceAtLeast(0.0)
}

internal data class MbtilesBounds(
    val west: Double,
    val south: Double,
    val east: Double,
    val north: Double,
) {
    fun isWholeWorld(): Boolean = east - west >= WHOLE_WORLD_DEGREES
}

private const val WHOLE_WORLD_DEGREES = 359.0

/** Why the map cannot be used, or null when it can. */
internal fun mbtilesError(file: File): PhoneOfflineMapError? =
    when (readMbtiles(file)) {
        is MbtilesContent.Raster, is MbtilesContent.Vector -> null
        MbtilesContent.Invalid -> PhoneOfflineMapError.INVALID
    }

internal fun isVectorMbtiles(values: Map<String, String>): Boolean =
    values["format"]?.trim()?.lowercase() in setOf("pbf", "mvt") ||
        values["json"]?.contains("\"vector_layers\"") == true

/** The raster metadata, or null when MapLibre could not use it. `bounds` is optional. */
internal fun rasterMbtilesMetadata(values: Map<String, String>): MbtilesMetadata? {
    val format = values["format"]?.trim()?.lowercase()
    return mbtilesMetadata(values).takeIf { format in RASTER_FORMATS }
}

/** What both kinds share: the declared zooms, scale and bounds, or null when one is unusable. */
internal fun mbtilesMetadata(values: Map<String, String>): MbtilesMetadata? {
    val bounds = values["bounds"]?.split(',')?.map { it.toDoubleOrNull() }
    val zoomAndScaleValid = validMbtilesZoomRange(values["minzoom"], values["maxzoom"]) && validScale(values["scale"])
    val boundsValid = bounds == null || validMbtilesBounds(bounds)
    return if (zoomAndScaleValid && boundsValid) {
        val coordinates = bounds?.map { requireNotNull(it) }
        val mapBounds = coordinates?.let { MbtilesBounds(it[0], it[1], it[2], it[3]) }
        MbtilesMetadata(values["attribution"], bounds = mapBounds)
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

private val RASTER_FORMATS = setOf("png", "jpg", "jpeg", "webp")
