package com.glancemap.glancemapcompanionapp.map.overlays

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.gpxopen.PhoneGpxOpenPreviewCard
import com.glancemap.glancemapcompanionapp.map.conditions.PhoneConditionsStatus
import com.glancemap.glancemapcompanionapp.map.conditions.phoneConditionsAttribution
import com.glancemap.glancemapcompanionapp.map.controls.MapControls
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapAttribution
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapControlsActions
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapControlsState
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleBackgroundButton
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleDownloadState
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchActions
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchControlState
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchOverlay
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchResult
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchResultCard
import com.glancemap.glancemapcompanionapp.map.settings.PhoneFullscreenControl
import com.glancemap.glancemapcompanionapp.map.weather.weatherMapAttribution

internal data class PhoneMapCommonOverlayState(
    val controls: PhoneMapControlsState,
    val attributions: List<String>,
    val search: PhoneMapSearchControlState,
    val visible: Boolean,
    val download: PhoneOfflineBundleDownloadState,
    val terrain: Boolean,
    val searchResult: PhoneMapSearchResult?,
    val hasSelectedPoi: Boolean,
    val hasSelectedFeature: Boolean,
)

internal data class PhoneMapCommonOverlayActions(
    val controls: PhoneMapControlsActions,
    val search: PhoneMapSearchActions,
    val onOpenBundle: () -> Unit,
    val onDismissSearchResult: () -> Unit,
    val onNavigateSearchResult: (PhoneMapSearchResult) -> Unit,
    val onSaveSearchResult: (PhoneMapSearchResult) -> Unit,
)

internal fun phoneMapGpxPreviewVisible(
    searchOpen: Boolean,
    searchSelected: Boolean,
    poiSelected: Boolean,
    featureSelected: Boolean,
    terrain: Boolean,
): Boolean = !searchOpen && !searchSelected && (terrain || (!poiSelected && !featureSelected))

@Composable
internal fun BoxScope.PhoneMapCommonOverlays(
    state: PhoneMapCommonOverlayState,
    actions: PhoneMapCommonOverlayActions,
    afterControls: @Composable BoxScope.() -> Unit = {},
) {
    var creditsHeight by remember { mutableStateOf(0.dp) }
    val topShift = phoneMapCreditsShift(creditsHeight)
    // Only the top of the controls moves: those at the bottom keep their place.
    Box(Modifier.fillMaxSize().padding(top = topShift)) { MapControls(state.controls, actions.controls) }
    afterControls()
    val weatherCredit = weatherMapAttribution(state.controls.mapSettings.weatherOverlayEnabled, state.terrain)
    PhoneMapCredits(state.attributions + listOfNotNull(weatherCredit)) { creditsHeight = it }
    PhoneConditionsStatus(
        modifier =
            Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 72.dp + topShift, start = 48.dp, end = 48.dp),
    )
    val controls = state.controls
    // Full screen hides the search bar and its scale, unless kept or a search is open.
    val searchKept = controls.mapSettings.showsInFullscreen(PhoneFullscreenControl.SEARCH, !controls.toolbarVisible)
    if (state.search.expanded || searchKept) {
        PhoneMapSearchOverlay(state.search, actions.search, state.visible, topShift)
    }
    PhoneOfflineBundleBackgroundButton(
        download = state.download,
        visible = !state.search.expanded,
        onOpen = actions.onOpenBundle,
    )
    PhoneGpxOpenPreviewCard(
        visible =
            phoneMapGpxPreviewVisible(
                searchOpen = state.search.expanded,
                searchSelected = state.searchResult != null,
                poiSelected = state.hasSelectedPoi,
                featureSelected = state.hasSelectedFeature,
                terrain = state.terrain,
            ),
        isMetric = state.search.isMetric,
    )
    state.searchResult?.takeUnless { state.search.expanded }?.let { result ->
        PhoneMapSearchResultCard(
            result = result,
            onDismiss = actions.onDismissSearchResult,
            onNavigate = { actions.onNavigateSearchResult(result) },
            onSave = { actions.onSaveSearchResult(result) },
        )
    }
}

/** The credits start 2 dp below the status bar and the top controls 16 dp: 2 dp apart, one line fits above them. */
private val PHONE_MAP_CREDITS_ROOM = 12.dp

/**
 * How far the top controls, the search with its scale bar and the overlay status move down so that credits wrapping
 * onto more lines, such as with heat hotspots and sea marks both on, do not run into them. One line moves nothing.
 */
internal fun phoneMapCreditsShift(creditsHeight: Dp): Dp = (creditsHeight - PHONE_MAP_CREDITS_ROOM).coerceAtLeast(0.dp)

@Composable
private fun BoxScope.PhoneMapCredits(
    attributions: List<String>,
    onHeight: (Dp) -> Unit,
) {
    val density = LocalDensity.current
    val credits = attributions + listOfNotNull(phoneConditionsAttribution())
    // Without credits nothing is drawn, so nothing has to move.
    if (credits.isEmpty()) SideEffect { onHeight(0.dp) }
    PhoneMapAttribution(
        credits,
        modifier =
            Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(start = 8.dp, end = 8.dp, top = 2.dp)
                .onSizeChanged { onHeight(with(density) { it.height.toDp() }) },
    )
}
