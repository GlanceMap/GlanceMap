package com.glancemap.glancemapcompanionapp.map.conditions

import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.diagnostics.captureErrorClass
import com.glancemap.glancemapcompanionapp.map.layers.TYROL_QUIET_ZONES_HOST
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/** The online overlays drawn over the map, by the name the debug capture gives them. */
internal enum class PhoneOverlayKind(
    val label: String,
    /**
     * The hosts its tiles come from, which tell its requests apart without recording a URL. A host is left out when
     * it also serves base maps, or when another overlay already claims it: the winter and hiking route layers share
     * Waymarked Trails' host, and the Swiss parks and quiet zones another, so those tile summaries cover both.
     */
    vararg val tileHosts: String,
) {
    /** The European radar reads parts of files from its own host. */
    RADAR("radar", "opengeo.ncep.noaa.gov", OPERA_RADAR_HOST),
    LIGHTNING("lightning", LIGHTNING_HOST),
    HOTSPOTS("hotspots", "gibs.earthdata.nasa.gov"),

    /** Timed as whole tiles, each made from many downloads. */
    SNOW("snow", SNOW_TILE_HOST),
    SEAMARKS("seamarks", "tiles.openseamap.org"),
    HIKING_ROUTES("hiking_routes", "tile.waymarkedtrails.org"),
    WINTER_ROUTES("winter_routes"),
    SKI_PISTES("ski_pistes", "tiles.opensnowmap.org"),
    GPS_TRACES("gps_traces", "gps.tile.openstreetmap.org"),
    PARKS("parks", "www.lfu.bayern.de", "kart.miljodirektoratet.no"),
    QUIET_ZONES("quiet_zones", "wms.geo.admin.ch", TYROL_QUIET_ZONES_HOST),
    NAMES("names"),
    ;

    companion object {
        fun ofHost(host: String): PhoneOverlayKind? = entries.firstOrNull { host in it.tileHosts }
    }
}

internal val PhoneConditionsLayer.overlayKind: PhoneOverlayKind?
    get() =
        when (this) {
            PhoneConditionsLayer.NONE -> null
            PhoneConditionsLayer.RADAR -> PhoneOverlayKind.RADAR
            PhoneConditionsLayer.LIGHTNING -> PhoneOverlayKind.LIGHTNING
            PhoneConditionsLayer.HOTSPOTS -> PhoneOverlayKind.HOTSPOTS
            PhoneConditionsLayer.SNOW -> PhoneOverlayKind.SNOW
        }

/**
 * Short `[PhoneOverlay]` capture events for the live overlays and the tile overlays: switched on or off, the
 * provider's list of images read or failed with its error type, the image shown and its age, radar or lightning
 * leaving or entering the area it covers, and summaries of tile download times. Never a position, a place or a
 * URL, since the overlays' request URLs hold the map area.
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

    /** Radar and lightning cover a part of the world, so elsewhere they are not asked for and the map says so. */
    fun coverage(
        layer: PhoneConditionsLayer,
        inside: Boolean,
    ) {
        val kind = layer.overlayKind ?: return
        log("event=${kind.label}_${if (inside) "inside" else "outside"}_coverage")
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
