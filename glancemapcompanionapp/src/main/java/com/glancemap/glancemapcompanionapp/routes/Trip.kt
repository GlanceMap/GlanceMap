package com.glancemap.glancemapcompanionapp.routes

import com.google.gson.annotations.SerializedName
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.UUID

enum class TripMeal { UNPLANNED, PACK, PROVIDED, NOT_NEEDED }

enum class TripOvernight { UNPLANNED, BIVOUAC, REFUGE, CAMPSITE, OTHER, NONE }

enum class TripBooking { NOT_REQUIRED, TO_BOOK, BOOKED }

enum class TripStageSplit {
    @SerializedName("walking_time")
    WALKING_TIME,

    @SerializedName("distance")
    DISTANCE,

    @SerializedName("elevation_gain")
    ELEVATION_GAIN,
}

data class Trip(
    @field:SerializedName(value = "id", alternate = ["a"])
    val id: String,
    @field:SerializedName(value = "name", alternate = ["b"])
    val name: String,
    @field:SerializedName(value = "startDate", alternate = ["c"])
    val startDate: String? = null,
    @field:SerializedName(value = "endDate", alternate = ["d"])
    val endDate: String? = null,
    @field:SerializedName(value = "people", alternate = ["e"])
    val people: Int = 1,
    @field:SerializedName(value = "notes", alternate = ["f"])
    val notes: String? = null,
    /** Usual local start (`HH:mm`) of a hiking day; a day can override it. Missing in older plans. */
    @field:SerializedName(value = "defaultStartTime", alternate = ["g"])
    val defaultStartTime: String? = null,
    @field:SerializedName("stageSplit")
    private val savedStageSplit: TripStageSplit? = null,
    /** Planned stops per hiking day, in minutes; new hiking days start with it. Missing in older plans. */
    @field:SerializedName("defaultBreakMinutes")
    val defaultBreakMinutes: Int? = null,
) {
    val stageSplit: TripStageSplit
        get() = savedStageSplit ?: TripStageSplit.WALKING_TIME

    init {
        require(id.isNotBlank() && name.isNotBlank()) { "A trip is missing its ID or name." }
        require(
            defaultStartTime == null || runCatching { LocalTime.parse(defaultStartTime) }.isSuccess,
        ) { "The trip start time is invalid." }
        require(people in 1..99) { "A trip must have between 1 and 99 hikers." }
        require(
            defaultBreakMinutes == null || defaultBreakMinutes in 1..MAX_TRIP_BREAK_MINUTES,
        ) { "The trip's daily breaks are invalid." }
        require(
            startDate == null || runCatching { LocalDate.parse(startDate) }.isSuccess,
        ) { "The trip start date is invalid." }
        require(
            endDate == null || runCatching { LocalDate.parse(endDate) }.isSuccess,
        ) { "The trip end date is invalid." }
        require(
            startDate == null || endDate == null || endDate >= startDate,
        ) { "The trip end date is before its start date." }
    }
}

/** The trip with [split] as its stage split; like a save, it stores the default as absent. */
internal fun Trip.withStageSplit(split: TripStageSplit): Trip {
    val saved = split.takeUnless { it == TripStageSplit.WALKING_TIME }
    return copy(savedStageSplit = saved)
}

data class TripUpdate(
    val name: String,
    val startDate: String,
    val endDate: String,
    val people: Int,
    val notes: String?,
    /** Usual local start (`HH:mm`) of a hiking day, or null to leave days without one. */
    val defaultStartTime: String? = null,
    val stageSplit: TripStageSplit = TripStageSplit.WALKING_TIME,
    /** Planned stops per hiking day, in minutes; 0 for none. */
    val defaultBreakMinutes: Int = 0,
) {
    val dayCount: Int
        get() = (ChronoUnit.DAYS.between(LocalDate.parse(startDate), LocalDate.parse(endDate)) + 1).toInt()

    init {
        require(name.isNotBlank()) { "Give this trip a name." }
        require(people in 1..99) { "A trip must have between 1 and 99 hikers." }
        require(defaultBreakMinutes in 0..MAX_TRIP_BREAK_MINUTES) { "Choose daily breaks of at most 10 hours." }
        require(
            ChronoUnit.DAYS.between(LocalDate.parse(startDate), LocalDate.parse(endDate)) in 0..365,
        ) { "Choose a trip lasting between 1 and 366 days." }
    }
}

/** Assigns calendar slots without discarding a day's route, meals, accommodation, or notes. */
internal fun List<TripPlanDay>.scheduleTrip(
    tripId: String,
    update: TripUpdate,
): List<TripPlanDay> {
    require(update.dayCount >= size) { "These dates would remove planned days. Remove extra days first." }
    val start = LocalDate.parse(update.startDate)
    return List(update.dayCount) { index ->
        (getOrNull(index) ?: TripPlanDay(id = UUID.randomUUID().toString(), dayNumber = index + 1))
            .copy(
                tripId = tripId,
                dayNumber = index + 1,
                plannedDate = start.plusDays(index.toLong()).toString(),
            )
    }
}

/**
 * Daily breaks after the trip's default changed from [previous] to [next] (null for none). New hiking days
 * take [next]; existing hiking days still on [previous] follow it, and a day given its own breaks keeps them.
 */
internal fun List<TripPlanDay>.withDefaultBreaks(
    existingDayIds: Set<String>,
    previous: Int?,
    next: Int?,
): List<TripPlanDay> =
    map { day ->
        val follows = day.id !in existingDayIds || day.breakMinutes == previous
        if (!day.isRestDay && follows) day.copy(breakMinutes = next) else day
    }

data class TripTotals(
    val distanceMeters: Double,
    val ascentMeters: Double,
    val descentMeters: Double,
    val walkingSeconds: Double,
    /** Planned energy for all hiking days, per hiker. */
    val activityKcal: Double,
    /** Food to plan per hiker: each routed hiking day's energy plus a resting day's for each day off. */
    val foodKcal: Double,
    val hikingDays: Int,
    val restDays: Int,
    val nights: Int,
    val breakfasts: Int,
    val lunches: Int,
    val dinners: Int,
    val providedMeals: Int,
    /** Breakfasts, lunches and dinners not planned yet, over all days. */
    val unplannedMeals: Int,
    /** Days whose night is not planned yet, the last day's included. */
    val unplannedNights: Int,
    val unbookedNights: Int,
    val missingRoutes: Int,
    /** Planned nights by kind, in [TripOvernight] order; kinds with no night are left out. */
    val nightKinds: List<Pair<TripOvernight, Int>> = emptyList(),
) {
    val packedMeals: Int
        get() = breakfasts + lunches + dinners

    val unplannedItems: Int
        get() = unplannedMeals + unplannedNights
}

internal fun TripPlanUiState.tripTotals(): TripTotals {
    val people = selectedTrip?.people ?: 1
    val hikes = days.filterNot { it.day.isRestDay }
    val plannedHikes = planDays.filterNot(TripPlanDay::isRestDay)
    val portions = (0..2).map { meal -> planDays.count { it.meals[meal] == TripMeal.PACK } * people }
    return TripTotals(
        distanceMeters = hikes.sumOf { it.briefing.distanceMeters },
        ascentMeters = hikes.sumOf { it.briefing.ascentMeters },
        descentMeters = hikes.sumOf { it.briefing.descentMeters },
        walkingSeconds = hikes.sumOf { it.briefing.estimatedDurationSeconds },
        activityKcal = hikes.sumOf { it.energy.activityKcal },
        foodKcal = hikes.sumOf { it.energy.dayKcal } + planDays.count(TripPlanDay::isRestDay) * restDayKcal,
        hikingDays = plannedHikes.size,
        restDays = planDays.count(TripPlanDay::isRestDay),
        nights = planDays.count { it.accommodation !in listOf(TripOvernight.UNPLANNED, TripOvernight.NONE) },
        breakfasts = portions[0],
        lunches = portions[1],
        dinners = portions[2],
        providedMeals = planDays.sumOf { it.meals.count { meal -> meal == TripMeal.PROVIDED } } * people,
        unplannedMeals = planDays.sumOf { day -> day.meals.count { it == TripMeal.UNPLANNED } },
        unplannedNights = planDays.count { it.accommodation == TripOvernight.UNPLANNED },
        unbookedNights =
            planDays.count {
                it.booking == TripBooking.TO_BOOK &&
                    it.accommodation in
                    listOf(
                        TripOvernight.REFUGE,
                        TripOvernight.CAMPSITE,
                        TripOvernight.OTHER,
                    )
            },
        missingRoutes = plannedHikes.size - hikes.size,
        nightKinds =
            TripOvernight.entries
                .filter { it != TripOvernight.UNPLANNED && it != TripOvernight.NONE }
                .map { kind -> kind to planDays.count { it.accommodation == kind } }
                .filter { it.second > 0 },
    )
}

internal const val TRIP_DEFAULT_START_TIME = "09:00"

/** Breaks per hiking day of a new trip; a saved trip without breaks keeps none. */
internal const val TRIP_DEFAULT_BREAK_MINUTES = 60

/** The breaks the trip popup starts with: the default for a new trip, or what the trip was saved with. */
internal fun Trip?.editorBreakMinutes(): Int =
    when {
        this == null -> TRIP_DEFAULT_BREAK_MINUTES
        else -> defaultBreakMinutes ?: 0
    }
