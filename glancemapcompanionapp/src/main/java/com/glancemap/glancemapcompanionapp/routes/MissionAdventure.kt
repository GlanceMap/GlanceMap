package com.glancemap.glancemapcompanionapp.routes

import com.google.gson.annotations.SerializedName
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.UUID

enum class MissionMeal { UNPLANNED, PACK, PROVIDED, NOT_NEEDED }

enum class MissionOvernight { UNPLANNED, BIVOUAC, REFUGE, CAMPSITE, OTHER, NONE }

enum class MissionBooking { NOT_REQUIRED, TO_BOOK, BOOKED }

enum class MissionStageSplit {
    @SerializedName("walking_time")
    WALKING_TIME,

    @SerializedName("distance")
    DISTANCE,

    @SerializedName("elevation_gain")
    ELEVATION_GAIN,
}

data class MissionAdventure(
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
    private val savedStageSplit: MissionStageSplit? = null,
    /** Planned stops per hiking day, in minutes; new hiking days start with it. Missing in older plans. */
    @field:SerializedName("defaultBreakMinutes")
    val defaultBreakMinutes: Int? = null,
) {
    val stageSplit: MissionStageSplit
        get() = savedStageSplit ?: MissionStageSplit.WALKING_TIME

    init {
        require(id.isNotBlank() && name.isNotBlank()) { "An adventure is missing its ID or name." }
        require(
            defaultStartTime == null || runCatching { LocalTime.parse(defaultStartTime) }.isSuccess,
        ) { "The adventure start time is invalid." }
        require(people in 1..99) { "An adventure must have between 1 and 99 hikers." }
        require(
            defaultBreakMinutes == null || defaultBreakMinutes in 1..MAX_MISSION_BREAK_MINUTES,
        ) { "The adventure's daily breaks are invalid." }
        require(
            startDate == null || runCatching { LocalDate.parse(startDate) }.isSuccess,
        ) { "The adventure start date is invalid." }
        require(
            endDate == null || runCatching { LocalDate.parse(endDate) }.isSuccess,
        ) { "The adventure end date is invalid." }
        require(
            startDate == null || endDate == null || endDate >= startDate,
        ) { "The adventure end date is before its start date." }
    }
}

/** The adventure with [split] as its stage split; like a save, it stores the default as absent. */
internal fun MissionAdventure.withStageSplit(split: MissionStageSplit): MissionAdventure {
    val saved = split.takeUnless { it == MissionStageSplit.WALKING_TIME }
    return copy(savedStageSplit = saved)
}

data class MissionAdventureUpdate(
    val name: String,
    val startDate: String,
    val endDate: String,
    val people: Int,
    val notes: String?,
    /** Usual local start (`HH:mm`) of a hiking day, or null to leave days without one. */
    val defaultStartTime: String? = null,
    val stageSplit: MissionStageSplit = MissionStageSplit.WALKING_TIME,
    /** Planned stops per hiking day, in minutes; 0 for none. */
    val defaultBreakMinutes: Int = 0,
) {
    val dayCount: Int
        get() = (ChronoUnit.DAYS.between(LocalDate.parse(startDate), LocalDate.parse(endDate)) + 1).toInt()

    init {
        require(name.isNotBlank()) { "Give this adventure a name." }
        require(people in 1..99) { "An adventure must have between 1 and 99 hikers." }
        require(defaultBreakMinutes in 0..MAX_MISSION_BREAK_MINUTES) { "Choose daily breaks of at most 10 hours." }
        require(
            ChronoUnit.DAYS.between(LocalDate.parse(startDate), LocalDate.parse(endDate)) in 0..365,
        ) { "Choose an adventure lasting between 1 and 366 days." }
    }
}

/** Assigns calendar slots without discarding a day's route, meals, accommodation, or notes. */
internal fun List<MissionPlanDay>.scheduleAdventure(
    adventureId: String,
    update: MissionAdventureUpdate,
): List<MissionPlanDay> {
    require(update.dayCount >= size) { "These dates would remove planned days. Remove extra days first." }
    val start = LocalDate.parse(update.startDate)
    return List(update.dayCount) { index ->
        (getOrNull(index) ?: MissionPlanDay(id = UUID.randomUUID().toString(), dayNumber = index + 1))
            .copy(
                adventureId = adventureId,
                dayNumber = index + 1,
                plannedDate = start.plusDays(index.toLong()).toString(),
            )
    }
}

/**
 * Daily breaks after the adventure's default changed from [previous] to [next] (null for none). New hiking days
 * take [next]; existing hiking days still on [previous] follow it, and a day given its own breaks keeps them.
 */
internal fun List<MissionPlanDay>.withDefaultBreaks(
    existingDayIds: Set<String>,
    previous: Int?,
    next: Int?,
): List<MissionPlanDay> =
    map { day ->
        val follows = day.id !in existingDayIds || day.breakMinutes == previous
        if (!day.isRestDay && follows) day.copy(breakMinutes = next) else day
    }

data class MissionAdventureTotals(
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
) {
    val packedMeals: Int
        get() = breakfasts + lunches + dinners

    val unplannedItems: Int
        get() = unplannedMeals + unplannedNights
}

internal fun MissionPlanUiState.adventureTotals(): MissionAdventureTotals {
    val people = selectedAdventure?.people ?: 1
    val hikes = days.filterNot { it.day.isRestDay }
    val plannedHikes = planDays.filterNot(MissionPlanDay::isRestDay)
    val portions = (0..2).map { meal -> planDays.count { it.meals[meal] == MissionMeal.PACK } * people }
    return MissionAdventureTotals(
        distanceMeters = hikes.sumOf { it.briefing.distanceMeters },
        ascentMeters = hikes.sumOf { it.briefing.ascentMeters },
        descentMeters = hikes.sumOf { it.briefing.descentMeters },
        walkingSeconds = hikes.sumOf { it.briefing.estimatedDurationSeconds },
        activityKcal = hikes.sumOf { it.energy.activityKcal },
        foodKcal = hikes.sumOf { it.energy.dayKcal } + planDays.count(MissionPlanDay::isRestDay) * restDayKcal,
        hikingDays = plannedHikes.size,
        restDays = planDays.count(MissionPlanDay::isRestDay),
        nights = planDays.count { it.accommodation !in listOf(MissionOvernight.UNPLANNED, MissionOvernight.NONE) },
        breakfasts = portions[0],
        lunches = portions[1],
        dinners = portions[2],
        providedMeals = planDays.sumOf { it.meals.count { meal -> meal == MissionMeal.PROVIDED } } * people,
        unplannedMeals = planDays.sumOf { day -> day.meals.count { it == MissionMeal.UNPLANNED } },
        unplannedNights = planDays.count { it.accommodation == MissionOvernight.UNPLANNED },
        unbookedNights =
            planDays.count {
                it.booking == MissionBooking.TO_BOOK &&
                    it.accommodation in
                    listOf(
                        MissionOvernight.REFUGE,
                        MissionOvernight.CAMPSITE,
                        MissionOvernight.OTHER,
                    )
            },
        missingRoutes = plannedHikes.size - hikes.size,
    )
}

/**
 * The first day the overview's to-plan chip opens: a hiking day without its GPX, a meal or night not planned,
 * or a stay still to book; the same things the chip counts.
 */
internal fun MissionPlanUiState.firstDayToPlan(): MissionPlanDay? {
    val routed = days.mapTo(HashSet()) { it.day.id }
    return planDays.firstOrNull { day ->
        val routeMissing = !day.isRestDay && day.id !in routed
        val toBook = day.booking == MissionBooking.TO_BOOK && day.accommodation.isBookable()
        routeMissing ||
            toBook ||
            day.accommodation == MissionOvernight.UNPLANNED ||
            MissionMeal.UNPLANNED in day.meals
    }
}

internal const val MISSION_DEFAULT_START_TIME = "08:00"
