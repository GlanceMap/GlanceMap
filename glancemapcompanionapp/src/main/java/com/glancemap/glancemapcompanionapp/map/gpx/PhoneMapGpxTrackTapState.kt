package com.glancemap.glancemapcompanionapp.map.gpx

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarker
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarkerKind

/** Overlay id prefix of the white casing drawn under the tapped track while its card is open. */
internal const val PHONE_MAP_GPX_HIGHLIGHT_PREFIX = "highlight/"

/**
 * The tapped GPX track: its open card, the casing drawn under it and the ring at the tapped point. A plain map
 * tap that no tool, marker or flag took asks [select] before the offline map's feature lookup.
 */
internal class PhoneMapGpxTrackTapState {
    val selection = mutableStateOf<PhoneMapGpxTrackSelection?>(null)

    /** Set while the 2D map shows tappable tracks; null in 3D, so taps there keep their behaviour. */
    var hitTest: ((PhoneMapCoordinate) -> PhoneMapGpxTrackSelection?)? = null

    /** Opens the card of the track under [point]; false when there is none. */
    fun select(point: PhoneMapCoordinate): Boolean {
        val hit = hitTest?.invoke(point)
        if (hit != null) selection.value = hit
        return hit != null
    }

    fun clear() {
        selection.value = null
    }

    /** [overlays] with a white casing just below the tapped track, so it stands out while its card is open. */
    fun highlighted(
        overlays: List<PhoneMapGpxOverlay>,
        general: PhoneMapGpxSettings,
    ): List<PhoneMapGpxOverlay> = phoneMapGpxHighlightedOverlays(overlays, selection.value?.hit?.overlayId, general)

    /** A small ring in the track's colour where the track was tapped. */
    fun ringMarker(): PhoneMapPointSelectionMarker? =
        selection.value?.let { selected ->
            PhoneMapPointSelectionMarker(
                kind = PhoneMapPointSelectionMarkerKind.WAYPOINT,
                point = PhoneMapCoordinate(selected.hit.point.latitude, selected.hit.point.longitude),
                colorArgb = selected.colorArgb,
            )
        }
}

internal fun phoneMapGpxHighlightedOverlays(
    overlays: List<PhoneMapGpxOverlay>,
    selectedId: String?,
    general: PhoneMapGpxSettings,
): List<PhoneMapGpxOverlay> {
    val index = overlays.indexOfFirst { it.id == selectedId }
    if (index < 0) return overlays
    val selected = overlays[index]
    val base = selected.settings ?: general
    val casing =
        selected.copy(
            id = PHONE_MAP_GPX_HIGHLIGHT_PREFIX + selected.id,
            settings =
                base.copy(
                    trackColorArgb = HIGHLIGHT_CASING_ARGB,
                    colorMode = PhoneMapGpxColorMode.SOLID,
                    trackWidth = base.trackWidth + HIGHLIGHT_CASING_EXTRA_WIDTH_DP,
                    trackOpacityPercent = FULL_OPACITY_PERCENT,
                    directionArrowsEnabled = false,
                ),
        )
    return overlays.take(index) + casing + overlays.drop(index)
}

private const val HIGHLIGHT_CASING_ARGB = 0xFFFFFFFF.toInt()
private const val HIGHLIGHT_CASING_EXTRA_WIDTH_DP = 5f
private const val FULL_OPACITY_PERCENT = 100
