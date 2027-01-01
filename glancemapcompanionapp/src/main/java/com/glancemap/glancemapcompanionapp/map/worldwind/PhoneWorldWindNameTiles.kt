package com.glancemap.glancemapcompanionapp.map.worldwind

import com.glancemap.glancemapcompanionapp.map.maplibre.PHONE_NAMES_TILES_URL
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneNameFeatures
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneNameLayer
import com.google.gson.JsonParser
import earth.worldwind.layer.mvt.MvtDecoder
import earth.worldwind.layer.mvt.MvtFeature
import earth.worldwind.layer.mvt.MvtGeometry
import earth.worldwind.layer.mvt.MvtGeometryType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Request
import java.net.HttpURLConnection
import kotlin.math.cos
import kotlin.math.hypot

/** The deepest zoom of the names' tiles; closer up, their names stay in use. */
internal const val PHONE_WORLDWIND_NAMES_MAX_ZOOM = 14

/** WorldWind draws one line per `\n`; 18 characters are about the 9 em after which the 2D maps start a new line. */
private const val NAME_LINE_CHARACTERS = 18
private const val METERS_PER_DEGREE = 111_320.0

/** A name read from a tile. */
internal data class PhoneWorldWindName(
    /** Its place in the overlay's layers, the most important first. */
    val layer: Int,
    /** The tiles' own importance within that layer, the lowest first. */
    val rank: Int,
    val text: String,
    val latitude: Double,
    val longitude: Double,
    /** The length of the river or lake the name belongs along; 0 for a name at a point. */
    val lineMeters: Double = 0.0,
)

/** The names that [layers] take from [tile], in the order of the layers. */
internal fun phoneWorldWindNamesInTile(
    bytes: ByteArray,
    tile: PhoneWorldWindTile,
    layers: List<PhoneNameLayer>,
): List<PhoneWorldWindName> {
    val scratch = MvtGeometry.Scratch()
    val wanted = layers.map { it.sourceLayer }.toSet()
    // A feature has some seventy translations, so they are read once for all layers.
    val sources =
        MvtDecoder.decode(bytes).layers.filter { it.name in wanted }.map { source ->
            source to source.features.map { it to it.toProperties(source) }
        }
    return layers.withIndex().filter { (_, layer) -> layer.shownFrom(tile) }.flatMap { (index, layer) ->
        sources.filter { (source, _) -> source.name == layer.sourceLayer }.flatMap { (source, features) ->
            features.mapNotNull { (feature, properties) ->
                val text = layer.textOf(feature.type, properties) ?: return@mapNotNull null
                val place = feature.place(tile, source.extent, scratch) ?: return@mapNotNull null
                val rank = if (layer.style.ranked) (properties["rank"] as? Number)?.toInt() ?: 0 else 0
                PhoneWorldWindName(index, rank, text, place.latitude, place.longitude, place.lineMeters)
            }
        }
    }
}

/** A tile is shown until the zoom after its own, except the deepest, which is shown at every closer zoom too. */
private fun PhoneNameLayer.shownFrom(tile: PhoneWorldWindTile): Boolean {
    val deepest = tile.z >= PHONE_WORLDWIND_NAMES_MAX_ZOOM
    return deepest || minZoom < tile.z + 1
}

private fun PhoneNameLayer.textOf(
    type: MvtGeometryType,
    properties: Map<String, Any?>,
): String? {
    val wanted =
        when (val accepted = features) {
            is PhoneNameFeatures.OfClass -> properties["class"] in accepted.classes
            PhoneNameFeatures.Points -> type == MvtGeometryType.POINT
            PhoneNameFeatures.Lines -> type == MvtGeometryType.LINESTRING
        }
    if (!wanted || "name" !in properties) return null
    return label.of(properties)?.split('\n')?.joinToString("\n", transform = ::phoneWorldWindNameLines)
}

/** Breaks a long name between words. */
internal fun phoneWorldWindNameLines(name: String): String =
    name.split(' ').reduce { text, word ->
        val lineLength = text.length - (text.lastIndexOf('\n') + 1)
        val separator = if (lineLength + 1 + word.length <= NAME_LINE_CHARACTERS) ' ' else '\n'
        "$text$separator$word"
    }

private class NamePlace(
    val latitude: Double,
    val longitude: Double,
    val lineMeters: Double = 0.0,
)

private fun MvtFeature.place(
    tile: PhoneWorldWindTile,
    extent: Int,
    scratch: MvtGeometry.Scratch,
): NamePlace? =
    when (type) {
        MvtGeometryType.POINT ->
            MvtGeometry.decodePoints(this, tile.z, tile.x, tile.y, extent, scratch).firstOrNull()?.let {
                NamePlace(it.latitude.inDegrees, it.longitude.inDegrees)
            }
        MvtGeometryType.LINESTRING ->
            MvtGeometry
                .decodeLines(this, tile.z, tile.x, tile.y, extent, simplify = true, scratch = scratch)
                .mapNotNull(::middleOf)
                .maxByOrNull { it.lineMeters }
        else -> null
    }

/** The point halfway along [line], which holds longitude and latitude in turn. */
private fun middleOf(line: DoubleArray): NamePlace? {
    val pieces =
        (0 until line.size / 2 - 1).map { index ->
            val at = index * 2
            val latitudes = line[at + 3] - line[at + 1]
            val longitudes = (line[at + 2] - line[at]) * cos(Math.toRadians(line[at + 1]))
            hypot(latitudes, longitudes) * METERS_PER_DEGREE
        }
    val total = pieces.sum()
    if (total <= 0.0) return null
    var left = total / 2
    var index = 0
    while (index < pieces.lastIndex && left > pieces[index]) left -= pieces[index++]
    val share = if (pieces[index] > 0.0) (left / pieces[index]).coerceIn(0.0, 1.0) else 0.0
    val at = index * 2
    return NamePlace(
        latitude = line[at + 1] + (line[at + 3] - line[at + 1]) * share,
        longitude = line[at] + (line[at + 2] - line[at]) * share,
        lineMeters = total,
    )
}

/** Reads the names' tiles, whose address changes with every weekly build and so comes from their description. */
internal class PhoneWorldWindNameTiles(
    private val http: Call.Factory,
    private val onFailure: (reason: String) -> Unit = {},
) {
    private val describing = Mutex()
    private var address: String? = null

    /** The tile, empty where the service has none, or null when it could not be loaded. */
    suspend fun load(tile: PhoneWorldWindTile): ByteArray? =
        withContext(Dispatchers.IO) {
            val template = describing.withLock { address ?: describe().also { address = it } }
            template?.let {
                download(
                    it
                        .replace("{z}", tile.z.toString())
                        .replace("{x}", tile.x.toString())
                        .replace("{y}", tile.y.toString()),
                )
            }
        }

    private fun describe(): String? =
        download(PHONE_NAMES_TILES_URL)?.let { description ->
            runCatching {
                JsonParser
                    .parseString(description.decodeToString())
                    .asJsonObject["tiles"]
                    .asJsonArray[0]
                    .asString
            }.onFailure { onFailure("description") }.getOrNull()
        }

    private fun download(url: String): ByteArray? =
        runCatching {
            http.newCall(Request.Builder().url(url).build()).execute().use { response ->
                when {
                    response.code == HttpURLConnection.HTTP_NOT_FOUND -> ByteArray(0)
                    response.isSuccessful -> response.body.bytes()
                    else -> null.also { onFailure("http_${response.code}") }
                }
            }
        }.onFailure { onFailure("error_${it::class.simpleName}") }.getOrNull()
}
