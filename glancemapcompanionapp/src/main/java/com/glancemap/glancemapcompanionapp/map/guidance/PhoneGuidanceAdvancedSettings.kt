package com.glancemap.glancemapcompanionapp.map.guidance

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapSettingPicker
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapsToggle

/** Guidance settings > Advanced. */
@Composable
internal fun PhoneGuidanceAdvancedSettings(
    settings: PhoneGuidanceFeedbackSettings,
    onChange: (PhoneGuidanceFeedbackSettings) -> Unit,
) {
    PhoneGuidanceOptions(settings, onChange)
    MapToolsMapsToggle(
        label = stringResource(R.string.phone_guidance_screen_off_saver),
        checked = settings.screenOffSaverEnabled,
        onCheckedChange = { onChange(settings.copy(screenOffSaverEnabled = it)) },
    )
    MapToolsMapsToggle(
        label = stringResource(R.string.phone_guidance_elevation_progress),
        checked = settings.elevationProgressEnabled,
        onCheckedChange = { onChange(settings.copy(elevationProgressEnabled = it)) },
    )
}

@Composable
private fun PhoneGuidanceOptions(
    settings: PhoneGuidanceFeedbackSettings,
    onChange: (PhoneGuidanceFeedbackSettings) -> Unit,
) {
    val startOptions =
        listOf(
            "GO_TO_START" to stringResource(R.string.phone_guidance_route_start_beginning),
            "NEAREST_POINT" to stringResource(R.string.phone_guidance_route_start_nearest),
            "ASK" to stringResource(R.string.phone_guidance_route_start_ask),
        )
    MapToolsMapSettingPicker(
        label = stringResource(R.string.phone_guidance_route_start),
        selectedLabel = startOptions.first { it.first == settings.routeStartBehavior }.second,
        options = startOptions,
        onSelect = { value ->
            onChange(settings.copy(routeStartBehavior = value))
        },
    )
    val reverseOptions =
        listOf(
            "ASK" to stringResource(R.string.phone_guidance_reverse_near_end),
            "NEVER" to stringResource(R.string.phone_guidance_reverse_never),
        )
    MapToolsMapSettingPicker(
        label = stringResource(R.string.phone_guidance_reverse_suggestion),
        selectedLabel = reverseOptions.first { it.first == settings.reverseSuggestionMode }.second,
        options = reverseOptions,
        onSelect = { value ->
            onChange(settings.copy(reverseSuggestionMode = value))
        },
    )
    val turnOptions =
        listOf(
            "ALL" to stringResource(R.string.phone_guidance_turn_alerts_all),
            "IMPORTANT" to stringResource(R.string.phone_guidance_turn_alerts_important),
            "OFF" to stringResource(R.string.phone_guidance_turn_alerts_off),
        )
    MapToolsMapSettingPicker(
        label = stringResource(R.string.phone_guidance_turn_alerts),
        selectedLabel = turnOptions.first { it.first == settings.turnAlertsMode }.second,
        options = turnOptions,
        onSelect = { value ->
            onChange(settings.copy(turnAlertsMode = value))
        },
    )
    PhoneOffRouteOptions(settings, onChange)
}
