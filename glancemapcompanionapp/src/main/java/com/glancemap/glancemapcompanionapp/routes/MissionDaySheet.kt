@file:Suppress("FunctionNaming")

package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import kotlin.math.roundToInt

/**
 * Everything needed to set up one day for meal prep and lodging, in one bottom sheet. Swiping sideways, or the
 * arrows beside the title, moves to the day before or after.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MissionDaySheet(
    page: MissionDaySheetPage,
    people: Int,
    restDayKcal: Double,
    dayCount: Int,
    actions: MissionDaySheetActions,
) {
    val day = page.day
    val weatherDay = if (day.isRestDay) day.copy(weatherLocation = page.weatherLocation) else day
    val hasWeatherLocation = if (day.isRestDay) page.weatherLocation != null else page.routeDay != null
    val canLoadWeather = day.hasForecastDate() && hasWeatherLocation
    LaunchedEffect(day.id, weatherDay.weatherKey(), day.plannedDate, day.plannedStartTime) {
        if (page.weather == null && canLoadWeather) actions.onLoadWeather(false)
    }
    val latestActions by rememberUpdatedState(actions)
    ModalBottomSheet(
        onDismissRequest = actions.onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        AnimatedContent(
            targetState = page,
            contentKey = { it.day.id },
            transitionSpec = {
                val forward = targetState.day.dayNumber > initialState.day.dayNumber
                val enter = slideInHorizontally { width -> if (forward) width else -width } + fadeIn()
                val exit = slideOutHorizontally { width -> if (forward) -width else width } + fadeOut()
                enter togetherWith exit
            },
            modifier =
                Modifier.pointerInput(Unit) {
                    var dragged = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dragged = 0f },
                        onDragEnd = {
                            when {
                                dragged <= -DAY_SWIPE_DISTANCE.toPx() -> latestActions.onNextDay?.invoke()
                                dragged >= DAY_SWIPE_DISTANCE.toPx() -> latestActions.onPreviousDay?.invoke()
                            }
                        },
                        onHorizontalDrag = { _, amount -> dragged += amount },
                    )
                },
            label = "mission-day-sheet",
        ) { shown ->
            MissionDaySheetContent(shown, people, restDayKcal, dayCount, actions)
        }
    }
}

@Composable
private fun MissionDaySheetContent(
    page: MissionDaySheetPage,
    people: Int,
    restDayKcal: Double,
    dayCount: Int,
    actions: MissionDaySheetActions,
) {
    val day = page.day
    val routeDay = page.routeDay
    val weatherDay = if (day.isRestDay) day.copy(weatherLocation = page.weatherLocation) else day
    val canLoadWeather =
        day.hasForecastDate() && if (day.isRestDay) page.weatherLocation != null else routeDay != null
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .navigationBarsPadding()
            .padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        MissionDaySheetHeader(day, routeDay, dayCount, actions)
        if (!day.isRestDay && routeDay != null) MissionDaySchedule(day, routeDay, actions.onUpdate)
        MissionDayTypeToggle(day, actions.onUpdate)
        if (!day.isRestDay) {
            if (routeDay == null) {
                OutlinedButton(onClick = actions.onChooseRoute, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.adventure_choose_route))
                }
            } else {
                MissionDayStats(routeDay)
            }
        }
        MissionSheetWeather(weatherDay, page.weather, canLoadWeather, actions)
        val dayKcal = if (day.isRestDay) restDayKcal else routeDay?.energy?.dayKcal
        MissionSheetMeals(day, people, dayKcal, actions.onUpdate)
        MissionSheetNight(day, actions)
        day.notes?.let { notes ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.day_sheet_notes), style = MaterialTheme.typography.titleSmall)
                Text(notes, style = MaterialTheme.typography.bodyMedium)
            }
        }
        HorizontalDivider()
        MissionSheetActionRow(routeDay != null, page.selected, actions)
    }
}

@Composable
private fun MissionDaySheetHeader(
    day: MissionPlanDay,
    routeDay: MissionPlanDayUi?,
    dayCount: Int,
    actions: MissionDaySheetActions,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = { actions.onPreviousDay?.invoke() },
            enabled = actions.onPreviousDay != null,
            modifier = Modifier.testTag("day-sheet-previous"),
        ) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.day_sheet_previous_day)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(day.dayTitle(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            (day.name ?: routeDay?.route?.displayName)?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            MissionStopReviewWarning(day)
        }
        IconButton(
            onClick = { actions.onNextDay?.invoke() },
            enabled = actions.onNextDay != null,
            modifier = Modifier.testTag("day-sheet-next"),
        ) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.day_sheet_next_day)) }
        MissionDaySheetMenu(day, dayCount, actions)
    }
}

@Composable
private fun MissionDaySheetMenu(
    day: MissionPlanDay,
    dayCount: Int,
    actions: MissionDaySheetActions,
) {
    var open by remember { mutableStateOf(false) }
    val close: (() -> Unit) -> Unit = { action ->
        open = false
        action()
    }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Default.MoreVert, stringResource(R.string.day_sheet_more))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (!day.isRestDay) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.adventure_choose_route)) },
                    onClick = { close(actions.onChooseRoute) },
                )
            }
            if (day.stageGroupId != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.stage_change_arrival)) },
                    onClick = { close(actions.onChangeArrival) },
                )
            }
            if (!day.isRestDay) {
                DropdownMenuItem(
                    text = {
                        Text(
                            if (day.completed) {
                                stringResource(R.string.day_done_reopen)
                            } else {
                                stringResource(R.string.day_done_mark, day.dayNumber)
                            },
                        )
                    },
                    onClick = { close(actions.onToggleDone) },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.day_sheet_remove_day)) },
                onClick = { close(actions.onRemove) },
                enabled = dayCount > 1,
            )
        }
    }
}

@Composable
private fun MissionDayTypeToggle(
    day: MissionPlanDay,
    onUpdate: ((MissionPlanDay) -> MissionPlanDayUpdate) -> Unit,
) {
    val options = listOf(false to R.string.adventure_hiking_day, true to R.string.adventure_day_off)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { position, (rest, label) ->
                SegmentedButton(
                    selected = day.isRestDay == rest,
                    onClick = { if (day.isRestDay != rest) onUpdate { it.toUpdate().copy(isRestDay = rest) } },
                    shape = SegmentedButtonDefaults.itemShape(position, options.size),
                ) { Text(stringResource(label)) }
            }
        }
        if (day.stageGroupId != null) {
            Text(
                stringResource(R.string.stage_linked_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MissionDayStats(routeDay: MissionPlanDayUi) {
    val briefing = routeDay.briefing
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        MissionStatTile(stringResource(R.string.recap_distance), briefing.distanceMeters.toMissionPlanDistance())
        MissionStatTile(
            stringResource(R.string.day_sheet_up_down),
            "${briefing.ascentMeters.roundToInt()}/${briefing.descentMeters.roundToInt()} m",
        )
        MissionStatTile(
            stringResource(R.string.recap_walking),
            briefing.estimatedDurationSeconds.toMissionPlanDuration(),
        )
        MissionStatTile(
            stringResource(R.string.day_sheet_burn),
            routeDay.energy.activityKcal.kcalOrDash(),
            highlighted = true,
        )
    }
}

@Composable
private fun MissionSheetWeather(
    day: MissionPlanDay,
    weather: MissionDayWeatherUiState?,
    canLoad: Boolean,
    actions: MissionDaySheetActions,
) {
    val samples = weather?.samples.orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.day_sheet_weather),
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
            )
            if (weather?.isLoading == true) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                IconButton(onClick = { actions.onLoadWeather(true) }, enabled = canLoad) {
                    Icon(Icons.Default.Refresh, stringResource(R.string.day_sheet_refresh_weather))
                }
            }
        }
        if (day.isRestDay) {
            Text(
                day.weatherLocation?.label ?: stringResource(R.string.adventure_rest_weather_location),
                style = MaterialTheme.typography.bodySmall,
            )
            if (day.weatherLocation == null) {
                TextButton(onClick = actions.onDetails) { Text(stringResource(R.string.adventure_set_location)) }
            }
        }
        if (samples.isEmpty()) {
            Text(weather.compactForecast(day), style = MaterialTheme.typography.bodySmall)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                samples.forEach { sample -> MissionWeatherSampleTile(sample) }
            }
            Text(stringResource(R.string.adventure_weather_attribution), style = MaterialTheme.typography.labelSmall)
        }
        weather?.message?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun RowScope.MissionWeatherSampleTile(sample: MissionDayWeatherSampleUi) {
    val scheduled = sample.scheduledOutlook
    val daily = sample.dailyOutlook
    val temperature =
        scheduled?.temperatureCelsius?.toMissionWeatherTemperature()
            ?: daily?.let { outlook ->
                val low = outlook.minimumTemperatureCelsius?.roundToInt()
                val high = outlook.maximumTemperatureCelsius?.roundToInt()
                if (low != null && high != null) "$low–$high°C" else null
            }
    val rain = (scheduled?.precipitationProbabilityPercent ?: daily?.precipitationProbabilityPercent)?.roundToInt()
    val label =
        listOfNotNull(
            stringResource(sample.target.position.labelResource()),
            sample.scheduledTimeIso8601?.toMissionWeatherTimeText(),
        ).joinToString(" ")
    val value =
        if (sample.forecast == null) {
            "—"
        } else {
            listOfNotNull(temperature, rain?.let { stringResource(R.string.mission_plan_rain_value, it) })
                .joinToString(" · ")
                .ifEmpty { "—" }
        }
    MissionStatTile(label, value, highlighted = (rain ?: 0) >= RAIN_HIGHLIGHT_PERCENT)
}

@Composable
private fun MissionSheetMeals(
    day: MissionPlanDay,
    people: Int,
    dayKcal: Double?,
    onUpdate: ((MissionPlanDay) -> MissionPlanDayUpdate) -> Unit,
) {
    val choices = listOf(MissionMeal.PACK, MissionMeal.PROVIDED, MissionMeal.NOT_NEEDED)
    val meals = listOf(R.string.adventure_breakfast, R.string.adventure_lunch, R.string.adventure_dinner)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                pluralStringResource(R.plurals.day_sheet_meals, people, people),
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
            )
            dayKcal?.takeIf { it > 0.0 }?.let {
                Text(
                    stringResource(R.string.day_sheet_day_need, it.toKcalText()),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        meals.forEachIndexed { mealIndex, label ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(label),
                    Modifier.width(MEAL_LABEL_WIDTH),
                    style = MaterialTheme.typography.bodyMedium,
                )
                SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                    choices.forEachIndexed { position, meal ->
                        val selected = day.meals[mealIndex] == meal
                        // Tapping the selected choice again returns the meal to "unplanned".
                        val next = if (selected) MissionMeal.UNPLANNED else meal
                        SegmentedButton(
                            selected = selected,
                            onClick = { onUpdate { it.toUpdate().withMeal(mealIndex, next) } },
                            shape = SegmentedButtonDefaults.itemShape(position, choices.size),
                            icon = {},
                        ) { Text(stringResource(meal.shortLabelResource()), maxLines = 1) }
                    }
                }
            }
        }
    }
}

private val MEAL_LABEL_WIDTH = 76.dp
private val DAY_SWIPE_DISTANCE = 64.dp
private const val RAIN_HIGHLIGHT_PERCENT = 50
