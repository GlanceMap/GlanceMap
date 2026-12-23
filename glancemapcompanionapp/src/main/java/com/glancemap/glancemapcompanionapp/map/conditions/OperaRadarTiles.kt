package com.glancemap.glancemapcompanionapp.map.conditions

import android.graphics.Bitmap
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.Instant

/** Never resolved: [OperaRadarTiles] answers these requests itself from the European radar files. */
internal const val OPERA_TILE_HOST = "radar-europe.glancemap.invalid"

internal fun operaRadarTileTemplate(frame: Instant): String {
    val name = operaFrameName(frame)
    return "https://$OPERA_TILE_HOST/$name/{z}/{x}/{y}.png"
}

private val tilePath = Regex("""/(\d{8}T\d{4})/(\d{1,2})/(\d{1,5})/(\d{1,5})\.png""")

internal fun operaTilePath(path: String): Pair<Instant, RadarMapTile>? {
    val parts = tilePath.matchEntire(path)?.groupValues ?: return null
    val tile = RadarMapTile(parts[2].toInt(), parts[3].toInt(), parts[4].toInt())
    return operaFrameOf(parts[1])?.takeIf { tile.zoom <= MAX_TILE_ZOOM }?.let { it to tile }
}

/** The coarsest resolution that still has a cell for every pixel, or the finest one. */
internal fun List<OperaRadarLevel>.forPixelsOf(meters: Double): OperaRadarLevel {
    val fine = filter { it.metersPerCell <= meters }
    return fine.maxByOrNull { it.metersPerCell } ?: first()
}

/** The colours of one map tile; [block] gives a decoded block of [level], or null for one that is empty. */
internal fun operaTilePixels(
    tile: RadarMapTile,
    level: OperaRadarLevel,
    block: (Int) -> ByteArray?,
): IntArray {
    val pixels = IntArray(tile.size * tile.size)
    val meridians = Array(tile.size) { OperaRadarGrid.Meridian(tile.longitude(it)) }
    val metersPerRow = OperaRadarGrid.HEIGHT_METERS / level.height
    val known = mutableMapOf<Int, ByteArray?>()
    for (row in 0 until tile.size) {
        val parallel = OperaRadarGrid.Parallel(tile.latitude(row))
        for (column in 0 until tile.size) {
            val east = parallel.east(meridians[column])
            val south = parallel.south(meridians[column])
            if (!OperaRadarGrid.contains(east, south)) continue
            val cellColumn = (east / level.metersPerCell).toInt().coerceAtMost(level.width - 1)
            val cellRow = (south / metersPerRow).toInt().coerceAtMost(level.height - 1)
            val index = level.blockAt(cellColumn, cellRow)
            val cells = known.getOrPut(index) { block(index) }
            val inBlock = cellRow % level.blockSize * level.blockSize + cellColumn % level.blockSize
            pixels[row * tile.size + column] = radarColor(cells?.get(inBlock) ?: RADAR_NONE)
        }
    }
    return pixels
}

/** The US radar's reflectivity colours, in steps of 5 dBZ; light grey where no radar sees, clear where it is dry. */
internal fun radarColor(cell: Byte): Int =
    when (cell) {
        RADAR_NONE -> NO_RADAR_COLOR
        RADAR_DRY -> 0
        else -> echoColors[((cell - MIN_SHOWN_DBZ.toInt()) / 5).coerceIn(echoColors.indices)]
    }

internal const val NO_RADAR_COLOR = 0x60808080

private val echoColors =
    longArrayOf(
        0xFF01A0F6,
        0xFF0000F6,
        0xFF00FF00,
        0xFF00C800,
        0xFF009000,
        0xFFFFFF00,
        0xFFE7C000,
        0xFFFF9000,
        0xFFFF0000,
        0xFFD60000,
        0xFFC00000,
        0xFFFF00FF,
        0xFF9955C9,
        0xFFFFFFFF,
    ).map(Long::toInt)

/**
 * Answers MapLibre's European radar requests: reads the parts of the composite a tile needs through the same client
 * and returns them as a coloured PNG. The parts are kept in memory, so neighbouring tiles share them.
 */
internal object OperaRadarTiles : Interceptor {
    private val levels = recent<Instant, List<OperaRadarLevel>>(KEPT_FRAMES)
    private val blocks = recent<Triple<Instant, Int, Int>, ByteArray>(KEPT_BLOCKS)

    override fun intercept(chain: Interceptor.Chain): Response {
        val url = chain.request().url
        if (url.host != OPERA_TILE_HOST) return chain.proceed(chain.request())
        return answer(chain, operaTilePath(url.encodedPath)?.let { (frame, tile) -> tilePng(chain, frame, tile) })
    }

    private fun tilePng(
        chain: Interceptor.Chain,
        frame: Instant,
        tile: RadarMapTile,
    ): ByteArray {
        val level = levels(chain, frame).forPixelsOf(tile.metersPerPixel)
        val pixels = operaTilePixels(tile, level) { block(chain, frame, level, it) }
        return pngOf(pixels, tile.size)
    }

    /** One download at a time, so that tiles asking for the same part wait for it instead of repeating it. */
    @Synchronized
    private fun levels(
        chain: Interceptor.Chain,
        frame: Instant,
    ): List<OperaRadarLevel> {
        val header = 0L until OPERA_HEADER_BYTES
        return levels.getOrPut(frame) { parseOperaRadarLevels(download(chain, frame, header)) }
    }

    @Synchronized
    private fun block(
        chain: Interceptor.Chain,
        frame: Instant,
        level: OperaRadarLevel,
        index: Int,
    ): ByteArray? {
        val bytes = level.bytesOf(index) ?: return null
        return blocks.getOrPut(Triple(frame, level.width, index)) {
            decodeOperaRadarBlock(download(chain, frame, bytes), level)
        }
    }

    private fun download(
        chain: Interceptor.Chain,
        frame: Instant,
        bytes: LongRange,
    ): ByteArray {
        val request =
            chain
                .request()
                .newBuilder()
                .url(operaFrameUrl(frame))
                .header("Range", "bytes=${bytes.first}-${bytes.last}")
                .build()
        return chain.proceed(request).use { response ->
            // The whole file is several megabytes, so an answer that ignores the range is not read.
            if (response.code != PARTIAL_CONTENT) throw IOException("Radar image unavailable")
            response.body.bytes()
        }
    }

    private fun answer(
        chain: Interceptor.Chain,
        png: ByteArray?,
    ): Response =
        Response
            .Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(if (png == null) 404 else 200)
            .message(if (png == null) "No radar tile" else "OK")
            .header("Cache-Control", "max-age=${OPERA_RADAR_MAX_AGE.seconds}")
            .body((png ?: ByteArray(0)).toResponseBody("image/png".toMediaType()))
            .build()

    private fun pngOf(
        pixels: IntArray,
        size: Int,
    ): ByteArray {
        val bitmap = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
        return ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            bitmap.recycle()
            out.toByteArray()
        }
    }
}

private fun <K, V> recent(size: Int): MutableMap<K, V> =
    object : LinkedHashMap<K, V>(size, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean = this.size > size
    }

private const val KEPT_FRAMES = 2

/** A quarter of a megabyte each. */
private const val KEPT_BLOCKS = 12
private const val MAX_TILE_ZOOM = 9
private const val PARTIAL_CONTENT = 206
