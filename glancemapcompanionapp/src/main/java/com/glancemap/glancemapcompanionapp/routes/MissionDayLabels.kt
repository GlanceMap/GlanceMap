package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.weather.weatherTemperatureRange
import kotlin.math.roundToInt

@Composable
internal fun MissionDayWeatherUiState?.compactForecast(day: MissionPlanDay): String =
    when {
        day.plannedDate == null -> stringResource(R.string.adventure_weather_date_needed)
        day.forecastTooFarAhead() -> stringResource(R.string.adventure_forecast_later)
        this?.isLoading == true -> stringResource(R.string.mission_plan_loading_day_weather)
        else -> forecastMetrics()
    }

@Composable
private fun MissionDayWeatherUiState?.forecastMetrics(): String {
    val daily = this?.samples.orEmpty().mapNotNull(MissionDayWeatherSampleUi::dailyOutlook)
    val low = daily.mapNotNull { it.minimumTemperatureCelsius }.minOrNull()
    val high = daily.mapNotNull { it.maximumTemperatureCelsius }.maxOrNull()
    val rain = daily.mapNotNull { it.precipitationProbabilityPercent }.maxOrNull()
    val metrics =
        listOfNotNull(
            if (low != null && high != null) weatherTemperatureRange(low, high) else null,
            rain?.let { stringResource(R.string.mission_plan_rain_value, it.roundToInt()) },
            if (this?.samples?.any { it.isCached } == true) stringResource(R.string.adventure_saved_forecast) else null,
        )
    return metrics.takeIf { it.isNotEmpty() }?.joinToString(" · ") ?: stringResource(
        if (
            this?.samples?.isNotEmpty() == true
        ) {
            R.string.mission_plan_forecast_unavailable
        } else {
            R.string.mission_plan_day_weather
        },
    )
}

internal fun MissionMeal.labelResource(): Int =
    when (this) {
        MissionMeal.UNPLANNED -> R.string.adventure_unplanned
        MissionMeal.PACK -> R.string.adventure_pack
        MissionMeal.PROVIDED -> R.string.adventure_provided
        MissionMeal.NOT_NEEDED -> R.string.adventure_skip
    }

/** Shorter meal labels for the day sheet's segmented buttons. */
internal fun MissionMeal.shortLabelResource(): Int =
    when (this) {
        MissionMeal.PROVIDED -> R.string.day_sheet_meal_provided
        else -> labelResource()
    }

internal fun MissionOvernight.labelResource(): Int =
    when (this) {
        MissionOvernight.UNPLANNED -> R.string.adventure_unplanned
        MissionOvernight.BIVOUAC -> R.string.adventure_bivouac
        MissionOvernight.REFUGE -> R.string.adventure_refuge
        MissionOvernight.CAMPSITE -> R.string.adventure_campsite
        MissionOvernight.OTHER -> R.string.adventure_other_stay
        MissionOvernight.NONE -> R.string.adventure_no_stay
    }

internal fun MissionBooking.labelResource(): Int =
    when (this) {
        MissionBooking.NOT_REQUIRED -> R.string.adventure_booking_not_required
        MissionBooking.TO_BOOK -> R.string.adventure_to_book
        MissionBooking.BOOKED -> R.string.adventure_booked
    }

private val BOOKABLE_STAYS = setOf(MissionOvernight.REFUGE, MissionOvernight.CAMPSITE, MissionOvernight.OTHER)

internal fun MissionOvernight.isBookable(): Boolean = this in BOOKABLE_STAYS

/**
 * True for names that are only digits and separators, such as "26 11:20" from a GPX timestamp; the row shows the
 * route's name instead.
 */
internal fun String.looksLikeTimestamp(): Boolean = TIMESTAMP_NAME.matches(trim())

private val TIMESTAMP_NAME = Regex("[0-9][0-9\\s:./-]*")

/**
 * The name the hiker gave the day, or null when there is none or it only repeats its GPX's title or a GPX
 * timestamp; the overview names the route on its own.
 */
internal fun MissionPlanDay.customName(routeDay: MissionPlanDayUi?): String? {
    val typed = name?.trim()
    return typed?.takeUnless { it.isEmpty() || it.looksLikeTimestamp() || it == routeDay?.route?.displayName }
}
