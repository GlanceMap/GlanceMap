package com.glancemap.glancemapcompanionapp.discovery

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Leaves the trails that fit the hiker's filters. The provider's list has no length, time or climb, so while a filter
 * is on each listed trail is read, nearest first, as far as the filters need. Without filters nothing is read here.
 */
internal class TrailFiltering(
    scope: CoroutineScope,
    private val results: StateFlow<TrailResultsState>,
    private val summaries: TrailSummaries,
    private val store: TrailFilterPreferences,
) {
    private val mutableFilters = MutableStateFlow(store.load())
    val filters = mutableFilters.asStateFlow()

    /** Readings under way or that did not settle the trail, so they are not asked again at once. */
    private val asked = MutableStateFlow(emptyMap<TrailReading, Boolean>())
    private val reading = MutableStateFlow(false)

    private val changes =
        combine(results, mutableFilters, summaries.values, asked, reading) { _, _, _, _, _ -> inputs() }

    val shown: StateFlow<FilteredTrails> =
        changes.map { it.filtered() }.stateIn(scope, SharingStarted.Eagerly, FilteredTrails())

    init {
        repeat(TRAIL_READS_AT_ONCE) { scope.launch { while (true) readNext() } }
    }

    fun change(filters: TrailFilters) {
        store.save(filters)
        forgetFailures()
        mutableFilters.value = filters
    }

    /** The list is on screen; what failed before may be asked again. */
    fun start() {
        reading.value = true
    }

    fun stop() {
        reading.value = false
        forgetFailures()
    }

    suspend fun loadRow(trail: PublishedTrail) {
        // With a filter on every listed trail is read here, so a row asks for nothing of its own.
        if (!filters.value.isActive) summaries.loadRow(trail)
    }

    private suspend fun readNext() {
        changes.first { it.next() != null }
        // The other reader may have taken it since.
        val next = inputs().next() ?: return
        asked.update { it + (next to true) }
        val summary = summaries.read(next.trail, next.heights)
        val settled = summary != null && (!next.heights || summary.heightsRead || summary.tooLong)
        asked.update { if (settled) it - next else it + (next to false) }
    }

    /** Read from the sources themselves, so what another reader just took is never offered again. */
    private fun inputs() =
        Inputs(
            trails = results.value.trails,
            filters = filters.value,
            summaries = summaries.values.value,
            asked = asked.value,
            reading = reading.value,
        )

    private fun forgetFailures() = asked.update { all -> all.filterValues { underWay -> underWay } }

    private data class Inputs(
        val trails: List<NearbyTrail> = emptyList(),
        val filters: TrailFilters = TrailFilters(),
        val summaries: Map<String, TrailSummary> = emptyMap(),
        /** True while the reading is under way, false once it failed. */
        val asked: Map<TrailReading, Boolean> = emptyMap(),
        val reading: Boolean = false,
    ) {
        fun next(): TrailReading? =
            if (reading && filters.isActive) {
                trails.firstNotNullOfOrNull { nearby -> readingOf(nearby.trail)?.takeIf { it !in asked } }
            } else {
                null
            }

        fun filtered(): FilteredTrails {
            if (!filters.isActive) return FilteredTrails(matching = trails, total = trails.size)
            val open = trails.filter { filters.fits(it.trail, summaries[it.trail.id]) == null }
            val (pending, unknown) =
                open.partition { nearby -> readingOf(nearby.trail)?.let { asked[it] != false } == true }
            return FilteredTrails(
                matching = trails.filter { filters.fits(it.trail, summaries[it.trail.id]) == true },
                unknown = unknown,
                pending = pending.size,
                total = trails.size,
            )
        }

        private fun readingOf(trail: PublishedTrail) = filters.reading(trail, summaries[trail.id])
    }
}
