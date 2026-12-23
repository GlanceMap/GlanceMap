package com.glancemap.glancemapcompanionapp.map.conditions

import com.glancemap.glancemapcompanionapp.map.layers.PhoneMapBox
import java.time.Duration
import java.time.Instant

// Flashes seen from space: the "accumulated flash area" of Meteosat's Lightning Imager, drawn by EUMETSAT.

internal const val LIGHTNING_HOST = "view.eumetsat.int"
private const val LIGHTNING_LAYER = "li_afa"

/** The capabilities of this one layer (2 KB), not of the whole service (280 KB). */
internal const val LIGHTNING_TIMES_URL =
    "https://$LIGHTNING_HOST/geoserver/mtg_fd/$LIGHTNING_LAYER/ows?service=WMS&version=1.3.0&request=GetCapabilities"

/**
 * Europe and Africa. The satellite over the equator sees further west and east, but not evenly; north of 70 degrees
 * the service publishes nothing.
 */
internal val LIGHTNING_AREA = PhoneMapBox(south = -40.0, north = 70.0, west = -25.0, east = 60.0)

/** An image is about ten minutes old when it arrives, and the next one comes five minutes later. */
internal val LIGHTNING_MAX_AGE: Duration = Duration.ofMinutes(30)

internal fun parseLightningFrame(xml: String): Instant? = parseWmsFrame(xml, LIGHTNING_LAYER)

/** Asks for an advertised time only: for any other, the service would silently answer with the nearest one. */
internal fun lightningTileTemplate(frame: Instant): String {
    val layer = "LAYERS=mtg_fd:$LIGHTNING_LAYER&TIME=$frame"
    return "https://$LIGHTNING_HOST/geoserver/wms?$CONDITIONS_WMS&$layer"
}

internal fun lightningImage(
    frame: Instant?,
    now: Instant,
): PhoneConditionsImage? {
    if (frame == null || frame.isAfter(now) || Duration.between(frame, now) > LIGHTNING_MAX_AGE) return null
    return PhoneConditionsImage(
        layer = PhoneConditionsLayer.LIGHTNING,
        tileUrl = lightningTileTemplate(frame),
        expiresAt = frame + LIGHTNING_MAX_AGE,
        frame = frame,
    )
}
