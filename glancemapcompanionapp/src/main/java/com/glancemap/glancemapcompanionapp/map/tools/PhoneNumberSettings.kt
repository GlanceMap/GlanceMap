package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.glancemap.glancemapcompanionapp.map.settings.MAX_PHONE_LUGGAGE_WEIGHT_KG
import com.glancemap.glancemapcompanionapp.map.settings.MAX_PHONE_USER_WEIGHT_KG
import com.glancemap.glancemapcompanionapp.map.settings.MIN_PHONE_BACKPACK_WEIGHT_KG
import com.glancemap.glancemapcompanionapp.map.settings.MIN_PHONE_BIKE_WEIGHT_KG
import com.glancemap.glancemapcompanionapp.map.settings.MIN_PHONE_LUGGAGE_WEIGHT_KG
import com.glancemap.glancemapcompanionapp.map.settings.MIN_PHONE_USER_WEIGHT_KG
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfileSwitch
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings

private const val MPS_TO_KMPH = 3.6f
private const val MPS_TO_MPH = 2.2369363f
private const val FEET_PER_METER = 3.28084f
private const val KG_TO_LB = 2.2046226f

// Values shown with one decimal step by that decimal, so + and − reach every value the field shows.
private const val FLAT_SPEED_STEP = 0.1f
private const val VERTICAL_RATE_STEP = 50f
private const val VERTICAL_RATE_STEP_FEET = 100f
private const val WEIGHT_STEP = 0.1f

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

/** The speed on the flat. Hike | Bike only picks which of the two speeds is shown and edited. */
@Composable
internal fun PhoneFlatSpeedSetting(
    settings: PhoneMapGpxSettings,
    isMetric: Boolean,
    onSettingsChanged: (PhoneMapGpxSettings) -> Unit,
) {
    val spec = phoneFlatSpeedSpec(isMetric)
    val factor = phoneFlatSpeedFactor(isMetric)
    var activity by rememberSaveable { mutableStateOf(PhoneActivityProfile.HIKE) }
    PhoneActivityProfileSwitch(activity, tagPrefix = "flat-speed", onSelect = { activity = it })
    // A new field per activity, so a number still being typed for one is never saved for the other.
    key(activity) {
        PhoneNumberSetting(
            label = stringResource(R.string.map_tools_gpx_flat_speed),
            value = (settings.flatSpeed(activity) * factor).coerceIn(spec.range),
            spec = spec,
            onChange = { shown -> onSettingsChanged(settings.withFlatSpeed(activity, shown / factor)) },
        )
    }
}

/** Climbing and descending rates are stored in vertical metres per hour and shown in metres or feet. */
internal fun phoneVerticalRateFactor(isMetric: Boolean): Float = if (isMetric) 1f else FEET_PER_METER

internal fun phoneVerticalRateSpec(
    isMetric: Boolean,
    maxMetersPerHour: Float,
): PhoneNumberSpec {
    val factor = phoneVerticalRateFactor(isMetric)
    return PhoneNumberSpec(
        unit = if (isMetric) "m/h" else "ft/h",
        step = if (isMetric) VERTICAL_RATE_STEP else VERTICAL_RATE_STEP_FEET,
        range = MIN_PHONE_GPX_VERTICAL_METERS_PER_HOUR * factor..maxMetersPerHour * factor,
    )
}

/** Advanced ETA's climbing and descending rates. */
@Composable
internal fun PhoneVerticalRateSettings(
    settings: PhoneMapGpxSettings,
    isMetric: Boolean,
    onSettingsChanged: (PhoneMapGpxSettings) -> Unit,
) {
    val factor = phoneVerticalRateFactor(isMetric)
    PhoneNumberSetting(
        label = stringResource(R.string.map_tools_gpx_uphill_rate),
        value = settings.uphillVerticalMetersPerHour * factor,
        spec = phoneVerticalRateSpec(isMetric, MAX_PHONE_GPX_UPHILL_VERTICAL_METERS_PER_HOUR),
        onChange = { rate -> onSettingsChanged(settings.copy(uphillVerticalMetersPerHour = rate / factor)) },
    )
    PhoneNumberSetting(
        label = stringResource(R.string.map_tools_gpx_downhill_rate),
        value = settings.downhillVerticalMetersPerHour * factor,
        spec = phoneVerticalRateSpec(isMetric, MAX_PHONE_GPX_DOWNHILL_VERTICAL_METERS_PER_HOUR),
        onChange = { rate -> onSettingsChanged(settings.copy(downhillVerticalMetersPerHour = rate / factor)) },
    )
}

/**
 * User profile's body, backpack, luggage and bike weights. Hike | Bike only picks which of them are shown: the ones
 * that count for that activity. A ride adds the backpack and the bags on the bike, so it shows both.
 */
@Composable
internal fun PhoneWeightSettings(
    settings: PhoneGeneralSettings,
    onSettingsChanged: (PhoneGeneralSettings) -> Unit,
) {
    var activity by rememberSaveable { mutableStateOf(settings.recordingActivity) }
    val bike = activity == PhoneActivityProfile.BIKE
    val factor = phoneWeightFactor(settings.isMetric)
    PhoneActivityProfileSwitch(activity, tagPrefix = "profile-weights", onSelect = { activity = it })
    PhoneNumberSetting(
        label = stringResource(R.string.map_tools_settings_body_weight),
        value = settings.userWeightKg * factor,
        spec = phoneWeightSpec(MIN_PHONE_USER_WEIGHT_KG..MAX_PHONE_USER_WEIGHT_KG, settings.isMetric),
        onChange = { shown -> onSettingsChanged(settings.copy(userWeightKg = shown / factor)) },
    )
    PhoneNumberSetting(
        label = stringResource(R.string.map_tools_settings_backpack_weight),
        value = settings.backpackWeightKg * factor,
        spec = phoneWeightSpec(MIN_PHONE_BACKPACK_WEIGHT_KG..MAX_PHONE_BACKPACK_WEIGHT_KG, settings.isMetric),
        onChange = { shown -> onSettingsChanged(settings.copy(backpackWeightKg = shown / factor)) },
    )
    if (bike) {
        val luggage = phoneWeightSpec(MIN_PHONE_LUGGAGE_WEIGHT_KG..MAX_PHONE_LUGGAGE_WEIGHT_KG, settings.isMetric)
        PhoneNumberSetting(
            label = stringResource(R.string.map_tools_settings_luggage_weight),
            value = settings.luggageWeightKg * factor,
            spec = luggage.copy(hint = stringResource(R.string.map_tools_settings_luggage_weight_hint)),
            onChange = { shown -> onSettingsChanged(settings.copy(luggageWeightKg = shown / factor)) },
        )
        PhoneNumberSetting(
            label = stringResource(R.string.map_tools_settings_bike_weight),
            value = settings.bikeWeightKg * factor,
            spec = phoneWeightSpec(MIN_PHONE_BIKE_WEIGHT_KG..MAX_PHONE_BIKE_WEIGHT_KG, settings.isMetric),
            onChange = { shown -> onSettingsChanged(settings.copy(bikeWeightKg = shown / factor)) },
        )
    }
}

/** Weights are stored in kilograms and shown in kilograms or pounds. */
internal fun phoneWeightFactor(isMetric: Boolean): Float = if (isMetric) 1f else KG_TO_LB

internal fun phoneWeightSpec(
    kilograms: ClosedFloatingPointRange<Float>,
    isMetric: Boolean,
): PhoneNumberSpec {
    val factor = phoneWeightFactor(isMetric)
    return PhoneNumberSpec(
        unit = if (isMetric) "kg" else "lb",
        step = WEIGHT_STEP,
        range = kilograms.start * factor..kilograms.endInclusive * factor,
        decimals = 1,
    )
}
