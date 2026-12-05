package com.glancemap.glancemapcompanionapp.map.worldwind

import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneOnlineElevationRepository
import earth.worldwind.WorldWind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Failures must continue this long without one loaded grid before they are shown. */
internal const val PHONE_WORLDWIND_ONLINE_DEM_NOTICE_MS = 10_000L

/** WorldWind waits up to a minute between attempts; failures further apart than this are unrelated. */
internal const val PHONE_WORLDWIND_ONLINE_DEM_STALE_MS = 120_000L

/** WorldWind waits at least five seconds before it asks again for a failed grid. */
internal const val PHONE_WORLDWIND_DEM_REDRAW_MS = 5_100L

/** Enough redraws to pass the minute WorldWind waits after its fourth failed attempt. */
internal const val PHONE_WORLDWIND_DEM_REDRAWS = 13

internal enum class PhoneWorldWindOnlineElevationNotice { NONE, RETRYING, NO_DATA }

/**
 * Describes online elevation from the terrain grids themselves. A single slow or failed download stays
 * silent, because WorldWind retries it; any grid that reads online elevation clears the notice.
 */
internal class PhoneWorldWindOnlineElevationStatus(
    private val clockMillis: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    private val lock = Any()
    private val state = MutableStateFlow(PhoneWorldWindOnlineElevationNotice.NONE)
    val notice: StateFlow<PhoneWorldWindOnlineElevationNotice> = state.asStateFlow()
    private var firstFailure: Long? = null
    private var lastFailure = 0L
    private var everLoaded = false

    fun record(read: PhoneWorldWindOnlineRead) =
        synchronized(lock) {
            when {
                read.failed -> recordFailure()
                read.hasData -> {
                    everLoaded = true
                    clear(PhoneWorldWindOnlineElevationNotice.NONE)
                }
                // Empty tiles are only worth reporting while no terrain has loaded at all.
                read.answered && !everLoaded -> clear(PhoneWorldWindOnlineElevationNotice.NO_DATA)
            }
        }

    private fun recordFailure() {
        val now = clockMillis()
        val first = firstFailure?.takeIf { now - lastFailure < PHONE_WORLDWIND_ONLINE_DEM_STALE_MS } ?: now
        firstFailure = first
        lastFailure = now
        if (now - first >= PHONE_WORLDWIND_ONLINE_DEM_NOTICE_MS) {
            state.value = PhoneWorldWindOnlineElevationNotice.RETRYING
        }
    }

    /** Hides a retry notice once nothing is failing any more, such as after moving to loaded terrain. */
    fun expireStale() =
        synchronized(lock) {
            if (state.value == PhoneWorldWindOnlineElevationNotice.RETRYING &&
                clockMillis() - lastFailure >= PHONE_WORLDWIND_ONLINE_DEM_STALE_MS
            ) {
                clear(PhoneWorldWindOnlineElevationNotice.NONE)
            }
        }

    private fun clear(notice: PhoneWorldWindOnlineElevationNotice) {
        firstFailure = null
        state.value = notice
    }
}

/** One grid's use of online elevation, filled in while the grid is sampled. */
internal class PhoneWorldWindOnlineRead(
    val source: PhoneOnlineElevationRepository,
    val zoom: Int,
    /** The grid's tiles were just requested, so a failed one is not downloaded again while sampling. */
    private val preloaded: Boolean = false,
) {
    var failed = false
        private set

    /** An online tile loaded, with or without data. */
    var answered = false
        private set

    var hasData = false
        private set

    /** Null when there is no data here or the tile failed; [failed] tells them apart. */
    suspend fun elevationAt(point: PhoneMapCoordinate): Double? {
        val elevation = source.elevationAt(point, zoom, retryFailed = !preloaded)
        when {
            elevation != null -> {
                answered = true
                hasData = true
            }
            source.isTileUnavailable(point, zoom) -> failed = true
            else -> answered = true
        }
        return elevation
    }
}

/**
 * WorldWind only retries a failed elevation grid while drawing, and a failure requests no redraw, so a
 * resting view would stay flat until touched. Each failure extends a short run of spaced redraws.
 */
internal class PhoneWorldWindElevationRedraw(
    private val scope: CoroutineScope,
    private val delayMillis: Long = PHONE_WORLDWIND_DEM_REDRAW_MS,
    private val requestRedraw: () -> Unit = { WorldWind.requestRedraw() },
) {
    private val lock = Any()
    private var remaining = 0
    private var running = false

    fun schedule() {
        val start =
            synchronized(lock) {
                remaining = PHONE_WORLDWIND_DEM_REDRAWS
                !running.also { running = true }
            }
        if (!start) return
        scope.launch {
            do {
                delay(delayMillis)
                requestRedraw()
            } while (synchronized(lock) { (--remaining > 0).also { running = it } })
        }
    }
}
