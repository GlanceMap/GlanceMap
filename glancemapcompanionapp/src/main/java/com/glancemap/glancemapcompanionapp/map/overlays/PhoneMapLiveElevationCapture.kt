package com.glancemap.glancemapcompanionapp.map.overlays

import android.os.SystemClock
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.terrain.PHONE_ONLINE_DEM_FAILURE_RETRY_MS

/** Where a live elevation reading was asked from, as it appears in capture lines. */
internal enum class PhoneMapLiveElevationSource(
    val label: String,
) {
    OFFLINE_DEM("offline_dem"),

    /** The online DEM tiles, read after the offline DEM had nothing. */
    ONLINE_DEM("online_dem"),
}

/**
 * Runs one live elevation reading and, while a phone diagnostics capture runs, logs where it was asked from,
 * whether it found a height, was empty or was cancelled by the map moving on, and how long it waited. An empty
 * online reading also logs the wait before the live loop asks that point again, and an online reading the DEM
 * zoom it read. The line has no coordinates.
 */
internal suspend fun phoneMapLiveElevationReading(
    source: PhoneMapLiveElevationSource,
    capture: PhoneMapLiveElevationCaptureSink = PhoneMapLiveElevationCaptureSink.Default,
    demZoom: Int? = null,
    read: suspend () -> Double?,
): Double? {
    if (!capture.active()) return read()
    val startedAt = capture.elapsedMillis()
    var outcome = "cancelled"
    try {
        val elevation = read()
        outcome = if (elevation == null) "none" else "found"
        return elevation
    } finally {
        val retry =
            if (outcome == "none" && source == PhoneMapLiveElevationSource.ONLINE_DEM) {
                " retry_in_ms=$PHONE_ONLINE_DEM_FAILURE_RETRY_MS"
            } else {
                ""
            }
        val zoom = demZoom?.let { " dem_zoom=$it" }.orEmpty()
        capture.log(
            "event=live_elevation source=${source.label} outcome=$outcome " +
                "wait_ms=${capture.elapsedMillis() - startedAt}$zoom$retry",
        )
    }
}

/** The capture and clock a reading reports to; tests replace them. */
internal class PhoneMapLiveElevationCaptureSink(
    val active: () -> Boolean,
    val elapsedMillis: () -> Long,
    val log: (String) -> Unit,
) {
    companion object {
        val Default =
            PhoneMapLiveElevationCaptureSink(
                active = PhoneDebugCapture::isActive,
                elapsedMillis = SystemClock::elapsedRealtime,
                log = { line -> PhoneDebugCapture.log(LIVE_ELEVATION_CAPTURE_TAG, line) },
            )
    }
}

private const val LIVE_ELEVATION_CAPTURE_TAG = "LiveElevation"
