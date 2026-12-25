package com.glancemap.glancemapcompanionapp.map.conditions

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** The live overlays, of which the map shows one at most. */
internal enum class PhoneConditionsLayer(
    /** Closer in, the tiles are enlarged: the source is no finer. */
    val maxZoom: Int = 9,
) {
    NONE,
    RADAR,
    LIGHTNING,
    HOTSPOTS,
    SNOW(maxZoom = SNOW_MAX_ZOOM),
}

/** One radar or lightning frame, or hotspot or snow day, as it is drawn on the map. */
internal data class PhoneConditionsImage(
    val layer: PhoneConditionsLayer,
    val tileUrl: String,
    /** The moment after which the image is too old to be shown. */
    val expiresAt: Instant,
    val frame: Instant? = null,
    val day: LocalDate? = null,
    /** Whose radar it is; null for the other overlays. */
    val region: PhoneRadarRegion? = null,
)

internal const val CONDITIONS_WMS =
    "SERVICE=WMS&VERSION=1.1.1&REQUEST=GetMap&FORMAT=image%2Fpng&STYLES=&" +
        "WIDTH=256&HEIGHT=256&SRS=EPSG%3A3857&BBOX={bbox-epsg-3857}&TRANSPARENT=TRUE"

internal const val NOAA_RADAR_URL = "https://opengeo.ncep.noaa.gov/geoserver/conus/conus_bref_qcd/ows?"

internal fun noaaRadarTileTemplate(frame: Instant): String {
    val image = "LAYERS=conus_bref_qcd&TIME=$frame"
    return "$NOAA_RADAR_URL$CONDITIONS_WMS&$image"
}

internal fun nasaHotspotTileTemplate(day: LocalDate): String =
    "https://gibs.earthdata.nasa.gov/wms/epsg4326/best/wms.cgi?" +
        "$CONDITIONS_WMS&LAYERS=VIIRS_NOAA20_Thermal_Anomalies_375m_All&TIME=$day"

internal fun radarImage(
    frame: Instant?,
    now: Instant,
): PhoneConditionsImage? =
    usableNoaaRadarFrame(frame, now)?.let {
        PhoneConditionsImage(
            layer = PhoneConditionsLayer.RADAR,
            tileUrl = noaaRadarTileTemplate(it),
            expiresAt = it + NOAA_RADAR_MAX_AGE,
            frame = it,
            region = PhoneRadarRegion.US,
        )
    }

internal fun europeRadarImage(
    frame: Instant?,
    now: Instant,
): PhoneConditionsImage? =
    usableOperaFrame(frame, now)?.let {
        PhoneConditionsImage(
            layer = PhoneConditionsLayer.RADAR,
            tileUrl = operaRadarTileTemplate(it),
            expiresAt = it + OPERA_RADAR_MAX_AGE,
            frame = it,
            region = PhoneRadarRegion.EUROPE,
        )
    }

internal fun hotspotImage(
    day: LocalDate?,
    now: Instant,
): PhoneConditionsImage? =
    usableNasaDay(day, now.atZone(ZoneOffset.UTC).toLocalDate())?.let {
        PhoneConditionsImage(
            layer = PhoneConditionsLayer.HOTSPOTS,
            tileUrl = nasaHotspotTileTemplate(it),
            expiresAt = nasaDayExpiry(it),
            day = it,
        )
    }

/** The first moment [usableNasaDay] refuses [day]. */
internal fun nasaDayExpiry(day: LocalDate): Instant =
    day
        .plusDays(NASA_MAX_DAYS + 1)
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
