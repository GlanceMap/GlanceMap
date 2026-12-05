package com.glancemap.glancemapcompanionapp.map.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.PhoneMapPlaceCard
import com.glancemap.glancemapcompanionapp.map.mapsforge.phoneMapPlaceShortcuts

@Composable
internal fun BoxScope.phoneMapSearchOverlay(
    presentation: PhoneMapSearchControlState,
    actions: PhoneMapSearchActions,
    isVisible: Boolean,
) {
    Column(
        modifier =
            Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        phoneMapSearchControl(
            presentation = presentation,
            actions = actions,
            modifier = Modifier.fillMaxWidth().padding(start = 48.dp, end = 56.dp),
        )
        if (isVisible && presentation.expanded) {
            PhoneMapSearchPanel(
                state = presentation.search,
                actions = actions,
                center = PhoneMapCoordinate(presentation.camera.latitude, presentation.camera.longitude),
                isMetric = presentation.isMetric,
            )
        }
    }
}

@Composable
internal fun BoxScope.phoneMapSearchResultCard(
    result: PhoneMapSearchResult,
    onDismiss: () -> Unit,
    onNavigate: () -> Unit,
    onSave: () -> Unit,
) {
    PhoneMapPlaceCard(
        title = result.label,
        onDismiss = onDismiss,
        eyebrow = stringResource(R.string.map_popup_search_result),
        subtitle = result.detail.takeIf(String::isNotBlank),
        actions = phoneMapPlaceShortcuts(onNavigate = onNavigate, onSave = onSave),
    )
}
