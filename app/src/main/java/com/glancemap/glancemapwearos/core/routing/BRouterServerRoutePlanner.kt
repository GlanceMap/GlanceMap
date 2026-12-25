package com.glancemap.glancemapwearos.core.routing

import android.content.res.Resources
import com.glancemap.glancemapwearos.R
import com.glancemap.trailcore.routing.BRouterRoutePreset
import com.glancemap.trailcore.routing.BRouterRouteRequest
import com.glancemap.trailcore.routing.buildBRouterProfileParams
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.mapsforge.core.model.LatLong
import org.xml.sax.Attributes
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import javax.xml.parsers.SAXParserFactory
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val SERVER_USER_AGENT = "WatchOnlineMapTrial/1 (Wear OS)"
private const val ROUND_TRIP_ENGINE_MODE = "4"
private const val LOOP_REQUESTS = 3
private const val MAX_ROUTE_BYTES = 10L * 1024L * 1024L
private const val MAX_ERROR_CHARS = 240
private val LOOP_DIRECTIONS = listOf(0, 90, 180, 270)

/** Sends the points of a route to BRouter's server (brouter.de), with the same route options as on the watch. */
internal class BRouterServerRoutePlanner(
    private val resources: Resources,
    private val client: OkHttpClient = routeClient(),
) : RoutePlanner {
    override suspend fun createRoute(request: RoutePlannerRequest): RoutePlannerOutput {
        val stamp = routeStamp()
        val title = resources.getString(R.string.gpx_brouter_route_title, stamp)
        return fetch(request.toSharedRequest(), title, "route-$stamp.gpx")
    }

    /**
     * The server takes a search radius, not a length. Each answer corrects the radius for the next request; three
     * requests at most, since the server is a free service.
     */
    override suspend fun createLoop(request: RoundTripPlannerRequest): RoutePlannerOutput {
        val target = request.targetDistanceMeters
        val stamp = routeStamp()
        val title = resources.getString(R.string.gpx_brouter_loop_title, request.targetLabel, stamp)
        val distances = mutableListOf<Int>()
        var radius = estimateRoundTripSearchRadiusMeters(target, request.pointCount, allowSameWayBack = false)
        repeat(LOOP_REQUESTS) { attempt ->
            val sameWayBack = request.allowOutAndBack && attempt == LOOP_REQUESTS - 1
            val route =
                fetch(request.toSharedRequest(), title, "loop-$stamp.gpx") {
                    addQueryParameter("engineMode", ROUND_TRIP_ENGINE_MODE)
                    addQueryParameter("roundTripDistance", radius.toString())
                    addQueryParameter("roundTripPoints", request.pointCount.toString())
                    addQueryParameter("allowSamewayback", if (sameWayBack) "1" else "0")
                    addQueryParameter("direction", LOOP_DIRECTIONS[request.variationIndex.mod(4)].toString())
                }
            val distance = route.distanceMeters()
            if (isLoopCloseEnough(distance, target)) return route
            distances += distance
            radius = correctedLoopRadius(radius, distance, target)
        }
        throw LoopRouteSuggestionException(
            lowerDistanceMeters = distances.filter { it < target }.maxOrNull(),
            higherDistanceMeters = distances.filter { it > target }.minOrNull(),
        )
    }

    private suspend fun fetch(
        request: BRouterRouteRequest,
        title: String,
        fileName: String,
        loopOptions: HttpUrl.Builder.() -> Unit = {},
    ): RoutePlannerOutput {
        val url = brouterServerUrl(request, title).newBuilder().apply(loopOptions).build()
        val call =
            client.newCall(
                Request
                    .Builder()
                    .url(url)
                    .header("User-Agent", SERVER_USER_AGENT)
                    .build(),
            )
        val (isSuccessful, body) =
            try {
                call.awaitBody()
            } catch (error: IOException) {
                throw IllegalStateException("Online routing did not answer. Check the internet connection.", error)
            }
        val points = if (isSuccessful) parseBRouterTrack(body) else emptyList()
        if (points.isEmpty()) {
            val answer = body.decodeToString().trim().replace('\n', ' ')
            val reason = if (answer.startsWith("<")) "" else answer.take(MAX_ERROR_CHARS)
            error(normalizeRoutingErrorMessage(reason, resources))
        }
        return RoutePlannerOutput(fileName = fileName, title = title, gpxBytes = body, points = points)
    }
}

internal fun brouterServerUrl(
    request: BRouterRouteRequest,
    title: String,
): HttpUrl {
    val stops =
        if (request.origin == request.destination && request.viaPoints.isEmpty()) {
            listOf(request.origin)
        } else {
            listOf(request.origin) + request.viaPoints + request.destination
        }
    val builder =
        HttpUrl
            .Builder()
            .scheme("https")
            .host("brouter.de")
            .addPathSegment("brouter")
            .addQueryParameter("lonlats", stops.joinToString("|") { "${it.longitude},${it.latitude}" })
            .addQueryParameter("profile", request.preset.serverProfile())
            .addQueryParameter("format", "gpx")
            .addQueryParameter("trackname", title)
    buildBRouterProfileParams(request).toSortedMap().forEach { (name, value) ->
        builder.addQueryParameter("profile:$name", value)
    }
    return builder.build()
}

/** The server's names for the profiles bundled with the app, as in the phone app. */
private fun BRouterRoutePreset.serverProfile(): String =
    when (this) {
        BRouterRoutePreset.BALANCED_HIKE,
        BRouterRoutePreset.PREFER_TRAILS,
        BRouterRoutePreset.PREFER_EASIEST,
        BRouterRoutePreset.CUSTOM_HIKE,
        -> "hiking-mountain"

        BRouterRoutePreset.BIKE_TOURING -> "trekking"
        BRouterRoutePreset.BIKE_ROAD -> "fastbike"
        BRouterRoutePreset.BIKE_QUIET_ROAD -> "fastbike-verylowtraffic"
        BRouterRoutePreset.BIKE_GRAVEL -> "gravel"
        BRouterRoutePreset.BIKE_MTB -> "mtb"
    }

internal fun correctedLoopRadius(
    radiusMeters: Int,
    actualMeters: Int,
    targetMeters: Int,
): Int {
    val factor = targetMeters.toDouble() / actualMeters.coerceAtLeast(1)
    return (radiusMeters * factor.coerceIn(0.4, 2.0)).toInt().coerceIn(LOOP_RADIUS_RANGE_METERS)
}

private val LOOP_RADIUS_RANGE_METERS = 250..25_000

/** The track points of the server's GPX, or none when the answer is not a readable GPX. */
internal fun parseBRouterTrack(gpx: ByteArray): List<RouteGeometryPoint> {
    val points = mutableListOf<RouteGeometryPoint>()
    val handler =
        object : DefaultHandler() {
            private var position: LatLong? = null
            private val text = StringBuilder()
            private var elevation: Double? = null

            override fun startElement(
                uri: String?,
                localName: String?,
                qName: String,
                attributes: Attributes,
            ) {
                text.setLength(0)
                if (qName != "trkpt") return
                elevation = null
                position = LatLong(attributes.getValue("lat").toDouble(), attributes.getValue("lon").toDouble())
            }

            override fun characters(
                chars: CharArray,
                start: Int,
                length: Int,
            ) {
                text.appendRange(chars, start, start + length)
            }

            override fun endElement(
                uri: String?,
                localName: String?,
                qName: String,
            ) {
                if (qName == "ele") elevation = text.toString().trim().toDoubleOrNull()
                if (qName == "trkpt") position?.let { points += RouteGeometryPoint(it, elevation) }
            }
        }
    return try {
        SAXParserFactory.newInstance().newSAXParser().parse(ByteArrayInputStream(gpx), handler)
        points
    } catch (_: SAXException) {
        emptyList()
    }
}

private fun RoutePlannerOutput.distanceMeters(): Int {
    val meters = points.zipWithNext { from, to -> from.latLong.sphericalDistance(to.latLong) }.sum()
    return meters.toInt()
}

private fun RoundTripPlannerRequest.toSharedRequest(): BRouterRouteRequest =
    RoutePlannerRequest(
        origin = start,
        destination = start,
        preset = preset,
        useElevation = useElevation,
        allowFerries = allowFerries,
        customHikeParams = customHikeParams,
    ).toSharedRequest()

private fun routeStamp(): String = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))

private fun routeClient(): OkHttpClient =
    OkHttpClient
        .Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(75, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()

private suspend fun Call.awaitBody(): Pair<Boolean, ByteArray> =
    suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        enqueue(
            object : Callback {
                override fun onFailure(
                    call: Call,
                    e: IOException,
                ) = continuation.resumeWithException(e)

                override fun onResponse(
                    call: Call,
                    response: Response,
                ) {
                    val answer = runCatching { response.use { it.isSuccessful to it.boundedBody() } }
                    answer.fold(continuation::resume, continuation::resumeWithException)
                }
            },
        )
    }

private fun Response.boundedBody(): ByteArray {
    val source = body.source()
    if (source.request(MAX_ROUTE_BYTES + 1)) throw IOException("The route is too large")
    return source.readByteArray()
}
