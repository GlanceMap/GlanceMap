package com.glancemap.glancemapcompanionapp.map.conditions

import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.diagnostics.captureErrorClass
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/** The online overlays drawn over the map, by the name the debug capture gives them. */
internal enum class PhoneOverlayKind(
    val label: String,
    /**
     * The host its tiles come from, which tells its requests apart without recording a URL. Null when the host
     * also serves base maps, or another overlay already claims it: the two winter and hiking route layers share
     * Waymarked Trails' host, so its tile summaries cover both.
     */
    val tileHost: String?,
) {
    RADAR("radar", "opengeo.ncep.noaa.gov"),
    HOTSPOTS("hotspots", "gibs.earthdata.nasa.gov"),
    SEAMARKS("seamarks", "tiles.openseamap.org"),
    HIKING_ROUTES("hiking_routes", "tile.waymarkedtrails.org"),
    WINTER_ROUTES("winter_routes", null),
    SKI_PISTES("ski_pistes", "tiles.opensnowmap.org"),
    GPS_TRACES("gps_traces", "gps.tile.openstreetmap.org"),
    PROTECTED_AREAS_FR("protected_areas_fr", null),
    WILDLIFE_ZONES_CH("wildlife_zones_ch", "wms.geo.admin.ch"),
    NAMES("names", null),
    ;

    companion object {
        /** The European radar reads parts of files from its own host. */
        fun ofHost(host: String): PhoneOverlayKind? {
            if (host == OPERA_RADAR_HOST) return RADAR
            return entries.firstOrNull { it.tileHost == host }
        }
    }
}

internal val PhoneConditionsLayer.overlayKind: PhoneOverlayKind?
    get() =
        when (this) {
            PhoneConditionsLayer.NONE -> null
            PhoneConditionsLayer.RADAR -> PhoneOverlayKind.RADAR
            PhoneConditionsLayer.HOTSPOTS -> PhoneOverlayKind.HOTSPOTS
        }

/**
 * Short `[PhoneOverlay]` capture events for rain radar, heat hotspots and the tile overlays: switched on or off, the
 * provider's list of images read or failed with its error type, the image shown and its age, radar leaving or
 * entering the area it covers, and summaries of tile download times. Never a position, a place or a URL, since
 * the overlays' request URLs hold the map area.
 */
internal object PhoneOverlayDiagnostics {
    private const val TAG = "PhoneOverlay"

    fun layer(
        kind: PhoneOverlayKind,
        on: Boolean,
    ) {
        if (!on) PhoneOverlayTileTiming.flush(kind)
        log("event=layer_${if (on) "on" else "off"} layer=${kind.label}")
    }

    /** Radar covers the mainland US and much of Europe, so elsewhere it is not asked for and the map says so. */
    fun radarCoverage(inside: Boolean) {
        log("event=radar_${if (inside) "inside" else "outside"}_coverage")
    }

    fun feedRead(
        kind: PhoneOverlayKind,
        durationMs: Long,
        found: Boolean,
    ) {
        log("event=feed_read layer=${kind.label} duration_ms=$durationMs result=${if (found) "image" else "none"}")
    }

    fun feedFailed(
        kind: PhoneOverlayKind,
        durationMs: Long,
        error: Throwable,
    ) {
        log("event=feed_failed layer=${kind.label} duration_ms=$durationMs error=${captureErrorClass(error)}")
    }

    fun imageShown(
        image: PhoneConditionsImage,
        now: Instant,
    ) {
        val kind = image.layer.overlayKind ?: return
        val today = now.atZone(ZoneOffset.UTC).toLocalDate()
        val age =
            image.frame?.let { "age_min=${Duration.between(it, now).toMinutes()}" }
                ?: image.day?.let { "age_days=${ChronoUnit.DAYS.between(it, today)}" }
                ?: "age=na"
        log("event=image_shown layer=${kind.label} $age")
    }

    internal fun log(message: String) {
        PhoneDebugCapture.log(TAG, message)
    }
}

/**
 * Adds up overlay tile downloads and logs one line per overlay every [TILES_PER_SUMMARY] tiles, or on the first
 * tile 30 s after the last line, and when the overlay is switched off. MapLibre answers from its own cache first,
 * so only tiles from the network are counted.
 */
internal object PhoneOverlayTileTiming {
    private const val TILES_PER_SUMMARY = 20
    private const val SUMMARY_INTERVAL_MS = 30_000L

    private class Totals(
        var startedAtMs: Long,
    ) {
        var tiles = 0
        var failed = 0
        var totalMs = 0L
        var slowestMs = 0L
        var lastError: String? = null
    }

    private val totals = mutableMapOf<PhoneOverlayKind, Totals>()

    /** [failure] is an HTTP status or an exception type, null for a tile that arrived. */
    @Synchronized
    fun record(
        host: String,
        durationMs: Long,
        failure: String?,
        nowMs: Long,
    ) {
        val kind = PhoneOverlayKind.ofHost(host) ?: return
        val sum = totals.getOrPut(kind) { Totals(nowMs) }
        sum.tiles += 1
        sum.totalMs += durationMs
        sum.slowestMs = maxOf(sum.slowestMs, durationMs)
        if (failure != null) {
            sum.failed += 1
            sum.lastError = failure
        }
        if (sum.tiles >= TILES_PER_SUMMARY || nowMs - sum.startedAtMs >= SUMMARY_INTERVAL_MS) flush(kind)
    }

    @Synchronized
    fun flush(kind: PhoneOverlayKind) {
        val sum = totals.remove(kind) ?: return
        PhoneOverlayDiagnostics.log(
            "event=tiles layer=${kind.label} tiles=${sum.tiles} failed=${sum.failed} " +
                "avg_ms=${sum.totalMs / sum.tiles} slowest_ms=${sum.slowestMs} error=${sum.lastError ?: "none"}",
        )
    }
}
