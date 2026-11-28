package com.glancemap.glancemapcompanionapp.hike

import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.compose.ui.unit.IntSize
import com.glancemap.glancemapcompanionapp.map.*
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import kotlinx.coroutines.delay

internal fun phoneHikeMapMarkers(ui: PhoneHikeUiState): List<PhoneMapPointSelectionMarker> {
    val model = ui.model ?: return emptyList()
    val plan = ui.plan ?: return emptyList()
    val checkpoints =
        model.orderedCheckpoints(plan).mapIndexed { index, (_, point) ->
            PhoneMapPointSelectionMarker(
                PhoneMapPointSelectionMarkerKind.CHECKPOINT,
                PhoneMapCoordinate(point.coordinate.latitude, point.coordinate.longitude),
                label = (index + 1).toString(),
            )
        }
    val inspection =
        ui.cursor?.takeIf { plan.inspecting }?.let { point ->
            PhoneMapPointSelectionMarker(
                PhoneMapPointSelectionMarkerKind.HIKE_INSPECTION,
                PhoneMapCoordinate(point.coordinate.latitude, point.coordinate.longitude),
            )
        }
    return checkpoints + listOfNotNull(inspection)
}

/** Keep inspection in view without sending a native camera command for every profile pixel. */
internal fun phoneHikeShouldPan(
    camera: PhoneMapCameraSnapshot,
    viewport: IntSize,
    point: GeoPoint,
): Boolean {
    val resolution = camera.groundResolutionMetersPerPixel ?: return false
    val radiusMeters = minOf(viewport.width, viewport.height) * .30 * resolution
    return radiusMeters > 0.0 &&
        haversineDistanceMeters(GeoPoint(camera.latitude, camera.longitude), point) > radiusMeters
}

internal enum class PhoneHikeCameraTarget { ROUTE, RETURN_TO_LIVE }

internal data class PhoneHikeCameraRequest(
    val token: Long,
    val target: PhoneHikeCameraTarget,
)

internal sealed interface PhoneHikeCameraAction {
    data object None : PhoneHikeCameraAction

    data object ReturnToLive : PhoneHikeCameraAction

    data class Pan(
        val point: GeoPoint,
    ) : PhoneHikeCameraAction
}

/**
 * What one user camera request does. Framing a route shows the inspection cursor, else the hiker's place on the
 * route, else its start. It is skipped when the map already shows the hiker: phone guidance follows this route, or
 * the map follows the location and the hiker is on the route.
 */
internal fun phoneHikeCameraAction(
    request: PhoneHikeCameraRequest,
    ui: PhoneHikeUiState,
    followingLocation: Boolean,
    guidanceFollowsModel: Boolean,
): PhoneHikeCameraAction {
    val inspecting = ui.plan?.inspecting == true
    val hikerAlreadyShown =
        !inspecting &&
            ((!ui.data.previewSelected && guidanceFollowsModel) || (followingLocation && ui.currentPosition != null))
    val point =
        (ui.cursor.takeIf { inspecting } ?: ui.currentPosition ?: ui.model?.atDistance(0.0))
            ?.takeUnless { ui.model == null || hikerAlreadyShown }
    return when {
        request.target == PhoneHikeCameraTarget.RETURN_TO_LIVE -> PhoneHikeCameraAction.ReturnToLive
        point == null -> PhoneHikeCameraAction.None
        else -> PhoneHikeCameraAction.Pan(point.coordinate)
    }
}

@Composable
@Suppress("FunctionNaming") // Compose UI functions use uppercase names.
internal fun PhoneHikeMapEffects(
    controller: PhoneHikeViewModel?,
    ui: PhoneHikeUiState,
    location: PhoneMapLocation?,
    camera: PhoneMapCameraSnapshot,
    viewport: IntSize,
    visible: Boolean,
    followingLocation: Boolean,
    onPan: (PhoneMapCoordinate) -> Unit,
    onReturnToLive: () -> Unit,
) {
    val latestUi by rememberUpdatedState(ui)
    val latestCamera by rememberUpdatedState(camera)
    val latestViewport by rememberUpdatedState(viewport)
    val latestFollowing by rememberUpdatedState(followingLocation)
    val latestPan by rememberUpdatedState(onPan)
    val latestReturn by rememberUpdatedState(onReturnToLive)
    var lastPanAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(controller, location) { controller?.updateLocation(location) }
    // A request waits while the map is hidden (a route opened from the Library frames once the map shows) and is
    // consumed in the view model, so recomposition or returning to the map never replays it.
    val request = ui.cameraRequest
    LaunchedEffect(request?.token, visible) {
        if (request == null || !visible) return@LaunchedEffect
        val current = latestUi
        controller?.consumeCameraRequest(request.token)
        val action =
            phoneHikeCameraAction(
                request = request,
                ui = current,
                followingLocation = latestFollowing,
                guidanceFollowsModel = controller?.matchesGuidance(current.model) == true,
            )
        when (action) {
            PhoneHikeCameraAction.None -> Unit
            PhoneHikeCameraAction.ReturnToLive -> latestReturn()
            is PhoneHikeCameraAction.Pan -> {
                latestPan(PhoneMapCoordinate(action.point.latitude, action.point.longitude))
                lastPanAt = SystemClock.elapsedRealtime()
            }
        }
    }
    // Inspection keeps the cursor in view only when the cursor moves, not on route refreshes or panel resizes.
    val inspecting = ui.plan?.inspecting == true
    val cursor = ui.cursor.takeIf { inspecting }
    LaunchedEffect(inspecting, cursor?.segmentIndex, cursor?.fraction, visible) {
        val point = cursor?.coordinate ?: return@LaunchedEffect
        if (!visible) return@LaunchedEffect
        delay((lastPanAt + 120L - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
        if (phoneHikeShouldPan(latestCamera, latestViewport, point)) {
            latestPan(PhoneMapCoordinate(point.latitude, point.longitude))
            lastPanAt = SystemClock.elapsedRealtime()
        }
    }
}

/**
 * Only closing the Hike panel ends inspection. Opening a checkpoint from elsewhere sets the cursor
 * just before the panel opens, so a closed panel alone must not clear it.
 */
internal fun phoneHikeInspectionEndsOnPanelChange(
    wasOpen: Boolean,
    isOpen: Boolean,
): Boolean = wasOpen && !isOpen
