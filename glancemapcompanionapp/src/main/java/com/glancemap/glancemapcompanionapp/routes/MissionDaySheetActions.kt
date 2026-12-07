package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/** Callbacks for one day in the adventure recap's day sheet. */
data class MissionDaySheetActions(
    val onUpdate: ((MissionPlanDay) -> MissionPlanDayUpdate) -> Unit,
    val onChooseRoute: () -> Unit,
    val onDetails: () -> Unit,
    val onChangeArrival: () -> Unit,
    val onLoadWeather: (Boolean) -> Unit,
    val onSetToday: () -> Unit,
    /** Opens the day in the map's Hike panel, with its elevation profile and weather along the route. */
    val onOpenHike: () -> Unit,
    val onRemove: () -> Unit,
    /** Ticks the day as done (asking where the hiker really stopped) or un-ticks it. */
    val onToggleDone: () -> Unit,
    val onDismiss: () -> Unit,
    /** Shows the day before or after this one; null at either end of the adventure. */
    val onPreviousDay: (() -> Unit)? = null,
    val onNextDay: (() -> Unit)? = null,
    /** Day off on a hiking day with a GPX: inserts a day off here and moves the stages back one day. */
    val onMakeDayOff: (() -> Unit)? = null,
    /** Sends this day's part of the GPX to the watch, as the Activity's Send to Watch does; null with no watch. */
    val onSendToWatch: (() -> Unit)? = null,
    /** True while a day is being cut from its GPX for the watch. */
    val preparingTransfer: Boolean = false,
)

/** What one day's sheet shows; swiping swaps the whole page for the day before or after. */
internal data class MissionDaySheetPage(
    val day: MissionPlanDay,
    val routeDay: MissionPlanDayUi?,
    val weather: MissionDayWeatherUiState?,
    val weatherLocation: WeatherForecastLocation?,
    val selected: Boolean,
)

/** Whether the day has a place to forecast: its GPX section, or for a day off the place it is spent. */
internal fun MissionDaySheetPage.hasWeatherLocation(): Boolean {
    val place = if (day.isRestDay) weatherLocation else routeDay
    return place != null
}

/** The forecast can load: a place, and a date within the forecast's reach. */
internal fun MissionDaySheetPage.canLoadWeather(): Boolean = day.hasForecastDate() && hasWeatherLocation()

internal fun MissionPlanDayUpdate.withMeal(
    mealIndex: Int,
    meal: MissionMeal,
): MissionPlanDayUpdate =
    when (mealIndex) {
        0 -> copy(breakfast = meal)
        1 -> copy(lunch = meal)
        else -> copy(dinner = meal)
    }

/**
 * Planned arrival from a local `HH:mm` start, the day's walking estimate and its planned breaks, or null if the
 * start is invalid.
 */
internal fun String.missionArrivalTime(
    durationSeconds: Double,
    breakMinutes: Int = 0,
): String? =
    runCatching {
        LocalTime
            .parse(this)
            .plusSeconds(durationSeconds.roundToInt().toLong())
            .plusMinutes(breakMinutes.toLong())
            .format(DateTimeFormatter.ofPattern("HH:mm"))
    }.getOrNull()
