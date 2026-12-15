package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryUiState
import com.glancemap.glancemapcompanionapp.routes.TripPlanDay
import com.glancemap.glancemapcompanionapp.routes.TripPlanUiState
import com.glancemap.glancemapcompanionapp.routes.TripRouteSource
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Send to Watch, Plan as a trip and the trip-day actions, set by the screen that knows the Library. */
internal class PhoneHikeRouteActions(
    val sendToWatch: PhoneHikeSendToWatchState = PhoneHikeSendToWatchState.HIDDEN,
    val onSendToWatch: () -> Unit = {},
    /** Turns this GPX into a new trip; null on a trip day, which already belongs to one. */
    val onPlanTrip: ((PhoneHikeTripRequest) -> Unit)? = null,
    /** On a trip day: the day and the way back to its trip, in place of Plan as a trip; null elsewhere. */
    val tripDay: PhoneHikeTripDayLink? = null,
    /** On a trip day: ticks it done, or back to not done; null elsewhere. */
    val tripDayDone: PhoneHikeTripDayDone? = null,
    /** With no activity open: opens Trip Plan to plan a multi-day trip; null hides the button. */
    val onPlanMultiDayHike: (() -> Unit)? = null,
)

/** The trip day a tab shows, and back to the Trip tab with all its days. */
internal class PhoneHikeTripDayLink(
    val day: TripPlanDay,
    val onOverview: () -> Unit,
)

/** The Finish day button at the bottom of a trip day's activity, Day N done once the day is finished. */
internal class PhoneHikeTripDayDone(
    val completed: Boolean,
    val dayNumber: Int,
    val onToggle: () -> Unit,
)

/** What the Activity tab's watch, trip and overview actions do, set by the screen that owns those flows. */
internal class PhoneHikeTabCallbacks(
    val onSendRoute: (PhoneHikeWatchTarget) -> Unit,
    val onSendFile: (PhoneHikeGpxFile) -> Unit,
    val onPlanTrip: (TripRouteSource, PhoneHikeTripRequest, startTime: String?) -> Unit,
    val onTripOverview: (tripId: String) -> Unit,
    /** Starts ticking a trip day as done; the host asks where the hiker really stopped. */
    val onTripDayDone: (tripId: String, dayId: String) -> Unit = { _, _ -> },
    val onReopenTripDay: (dayId: String) -> Unit = {},
)

/** The Library and Trip state the Activity tab reads to offer its watch and trip actions. */
internal data class PhoneHikeTodayInputs(
    val libraryState: RouteLibraryUiState,
    val tripPlanUiState: TripPlanUiState,
    val watchEnabled: Boolean,
)

/**
 * When the oldest forecast was fetched, short enough to sit under the weather icon: the time today, the weekday within
 * a week, else the day and month.
 */
internal fun phoneHikeWeatherUpdatedLabel(
    samples: List<PhoneHikeWeatherSample>,
    zone: ZoneId,
    today: LocalDate = LocalDate.now(zone),
): String? =
    samples.minOfOrNull { it.forecast.fetchedAtEpochMillis }?.let {
        val fetched = Instant.ofEpochMilli(it).atZone(zone)
        val days = ChronoUnit.DAYS.between(fetched.toLocalDate(), today)
        val pattern =
            when {
                days == 0L -> PhoneClockFormat.timePattern
                days in 1L..6L -> "EEE"
                else -> "d MMM"
            }
        fetched.format(DateTimeFormatter.ofPattern(pattern))
    }

internal fun phoneHikeTripRoute(
    model: PhoneHikeRouteModel,
    timeline: PhoneHikeTimeline,
    departure: Instant?,
    zone: ZoneId,
    metric: Boolean,
) = PhoneHikeTripRoute(
    title = model.route.title,
    distanceMeters = model.totalDistanceMeters,
    walkingSeconds = timeline.totalSeconds,
    startDate = departure?.atZone(zone)?.toLocalDate() ?: LocalDate.now(zone),
    metric = metric,
)
