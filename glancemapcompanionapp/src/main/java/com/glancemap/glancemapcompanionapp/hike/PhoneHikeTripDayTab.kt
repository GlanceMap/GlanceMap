package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.routes.TripPlanDay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun TripPlanDay.tabDay(): PhoneHikeTabDay {
    val ownName = name?.trim()?.takeIf(String::isNotEmpty)
    return PhoneHikeTabDay(dayNumber, plannedDate, ownName)
}

/** Names [routeId]'s tab by [day], or by its GPX again when [day] is null. */
internal fun PhoneHikeWorkspaceData.withTabDay(
    routeId: String,
    day: PhoneHikeTabDay?,
): PhoneHikeWorkspaceData = copy(tabDays = if (day == null) tabDays - routeId else tabDays + (routeId to day))

/** What follows "Day N" in the tab: the day's own name, else its short date. */
internal fun PhoneHikeTabDay.detail(locale: Locale): String? {
    val shortDate = DateTimeFormatter.ofPattern("d MMM", locale)
    return name ?: localDate()?.format(shortDate)
}

/** "Day 1 · 8 Dec" for a trip day, the GPX title for any other activity. */
@Composable
internal fun phoneHikeTabLabel(
    data: PhoneHikeWorkspaceData,
    routeId: String,
): String {
    val day = data.tabDays[routeId] ?: return data.tabTitle(routeId)
    return day.detail(Locale.getDefault())?.let { stringResource(R.string.stage_day_date, day.number, it) }
        ?: stringResource(R.string.recap_day_number, day.number)
}

/**
 * The day on which the header's departure needs no date. The tab of an unnamed trip day already gives its date, so
 * that is its day; everywhere else it is [today].
 */
internal fun phoneHikeDepartureReference(
    tripDay: TripPlanDay?,
    today: LocalDate,
): LocalDate =
    tripDay
        ?.tabDay()
        ?.takeIf { it.name == null }
        ?.localDate() ?: today

private fun PhoneHikeTabDay.localDate(): LocalDate? = date?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
