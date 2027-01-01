package com.glancemap.glancemapcompanionapp.weather

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupAction
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPromptCard
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPromptPosition

/** Asks for the weather point in the full-width top card, so the hint and the action are never cut off. */
@Composable
internal fun BoxScope.WeatherMapSelectionCard(
    onUseCenter: () -> Unit,
    onCancel: () -> Unit,
) {
    PhoneMapPromptCard(
        title = stringResource(R.string.weather_choose_location),
        hint = stringResource(R.string.weather_choose_location_hint),
        onCancel = onCancel,
        primaryAction = PhoneMapPopupAction(stringResource(R.string.discovery_use_center), onUseCenter),
        position = PhoneMapPromptPosition.TOP_FULL_WIDTH,
    )
}
