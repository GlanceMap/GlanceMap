package com.glancemap.glancemapcompanionapp.routes

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import kotlinx.coroutines.delay

/** At most one follow move per this interval, the Hike cursor's pace. */
internal const val MISSION_NIGHT_FOLLOW_INTERVAL_MS = 120L

/** How long to wait before the next follow move so moves stay [MISSION_NIGHT_FOLLOW_INTERVAL_MS] apart. */
internal fun missionNightFollowDelayMillis(
    lastMoveAtMillis: Long,
    nowMillis: Long,
): Long = (lastMoveAtMillis + MISSION_NIGHT_FOLLOW_INTERVAL_MS - nowMillis).coerceAtLeast(0L)

/**
 * The Mission tab's camera: it moves to [MissionTripMapLayer.focus] when the user picks another day, and while
 * a night is dragged on the trip profile it keeps the dragged point centred, throttled like the Hike cursor so
 * the native camera never gets a command per profile pixel.
 */
@Composable
internal fun MissionMapCameraEffects(
    layer: MissionTripMapLayer?,
    onFocus: (PhoneMapCoordinate) -> Unit,
    onFollow: (PhoneMapCoordinate) -> Unit,
) {
    val latestFocus by rememberUpdatedState(onFocus)
    val latestFollow by rememberUpdatedState(onFollow)
    LaunchedEffect(layer?.focusKey) {
        val focus = layer?.focus ?: return@LaunchedEffect
        latestFocus(focus)
    }
    var lastFollowAt by remember { mutableLongStateOf(0L) }
    val follow = layer?.follow
    LaunchedEffect(follow) {
        val point = follow ?: return@LaunchedEffect
        delay(missionNightFollowDelayMillis(lastFollowAt, SystemClock.elapsedRealtime()))
        latestFollow(point)
        lastFollowAt = SystemClock.elapsedRealtime()
    }
}
