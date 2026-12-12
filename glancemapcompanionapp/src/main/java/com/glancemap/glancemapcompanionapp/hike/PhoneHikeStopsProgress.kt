package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.map.location.phoneMapMarkerFreshnessMaxAgeMillis
import java.time.Instant

/** A stop counts as ahead once it is more than this far past the position, as the old "Next:" line did. */
private const val STOP_AHEAD_METERS = 1.0

/** Where the user is on the route, for the Stops next-stop card and its "You" row. */
internal data class PhoneHikeStopsProgress(
    val position: PhoneHikePosition,
    /** False when the map would call the fix stale: the values come from the last fix. */
    val fresh: Boolean,
    /** Age of the last fix in seconds, shown while it is not fresh. */
    val fixAgeSeconds: Double? = null,
    /** Wall-clock time of the last fix, shown on the "You" row while it is not fresh. */
    val fixTime: Instant? = null,
)

/**
 * The map location marker's freshness rule (`phoneMapMarkerFreshnessMaxAgeMillis`: three expected intervals,
 * 10 to 30 s), so the Stops card and the map agree and the card does not blink between two normal fixes.
 */
internal fun isPhoneHikeFixFresh(
    fixElapsedRealtimeMillis: Long?,
    nowElapsedRealtimeMillis: Long,
    expectedIntervalMillis: Long,
): Boolean =
    fixElapsedRealtimeMillis != null &&
        fixElapsedRealtimeMillis > 0L &&
        nowElapsedRealtimeMillis - fixElapsedRealtimeMillis in
        0L..phoneMapMarkerFreshnessMaxAgeMillis(expectedIntervalMillis)

/** Height gained and lost between two route positions. */
internal data class PhoneHikeClimb(
    val ascentMeters: Double,
    val descentMeters: Double,
)

/** Gain and loss from [from] to [to], or null when either lacks elevation totals. */
internal fun phoneHikeClimb(
    from: PhoneHikePosition?,
    to: PhoneHikePosition?,
): PhoneHikeClimb? {
    val ascent = from?.ascentMeters?.let { start -> to?.ascentMeters?.minus(start) }
    val descent = from?.descentMeters?.let { start -> to?.descentMeters?.minus(start) }
    return if (ascent == null || descent == null) {
        null
    } else {
        PhoneHikeClimb(ascent.coerceAtLeast(0.0), descent.coerceAtLeast(0.0))
    }
}

/** Index of the first stop ahead of [meters] (where the "You" row goes), or the list size past the finish. */
internal fun List<PhoneHikeRouteWeatherStop>.indexAhead(meters: Double): Int {
    val index = indexOfFirst { it.meters > meters + STOP_AHEAD_METERS }
    return if (index < 0) size else index
}

/**
 * Gain and loss for each stop row, from the row above it: the previous stop, or the user's position when the
 * "You" row ([you]) sits between them. The first row has none.
 */
internal fun phoneHikeStopClimbs(
    stops: List<PhoneHikeRouteWeatherStop>,
    you: PhoneHikePosition?,
): List<PhoneHikeClimb?> {
    val youIndex = you?.let { stops.indexAhead(it.distanceMeters) }
    return stops.mapIndexed { index, stop ->
        val above = if (index == youIndex) you else stops.getOrNull(index - 1)?.position
        phoneHikeClimb(above, stop.position)
    }
}

/** Live state of the Stops list; [progress] is null while guidance follows the route without a position yet. */
internal class PhoneHikeStopsLive(
    val progress: PhoneHikeStopsProgress?,
)
