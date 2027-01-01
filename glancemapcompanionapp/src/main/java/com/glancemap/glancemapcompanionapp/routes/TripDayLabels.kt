package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.weather.weatherTemperatureRange
import kotlin.math.roundToInt

@Composable
internal fun TripDayWeatherUiState?.compactForecast(day: TripPlanDay): String =
    when {
        day.plannedDate == null -> stringResource(R.string.trip_weather_date_needed)
        day.forecastTooFarAhead() -> stringResource(R.string.trip_forecast_later)
        this?.isLoading == true -> stringResource(R.string.trip_plan_loading_day_weather)
        else -> forecastMetrics()
    }

@Composable
private fun TripDayWeatherUiState?.forecastMetrics(): String {
    val daily = this?.samples.orEmpty().mapNotNull(TripDayWeatherSampleUi::dailyOutlook)
    val low = daily.mapNotNull { it.minimumTemperatureCelsius }.minOrNull()
    val high = daily.mapNotNull { it.maximumTemperatureCelsius }.maxOrNull()
    val rain = daily.mapNotNull { it.precipitationProbabilityPercent }.maxOrNull()
    val metrics =
        listOfNotNull(
            if (low != null && high != null) weatherTemperatureRange(low, high) else null,
            rain?.let { stringResource(R.string.trip_plan_rain_value, it.roundToInt()) },
            if (this?.samples?.any { it.isCached } == true) stringResource(R.string.trip_saved_forecast) else null,
        )
    return metrics.takeIf { it.isNotEmpty() }?.joinToString(" · ") ?: stringResource(
        if (
            this?.samples?.isNotEmpty() == true
        ) {
            R.string.trip_plan_forecast_unavailable
        } else {
            R.string.trip_plan_day_weather
        },
    )
}

internal fun TripMeal.labelResource(): Int =
    when (this) {
        TripMeal.UNPLANNED -> R.string.trip_unplanned
        TripMeal.PACK -> R.string.trip_pack
        TripMeal.PROVIDED -> R.string.trip_provided
        TripMeal.NOT_NEEDED -> R.string.trip_skip
    }

/** Shorter meal labels for the day sheet's segmented buttons. */
internal fun TripMeal.shortLabelResource(): Int =
    when (this) {
        TripMeal.PROVIDED -> R.string.day_sheet_meal_provided
        else -> labelResource()
    }

internal fun TripOvernight.labelResource(): Int =
    when (this) {
        TripOvernight.UNPLANNED -> R.string.trip_unplanned
        TripOvernight.BIVOUAC -> R.string.trip_bivouac
        TripOvernight.REFUGE -> R.string.trip_refuge
        TripOvernight.CAMPSITE -> R.string.trip_campsite
        TripOvernight.OTHER -> R.string.trip_other_stay
        TripOvernight.NONE -> R.string.trip_no_stay
    }

internal fun TripBooking.labelResource(): Int =
    when (this) {
        TripBooking.NOT_REQUIRED -> R.string.trip_booking_not_required
        TripBooking.TO_BOOK -> R.string.trip_to_book
        TripBooking.BOOKED -> R.string.trip_booked
    }

private val BOOKABLE_STAYS = setOf(TripOvernight.REFUGE, TripOvernight.CAMPSITE, TripOvernight.OTHER)

internal fun TripOvernight.isBookable(): Boolean = this in BOOKABLE_STAYS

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
internal fun TripPlanDay.customName(routeDay: TripPlanDayUi?): String? {
    val typed = name?.trim()
    return typed?.takeUnless { it.isEmpty() || it.looksLikeTimestamp() || it == routeDay?.route?.displayName }
}
