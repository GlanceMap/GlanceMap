package com.glancemap.glancemapcompanionapp.map.maplibre

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.maplibre.android.maps.MapView

/** The style a map view shows; a new [viewNumber] means a new map view. */
internal data class PhoneMapLibreShownStyle(
    val style: PhoneMapLibreStyleKey,
    val viewNumber: Int = 0,
) {
    /**
     * MapLibre keeps downloading the icon sheet of a style that brought its own (Open Waters: Seamap has 1.4 MB of
     * icons) after another style replaced it, and adds those icons to the new style each time. Every map shown
     * later in that view then took 13 to 19 seconds on a Galaxy S8 Active. Only a new view ends it.
     */
    fun needsFreshViewFor(next: PhoneMapLibreStyleKey): Boolean {
        val shownStyleUrl = style.provider.styleUrl
        return shownStyleUrl != null && shownStyleUrl != next.provider.styleUrl
    }

    fun showing(next: PhoneMapLibreStyleKey): PhoneMapLibreShownStyle {
        val nextViewNumber = if (needsFreshViewFor(next)) viewNumber + 1 else viewNumber
        return PhoneMapLibreShownStyle(next, nextViewNumber)
    }
}

/**
 * What the map view shows for the [wanted] style. Most styles replace each other in the same view. Where a fresh
 * view is needed, the old one stays until its render thread is free: destroying it earlier would freeze the screen
 * for as long as that thread is busy.
 */
@Composable
internal fun rememberPhoneMapLibreShownStyle(
    wanted: PhoneMapLibreStyleKey,
    mapView: MapView?,
): PhoneMapLibreShownStyle {
    var settled by remember { mutableStateOf(PhoneMapLibreShownStyle(wanted)) }
    val needsFreshView = settled.needsFreshViewFor(wanted)
    LaunchedEffect(wanted, needsFreshView, mapView) {
        if (!needsFreshView) return@LaunchedEffect
        mapView?.phoneMapLibreRenderThread()?.awaitIdle(FRESH_VIEW_MAX_WAIT_MS)
        settled = settled.showing(wanted)
    }
    if (needsFreshView) return settled
    val shown = settled.showing(wanted)
    SideEffect { settled = shown }
    return shown
}

/** A render thread that never answers has no surface any more, so the switch must not wait for it forever. */
private const val FRESH_VIEW_MAX_WAIT_MS = 30_000L
