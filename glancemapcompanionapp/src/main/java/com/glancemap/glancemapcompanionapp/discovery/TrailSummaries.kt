package com.glancemap.glancemapcompanionapp.discovery

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** What was read about the listed trails, for their rows and the filters; two are read at a time. */
internal class TrailSummaries(
    private val repository: TrailDiscoveryRepository,
) {
    private val mutableValues = MutableStateFlow(emptyMap<String, TrailSummary>())
    val values = mutableValues.asStateFlow()
    private val requests = Semaphore(TRAIL_READS_AT_ONCE)

    /** Trails read for their row; one whose heights could not be read is not asked about at every scroll. */
    private val rowsRead = mutableSetOf<String>()

    /**
     * Reads everything a listed trail's row can say. Called by the row while it is on screen, after a pause, so
     * scrolling past asks for nothing. Long-distance trails are skipped: they are large downloads for one line.
     */
    suspend fun loadRow(trail: PublishedTrail) {
        if (trail.longDistance || trail.id in rowsRead) return
        delay(ROW_DELAY_MILLIS)
        val known = values.value[trail.id]
        val complete = known != null && (known.heightsRead || known.tooLong)
        if (complete || read(trail, heights = true) != null) rowsRead += trail.id
    }

    suspend fun read(
        trail: PublishedTrail,
        heights: Boolean,
    ): TrailSummary? {
        val summary = requests.withPermit { repository.summary(trail, heights) }
        if (summary != null) mutableValues.update { it + (trail.id to summary) }
        return summary
    }

    private companion object {
        const val ROW_DELAY_MILLIS = 400L
    }
}

internal const val TRAIL_READS_AT_ONCE = 2
