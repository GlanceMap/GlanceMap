package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailGuidanceHint
import com.glancemap.trailcore.profile.TrailGuidanceHintSource
import com.glancemap.trailcore.profile.TrailPoint
import org.w3c.dom.Element
import org.w3c.dom.NodeList
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.ext.DefaultHandler2
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.Instant
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.parsers.SAXParserFactory

data class ParsedCompanionRoute(
    val title: String?,
    val points: List<TrailPoint>,
    val waypoints: List<RouteWaypoint>,
    val activityStatistics: RecordedActivityStatistics? = null,
)

data class RouteWaypoint(
    val location: GeoPoint,
    val title: String?,
    val description: String?,
)

/** Reads only the route data required for the companion's planning library. */
@Suppress("TooManyFunctions")
object CompanionGpxRouteParser {
    fun parse(input: InputStream): ParsedCompanionRoute =
        parseContents(input).also { parsed ->
            require(parsed.points.size >= MINIMUM_ROUTE_POINT_COUNT) {
                "The GPX does not contain a track or route with at least two points."
            }
        }

    /** Like [parse], but also accepts a GPX of waypoints; [ParsedCompanionRoute.points] is then empty. */
    internal fun parseContents(input: InputStream): ParsedCompanionRoute {
        val gpxBytes = readBoundedGpx(input)
        rejectDocumentType(gpxBytes)
        val root =
            ByteArrayInputStream(gpxBytes).use { source ->
                DocumentBuilderFactory
                    .newInstance()
                    .newDocumentBuilder()
                    .parse(source)
                    .documentElement
            }
        val trackPoints = root.trackPoints()
        val routePoints = root.routePoints()
        val points =
            listOf(trackPoints, routePoints).firstOrNull { it.size >= MINIMUM_ROUTE_POINT_COUNT }.orEmpty()
        return ParsedCompanionRoute(
            title = root.routeTitle(),
            points = points,
            waypoints = root.descendantsNamed(WAYPOINT_TAG).mapNotNull { waypoint -> waypoint.toRouteWaypoint() },
            activityStatistics = recordedActivityStatistics(root, points),
        )
    }

    internal fun rejectDocumentType(bytes: ByteArray) {
        val rootReached = SAXException("GPX root reached")
        val handler =
            object : DefaultHandler2() {
                override fun startDTD(
                    name: String?,
                    publicId: String?,
                    systemId: String?,
                ) = throw SAXException("GPX files containing a document type declaration are not supported.")

                override fun startElement(
                    uri: String?,
                    localName: String?,
                    qName: String?,
                    attributes: Attributes?,
                ) = throw rootReached
            }
        val reader = SAXParserFactory.newInstance().newSAXParser().xmlReader
        reader.contentHandler = handler
        reader.setProperty("http://xml.org/sax/properties/lexical-handler", handler)
        try {
            reader.parse(InputSource(ByteArrayInputStream(bytes)))
        } catch (error: SAXException) {
            if (error !== rootReached) throw error
        }
    }

    internal fun readBoundedGpx(input: InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(count <= MAX_GPX_BYTES - output.size()) { "GPX file is too large (maximum 32 MiB)." }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private fun Element.routeTitle(): String? =
        child(METADATA_TAG)?.text(NAME_TAG)
            ?: descendantsNamed(TRACK_TAG).firstOrNull()?.text(NAME_TAG)
            ?: descendantsNamed(ROUTE_TAG).firstOrNull()?.text(NAME_TAG)

    private fun Element.trackPoints(): List<TrailPoint> {
        val points = mutableListOf<TrailPoint>()
        descendantsNamed(TRACK_TAG).forEach { track ->
            track.kids(TRACK_SEGMENT_TAG).forEach { segment ->
                segment.appendPointsTo(points, TRACK_POINT_TAG)
            }
        }
        return points
    }

    private fun Element.routePoints(): List<TrailPoint> {
        val points = mutableListOf<TrailPoint>()
        descendantsNamed(ROUTE_TAG).forEach { route ->
            route.appendPointsTo(points, ROUTE_POINT_TAG)
        }
        return points
    }

    private fun Element.appendPointsTo(
        destination: MutableList<TrailPoint>,
        pointTag: String,
    ) {
        var firstValidPoint = true
        var skippedInvalidPoint = false
        kids(pointTag).forEach { point ->
            val trailPoint = point.toTrailPoint(startsNewSegment = destination.isNotEmpty() && firstValidPoint)
            if (trailPoint == null) {
                skippedInvalidPoint = true
            } else {
                destination +=
                    if (skippedInvalidPoint) trailPoint.copy(hasPlaybackDiscontinuity = true) else trailPoint
                firstValidPoint = false
                skippedInvalidPoint = false
            }
        }
    }

    private fun Element.toTrailPoint(startsNewSegment: Boolean): TrailPoint? =
        locationOrNull()?.let { location ->
            TrailPoint(
                location = location,
                elevationMeters = text(ELEVATION_TAG)?.toDoubleOrNull()?.takeIf(Double::isFinite),
                startsNewSegment = startsNewSegment,
                guidanceHint = guidanceHint(),
                hasTimestamp = text(TIME_TAG) != null,
                timestampMillis =
                    text(TIME_TAG)?.let { time -> runCatching { Instant.parse(time).toEpochMilli() }.getOrNull() },
                hasPlaybackDiscontinuity = child("extensions")?.text("segmentStartReason") != null,
            )
        }

    @Suppress("ReturnCount") // Keeps the existing early exits unchanged.
    private fun Element.guidanceHint(): TrailGuidanceHint? {
        val voiceHint =
            descendantsNamed(VOICE_HINT_TAG)
                .firstOrNull { hint ->
                    hint.nodeName.substringBefore(':').equals(BROUTER_PREFIX, ignoreCase = true) ||
                        hint.namespaceURI?.contains(BROUTER_PREFIX, ignoreCase = true) == true
                }?.textContent
                ?.trim()
                ?.substringBefore(';')
                ?.takeIf(String::isNotBlank)
        if (voiceHint != null) {
            return TrailGuidanceHint(
                commandCode = voiceHint,
                message = text(DESCRIPTION_TAG).guidanceHintMessage(),
                source = TrailGuidanceHintSource.BROUTER,
            )
        }
        val symbol =
            text(SYMBOL_TAG)
                ?.takeUnless { it.equals(PASS_PLACE_SYMBOL, ignoreCase = true) }
                ?: return null
        return TrailGuidanceHint(
            commandCode = symbol,
            message = text(DESCRIPTION_TAG).guidanceHintMessage(),
            source = TrailGuidanceHintSource.GPX_SYMBOL,
        )
    }

    private fun String?.guidanceHintMessage(): String? =
        this
            ?.trim()
            ?.takeIf(String::isNotBlank)
            ?.takeUnless { it.equals("start", ignoreCase = true) || it.equals("end", ignoreCase = true) }

    private fun Element.toRouteWaypoint(): RouteWaypoint? =
        locationOrNull()?.let { location ->
            RouteWaypoint(
                location = location,
                title = text(NAME_TAG),
                description = text(DESCRIPTION_TAG),
            )
        }

    private fun Element.locationOrNull(): GeoPoint? {
        val latitude = getAttribute(LATITUDE_ATTRIBUTE).toDoubleOrNull()
        val longitude = getAttribute(LONGITUDE_ATTRIBUTE).toDoubleOrNull()
        if (latitude == null || longitude == null) return null
        return runCatching { GeoPoint(latitude = latitude, longitude = longitude) }.getOrNull()
    }

    private fun Element.text(tagName: String): String? = child(tagName)?.textContent?.trim()?.takeIf(String::isNotBlank)

    private fun Element.child(tagName: String): Element? = kids(tagName).firstOrNull()

    private fun Element.kids(tagName: String): List<Element> = childNodes.elements().filter { it.isTag(tagName) }

    private fun Element.descendantsNamed(tagName: String): List<Element> =
        childNodes.elements().flatMap { child ->
            buildList {
                if (child.isTag(tagName)) add(child)
                addAll(child.descendantsNamed(tagName))
            }
        }

    private fun NodeList.elements(): List<Element> = (0 until length).mapNotNull { item(it) as? Element }

    private fun Element.isTag(name: String): Boolean = localName == name || nodeName.substringAfter(':') == name

    private const val DESCRIPTION_TAG = "desc"
    private const val MAX_GPX_BYTES = 32 * 1024 * 1024
    private const val ELEVATION_TAG = "ele"
    private const val LATITUDE_ATTRIBUTE = "lat"
    private const val LONGITUDE_ATTRIBUTE = "lon"
    private const val METADATA_TAG = "metadata"
    internal const val MINIMUM_ROUTE_POINT_COUNT = 2
    private const val NAME_TAG = "name"
    private const val ROUTE_POINT_TAG = "rtept"
    private const val ROUTE_TAG = "rte"
    private const val TRACK_POINT_TAG = "trkpt"
    private const val TRACK_SEGMENT_TAG = "trkseg"
    private const val TRACK_TAG = "trk"
    private const val TIME_TAG = "time"
    private const val WAYPOINT_TAG = "wpt"
    private const val SYMBOL_TAG = "sym"
    private const val VOICE_HINT_TAG = "voicehint"
    private const val BROUTER_PREFIX = "brouter"
    private const val PASS_PLACE_SYMBOL = "pass_place"
}
