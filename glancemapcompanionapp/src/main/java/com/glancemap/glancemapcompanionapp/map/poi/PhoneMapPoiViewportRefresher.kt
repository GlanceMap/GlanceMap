package com.glancemap.glancemapcompanionapp.map.poi

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

/** How far the visible map moved from the area whose POIs were read. */
internal enum class PhoneMapPoiViewportChange {
    NONE,

    /** A strip at the edge at most; the POIs already read still fit. */
    SMALL,

    /** Needs a new read, but a read still running is worth finishing. */
    MOVED,

    /** Mostly another area, or another zoom band: a read still running is of no use. */
    FAR,
}

/** The largest move of an edge, as a share of the read area's own height or width, decides the change. */
internal fun phoneMapPoiViewportChange(
    read: PhoneMapViewport,
    visible: PhoneMapViewport,
): PhoneMapPoiViewportChange {
    val height = (read.maxLat - read.minLat).coerceAtLeast(MINIMUM_SPAN_DEGREES)
    val width = (read.maxLon - read.minLon).coerceAtLeast(MINIMUM_SPAN_DEGREES)
    val moved =
        max(
            max(abs(visible.minLat - read.minLat), abs(visible.maxLat - read.maxLat)) / height,
            max(abs(visible.minLon - read.minLon), abs(visible.maxLon - read.maxLon)) / width,
        )
    return when {
        visible == read -> PhoneMapPoiViewportChange.NONE
        phoneMapPoiZoomBand(visible.zoom) != phoneMapPoiZoomBand(read.zoom) -> PhoneMapPoiViewportChange.FAR
        moved <= SMALL_MOVE_SHARE -> PhoneMapPoiViewportChange.SMALL
        moved <= RELATED_MOVE_SHARE -> PhoneMapPoiViewportChange.MOVED
        else -> PhoneMapPoiViewportChange.FAR
    }
}

/**
 * Decides when the map's POIs are read again. A map that follows the location moves up to ten times a second;
 * starting over on each move cancelled every read before it finished, so no POIs came through at all.
 *
 * A read starts once the map has been still for [PAUSE_MILLIS], or after [MAXIMUM_WAIT_MILLIS] on a map that
 * keeps moving. A small move starts none until the map rests for [REST_MILLIS]. A running read is only
 * cancelled when the map shows mostly another area; otherwise it finishes and the latest area is read next.
 *
 * All calls come from the main thread, and [read] runs in [scope].
 */
internal class PhoneMapPoiViewportRefresher(
    private val scope: CoroutineScope,
    private val read: suspend (PhoneMapViewport) -> Unit,
) {
    private enum class Stage { IDLE, WAITING, READING, RESTING }

    private var stage = Stage.IDLE
    private var job: Job? = null
    private var visible: PhoneMapViewport? = null

    /** Counted, as a marker that wobbles between two places can be back where it was at each look. */
    private var moves = 0L

    /** The area being read or read last; null when nothing usable was read. */
    private var readArea: PhoneMapViewport? = null

    fun moveTo(viewport: PhoneMapViewport) {
        moves += 1
        visible = viewport
        // A read that ended without a result does not count as one.
        if (stage == Stage.READING && job?.isActive != true) cancel()
        // A waiting read takes the latest area when it starts.
        if (stage == Stage.WAITING) return
        when (readArea?.let { phoneMapPoiViewportChange(it, viewport) }) {
            null, PhoneMapPoiViewportChange.FAR -> restart(viewport)
            PhoneMapPoiViewportChange.MOVED -> if (stage != Stage.READING) restart(viewport)
            PhoneMapPoiViewportChange.SMALL -> if (stage == Stage.IDLE) start(Stage.RESTING)
            PhoneMapPoiViewportChange.NONE -> Unit
        }
    }

    /** Reads [viewport] whatever was read before, for example after the shown categories changed. */
    fun restart(viewport: PhoneMapViewport) {
        cancel()
        visible = viewport
        start(Stage.WAITING)
    }

    fun cancel() {
        job?.cancel()
        job = null
        readArea = null
        stage = Stage.IDLE
    }

    private fun start(first: Stage) {
        stage = first
        job = scope.launch { refresh() }
    }

    private suspend fun refresh() {
        while (stage != Stage.IDLE) {
            stage =
                if (stage == Stage.RESTING) {
                    awaitStill(REST_MILLIS, maximumMillis = Long.MAX_VALUE)
                    if (visible == readArea) Stage.IDLE else Stage.WAITING
                } else {
                    readOnceStill()
                }
        }
    }

    /** Reads the latest area after a pause, and returns what its result still leaves to do. */
    private suspend fun readOnceStill(): Stage {
        awaitStill(PAUSE_MILLIS, MAXIMUM_WAIT_MILLIS)
        val area = visible ?: return Stage.IDLE
        readArea = area
        stage = Stage.READING
        read(area)
        return when (phoneMapPoiViewportChange(area, visible ?: area)) {
            PhoneMapPoiViewportChange.NONE -> Stage.IDLE
            PhoneMapPoiViewportChange.SMALL -> Stage.RESTING
            PhoneMapPoiViewportChange.MOVED, PhoneMapPoiViewportChange.FAR -> Stage.WAITING
        }
    }

    /** Returns when the map has not moved for [stillMillis], or after [maximumMillis]. */
    private suspend fun awaitStill(
        stillMillis: Long,
        maximumMillis: Long,
    ) {
        var waited = 0L
        do {
            val before = moves
            delay(stillMillis)
            waited += stillMillis
        } while (moves != before && waited < maximumMillis)
    }

    private companion object {
        const val PAUSE_MILLIS = 200L
        const val MAXIMUM_WAIT_MILLIS = 1_000L
        const val REST_MILLIS = 1_000L
    }
}

private const val SMALL_MOVE_SHARE = 0.05
private const val RELATED_MOVE_SHARE = 0.5
private const val MINIMUM_SPAN_DEGREES = 1e-9
