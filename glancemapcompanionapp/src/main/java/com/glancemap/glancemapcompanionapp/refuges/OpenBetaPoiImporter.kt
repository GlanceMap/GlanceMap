package com.glancemap.glancemapcompanionapp.refuges

import android.content.Context
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.ceil

private const val OPEN_BETA_ENDPOINT = "https://api.openbeta.io"
private const val OPEN_BETA_MAX_RADIUS_METERS = 20_000
private const val OPEN_BETA_RESPONSE_LIMIT = 2 * 1024 * 1024
private const val OPEN_BETA_TIMEOUT_MS = 15_000
private const val OPEN_BETA_REQUEST_DELAY_MS = 1_000L

internal class OpenBetaPoiImporter(
    private val context: Context,
) {
    @Volatile private var activeConnection: HttpURLConnection? = null

    @Volatile private var cancelRequested = false

    fun cancelActiveImport() {
        cancelRequested = true
        activeConnection?.disconnect()
    }

    suspend fun importFromBbox(
        bboxInput: String,
        fileNameInput: String,
        reportProgress: PoiImportProgress,
    ): RefugesImportResult {
        cancelRequested = false
        currentCoroutineContext().ensureActive()
        val bounds = parseBbox(bboxInput)
        val center = GeoPoint((bounds.minLat + bounds.maxLat) / 2, (bounds.minLon + bounds.maxLon) / 2)
        val radius = openBetaRadiusMeters(bounds, center)
        reportProgress(2, "Finding OpenBeta climbing areas…")
        val variables =
            JsonObject().apply {
                add(
                    "lnglat",
                    JsonObject().apply {
                        addProperty("lat", center.latitude)
                        addProperty("lng", center.longitude)
                    },
                )
                addProperty("maxDistance", radius)
            }
        val areas = parseOpenBetaAreas(request(OPEN_BETA_AREAS_QUERY, variables), bounds)
        require(areas.isNotEmpty()) { "No geocoded OpenBeta areas found in this area." }
        var totalRouteBytes = 0
        val points =
            areas.mapIndexed { index, area ->
                currentCoroutineContext().ensureActive()
                reportProgress(5 + 80 * index / areas.size, "Downloading OpenBeta area ${index + 1}/${areas.size}…")
                delay(OPEN_BETA_REQUEST_DELAY_MS)
                val areaVariables = JsonObject().apply { addProperty("uuid", area.id) }
                val routes = parseOpenBetaRoutes(request(OPEN_BETA_ROUTES_QUERY, areaVariables))
                val encodedRoutes = Gson().toJson(routes)
                totalRouteBytes += encodedRoutes.toByteArray(Charsets.UTF_8).size
                require(totalRouteBytes <= OPEN_BETA_RESPONSE_LIMIT) {
                    "OpenBeta route data is too large. Select a smaller area."
                }
                PoiSqlitePoint(
                    lat = area.latitude,
                    lon = area.longitude,
                    categoryName = "Climbing areas",
                    tags =
                        mapOf(
                            "name" to area.name,
                            "source" to "OpenBeta (CC0)",
                            "website" to "https://openbeta.io/area/${URLEncoder.encode(area.id, "UTF-8")}",
                            "openbeta:routes" to encodedRoutes,
                        ),
                )
            }
        return saveSnapshot(bounds, fileNameInput, points, reportProgress)
    }

    private suspend fun saveSnapshot(
        bounds: BBox,
        fileNameInput: String,
        points: List<PoiSqlitePoint>,
        reportProgress: PoiImportProgress,
    ): RefugesImportResult {
        val directory = PhoneOfflineStorage(context).poiDirectory().apply { mkdirs() }
        val output = File(directory, normalizeFileName(fileNameInput))
        val temporary = File.createTempFile(".openbeta-", ".tmp", directory)
        try {
            PoiSqliteCodec.write(
                temporary,
                points,
                PoiSqliteWriteOptions(comment = "Climbing data: OpenBeta, CC0", writer = "glancemap-openbeta"),
            )
            currentCoroutineContext().ensureActive()
            check(temporary.renameTo(output)) { "Could not save the OpenBeta POI file." }
        } finally {
            temporary.delete()
        }
        reportProgress(100, "OpenBeta POIs ready.")
        return RefugesImportResult(poiShareUri(context, output), output.name, points.size, 1, bounds.asQueryParam())
    }

    private fun request(
        query: String,
        variables: JsonObject,
    ): String {
        val connection = URL(OPEN_BETA_ENDPOINT).openConnection() as HttpURLConnection
        activeConnection = connection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = OPEN_BETA_TIMEOUT_MS
            connection.readTimeout = OPEN_BETA_TIMEOUT_MS
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("User-Agent", "GlanceMapCompanion/1")
            val body =
                JsonObject()
                    .apply {
                        addProperty("query", query)
                        add("variables", variables)
                    }.toString()
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            check(connection.responseCode == HttpURLConnection.HTTP_OK) { "OpenBeta service request failed." }
            return connection.inputStream.use(::readOpenBetaResponse)
        } catch (error: IOException) {
            if (cancelRequested) throw CancellationException("Cancelled by user")
            throw error
        } finally {
            activeConnection = null
            connection.disconnect()
        }
    }
}

private fun readOpenBetaResponse(input: InputStream): String {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        require(output.size() + count <= OPEN_BETA_RESPONSE_LIMIT) { "OpenBeta response is too large." }
        output.write(buffer, 0, count)
    }
    return output.toString(Charsets.UTF_8.name())
}

internal fun openBetaRadiusMeters(
    bounds: BBox,
    center: GeoPoint,
): Int {
    val corners =
        listOf(
            GeoPoint(bounds.minLat, bounds.minLon),
            GeoPoint(bounds.minLat, bounds.maxLon),
            GeoPoint(bounds.maxLat, bounds.minLon),
            GeoPoint(bounds.maxLat, bounds.maxLon),
        )
    val radius = ceil(corners.maxOf { haversineDistanceMeters(center, it) }).toInt().coerceAtLeast(1)
    require(radius <= OPEN_BETA_MAX_RADIUS_METERS) { "Select an area within a 20 km radius for OpenBeta." }
    return radius
}

private const val OPEN_BETA_AREAS_QUERY =
    "query Areas(\$lnglat: Point, \$maxDistance: Int) { " +
        "cragsNear(lnglat: \$lnglat, maxDistance: \$maxDistance, includeCrags: true) { " +
        "count crags { uuid areaName metadata { lat lng } } } }"
private const val OPEN_BETA_ROUTES_QUERY =
    "query Routes(\$uuid: ID!) { area(uuid: \$uuid) { " +
        "climbs { name grades { french yds vscale font uiaa ewbank wi } } } }"
