package com.glancemap.trailcore.dem

/**
 * Mapterhorn elevation tiles: 512 px WebP images in Web Mercator, heights Terrarium-encoded. Tiles exist down to
 * zoom 12 everywhere and deeper where better data exists (zoom 16 to 17 in the Alps); beyond that the server answers
 * 404. Sea pixels carry 0 m.
 */
const val MAPTERHORN_TILE_URL = "https://tiles.mapterhorn.com/{z}/{x}/{y}.webp"
const val MAPTERHORN_TILE_SIZE = 512
const val MAPTERHORN_ATTRIBUTION_URL = "https://mapterhorn.com/attribution"

data class MapterhornTileId(
    val zoom: Int,
    val x: Int,
    val y: Int,
) {
    fun url(): String =
        MAPTERHORN_TILE_URL
            .replace("{z}", zoom.toString())
            .replace("{x}", x.toString())
            .replace("{y}", y.toString())

    /** The tile one zoom out that contains this one, or null at zoom 0. */
    fun parent(): MapterhornTileId? = if (zoom == 0) null else MapterhornTileId(zoom - 1, x shr 1, y shr 1)
}

/** Height in metres of one Terrarium pixel, or NaN for a transparent or all-zero (no data) pixel. */
fun terrariumHeight(argb: Int): Float {
    if ((argb ushr 24) == 0 || (argb and 0x00ffffff) == 0) return Float.NaN
    val red = (argb ushr 16) and 0xff
    val green = (argb ushr 8) and 0xff
    val blue = argb and 0xff
    return (red * 256.0 + green + blue / 256.0 - 32768.0).toFloat()
}

/** Heights of a decoded tile's ARGB pixels, row by row. */
fun terrariumHeights(argb: IntArray): FloatArray = FloatArray(argb.size) { index -> terrariumHeight(argb[index]) }
