package com.glancemap.glancemapcompanionapp.map.overlays

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    MapControls(state.controls, actions.controls)
    afterControls()
    PhoneMapAttribution(
        state.attributions + listOfNotNull(phoneConditionsAttribution()),
        modifier =
            Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(start = 8.dp, end = 8.dp, top = 2.dp),
    )
    PhoneConditionsStatus(
        modifier =
            Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 72.dp, start = 48.dp, end = 48.dp),
    )
    val controls = state.controls
    // Full screen hides the search bar and its scale, unless kept or a search is open.
    val searchKept = controls.mapSettings.showsInFullscreen(PhoneFullscreenControl.SEARCH, !controls.toolbarVisible)
    if (state.search.expanded || searchKept) {
        PhoneMapSearchOverlay(state.search, actions.search, state.visible)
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
