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

    /**
     * Reads a listed trail's length and difficulty. Called by its row while that is on screen, after a pause, so
     * scrolling past asks for nothing. Long-distance trails are skipped: they are large downloads for one line.
     */
    suspend fun loadRow(trail: PublishedTrail) {
        if (trail.longDistance || trail.id in values.value) return
        delay(ROW_DELAY_MILLIS)
        read(trail, heights = false)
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
