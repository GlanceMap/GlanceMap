package com.glancemap.glancemapcompanionapp.health

import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import org.w3c.dom.Element
import java.time.Instant
import javax.xml.parsers.DocumentBuilderFactory

internal data class HealthRoutePoint(
    val time: Instant,
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double?,
)

internal data class HealthRecordedActivity(
    val profile: String?,
    val points: List<HealthRoutePoint>,
)

internal fun parseHealthConnectActivity(bytes: ByteArray): HealthRecordedActivity? {
    if (bytes.size > 32 * 1024 * 1024) return null
    return try {
        CompanionGpxRouteParser.rejectDocumentType(bytes)
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val root = factory.newDocumentBuilder().parse(bytes.inputStream()).documentElement
        require(root.localName == "gpx")
        val tracks = root.getElementsByTagNameNS("*", "trk")
        require(tracks.length == 1)
        val track = tracks.item(0) as Element
        val nodes = track.getElementsByTagNameNS("*", "trkpt")
        val points = (0 until nodes.length).map { index -> (nodes.item(index) as Element).toHealthRoutePoint() }
        require(points.size >= 2)
        require(points.zipWithNext().all { (a, b) -> a.time.isBefore(b.time) })
        val profile =
            track
                .getElementsByTagNameNS("*", "type")
                .item(0)
                ?.textContent
                ?.trim()
        HealthRecordedActivity(profile, points)
    } catch (_: Exception) {
        null
    }
}

private fun Element.toHealthRoutePoint(): HealthRoutePoint {
    val latitude = requireNotNull(getAttribute("lat").toDoubleOrNull())
    val longitude = requireNotNull(getAttribute("lon").toDoubleOrNull())
    require(latitude in -90.0..90.0)
    require(longitude in -180.0..180.0)
    val time = requireNotNull(getElementsByTagNameNS("*", "time").item(0)?.textContent)
    val elevation =
        getElementsByTagNameNS("*", "ele")
            .item(0)
            ?.textContent
            ?.toDoubleOrNull()
    return HealthRoutePoint(Instant.parse(time), latitude, longitude, elevation?.takeIf(Double::isFinite))
}

internal fun healthActivityId(activity: HealthRecordedActivity): String {
    val digest = java.security.MessageDigest.getInstance("SHA-256")
    activity.points.forEach { point ->
        val data =
            java.nio.ByteBuffer
                .allocate(28)
                .putLong(point.time.epochSecond)
                .putInt(point.time.nano)
                .putDouble(point.latitude)
                .putDouble(point.longitude)
                .array()
        digest.update(data)
    }
    return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
}

internal fun healthSessionEnd(activity: HealthRecordedActivity): Instant =
    activity.points
        .last()
        .time
        .plusMillis(1)
