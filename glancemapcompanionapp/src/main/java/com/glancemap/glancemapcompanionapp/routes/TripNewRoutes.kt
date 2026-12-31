package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.glancemap.glancemapcompanionapp.hike.phoneHikeTripSuggestedDays
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import java.time.LocalDate

/**
 * One GPX of a new trip and how many hiking days it covers; several follow each other in trip order. A single
 * GPX is split across all the trip's hiking days, so its [days] is not used.
 */
internal data class TripNewRoute(
    val source: TripRouteSource,
    val days: Int = 1,
)

/**
 * The GPX the New trip popup loaded: none, one split across the whole trip, or several in a row, each
 * covering its own days. One GPX keeps the popup as it was; several start in name order, and the user
 * can reorder them and choose how many days each one covers.
 */
@Stable
internal class TripEditorGpx {
    var routes by mutableStateOf<List<RouteLibraryRoute>>(emptyList())
        private set
    private var shares by mutableStateOf<List<Int>>(emptyList())

    /** Each GPX and its days from before the screen was rebuilt, until the Library holds them all again. */
    private var waiting: List<Pair<String, Int>> = emptyList()

    val single: RouteLibraryRoute? get() = routes.singleOrNull()
    val several: Boolean get() = routes.size > 1
    val walkingSeconds: Double get() = routes.sumOf { it.summary.estimatedDurationSeconds }

    /** Uses [picked] in name order, so "Stage 2" comes before "Stage 10", each covering one day to start. */
    fun use(picked: List<RouteLibraryRoute>) {
        routes = picked.distinctBy { it.id }.sortedWith(compareBy(TRIP_NATURAL_ORDER) { it.displayName })
        shares = List(routes.size) { 1 }
        waiting = emptyList()
    }

    fun clear() = use(emptyList())

    /** Puts back the GPX chosen before the phone rotated or folded, as soon as [library] holds them. */
    fun restoreFrom(library: List<PhoneLibraryItem>) {
        if (waiting.isEmpty()) return
        val saved = library.filterIsInstance<PhoneLibraryItem.Gpx>().associate { it.route.id to it.route }
        val found = waiting.mapNotNull { (id, days) -> saved[id]?.let { it to days } }
        if (found.size > routes.size) {
            routes = found.map { it.first }
            shares = found.map { it.second }
        }
        if (found.size == waiting.size) waiting = emptyList()
    }

    /** The fewest days the trip can have: one per GPX, or [existingDays] when that is more. */
    fun minDays(existingDays: Int): Int = maxOf(existingDays, routes.size, 1)

    /** A day per GPX for several; for one, about seven hours of walking a day, as Plan as a trip suggests. */
    fun suggestedDays(existingDays: Int): Int {
        val fewest = minDays(existingDays)
        return if (several) fewest else phoneHikeTripSuggestedDays(walkingSeconds).coerceAtLeast(fewest)
    }

    /** How many days each GPX covers when the trip has [total] days, keeping the counts chosen so far. */
    fun days(total: Int): List<Int> = tripFitDays(shares, routes.map { it.summary.estimatedDurationSeconds }, total)

    /** Gives the GPX at [index] [days] days and returns the trip's new number of days. */
    fun setDays(
        index: Int,
        days: Int,
        total: Int,
    ): Int {
        val next = days(total).toMutableList()
        next[index] = days.coerceAtLeast(1)
        shares = next
        waiting = emptyList()
        return next.sum()
    }

    /** Moves the GPX at [from] to [to] in trip order; it keeps the days it covers, and the days renumber. */
    fun move(
        from: Int,
        to: Int,
        total: Int,
    ) {
        if (from !in routes.indices || to !in routes.indices || from == to) return
        val counts = days(total).toMutableList()
        val order = routes.toMutableList()
        order.add(to, order.removeAt(from))
        counts.add(to, counts.removeAt(from))
        routes = order
        shares = counts
        waiting = emptyList()
    }

    /** [picked] as the trip's end, moved later when it would leave one of several GPX without a day. */
    fun endDate(
        start: String,
        picked: String,
    ): String {
        val earliest = LocalDate.parse(start).plusDays(routes.size - 1L)
        return if (several && LocalDate.parse(picked) < earliest) earliest.toString() else picked
    }

    /** What the trip is created with: each GPX and its days, in order; empty without a GPX. */
    fun newRoutes(total: Int): List<TripNewRoute> {
        val one = single
        return when {
            several -> routes.zip(days(total)) { route, days -> TripNewRoute(TripRouteSource.Library(route.id), days) }
            one != null -> listOf(TripNewRoute(TripRouteSource.Library(one.id), total))
            else -> emptyList()
        }
    }

    companion object {
        /** Keeps route ids and days only; the routes themselves come back through [restoreFrom]. */
        val Saver =
            listSaver<TripEditorGpx, Any>(
                save = { gpx ->
                    val chosen = gpx.waiting.ifEmpty { gpx.routes.map { it.id }.zip(gpx.shares) }
                    chosen.flatMap { (id, days) -> listOf(id, days) }
                },
                restore = { saved ->
                    TripEditorGpx().apply {
                        waiting = saved.chunked(2) { (id, days) -> id as String to days as Int }
                    }
                },
            )
    }
}

/** The New trip popup's GPX, kept when the phone rotates or folds; [library] is where they are found again. */
@Composable
internal fun rememberTripEditorGpx(library: List<PhoneLibraryItem>): TripEditorGpx {
    val gpx = rememberSaveable(saver = TripEditorGpx.Saver) { TripEditorGpx() }
    SideEffect { gpx.restoreFrom(library) }
    return gpx
}

/** Which trip the editor is open for, by id, so it reopens on the same trip when the phone rotates or folds. */
@Stable
internal class TripEditorTarget(
    /** Null while closed, empty for a new trip, otherwise the trip's id. */
    private val saved: MutableState<String?>,
) {
    fun open(trip: Trip?) {
        saved.value = trip?.id.orEmpty()
    }

    fun close() {
        saved.value = null
    }

    /** The trip being edited, or null for a new one. */
    fun trip(trips: List<Trip>): Trip? = trips.firstOrNull { it.id == saved.value }

    /** An edit waits until its trip is loaded again, so it never shows as a new trip. */
    fun isOpen(trips: List<Trip>): Boolean = saved.value == "" || trip(trips) != null
}

@Composable
internal fun rememberTripEditorTarget(): TripEditorTarget {
    val saved = rememberSaveable { mutableStateOf<String?>(null) }
    return remember(saved) { TripEditorTarget(saved) }
}

/**
 * [shares] grown or shrunk to [total] days, at least one per GPX. An added day goes to the GPX with the most
 * walking per day; a removed day comes from the one with the least, among those covering more than one day.
 */
internal fun tripFitDays(
    shares: List<Int>,
    walkingSeconds: List<Double>,
    total: Int,
): List<Int> {
    val days = shares.map { it.coerceAtLeast(1) }.toMutableList()
    if (days.isEmpty()) return days
    val perDay = { index: Int -> walkingSeconds[index] / days[index] }
    while (days.sum() < total) {
        val busiest = days.indices.maxBy(perDay)
        days[busiest]++
    }
    while (days.sum() > total && days.any { it > 1 }) {
        val lightest = days.indices.filter { days[it] > 1 }.minBy(perDay)
        days[lightest]--
    }
    return days
}

/** Imports [sources] one after the other, keeping their order and skipping the ones that fail. */
internal fun TripGpxPick.importAll(
    sources: List<TripRouteSource>,
    onDone: (List<RouteLibraryRoute>) -> Unit,
) = importNext(sources, emptyList(), onDone)

private fun TripGpxPick.importNext(
    sources: List<TripRouteSource>,
    loaded: List<RouteLibraryRoute>,
    onDone: (List<RouteLibraryRoute>) -> Unit,
) {
    val next = sources.firstOrNull() ?: return onDone(loaded)
    onImport(next) { route -> importNext(sources.drop(1), loaded + listOfNotNull(route), onDone) }
}

/** Compares names with their numbers as numbers, so "Stage 2" sorts before "Stage 10". */
internal val TRIP_NATURAL_ORDER: Comparator<String> =
    Comparator { a, b ->
        val left = NUMBER_RUNS.findAll(a.lowercase()).map { it.value }.toList()
        val right = NUMBER_RUNS.findAll(b.lowercase()).map { it.value }.toList()
        left.zip(right).firstNotNullOfOrNull { (x, y) -> compareRuns(x, y).takeIf { it != 0 } }
            ?: left.size.compareTo(right.size)
    }

private fun compareRuns(
    a: String,
    b: String,
): Int {
    val numbers = a.first().isDigit() && b.first().isDigit()
    return if (numbers) {
        a
            .trimStart('0')
            .length
            .compareTo(b.trimStart('0').length)
            .takeIf { it != 0 }
            ?: a.trimStart('0').compareTo(b.trimStart('0'))
    } else {
        a.compareTo(b)
    }
}

private val NUMBER_RUNS = Regex("\\d+|\\D+")
