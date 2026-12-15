package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.gpx.MAX_PHONE_GPX_DOWNHILL_VERTICAL_METERS_PER_HOUR
import com.glancemap.glancemapcompanionapp.map.gpx.MAX_PHONE_GPX_FLAT_SPEED_METERS_PER_SECOND
import com.glancemap.glancemapcompanionapp.map.gpx.MAX_PHONE_GPX_UPHILL_VERTICAL_METERS_PER_HOUR
import com.glancemap.glancemapcompanionapp.map.gpx.MIN_PHONE_GPX_FLAT_SPEED_METERS_PER_SECOND
import com.glancemap.glancemapcompanionapp.map.gpx.MIN_PHONE_GPX_VERTICAL_METERS_PER_HOUR
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.settings.MAX_PHONE_BACKPACK_WEIGHT_KG
import com.glancemap.glancemapcompanionapp.map.settings.MAX_PHONE_BIKE_WEIGHT_KG
import com.glancemap.glancemapcompanionapp.map.settings.MAX_PHONE_USER_WEIGHT_KG
import com.glancemap.glancemapcompanionapp.map.settings.MIN_PHONE_BACKPACK_WEIGHT_KG
import com.glancemap.glancemapcompanionapp.map.settings.MIN_PHONE_BIKE_WEIGHT_KG
import com.glancemap.glancemapcompanionapp.map.settings.MIN_PHONE_USER_WEIGHT_KG
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings

private const val MPS_TO_KMPH = 3.6f
private const val MPS_TO_MPH = 2.2369363f

// Values shown with one decimal step by that decimal, so + and − reach every value the field shows.
private const val FLAT_SPEED_STEP = 0.1f
private const val VERTICAL_RATE_STEP = 50f
private const val WEIGHT_STEP_KG = 0.1f

/** Flat speed is stored in m/s and shown in km/h or mph. */
internal fun phoneFlatSpeedFactor(isMetric: Boolean): Float = if (isMetric) MPS_TO_KMPH else MPS_TO_MPH

internal fun phoneFlatSpeedSpec(isMetric: Boolean): PhoneNumberSpec {
    val factor = phoneFlatSpeedFactor(isMetric)
    return PhoneNumberSpec(
        unit = if (isMetric) "km/h" else "mph",
        step = FLAT_SPEED_STEP,
        range =
            MIN_PHONE_GPX_FLAT_SPEED_METERS_PER_SECOND * factor..MAX_PHONE_GPX_FLAT_SPEED_METERS_PER_SECOND * factor,
        decimals = 1,
    )
}

@Composable
internal fun PhoneFlatSpeedSetting(
    settings: PhoneMapGpxSettings,
    isMetric: Boolean,
    onSettingsChanged: (PhoneMapGpxSettings) -> Unit,
) {
    val spec = phoneFlatSpeedSpec(isMetric)
    val factor = phoneFlatSpeedFactor(isMetric)
    PhoneNumberSetting(
        label = stringResource(R.string.map_tools_gpx_flat_speed),
        value = (settings.flatSpeedMetersPerSecond * factor).coerceIn(spec.range),
        spec = spec,
        onChange = { shown -> onSettingsChanged(settings.copy(flatSpeedMetersPerSecond = shown / factor)) },
    )
}

/** Advanced ETA's climbing and descending rates, in vertical metres per hour. */
@Composable
internal fun PhoneVerticalRateSettings(
    settings: PhoneMapGpxSettings,
    onSettingsChanged: (PhoneMapGpxSettings) -> Unit,
) {
    PhoneNumberSetting(
        label = stringResource(R.string.map_tools_gpx_uphill_rate),
        value = settings.uphillVerticalMetersPerHour,
        spec =
            PhoneNumberSpec(
                "m/h",
                VERTICAL_RATE_STEP,
                MIN_PHONE_GPX_VERTICAL_METERS_PER_HOUR..MAX_PHONE_GPX_UPHILL_VERTICAL_METERS_PER_HOUR,
            ),
        onChange = { rate -> onSettingsChanged(settings.copy(uphillVerticalMetersPerHour = rate)) },
    )
    PhoneNumberSetting(
        label = stringResource(R.string.map_tools_gpx_downhill_rate),
        value = settings.downhillVerticalMetersPerHour,
        spec =
            PhoneNumberSpec(
                "m/h",
                VERTICAL_RATE_STEP,
                MIN_PHONE_GPX_VERTICAL_METERS_PER_HOUR..MAX_PHONE_GPX_DOWNHILL_VERTICAL_METERS_PER_HOUR,
            ),
        onChange = { rate -> onSettingsChanged(settings.copy(downhillVerticalMetersPerHour = rate)) },
    )
}

/**
 * Body, carried and bike weights, shared by the User profile and the Record panel. The carried weight is
 * "Backpack" for hiking and "Luggage" for cycling, as on the watch; the bike weight shows only for cycling.
 * [profile] is the recording's own while one is active.
 */
@Composable
internal fun PhoneWeightSettings(
    settings: PhoneGeneralSettings,
    onSettingsChanged: (PhoneGeneralSettings) -> Unit,
    profile: PhoneActivityProfile = settings.activityProfile,
) {
    val bike = profile == PhoneActivityProfile.BIKE
    PhoneNumberSetting(
        label = stringResource(R.string.map_tools_settings_body_weight),
        value = settings.userWeightKg,
        spec = phoneWeightSpec(MIN_PHONE_USER_WEIGHT_KG..MAX_PHONE_USER_WEIGHT_KG),
        onChange = { kg -> onSettingsChanged(settings.copy(userWeightKg = kg)) },
    )
    PhoneNumberSetting(
        label =
            stringResource(
                if (bike) R.string.map_tools_settings_luggage_weight else R.string.map_tools_settings_backpack_weight,
            ),
        value = settings.backpackWeightKg,
        spec = phoneWeightSpec(MIN_PHONE_BACKPACK_WEIGHT_KG..MAX_PHONE_BACKPACK_WEIGHT_KG),
        onChange = { kg -> onSettingsChanged(settings.copy(backpackWeightKg = kg)) },
    )
    if (bike) {
        PhoneNumberSetting(
            label = stringResource(R.string.map_tools_settings_bike_weight),
            value = settings.bikeWeightKg,
            spec = phoneWeightSpec(MIN_PHONE_BIKE_WEIGHT_KG..MAX_PHONE_BIKE_WEIGHT_KG),
            onChange = { kg -> onSettingsChanged(settings.copy(bikeWeightKg = kg)) },
        )
    }
}

internal fun phoneWeightSpec(range: ClosedFloatingPointRange<Float>) = PhoneNumberSpec("kg", WEIGHT_STEP_KG, range, 1)
