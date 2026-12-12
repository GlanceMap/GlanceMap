package com.glancemap.glancemapcompanionapp.map.conditions

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

internal enum class PhoneConditionsLayer { NONE, RADAR, FIRE }

private const val COMMON_WMS =
    "SERVICE=WMS&VERSION=1.1.1&REQUEST=GetMap&FORMAT=image%2Fpng&STYLES=&" +
        "WIDTH=256&HEIGHT=256&SRS=EPSG%3A3857&BBOX={bbox-epsg-3857}&TRANSPARENT=TRUE"

internal fun noaaRadarTileTemplate(frame: Instant): String =
    "https://opengeo.ncep.noaa.gov/geoserver/conus/conus_bref_qcd/ows?" +
        "$COMMON_WMS&LAYERS=conus_bref_qcd&TIME=$frame"

internal fun nasaThermalTileTemplate(day: LocalDate): String =
    "https://gibs.earthdata.nasa.gov/wms/epsg4326/best/wms.cgi?" +
        "$COMMON_WMS&LAYERS=VIIRS_NOAA20_Thermal_Anomalies_375m_All&TIME=$day"

internal fun conditionsTileTemplate(
    layer: PhoneConditionsLayer,
    radarFrame: Instant?,
    day: LocalDate?,
    now: Instant,
    available: Boolean,
): String? {
    if (!available) return null
    return when (layer) {
        PhoneConditionsLayer.NONE -> null
        PhoneConditionsLayer.RADAR -> usableNoaaRadarFrame(radarFrame, now)?.let(::noaaRadarTileTemplate)
        PhoneConditionsLayer.FIRE ->
            usableNasaThermalDay(day, now.atZone(ZoneOffset.UTC).toLocalDate())?.let(::nasaThermalTileTemplate)
    }
}
