package com.glancemap.glancemapcompanionapp.routes

import android.content.Context
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.glancemap.glancemapcompanionapp.map.storage.writeSynced
import com.glancemap.trailcore.profile.TrailRouteProfile
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.time.LocalDate
import java.util.UUID

/** Keeps trip metadata local; GPX files remain in the shared route library. */
@Suppress("TooManyFunctions") // Each operation is one atomic edit of the same local trip index.
internal class TripPlanRepository private constructor(
    private val directory: () -> File,
    private val legacyName: String,
) {
    constructor(context: Context) : this(
        directory = { PhoneOfflineStorage(context.applicationContext).tripPlanDirectory() },
        legacyName = context.getString(R.string.trip_existing_plan),
    )

    internal constructor(directory: File, legacyName: String) : this({ directory }, legacyName)

    private val gson = Gson()
    private val indexFile: File
        get() = File(directory(), INDEX_FILE_NAME)

    suspend fun load(): TripPlanIndex = mutex.withLock { readIndex() }

    suspend fun saveTrip(
        id: String?,
        update: TripUpdate,
    ): TripPlanIndex =
        mutex.withLock {
            val current = readIndex()
            val tripId = id ?: UUID.randomUUID().toString()
            require(
                id == null || current.trips.any { it.id == id },
            ) { "This trip no longer exists. Reopen Trips and try again." }
            val trip =
                Trip(
                    tripId,
                    update.name.trim(),
                    update.startDate,
                    update.endDate,
                    update.people,
                    update.notes.normalizedTripPlanText(),
                    update.defaultStartTime,
                    savedStageSplit = update.stageSplit.takeUnless { it == TripStageSplit.WALKING_TIME },
                    defaultBreakMinutes = update.defaultBreakMinutes.takeIf { it > 0 },
                )
            val existing = current.days.filter { it.tripId == tripId }
            val days =
                existing
                    .scheduleTrip(tripId, update)
                    .withDefaultBreaks(
                        existingDayIds = existing.map(TripPlanDay::id).toSet(),
                        previous = current.trips.firstOrNull { it.id == tripId }?.defaultBreakMinutes,
                        next = trip.defaultBreakMinutes,
                    )
            writeIndex(
                current.copy(
                    trips = current.trips.filterNot { it.id == tripId } + trip,
                    days = current.days.filterNot { it.tripId == tripId } + days,
                    selectedTripId = tripId,
                    selectedDayId = current.selectedDayId?.takeIf { selected -> days.any { it.id == selected } },
                ),
            )
        }

    /** Changes the usual start of hiking days; days with their own start time keep it. */
    suspend fun setTripStartTime(
        id: String,
        startTime: String,
    ): TripPlanIndex =
        mutex.withLock {
            val current = readIndex()
            require(
                current.trips.any { it.id == id },
            ) { "This trip no longer exists. Reopen Trips and try again." }
            writeIndex(
                current.copy(
                    trips =
                        current.trips.map {
                            if (it.id == id) it.copy(defaultStartTime = startTime) else it
                        },
                ),
            )
        }

    suspend fun duplicateTrip(
        id: String,
        duplicate: TripDuplicate,
    ): TripPlanIndex = mutex.withLock { writeIndex(readIndex().withDuplicatedTrip(id, duplicate)) }

    suspend fun deleteTrip(
        id: String,
    ): TripPlanIndex = mutex.withLock { writeIndex(readIndex().withoutTrip(id)) }

    /** Removes several trips in one write, so a failure leaves all of them in place. */
    suspend fun deleteTrips(ids: Set<String>): TripPlanIndex =
        mutex.withLock {
            val remaining = ids.fold(readIndex()) { index, id -> index.withoutTrip(id) }
            writeIndex(remaining)
        }

    suspend fun selectTrip(id: String): TripPlanIndex =
        mutex.withLock {
            val current = readIndex()
            require(
                current.trips.any { it.id == id },
            ) { "This trip no longer exists. Reopen Trips and try again." }
            writeIndex(current.copy(selectedTripId = id, selectedDayId = null))
        }

    suspend fun addDay(
        routeId: String? = null,
        isRestDay: Boolean = false,
    ): TripPlanIndex =
        mutex.withLock {
            val current = readIndex()
            val trip =
                requireNotNull(
                    current.selectedTrip,
                ) { "Choose a trip before changing its days." }
            val days = current.days.filter { it.tripId == trip.id }
            val date = trip.startDate?.let { LocalDate.parse(it).plusDays(days.size.toLong()).toString() }
            val next =
                TripPlanDay(
                    UUID.randomUUID().toString(),
                    days.size + 1,
                    routeId,
                    tripId = trip.id,
                    plannedDate = date,
                    isRestDay = isRestDay,
                    breakMinutes = trip.defaultBreakMinutes.takeUnless { isRestDay },
                )
            writeIndex(
                current.copy(
                    days = current.days + next,
                    trips =
                        current.trips.map {
                            if (
                                it.id == trip.id
                            ) {
                                it.copy(endDate = date ?: it.endDate)
                            } else {
                                it
                            }
                        },
                ),
            )
        }

    suspend fun assignRoute(
        dayId: String,
        routeId: String,
    ): TripPlanIndex =
        changeDay(dayId) { day ->
            if (
                day.routeId == routeId
            ) {
                day
            } else {
                day.copy(routeId = routeId, startDistanceMeters = 0.0, endDistanceMeters = null)
            }
        }

    suspend fun planStages(
        tripId: String,
        routeId: String,
        dayIds: List<String>,
        stops: List<Double>,
        totalDistance: Double,
    ): TripPlanIndex =
        mutex.withLock {
            val current = readIndex()
            require(
                current.trips.any { it.id == tripId },
            ) { "This trip no longer exists. Reopen Trips and try again." }
            val days =
                current.days
                    .withLinkedStages(tripId, routeId, dayIds, stops, totalDistance)
                    .reviewMovedRestStays(current.days)
            days.validateStageLinks()
            writeIndex(current.copy(days = days, selectedTripId = tripId))
        }

    /**
     * Reapplies [split], or the trip's saved split when it is null, keeping done days and booked nights fixed.
     * A chosen [split] is saved on the trip in the same write, so its editor shows it next time.
     */
    suspend fun rebalanceRemaining(
        tripId: String,
        profiles: Map<String, TrailRouteProfile>,
        split: TripStageSplit? = null,
    ): TripPlanIndex =
        mutex.withLock {
            val current = readIndex()
            val trips =
                if (split == null) {
                    current.trips
                } else {
                    current.trips.map { if (it.id == tripId) it.withStageSplit(split) else it }
                }
            val chosen = trips.firstOrNull { it.id == tripId }?.stageSplit ?: TripStageSplit.WALKING_TIME
            val days =
                current.days
                    .rebalancedRemainingStages(tripId, chosen, profiles::get)
                    .reviewMovedRestStays(current.days)
            days.validateStageLinks()
            writeIndex(current.copy(trips = trips, days = days))
        }

    suspend fun selectDay(dayId: String): TripPlanIndex =
        mutex.withLock {
            val current = readIndex()
            val day = current.days.firstOrNull { it.id == dayId && !it.isRestDay && it.routeId != null }
            writeIndex(
                current.copy(
                    selectedDayId = day?.id,
                    selectedTripId = day?.tripId ?: current.selectedTripId,
                ),
            )
        }

    suspend fun updateSegment(
        dayId: String,
        startDistanceMeters: Double,
        endDistanceMeters: Double?,
    ): TripPlanIndex =
        changeDay(dayId) {
            it.copy(
                startDistanceMeters = startDistanceMeters,
                endDistanceMeters = endDistanceMeters,
            )
        }

    suspend fun updateDay(
        dayId: String,
        update: TripPlanDayUpdate,
    ): TripPlanIndex = editDay(dayId) { update }

    suspend fun editDay(
        dayId: String,
        edit: (TripPlanDay) -> TripPlanDayUpdate,
    ): TripPlanIndex = changeDay(dayId) { day -> day.withUpdate(edit(day)) }

    suspend fun moveDay(
        dayId: String,
        targetIndex: Int,
    ): TripPlanIndex =
        mutex.withLock {
            val current = readIndex()
            val trip =
                requireNotNull(
                    current.selectedTrip,
                ) { "Choose a trip before changing its days." }
            val tripDays = current.days.filter { it.tripId == trip.id }
            val days = tripDays.moveTripPlanDay(dayId, targetIndex).unlinkReorderedStageGroups()
            writeIndex(current.withTripDays(trip, days))
        }

    /** Day off on a planned hiking day: a new day off takes its place and the stages move back one day. */
    suspend fun insertRestDayBefore(
        dayId: String,
        restDayId: String = UUID.randomUUID().toString(),
    ): TripPlanIndex =
        mutex.withLock {
            val current = readIndex()
            val trip =
                requireNotNull(
                    current.selectedTrip,
                ) { "Choose a trip before changing its days." }
            val tripDays = current.days.filter { it.tripId == trip.id }
            val restDay = TripPlanDay(restDayId, 1, tripId = trip.id, isRestDay = true)
            val days = tripDays.insertTripRestDayBefore(dayId, restDay)
            days.validateStageLinks()
            writeIndex(current.withTripDays(trip, days))
        }

    suspend fun removeDay(dayId: String): TripPlanIndex =
        mutex.withLock {
            val current = readIndex()
            val trip =
                requireNotNull(
                    current.selectedTrip,
                ) { "Choose a trip before changing its days." }
            val group = current.days.firstOrNull { it.id == dayId }?.stageGroupId
            val days =
                current.days
                    .unlinkStageGroups(setOfNotNull(group))
                    .filter { it.tripId == trip.id && it.id != dayId }
            require(days.isNotEmpty()) { "Keep at least one day in this trip." }
            writeIndex(current.withTripDays(trip, days))
        }

    /** Removes a day; a linked stage's stretch goes to its neighbours, or off the trip, as [mode] says. */
    suspend fun removeDay(
        dayId: String,
        mode: TripDayRemoval,
    ): TripPlanIndex =
        mutex.withLock {
            val current = readIndex()
            val trip =
                requireNotNull(
                    current.selectedTrip,
                ) { "Choose a trip before changing its days." }
            val days = current.days.filter { it.tripId == trip.id }.withoutDay(dayId, mode)
            require(days.isNotEmpty()) { "Keep at least one day in this trip." }
            days.validateStageLinks()
            writeIndex(current.withTripDays(trip, days))
        }

    private suspend fun changeDay(
        dayId: String,
        change: (TripPlanDay) -> TripPlanDay,
    ): TripPlanIndex =
        mutex.withLock {
            val current = readIndex()
            require(
                current.days.any { it.id == dayId },
            ) { "This day no longer exists. Reopen the trip and try again." }
            val original = current.days.first { it.id == dayId }
            val trip = current.trips.firstOrNull { it.id == original.tripId }
            val changed = change(original).withHikingDefaults(original, trip)
            val days =
                current.days
                    .changeLinkedDay(changed)
                    .unlinkStagesAround(changed, original)
                    .reviewMovedRestStays(current.days)
            days.validateStageLinks()
            writeIndex(current.copy(days = days))
        }

    private fun TripPlanIndex.withTripDays(
        trip: Trip,
        updated: List<TripPlanDay>,
    ): TripPlanIndex {
        val start = trip.startDate?.let(LocalDate::parse)
        val scheduled =
            updated.mapIndexed { index, day ->
                day.copy(
                    dayNumber = index + 1,
                    plannedDate = start?.plusDays(index.toLong())?.toString() ?: day.plannedDate,
                )
            }
        return copy(
            days = days.filterNot { it.tripId == trip.id } + scheduled,
            trips =
                trips.map {
                    if (it.id == trip.id &&
                        start != null
                    ) {
                        it.copy(endDate = start.plusDays((scheduled.size - 1).toLong()).toString())
                    } else {
                        it
                    }
                },
            selectedDayId = selectedDayId?.takeIf { selected -> scheduled.any { it.id == selected && !it.isRestDay } },
        )
    }

    private fun readIndex(): TripPlanIndex =
        if (indexFile.isFile) {
            decodeTripPlanIndex(
                indexFile.readText(),
                legacyName,
            )
        } else {
            TripPlanIndex()
        }

    private fun writeIndex(index: TripPlanIndex): TripPlanIndex {
        directory().mkdirs()
        val temporaryFile = File(directory(), "$INDEX_FILE_NAME.tmp")
        // Every trip is in this one file: a shutdown must never leave it empty under its final name.
        temporaryFile.writeSynced { output -> output.write(gson.toJson(index).toByteArray()) }
        check(temporaryFile.renameTo(indexFile)) { "Could not save the trip plan." }
        return index
    }

    internal data class TripPlanIndex(
        @field:SerializedName(value = "days", alternate = ["a"])
        val days: List<TripPlanDay> = emptyList(),
        @field:SerializedName(value = "selectedDayId", alternate = ["b"])
        val selectedDayId: String? = null,
        @field:SerializedName(value = "trips", alternate = ["c"])
        val trips: List<Trip> = emptyList(),
        @field:SerializedName(value = "selectedTripId", alternate = ["d"])
        val selectedTripId: String? = null,
    ) {
        val selectedTrip: Trip?
            get() = trips.firstOrNull { it.id == selectedTripId }
    }

    private companion object {
        const val INDEX_FILE_NAME = "trip-plan.json"
        val mutex = Mutex()
    }
}

private fun String?.normalizedTripPlanText(): String? = this?.trim()?.takeIf(String::isNotEmpty)

/** A failed decode must surface to the caller, never become an empty plan that can overwrite data. */
internal fun decodeTripPlanIndex(
    json: String,
    legacyName: String,
): TripPlanRepository.TripPlanIndex {
    val root = JsonParser.parseString(json).asJsonObject
    require(root.has("days") || root.has("a")) { "The saved trip plan is missing its day list." }
    val saved = Gson().fromJson(root, SavedTripPlanIndex::class.java)
    val days = requireNotNull(saved.days) { "The saved trip day list could not be read." }.map { it.copy() }
    val trips = saved.trips.orEmpty().map { it.copy() }
    days.validateStageLinks()
    require(
        days.map { it.id }.distinct().size == days.size,
    ) { "The saved trip plan contains duplicate day IDs." }
    require(
        trips.map { it.id }.distinct().size == trips.size,
    ) { "The saved trip plan contains duplicate trip IDs." }
    if (trips.isEmpty() && days.isNotEmpty()) {
        val id = "legacy-trip"
        return TripPlanRepository.TripPlanIndex(
            days = days.map { it.copy(tripId = id) },
            selectedDayId = saved.selectedDayId,
            trips = listOf(Trip(id, legacyName)),
            selectedTripId = id,
        )
    }
    require(
        days.all { day -> trips.any { it.id == day.tripId } },
    ) { "A saved day belongs to a trip that is missing." }
    return TripPlanRepository.TripPlanIndex(
        days = days,
        selectedDayId = saved.selectedDayId,
        trips = trips,
        selectedTripId =
            saved.selectedTripId?.takeIf { id -> trips.any { it.id == id } }
                ?: trips.firstOrNull()?.id,
    )
}

private data class SavedTripPlanIndex(
    @field:SerializedName(value = "days", alternate = ["a"])
    val days: List<TripPlanDay>? = null,
    @field:SerializedName(value = "selectedDayId", alternate = ["b"])
    val selectedDayId: String? = null,
    @field:SerializedName(value = "trips", alternate = ["c"])
    val trips: List<Trip>? = null,
    @field:SerializedName(value = "selectedTripId", alternate = ["d"])
    val selectedTripId: String? = null,
)
