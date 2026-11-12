package com.glancemap.glancemapcompanionapp.weather

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.PhoneMapPopupAction
import com.glancemap.glancemapcompanionapp.map.PhoneMapPromptBanner

/** Asks for the weather point while the map is in weather-point selection. */
@Composable
internal fun BoxScope.weatherMapSelectionCard(
    onUseCenter: () -> Unit,
    onCancel: () -> Unit,
) {
    PhoneMapPromptBanner(
        title = stringResource(R.string.weather_choose_location),
        hint = stringResource(R.string.weather_choose_location_hint),
        onCancel = onCancel,
        primaryAction = PhoneMapPopupAction(stringResource(R.string.discovery_use_center), onUseCenter),
    )
}
