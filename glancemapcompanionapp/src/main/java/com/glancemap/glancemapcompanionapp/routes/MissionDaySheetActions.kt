package com.glancemap.glancemapcompanionapp.routes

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
    val onJourney: () -> Unit,
    val onProfile: () -> Unit,
    val onRemove: () -> Unit,
    /** Ticks the day as done (asking where the hiker really stopped) or un-ticks it. */
    val onToggleDone: () -> Unit,
    val onDismiss: () -> Unit,
)

internal fun MissionPlanDayUpdate.withMeal(
    mealIndex: Int,
    meal: MissionMeal,
): MissionPlanDayUpdate =
    when (mealIndex) {
        0 -> copy(breakfast = meal)
        1 -> copy(lunch = meal)
        else -> copy(dinner = meal)
    }

/** Planned arrival from a local `HH:mm` start and the day's walking estimate, or null if the start is invalid. */
internal fun String.missionArrivalTime(durationSeconds: Double): String? =
    runCatching {
        LocalTime
            .parse(this)
            .plusSeconds(durationSeconds.roundToInt().toLong())
            .format(DateTimeFormatter.ofPattern("HH:mm"))
    }.getOrNull()
