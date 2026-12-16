package com.glancemap.glancemapcompanionapp.health

import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import com.glancemap.trailcore.recording.RecordingSegmentStartReason
import org.w3c.dom.Element
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.time.Instant
import javax.xml.parsers.DocumentBuilderFactory

private const val MAXIMUM_GPX_BYTES = 32 * 1024 * 1024
private val PAUSE_REASONS = setOf(RecordingSegmentStartReason.MANUAL_PAUSE, RecordingSegmentStartReason.AUTO_PAUSE)

/** A recorded point with the measurements `TraceGpxEncoder` writes beside it. */
internal data class HealthRoutePoint(
    val time: Instant,
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double?,
    val speedMps: Double? = null,
    val heartRateBpm: Long? = null,
    /** Steps a minute, or crank turns a minute on a bike. */
    val cadence: Double? = null,
    val powerWatts: Double? = null,
    /** The recording was paused, by hand or automatically, between the previous point and this one. */
    val isAfterPause: Boolean = false,
)

internal data class HealthRecordedActivity(
    val profile: String?,
    val points: List<HealthRoutePoint>,
)

/** Null for a file without a single track that has times in a usable order. */
internal fun parseHealthConnectActivity(bytes: ByteArray): HealthRecordedActivity? {
    if (bytes.size > MAXIMUM_GPX_BYTES) return null
    return try {
        CompanionGpxRouteParser.rejectDocumentType(bytes)
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val root = factory.newDocumentBuilder().parse(bytes.inputStream()).documentElement
        require(root.localName == "gpx")
        val tracks = root.getElementsByTagNameNS("*", "trk")
        require(tracks.length == 1)
        val track = tracks.item(0) as Element
        val nodes = track.getElementsByTagNameNS("*", "trkpt")
        val points = (0 until nodes.length).mapNotNull { (nodes.item(it) as Element).toHealthRoutePoint() }
        val usable = points.inTimeOrder()
        // A few repeated or backwards times are skipped, as in playback. When most disagree, there is no order.
        require(usable.size >= 2 && usable.size * 2 >= points.size)
        HealthRecordedActivity(track.text("type"), usable)
    } catch (_: Exception) {
        null
    }
}

private fun Element.text(tag: String): String? =
    getElementsByTagNameNS("*", tag)
        .item(0)
        ?.textContent
        ?.trim()

private fun Element.number(tag: String): Double? = text(tag)?.toDoubleOrNull()?.takeIf(Double::isFinite)

/** Null without a valid place and time. */
private fun Element.toHealthRoutePoint(): HealthRoutePoint? {
    val latitude = getAttribute("lat").toDoubleOrNull()?.takeIf { it in -90.0..90.0 }
    val longitude = getAttribute("lon").toDoubleOrNull()?.takeIf { it in -180.0..180.0 }
    val time = text("time")?.let { runCatching { Instant.parse(it) }.getOrNull() }
    if (latitude == null || longitude == null || time == null) return null
    return HealthRoutePoint(
        time = time,
        latitude = latitude,
        longitude = longitude,
        altitudeMeters = number("ele"),
        speedMps = number("speedMps"),
        heartRateBpm = number("heartRateBpm")?.toLong(),
        cadence = number("cadenceSpm"),
        powerWatts = number("powerWatts"),
        isAfterPause = text("segmentStartReason") in PAUSE_REASONS,
    )
}

/**
 * The longest run of points whose times strictly increase, so one wrong time costs one point. A pause that ends at a
 * skipped point ends at the next one kept.
 */
private fun List<HealthRoutePoint>.inTimeOrder(): List<HealthRoutePoint> {
    val previous = IntArray(size)
    // For each run length, the point that ends such a run the earliest.
    val ends = mutableListOf<Int>()
    forEachIndexed { index, point ->
        val found = ends.binarySearchBy(point.time) { this[it].time }
        val length = if (found >= 0) found else -found - 1
        previous[index] = if (length == 0) -1 else ends[length - 1]
        // The first of several equal times is kept.
        if (length == ends.size) {
            ends += index
        } else if (found < 0) {
            ends[length] = index
        }
    }
    val backwards = generateSequence(ends.lastOrNull()) { index -> previous[index].takeIf { it >= 0 } }
    val kept = backwards.toList().asReversed()
    return kept.mapIndexed { position, index ->
        val after = if (position == 0) index else kept[position - 1] + 1
        this[index].copy(isAfterPause = position > 0 && (after..index).any { this[it].isAfterPause })
    }
}

/** Follows the recorded times and places only, so sending the same activity again updates it. */
internal fun healthActivityId(activity: HealthRecordedActivity): String {
    val digest = MessageDigest.getInstance("SHA-256")
    activity.points.forEach { point ->
        val data =
            ByteBuffer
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
