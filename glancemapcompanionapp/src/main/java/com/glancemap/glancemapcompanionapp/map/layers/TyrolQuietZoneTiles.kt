package com.glancemap.glancemapcompanionapp.map.layers

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.asinh
import kotlin.math.tan

/** Never resolved: [TyrolQuietZoneTiles] draws these tiles itself. */
private const val TILE_HOST = "quiet-zones-tyrol$IN_APP_TILE_DOMAIN"
internal const val TYROL_QUIET_ZONE_TILE_URL = "https://$TILE_HOST/{z}/{x}/{y}.png"

internal const val TYROL_QUIET_ZONES_HOST = "services3.arcgis.com"

/** Tyrol publishes shapes only. All 270 come in one answer (55 KB), so the request says nothing about the view. */
private const val SHAPES_URL =
    "https://$TYROL_QUIET_ZONES_HOST/hG7UfxX49PQ8XkXh/arcgis/rest/services/Wald_und_Wildschutzzonen/FeatureServer/0/" +
        "query?where=1%3D1&outFields=OBJECTID&f=geojson&outSR=4326&geometryPrecision=5&maxAllowableOffset=0.00005"

/** One zone: each ring, holes included, as x, y, x, y... from 0 to 1 across the Web Mercator world. */
internal class QuietZoneShape(
    val rings: List<DoubleArray>,
) {
    private val xs = rings.flatMap { ring -> ring.filterIndexed { index, _ -> index % 2 == 0 } }
    private val ys = rings.flatMap { ring -> ring.filterIndexed { index, _ -> index % 2 == 1 } }
    private val across = xs.min()..xs.max()
    private val down = ys.min()..ys.max()

    fun touches(tile: QuietZoneTile): Boolean {
        val size = 1.0 / tile.perWorld
        val left = tile.x * size
        val top = tile.y * size
        return left <= across.endInclusive &&
            left + size >= across.start &&
            top <= down.endInclusive &&
            top + size >= down.start
    }
}

internal data class QuietZoneTile(
    val zoom: Int,
    val x: Int,
    val y: Int,
) {
    val perWorld: Double get() = (1 shl zoom).toDouble()
}

private val tilePath = Regex("""/(\d{1,2})/(\d{1,7})/(\d{1,7})\.png""")

internal fun quietZoneTile(path: String): QuietZoneTile? {
    val (zoom, x, y) = tilePath.matchEntire(path)?.destructured ?: return null
    return QuietZoneTile(zoom.toInt(), x.toInt(), y.toInt()).takeIf { it.zoom <= MAX_ZOOM }
}

/** The zones of a GeoJSON answer. Throws when it is none: the service sends its errors with a successful status. */
internal fun parseQuietZones(geoJson: String): List<QuietZoneShape> {
    val features = JsonParser.parseString(geoJson).asJsonObject.getAsJsonArray("features")
    return features.mapNotNull { feature ->
        val geometry = feature.asJsonObject.get("geometry") as? JsonObject
        val rings =
            when (geometry?.get("type")?.asString) {
                "Polygon" -> geometry.getAsJsonArray("coordinates").toList()
                "MultiPolygon" -> geometry.getAsJsonArray("coordinates").flatMap(JsonElement::getAsJsonArray)
                else -> emptyList()
            }
        rings.takeIf { it.isNotEmpty() }?.let { QuietZoneShape(it.map { ring -> projected(ring.asJsonArray) }) }
    }
}

private fun projected(ring: JsonArray): DoubleArray {
    val points = DoubleArray(ring.size() * 2)
    ring.forEachIndexed { index, point ->
        val (longitude, latitude) = point.asJsonArray.map(JsonElement::getAsDouble)
        points[index * 2] = longitude / 360.0 + 0.5
        points[index * 2 + 1] = 0.5 - asinh(tan(Math.toRadians(latitude))) / (2 * Math.PI)
    }
    return points
}

/**
 * Answers the map's requests for Tyrol's quiet zones: reads the shapes once per app process, through the same
 * client, and draws each tile from them.
 */
internal object TyrolQuietZoneTiles : Interceptor {
    private var zones: List<QuietZoneShape>? = null
    private var failedAtMillis: Long? = null

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.url.host != TILE_HOST) return chain.proceed(request)
        val png = quietZoneTile(request.url.encodedPath)?.let { tile -> tilePng(zones(chain), tile) }
        return Response
            .Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(if (png == null) 404 else 200)
            .message(if (png == null) "No quiet zone tile" else "OK")
            .header("Cache-Control", "max-age=$DAY_SECONDS")
            .body((png ?: ByteArray(0)).toResponseBody("image/png".toMediaType()))
            .build()
    }

    /** One download for all waiting tiles; after a failure the service gets a pause. */
    @Synchronized
    private fun zones(chain: Interceptor.Chain): List<QuietZoneShape> {
        zones?.let { return it }
        val now = SystemClock.elapsedRealtime()
        if (failedAtMillis?.let { now - it < RETRY_MILLIS } == true) throw IOException("Quiet zones unavailable")
        val request =
            chain
                .request()
                .newBuilder()
                .url(SHAPES_URL)
                .build()
        return runCatching { chain.proceed(request).use { parseQuietZones(it.body.string()) } }
            .onSuccess { zones = it }
            .getOrElse { error ->
                // A tile that left the view cancels its call, which says nothing about the service.
                if (!chain.call().isCanceled()) failedAtMillis = now
                throw IOException("Quiet zones unavailable", error)
            }
    }

    private fun tilePng(
        zones: List<QuietZoneShape>,
        tile: QuietZoneTile,
    ): ByteArray {
        val bitmap = Bitmap.createBitmap(TILE_PIXELS, TILE_PIXELS, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = RECOMMENDED_FILL }
        val outline =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = RECOMMENDED_OUTLINE
                style = Paint.Style.STROKE
                strokeWidth = 1f
            }
        zones.filter { it.touches(tile) }.forEach { zone ->
            val path = zone.pathIn(tile)
            canvas.drawPath(path, fill)
            canvas.drawPath(path, outline)
        }
        return ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            bitmap.recycle()
            out.toByteArray()
        }
    }

    private fun QuietZoneShape.pathIn(tile: QuietZoneTile): Path {
        val path = Path().apply { fillType = Path.FillType.EVEN_ODD }
        rings.forEach { ring ->
            for (index in ring.indices step 2) {
                val x = ((ring[index] * tile.perWorld - tile.x) * TILE_PIXELS).toFloat()
                val y = ((ring[index + 1] * tile.perWorld - tile.y) * TILE_PIXELS).toFloat()
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
        }
        return path
    }
}

/** As the Swiss map colours the zones that are recommended, not binding. */
private const val RECOMMENDED_FILL = 0xFFFFE680.toInt()
private const val RECOMMENDED_OUTLINE = 0xFF5A5A78.toInt()
private const val TILE_PIXELS = 256
private const val MAX_ZOOM = 18
private const val RETRY_MILLIS = 30_000L
private const val DAY_SECONDS = 86_400
