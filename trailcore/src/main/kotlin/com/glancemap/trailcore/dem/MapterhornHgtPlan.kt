package com.glancemap.trailcore.dem

import java.util.Locale
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

/**
 * The two offline elevation sizes. Both are built from Mapterhorn: Standard samples zoom 10 into a 3″ grid
 * (1201 × 1201), Detailed samples zoom 11 into a 1″ grid (3601 × 3601). Zoom 11 differs from zoom 12 by only
 * 1–2 m RMSE once resampled to 1″, at a quarter of the requests.
 */
enum class HgtResolution(
    val samplesPerSide: Int,
    val mapterhornZoom: Int,
) {
    STANDARD(samplesPerSide = 1201, mapterhornZoom = 10),
    DETAILED(samplesPerSide = 3601, mapterhornZoom = 11),
}

/**
 * The phone's Fine elevation level keeps Mapterhorn's zoom-12 tiles as they are (about 13 m per pixel at 45°N)
 * instead of converting them to HGT.
 */
const val MAPTERHORN_FINE_ZOOM = 12

private const val MERCATOR_LIMIT = 85.05112878

/** Global pixel x of a longitude, shifted so that pixel centres sit on whole numbers. */
internal fun mapterhornPixelX(
    longitude: Double,
    worldPixels: Int,
): Double = ((longitude + 180.0) / 360.0 * worldPixels - 0.5).coerceIn(0.0, (worldPixels - 1).toDouble())

/** Global pixel y of a latitude, shifted like [mapterhornPixelX]. */
internal fun mapterhornPixelY(
    latitude: Double,
    worldPixels: Int,
): Double {
    val radians = latitude.coerceIn(-MERCATOR_LIMIT, MERCATOR_LIMIT) * PI / 180.0
    val pixel = (1.0 - ln(tan(PI / 4.0 + radians / 2.0)) / PI) / 2.0 * worldPixels - 0.5
    return pixel.coerceIn(0.0, (worldPixels - 1).toDouble())
}

/** A 1° HGT tile such as `N45E006`, named after its south-west corner. */
data class HgtTileId(
    val southLatitude: Int,
    val westLongitude: Int,
) {
    val name: String
        get() =
            String.format(
                Locale.ROOT,
                "%s%02d%s%03d",
                if (southLatitude < 0) "S" else "N",
                kotlin.math.abs(southLatitude),
                if (westLongitude < 0) "W" else "E",
                kotlin.math.abs(westLongitude),
            )

    companion object {
        private val PATTERN = Regex("""([NS])(\d{2})([EW])(\d{3})""")

        fun parse(name: String): HgtTileId? {
            val match = PATTERN.matchEntire(name.uppercase(Locale.ROOT)) ?: return null
            val groups = match.groupValues
            val latitude = groups[2].toInt() * if (groups[1] == "S") -1 else 1
            val longitude = groups[4].toInt() * if (groups[3] == "W") -1 else 1
            return HgtTileId(latitude, longitude).takeIf { latitude in -90..89 && longitude in -180..179 }
        }
    }
}

/**
 * Where each HGT sample of one 1° tile falls in the Mapterhorn pixel grid, and which Mapterhorn tiles cover it.
 *
 * HGT rows run north to south and columns west to east; the outer rows and columns lie on the tile's edges, shared
 * with the neighbouring tiles. Pixel coordinates are global at [zoom] and centred (pixel `i` covers `i..i+1`, so its
 * centre is `i + 0.5`); bilinear sampling needs the pixel to the right and below too, so those tiles are included.
 */
class MapterhornHgtPlan(
    val tile: HgtTileId,
    val resolution: HgtResolution,
    /** The Mapterhorn zoom sampled; finer than the resolution's own when the tiles were downloaded for Fine. */
    val zoom: Int = resolution.mapterhornZoom,
) {
    val samplesPerSide: Int = resolution.samplesPerSide
    private val worldPixels: Int = MAPTERHORN_TILE_SIZE shl zoom

    /** Global pixel x of each column, already shifted so pixel centres sit on whole numbers. */
    val columnPixels: DoubleArray =
        DoubleArray(samplesPerSide) { column ->
            val longitude = tile.westLongitude + column.toDouble() / (samplesPerSide - 1)
            mapterhornPixelX(longitude, worldPixels)
        }

    /** Global pixel y of each row, north first. */
    val rowPixels: DoubleArray =
        DoubleArray(samplesPerSide) { row ->
            val latitude = (tile.southLatitude + 1) - row.toDouble() / (samplesPerSide - 1)
            mapterhornPixelY(latitude, worldPixels)
        }

    val tileXRange: IntRange = tileRange(columnPixels)
    val tileYRange: IntRange = tileRange(rowPixels)

    /** Every Mapterhorn tile the conversion reads, north row first. */
    val tiles: List<MapterhornTileId> =
        tileYRange.flatMap { y -> tileXRange.map { x -> MapterhornTileId(zoom, x, y) } }

    private fun tileRange(pixels: DoubleArray): IntRange {
        val first = floor(pixels.min()).toInt()
        val last = minOf(floor(pixels.max()).toInt() + 1, worldPixels - 1)
        return (first / MAPTERHORN_TILE_SIZE)..(last / MAPTERHORN_TILE_SIZE)
    }

    companion object {
        fun of(
            tileName: String,
            resolution: HgtResolution,
            zoom: Int = resolution.mapterhornZoom,
        ): MapterhornHgtPlan? = HgtTileId.parse(tileName)?.let { MapterhornHgtPlan(it, resolution, zoom) }
    }
}
