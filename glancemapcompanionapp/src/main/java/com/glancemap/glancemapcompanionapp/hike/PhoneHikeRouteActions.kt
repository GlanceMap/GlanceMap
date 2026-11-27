package com.glancemap.glancemapcompanionapp.hike

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The Send to Watch icon and the Plan as a mission chip, set by the screen that knows the Library. */
internal class PhoneHikeRouteActions(
    val sendToWatch: PhoneHikeSendToWatchState = PhoneHikeSendToWatchState.HIDDEN,
    val onSendToWatch: () -> Unit = {},
    /** Turns this Library GPX into a new mission; null where it cannot be split into days. */
    val onPlanMission: ((PhoneHikeMissionRequest) -> Unit)? = null,
)

/** When the oldest loaded forecast was fetched, as a clock time with the weekday when it is not today. */
internal fun phoneHikeWeatherUpdatedLabel(
    samples: List<PhoneHikeWeatherSample>,
    zone: ZoneId,
): String? =
    samples.minOfOrNull { it.forecast.fetchedAtEpochMillis }?.let {
        hikeClockLabel(Instant.ofEpochMilli(it), zone, LocalDate.now(zone))
    }

internal fun phoneHikeMissionRoute(
    model: PhoneHikeRouteModel,
    timeline: PhoneHikeTimeline,
    departure: Instant?,
    zone: ZoneId,
    metric: Boolean,
) = PhoneHikeMissionRoute(
    title = model.route.title,
    distanceMeters = model.totalDistanceMeters,
    walkingSeconds = timeline.totalSeconds,
    startDate = departure?.atZone(zone)?.toLocalDate() ?: LocalDate.now(zone),
    metric = metric,
)
