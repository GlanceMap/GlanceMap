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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Weekend
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/**
 * Everything needed to set up one day for meal prep and lodging, in one bottom sheet. Swiping sideways, or the
 * arrows beside the title, moves to the day before or after.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TripDaySheet(
    page: TripDaySheetPage,
    people: Int,
    restDayKcal: Double,
    dayCount: Int,
    actions: TripDaySheetActions,
) {
    val day = page.day
    val weatherDay = if (day.isRestDay) day.copy(weatherLocation = page.weatherLocation) else day
    val canLoadWeather = page.canLoadWeather()
    LaunchedEffect(day.id, weatherDay.weatherKey(), day.plannedDate, day.plannedStartTime) {
        if (page.weather == null && canLoadWeather) actions.onLoadWeather(false)
    }
    val latestActions by rememberUpdatedState(actions)
    // Kept above the pages, so the hourly row stays open or closed while swiping between days.
    val hours = rememberTripDayWeatherHoursToggle()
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
            // Full height, so days of different lengths never resize the sheet.
            modifier =
                Modifier.fillMaxHeight().pointerInput(Unit) {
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
            label = "trip-day-sheet",
        ) { shown ->
            TripDaySheetContent(shown, TripDaySheetFrame(people, restDayKcal, dayCount, hours), actions)
        }
    }
}

@Composable
private fun TripDaySheetContent(
    page: TripDaySheetPage,
    frame: TripDaySheetFrame,
    actions: TripDaySheetActions,
) {
    val hours = frame.hours
    val day = page.day
    val routeDay = page.routeDay
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .navigationBarsPadding()
            .padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TripDaySheetHeader(day, routeDay, frame.dayCount, actions)
            // Right under the title: the day type decides what the rest of the sheet shows.
            TripDayTypeChip(day, actions)
        }
        // The plan of the day, then its forecast just under it on a line that never changes height.
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!day.isRestDay && routeDay != null) TripDaySchedule(day, routeDay, actions.onUpdate)
            if (!day.isRestDay && routeDay == null) {
                OutlinedButton(onClick = actions.onChooseRoute, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.trip_choose_route))
                }
            }
            if (page.hasWeatherLocation()) {
                // Only a hiking day with a planned start has hours; the Activity opens from the bottom row.
                val hasHours = routeDay != null && !day.isRestDay && day.plannedStartTime != null
                TripDayWeatherLine(
                    day = day,
                    weather = page.weather,
                    onLoad = actions.onLoadWeather.takeIf { page.canLoadWeather() },
                    hoursExpanded = hours.expanded.takeIf { hasHours },
                    onToggleHours = hours::toggle,
                )
                if (hasHours && hours.expanded) TripDayWeatherHours(day.id, page.weather, hours)
            }
        }
        TripMealTiles(
            day = day,
            people = frame.people,
            totalKcal = if (day.isRestDay) frame.restDayKcal else routeDay?.energy?.dayKcal,
            hikingKcal = routeDay?.energy?.activityKcal?.takeUnless { day.isRestDay },
            onUpdate = actions.onUpdate,
        )
        TripNightTiles(day, actions)
        HorizontalDivider()
        TripSheetBottom(day, routeDay != null, page.selected, actions)
    }
}

@Composable
private fun TripDaySheetHeader(
    day: TripPlanDay,
    routeDay: TripPlanDayUi?,
    dayCount: Int,
    actions: TripDaySheetActions,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = { actions.onPreviousDay?.invoke() },
            enabled = actions.onPreviousDay != null,
            modifier = Modifier.testTag("day-sheet-previous"),
        ) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.day_sheet_previous_day)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // The tab and the trip overview already name the route; only a name the hiker gave the day stays.
            Text(day.dayTitle(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            day.customName(routeDay)?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            TripStopReviewWarning(day)
        }
        IconButton(
            onClick = { actions.onNextDay?.invoke() },
            enabled = actions.onNextDay != null,
            modifier = Modifier.testTag("day-sheet-next"),
        ) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.day_sheet_next_day)) }
        TripDaySheetMenu(day, dayCount, actions)
    }
}

@Composable
private fun TripDaySheetMenu(
    day: TripPlanDay,
    dayCount: Int,
    actions: TripDaySheetActions,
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
                    text = { Text(stringResource(R.string.trip_choose_route)) },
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

/** "Hiking day ▾" or "Day off ▾" as one small chip; its menu switches the day's type. */
@Composable
private fun TripDayTypeChip(
    day: TripPlanDay,
    actions: TripDaySheetActions,
) {
    // A hiking day with its GPX section keeps that section: the day off is inserted and the stages move back.
    val makeDayOff = actions.onMakeDayOff?.takeIf { !day.isRestDay && day.routeId != null }
    val options = listOf(false to R.string.trip_hiking_day, true to R.string.trip_day_off)
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = true,
            onClick = { open = true },
            label = {
                Text(stringResource(if (day.isRestDay) R.string.trip_day_off else R.string.trip_hiking_day))
            },
            leadingIcon = {
                Icon(
                    if (day.isRestDay) Icons.Default.Weekend else Icons.Default.Hiking,
                    null,
                    Modifier.size(FilterChipDefaults.IconSize),
                )
            },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
            modifier = Modifier.testTag("day-sheet-type"),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (rest, label) ->
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    trailingIcon = { if (day.isRestDay == rest) Icon(Icons.Default.Check, null) },
                    onClick = {
                        open = false
                        when {
                            day.isRestDay == rest -> Unit
                            rest && makeDayOff != null -> makeDayOff()
                            else -> actions.onUpdate { it.toUpdate().copy(isRestDay = rest) }
                        }
                    },
                    modifier = Modifier.testTag("day-sheet-type-${if (rest) "off" else "hike"}"),
                )
            }
        }
    }
}

/** What every page of the sheet shares: the trip's hikers and day count, and the hourly row's state. */
private data class TripDaySheetFrame(
    val people: Int,
    val restDayKcal: Double,
    val dayCount: Int,
    val hours: TripDayWeatherHoursToggle,
)

private val DAY_SWIPE_DISTANCE = 64.dp
