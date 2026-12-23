package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.trailcore.geo.GeoPoint
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.io.IOException

private const val SWISS_LAYER = "ch.astra.wanderland"
private const val SWISS_API = "https://api3.geo.admin.ch/rest/services/api/MapServer"

/** A route or stage with its whole line, nearly always in one piece. */
internal class SwissTrail(
    val trail: PublishedTrail,
    val pieces: TrailLines,
)

internal fun swissSearchRequest(query: TrailDiscoveryQuery): Request {
    val area = query.bounds()
    val box = "${area.west},${area.south},${area.east},${area.north}"
    val url =
        SWISS_API
            .toHttpUrl()
            .newBuilder()
            .addPathSegment("identify")
            .addQueryParameter("geometryType", "esriGeometryEnvelope")
            .addQueryParameter("geometry", box)
            .addQueryParameter("mapExtent", box)
            .addQueryParameter("imageDisplay", "500,500,96")
            .addQueryParameter("tolerance", "0")
            .addQueryParameter("layers", "all:$SWISS_LAYER")
            .addQueryParameter("sr", "4326")
            .addQueryParameter("geometryFormat", "geojson")
            .addQueryParameter("returnGeometry", "true")
            .addQueryParameter("limit", SWISS_LIST_LIMIT.toString())
            .build()
    return Request.Builder().url(url).build()
}

internal fun swissTrailRequest(id: String): Request {
    require(id.matches(swissTrailId))
    val url =
        SWISS_API
            .toHttpUrl()
            .newBuilder()
            .addPathSegment(SWISS_LAYER)
            .addPathSegment(id)
            .addQueryParameter("sr", "4326")
            .addQueryParameter("geometryFormat", "geojson")
            .build()
    return Request.Builder().url(url).build()
}

/** A malformed record only loses its own trail. */
internal fun parseSwissTrails(
    json: String,
    language: String,
): List<SwissTrail> {
    val records = trailRecords(json, "results", SWISS_LIST_LIMIT)
    val trails = records.mapNotNull { runCatching { it.swissTrail(language) }.getOrNull() }
    if (trails.isEmpty() && records.isNotEmpty()) throw IOException("Invalid route records")
    return trails.distinctBy { it.trail.id }
}

internal fun parseSwissTrail(
    json: String,
    language: String,
): SwissTrail =
    JsonParser
        .parseString(json)
        .asJsonObject
        .getAsJsonObject("feature")
        .swissTrail(language)

private fun JsonObject.swissTrail(language: String): SwissTrail {
    val id = trailText("featureId").also { require(it.matches(swissTrailId)) }
    val fields = getAsJsonObject("properties")
    val number = fields.trailText("chmobil_route_number").also { require(it.all(Char::isDigit) && it.isNotEmpty()) }
    val trail =
        PublishedTrail(
            id = "ch:$id",
            title = fields.trailText("chmobil_title").take(200).also { require(it.isNotEmpty()) },
            isStage = fields.get("chmobil_has_segment")?.asBoolean == true,
            // The routes are signed with their number in white on green.
            sign = TrailSign(number, TrailSignColor.GREEN, TrailSignColor.WHITE),
            source =
                TrailSource(
                    name = "SchweizMobil",
                    trailId = id,
                    url = swissTrailPage(id, language),
                    attribution = "Wanderland Schweiz © Federal Roads Office FEDRO, SchweizMobil, cantons",
                    license = "Open use, source required — https://opendata.swiss/en/terms-of-use",
                    origin = TrailOrigin.SWITZERLAND,
                ),
        )
    return SwissTrail(trail, getAsJsonObject("geometry").swissLines())
}

private fun JsonObject.swissLines(): TrailLines {
    val coordinates = getAsJsonArray("coordinates")
    val lines = if (trailText("type") == "LineString") listOf(coordinates) else coordinates.map { it.asJsonArray }
    val pieces =
        lines.map { line ->
            val points = line.map { it.asJsonArray }.map { GeoPoint(it[1].asDouble, it[0].asDouble) }
            // Some points of this data repeat the one before them.
            points
                .filterIndexed { index, point -> index == 0 || point != points[index - 1] }
                .also { require(it.size >= 2) }
        }
    require(pieces.isNotEmpty() && pieces.sumOf { it.size } <= DISCOVERY_POINT_LIMIT)
    return pieces
}

/** The route's own page, which also tells about closures; "1.11" is stage 11 of route 1, "345.00" a whole route. */
private fun swissTrailPage(
    id: String,
    language: String,
): String {
    val (route, stage) = id.split('.').map(String::toInt)
    val (home, routePath, stagePath) =
        when (language) {
            "de" -> Triple("de/wanderland", "route", "etappe")
            "fr" -> Triple("fr/suisse-a-pied", "route", "etape")
            "it" -> Triple("it/svizzera-a-piedi", "percorso", "tappa")
            else -> Triple("en/hiking-in-switzerland", "route", "stage")
        }
    val page = "https://schweizmobil.ch/$home/$routePath-$route"
    return if (stage == 0) page else "$page/$stagePath-$stage"
}

private val swissTrailId = Regex("[0-9]{1,5}\\.[0-9]{1,3}")
