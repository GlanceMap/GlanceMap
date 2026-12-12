package com.glancemap.glancemapwearos.presentation.features.navigate.screen

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.glancemap.glancemapwearos.presentation.features.navigate.PoiTapPopupContent
import com.glancemap.glancemapwearos.presentation.features.navigate.buildPoiTapPopupContent
import com.glancemap.glancemapwearos.presentation.features.poi.PoiNavigateTarget
import com.glancemap.glancemapwearos.presentation.features.poi.PoiOverlayMarker
import kotlinx.coroutines.delay

/**
 * Owner of the POI tap popup on the navigate map: the tapped marker, its popup text, whether the
 * popup is expanded, and whether the user is scrolling it (which pauses the timeout).
 */
@Stable
internal class NavigatePoiTapPopupState {
    var marker by mutableStateOf<PoiOverlayMarker?>(null)
        private set
    var popup by mutableStateOf<PoiTapPopupContent?>(null)
        private set
    var expanded by mutableStateOf(false)
        private set
    var scrollInProgress by mutableStateOf(false)
        private set

    val message: String?
        get() =
            when {
                popup == null -> null
                expanded -> popup?.expandedText ?: popup?.compactText
                else -> popup?.compactText
            }

    val canExpand: Boolean
        get() = popup?.canExpand == true

    val canCreateGpx: Boolean
        get() = marker != null

    fun show(
        marker: PoiOverlayMarker,
        content: PoiTapPopupContent,
    ) {
        this.marker = marker
        popup = content
        expanded = false
        scrollInProgress = false
    }

    fun dismiss() {
        marker = null
        popup = null
        expanded = false
        scrollInProgress = false
    }

    fun toggleExpanded() {
        expanded = !expanded
    }

    fun onScrollInProgressChanged(isScrolling: Boolean) {
        scrollInProgress = isScrolling
    }
}

@Composable
internal fun rememberNavigatePoiTapPopupState(): NavigatePoiTapPopupState = remember { NavigatePoiTapPopupState() }

/** Opens the popup for a POI chosen elsewhere (for example from POI search), then consumes it. */
@Composable
internal fun NavigatePoiFocusTargetEffect(
    state: NavigatePoiTapPopupState,
    poiFocusTarget: PoiNavigateTarget?,
    isMetric: Boolean,
    resources: Resources,
    onPoiFocusTargetConsumed: () -> Unit,
) {
    LaunchedEffect(poiFocusTarget) {
        val target = poiFocusTarget ?: return@LaunchedEffect
        val marker =
            PoiOverlayMarker(
                key = "focus:${target.lat},${target.lon}:${target.label.orEmpty()}",
                lat = target.lat,
                lon = target.lon,
                label = target.label,
                type = target.type,
                details = target.details,
            )
        state.show(marker, buildPoiTapPopupContent(marker, isMetric = isMetric, resources = resources))
        onPoiFocusTargetConsumed()
    }
}

/** Closes the popup after the configured timeout; time spent scrolling the popup does not count. */
@Composable
internal fun NavigatePoiTapPopupTimeoutEffect(
    state: NavigatePoiTapPopupState,
    poiPopupTimeoutSeconds: Int,
    poiPopupManualCloseOnly: Boolean,
) {
    val latestScrollInProgress = rememberUpdatedState(state.scrollInProgress)
    val popup = state.popup
    LaunchedEffect(popup, state.expanded, poiPopupTimeoutSeconds, poiPopupManualCloseOnly) {
        if (popup == null || poiPopupManualCloseOnly) return@LaunchedEffect
        var remainingMs = poiPopupTimeoutSeconds.coerceAtLeast(1) * 1_000L
        while (remainingMs > 0L) {
            val tickMs = minOf(100L, remainingMs)
            delay(tickMs)
            if (!latestScrollInProgress.value) {
                remainingMs -= tickMs
            }
        }
        state.dismiss()
    }
}
