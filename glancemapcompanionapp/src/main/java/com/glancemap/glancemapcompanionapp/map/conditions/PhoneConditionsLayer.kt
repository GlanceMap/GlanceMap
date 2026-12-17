package com.glancemap.glancemapcompanionapp.map.conditions

import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapViewport
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** The live overlays, of which the map shows one at most. */
internal enum class PhoneConditionsLayer { NONE, RADAR, HOTSPOTS }

/** One radar frame or hotspot day, as it is drawn on the map. */
internal data class PhoneConditionsImage(
    val layer: PhoneConditionsLayer,
    val tileUrl: String,
    /** The moment after which the image is too old to be shown. */
    val expiresAt: Instant,
    val frame: Instant? = null,
    val day: LocalDate? = null,
)

private const val COMMON_WMS =
    "SERVICE=WMS&VERSION=1.1.1&REQUEST=GetMap&FORMAT=image%2Fpng&STYLES=&" +
        "WIDTH=256&HEIGHT=256&SRS=EPSG%3A3857&BBOX={bbox-epsg-3857}&TRANSPARENT=TRUE"

internal const val NOAA_RADAR_URL = "https://opengeo.ncep.noaa.gov/geoserver/conus/conus_bref_qcd/ows?"

internal fun noaaRadarTileTemplate(frame: Instant): String {
    val image = "LAYERS=conus_bref_qcd&TIME=$frame"
    return "$NOAA_RADAR_URL$COMMON_WMS&$image"
}

internal fun nasaHotspotTileTemplate(day: LocalDate): String =
    "https://gibs.earthdata.nasa.gov/wms/epsg4326/best/wms.cgi?" +
        "$COMMON_WMS&LAYERS=VIIRS_NOAA20_Thermal_Anomalies_375m_All&TIME=$day"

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
        )
    }

internal fun hotspotImage(
    day: LocalDate?,
    now: Instant,
): PhoneConditionsImage? =
    usableNasaHotspotDay(day, now.atZone(ZoneOffset.UTC).toLocalDate())?.let {
        PhoneConditionsImage(
            layer = PhoneConditionsLayer.HOTSPOTS,
            tileUrl = nasaHotspotTileTemplate(it),
            expiresAt = it.plusDays(NASA_HOTSPOT_MAX_DAYS + 1).atStartOfDay(ZoneOffset.UTC).toInstant(),
            day = it,
        )
    }

/** Whether any of the visible map is in the area the radar service publishes, the mainland US. */
internal fun radarCovers(view: PhoneMapViewport): Boolean {
    // A map dragged across the date line reports longitudes past 180 degrees.
    val longitudes = listOf(-360.0, 0.0, 360.0).any { view.minLon + it <= -60.0 && view.maxLon + it >= -130.0 }
    return longitudes && view.minLat <= 55.0 && view.maxLat >= 20.0
}
