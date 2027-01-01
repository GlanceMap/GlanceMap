package com.glancemap.glancemapcompanionapp.map.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFollowMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A plain screen over the map at a start without a last place, such as the very first one, so the world view the map
 * starts with is not seen before the first position. It is there from the location question of the very first start on.
 * It goes once the map shows that position, the user moves the map or refuses location, or the wait for a position
 * ends, and never comes back. Touches reach the map below.
 */
@Composable
internal fun PhoneMapStartCover(
    inputs: PhoneMapStartCenterInputs,
    mode: PhoneMapMode,
    fallback: PhoneMapStartupFallback,
) {
    val waiting = phoneMapWaitsForFirstPlace(mode, fallback, inputs.location.positionExpected)
    var covered by rememberSaveable { mutableStateOf(waiting) }
    val target = phoneMapFirstPlace(inputs, mode)
    val currentCamera by rememberUpdatedState(inputs.center.camera)
    LaunchedEffect(waiting, target != null) {
        if (waiting || !covered) return@LaunchedEffect
        if (target != null) {
            // An offline map that does not reach the position never moves there, so this ends by itself.
            withTimeoutOrNull(PHONE_MAP_START_MOVE_MILLIS) {
                snapshotFlow { currentCamera() }
                    .first { phoneMapIsNear(it.center, target) && it.zoom >= PHONE_MAP_FAR_ZOOM }
            }
        }
        covered = false
    }
    AnimatedVisibility(visible = covered, enter = EnterTransition.None, exit = fadeOut()) {
        StartCoverContent(searching = inputs.location.hasPermission)
    }
}

@Composable
private fun StartCoverContent(searching: Boolean) {
    var isSlow by remember { mutableStateOf(false) }
    LaunchedEffect(searching) {
        if (!searching) return@LaunchedEffect
        delay(PHONE_MAP_START_TEXT_MILLIS)
        isSlow = true
    }
    Box(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).testTag("map-start-cover"),
        contentAlignment = Alignment.Center,
    ) {
        if (isSlow) {
            Text(
                stringResource(R.string.map_start_finding_position),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** GPS-off mode and a map whose user refused location have no position to wait for. */
internal fun phoneMapWaitsForFirstPlace(
    mode: PhoneMapMode,
    fallback: PhoneMapStartupFallback,
    positionExpected: Boolean,
): Boolean =
    positionExpected &&
        !mode.isOffline &&
        mode.follow == PhoneMapFollowMode.FOLLOW_LOCATION &&
        fallback == PhoneMapStartupFallback.WAITING

/** Where the map goes by itself after the wait; null once the user moves it, or when it stays where it is. */
internal fun phoneMapFirstPlace(
    inputs: PhoneMapStartCenterInputs,
    mode: PhoneMapMode,
): PhoneMapCoordinate? {
    val location = inputs.location.location
    return when {
        mode.isDetachedFromLocation -> null
        location == null -> inputs.center.gpxCenter
        else -> PhoneMapCoordinate(location.latitude, location.longitude)
    }
}

/** Near enough to be the same view: the marker may sit below the middle of the map. */
internal fun phoneMapIsNear(
    center: PhoneMapCoordinate,
    target: PhoneMapCoordinate,
): Boolean =
    haversineDistanceMeters(
        GeoPoint(center.latitude, center.longitude),
        GeoPoint(target.latitude, target.longitude),
    ) < PHONE_MAP_START_NEAR_METERS

private const val PHONE_MAP_START_MOVE_MILLIS = 1_500L
private const val PHONE_MAP_START_TEXT_MILLIS = 2_000L
private const val PHONE_MAP_START_NEAR_METERS = 5_000.0
