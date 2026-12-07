package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.routes.MissionPlanDay
import com.glancemap.glancemapcompanionapp.routes.MissionPlanUiState
import com.glancemap.glancemapcompanionapp.routes.MissionRouteSource
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryUiState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Send to Watch, Plan as a mission and the mission-day actions, set by the screen that knows the Library. */
internal class PhoneHikeRouteActions(
    val sendToWatch: PhoneHikeSendToWatchState = PhoneHikeSendToWatchState.HIDDEN,
    val onSendToWatch: () -> Unit = {},
    /** Turns this GPX into a new mission; null on a mission day, which already belongs to one. */
    val onPlanMission: ((PhoneHikeMissionRequest) -> Unit)? = null,
    /** On a mission day: back to the Mission tab with all its days, in place of Plan as a mission. */
    val onMissionOverview: (() -> Unit)? = null,
    /** On a mission day: ticks it done, or back to not done; null elsewhere. */
    val missionDayDone: PhoneHikeMissionDayDone? = null,
    /** The mission day this tab shows, named with its date in the line above the header; null elsewhere. */
    val missionDay: MissionPlanDay? = null,
)

/** The Done button at the bottom of a mission day's activity. */
internal class PhoneHikeMissionDayDone(
    val completed: Boolean,
    val onToggle: () -> Unit,
)

/** What the Activity tab's watch, mission and overview actions do, set by the screen that owns those flows. */
internal class PhoneHikeTabCallbacks(
    val onSendRoute: (PhoneHikeWatchTarget) -> Unit,
    val onSendFile: (PhoneHikeGpxFile) -> Unit,
    val onPlanMission: (MissionRouteSource, PhoneHikeMissionRequest, startTime: String?) -> Unit,
    val onMissionOverview: (adventureId: String) -> Unit,
    /** Starts ticking a mission day as done; the host asks where the hiker really stopped. */
    val onMissionDayDone: (adventureId: String, dayId: String) -> Unit = { _, _ -> },
    val onReopenMissionDay: (dayId: String) -> Unit = {},
)

/** The Library and Mission state the Activity tab reads to offer its watch and mission actions. */
internal data class PhoneHikeTodayInputs(
    val libraryState: RouteLibraryUiState,
    val missionPlanUiState: MissionPlanUiState,
    val watchEnabled: Boolean,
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
