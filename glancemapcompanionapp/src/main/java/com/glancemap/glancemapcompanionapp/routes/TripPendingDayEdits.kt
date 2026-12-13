package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Day edits shown before their save ends, so a meal or night tile changes on the tap. The save itself runs as
 * before; each edit still waiting is applied again to every plan published meanwhile, so quick taps build on each
 * other, and a save that fails drops only its own edit. Only an edit that keeps the day's route work
 * ([sameRouteWork]) shows early; any other waits for its save. Used from the main thread only.
 */
internal class TripPendingDayEdits {
    /** One edit waiting for its save. */
    class Edit(
        val dayId: String,
        val change: (TripPlanDay) -> TripPlanDayUpdate,
    )

    private var saved: TripPlanUiState? = null
    private val pending = mutableListOf<Edit>()

    /** Starts showing [change] for [dayId]; null when it changes more than the day's own details. */
    fun begin(
        dayId: String,
        change: (TripPlanDay) -> TripPlanDayUpdate,
        current: TripPlanUiState,
    ): Edit? {
        if (current.withDayEdit(dayId, change) == null) return null
        return Edit(dayId, change).also(pending::add)
    }

    /** Stops showing [edit]: its save ended, saved or not. */
    fun end(edit: Edit) {
        pending.remove(edit)
    }

    /** Records [state] as the saved plan and returns it with the edits still waiting. */
    fun published(state: TripPlanUiState): TripPlanUiState {
        saved = state
        return shown(state)
    }

    /** [current] with the saved plan's days and the edits still waiting on them. */
    fun shown(current: TripPlanUiState): TripPlanUiState {
        val base = saved ?: return current
        val edited = pending.fold(base) { state, edit -> state.withDayEdit(edit.dayId, edit.change) ?: state }
        return current.copy(days = edited.days, planDays = edited.planDays, libraryDays = edited.libraryDays)
    }
}

/**
 * The state with [change] applied to day [dayId], or null when the day is not shown or the change touches more
 * than its meals and night ([sameRouteWork]), as those need the repository's checks and a full rebuild.
 */
internal fun TripPlanUiState.withDayEdit(
    dayId: String,
    change: (TripPlanDay) -> TripPlanDayUpdate,
): TripPlanUiState? {
    val shown = planDays.firstOrNull { it.id == dayId }
    val edited =
        shown?.let { day -> day.withUpdate(change(day)).takeIf { it != day && it.sameRouteWork(day) } }
            ?: return null
    return copy(
        planDays = planDays.map { if (it.id == dayId) edited else it },
        // Saved days keep no default start time, so the edit runs on the saved day as the repository runs it.
        libraryDays = libraryDays.map { if (it.id == dayId) it.withUpdate(change(it)) else it },
        days = days.map { if (it.day.id == dayId) it.copy(day = edited) else it },
    )
}

/**
 * True when the days differ at most in meals and night (type, booking, place name): nothing the day's GPX
 * section, timing, energy or forecast reads.
 */
internal fun TripPlanDay.sameRouteWork(other: TripPlanDay): Boolean =
    copy(
        breakfast = other.breakfast,
        lunch = other.lunch,
        dinner = other.dinner,
        overnight = other.overnight,
        overnightType = other.overnightType,
        booking = other.booking,
    ) == other

/** True when [this] index differs from [previous] at most in its days' meals and nights and the selected day. */
internal fun TripPlanRepository.TripPlanIndex.keepsRouteWorkOf(previous: TripPlanRepository.TripPlanIndex): Boolean {
    val sameTrips = trips == previous.trips && selectedTripId == previous.selectedTripId
    val before = previous.days.associateBy(TripPlanDay::id)
    val sameDays = days.size == previous.days.size && days.all { day -> before[day.id]?.sameRouteWork(day) == true }
    return sameTrips && sameDays
}

/** What the last plan update read and built, kept so a day-only edit does not read or build it again. */
internal class TripPublishedPlan(
    val index: TripPlanRepository.TripPlanIndex,
    val routes: List<RouteLibraryRoute>,
    val general: PhoneGeneralSettings,
    val dayUi: Map<String, TripPlanDayUi>,
) {
    /** The day's last built UI with [day] in it, when nothing it was built from has changed. */
    fun reusableDayUi(
        day: TripPlanDay,
        route: RouteLibraryRoute,
        settings: PhoneGeneralSettings,
    ): TripPlanDayUi? =
        dayUi[day.id]
            ?.takeIf { settings == general && it.route == route && it.day.sameRouteWork(day) }
            ?.copy(day = day)

    /** The routes read last time, when [index] changes no day's route work since. */
    fun routesFor(index: TripPlanRepository.TripPlanIndex): List<RouteLibraryRoute>? {
        val unchanged = index.keepsRouteWorkOf(this.index)
        return routes.takeIf { unchanged }
    }
}

/** The day's UI: the last one built when the last plan update can reuse it, else built from [details]. */
internal suspend fun TripPublishedPlan?.dayUi(
    day: TripPlanDay,
    route: RouteLibraryRoute,
    details: RouteLibraryRouteDetails,
    general: PhoneGeneralSettings,
): TripPlanDayUi =
    this?.reusableDayUi(day, route, general)
        ?: TripPlanDayUi(
            day,
            route,
            details.tripPlanBriefing(day),
            details.tripDayTimeline(day),
            details.tripDayPlanProfile(day),
            withContext(Dispatchers.Default) { details.tripDayEnergy(day, general) },
            withContext(Dispatchers.Default) { details.tripDayMapPoints(day) },
        )
