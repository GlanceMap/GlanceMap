package com.glancemap.glancemapcompanionapp.routes

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import com.glancemap.glancemapcompanionapp.gpxopen.center
import com.glancemap.glancemapcompanionapp.gpxopen.phoneGpxOpenZoom
import com.glancemap.glancemapcompanionapp.map.PhoneMapFocusActions
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** At most one follow move per this interval, the Hike cursor's pace. */
internal const val TRIP_NIGHT_FOLLOW_INTERVAL_MS = 120L

/** How long to wait before the next follow move so moves stay [TRIP_NIGHT_FOLLOW_INTERVAL_MS] apart. */
internal fun tripNightFollowDelayMillis(
    lastMoveAtMillis: Long,
    nowMillis: Long,
): Long = (lastMoveAtMillis + TRIP_NIGHT_FOLLOW_INTERVAL_MS - nowMillis).coerceAtLeast(0L)

/**
 * The Trip tab's camera: after Plan on map it fits the whole trip into the map once the map has a size, it moves
 * to [TripOverviewMapLayer.focus] when the user picks another day, and while a night is dragged on the trip
 * profile it keeps the dragged point centred, throttled like the Hike cursor so the native camera never gets a
 * command per profile pixel.
 */
@Composable
internal fun TripMapCameraEffects(
    layer: TripOverviewMapLayer?,
    viewport: IntSize,
    actions: PhoneMapFocusActions,
    followInsetPx: Int,
) {
    val latestActions by rememberUpdatedState(actions)
    val latestViewport by rememberUpdatedState(viewport)
    val latestInset by rememberUpdatedState(followInsetPx)
    val density = LocalDensity.current.density.toDouble()
    LaunchedEffect(layer?.focusKey) {
        val bounds = layer?.fitBounds
        if (bounds == null) {
            layer?.focus?.let { latestActions.onTripFocus(it) }
            return@LaunchedEffect
        }
        val size = snapshotFlow { latestViewport }.first { it != IntSize.Zero }
        latestActions.onTripFit(bounds.center(), phoneGpxOpenZoom(bounds, size.width / density, size.height / density))
    }
    var lastFollowAt by remember { mutableLongStateOf(0L) }
    val follow = layer?.follow
    LaunchedEffect(follow) {
        val point = follow ?: return@LaunchedEffect
        delay(tripNightFollowDelayMillis(lastFollowAt, SystemClock.elapsedRealtime()))
        latestActions.onTripFollow(point, latestInset)
        lastFollowAt = SystemClock.elapsedRealtime()
    }
}
