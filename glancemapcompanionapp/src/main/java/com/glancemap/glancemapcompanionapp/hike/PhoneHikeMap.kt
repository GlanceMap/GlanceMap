package com.glancemap.glancemapcompanionapp.hike

import android.os.SystemClock
import androidx.compose.runtime.*
import com.glancemap.glancemapcompanionapp.map.*
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.bundle.fraction
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarker
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarkerKind
import com.glancemap.trailcore.geo.GeoPoint
import kotlinx.coroutines.delay

@Suppress("ReturnCount") // Keeps the existing early exits unchanged.
internal fun phoneHikeMapMarkers(
    ui: PhoneHikeUiState,
    /** Off while Activity playback shows its own marker of the same kind. */
    showInspection: Boolean = true,
): List<PhoneMapPointSelectionMarker> {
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
        ui.cursor?.takeIf { plan.inspecting && showInspection }?.let { point ->
            PhoneMapPointSelectionMarker(
                PhoneMapPointSelectionMarkerKind.HIKE_INSPECTION,
                PhoneMapCoordinate(point.coordinate.latitude, point.coordinate.longitude),
            )
        }
    return checkpoints + listOfNotNull(inspection)
}

private const val PHONE_HIKE_FOLLOW_INTERVAL_MS = 120L

/** [START] is a tap on the tab already selected: it always pans to the GPX's first point. */
internal enum class PhoneHikeCameraTarget { ROUTE, RETURN_TO_LIVE, START }

internal data class PhoneHikeCameraRequest(
    val token: Long,
    val target: PhoneHikeCameraTarget,
)

/**
 * How a Hike pan places its point. [ROUTE] keeps the map's usual target placement; [CURSOR] and [FOLLOW] put the
 * inspection cursor in the middle of the visible map, and [FOLLOW] (the cursor moving on the profile) also keeps
 * the user's zoom.
 */
internal enum class PhoneHikePanKind { ROUTE, CURSOR, FOLLOW }

internal sealed interface PhoneHikeCameraAction {
    data object None : PhoneHikeCameraAction

    data object ReturnToLive : PhoneHikeCameraAction

    data class Pan(
        val point: GeoPoint,
        val kind: PhoneHikePanKind = PhoneHikePanKind.ROUTE,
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
): PhoneHikeCameraAction =
    when (request.target) {
        PhoneHikeCameraTarget.RETURN_TO_LIVE -> PhoneHikeCameraAction.ReturnToLive
        PhoneHikeCameraTarget.START ->
            ui.model?.atDistance(0.0)?.let { PhoneHikeCameraAction.Pan(it.coordinate) } ?: PhoneHikeCameraAction.None
        PhoneHikeCameraTarget.ROUTE -> phoneHikeRouteCameraAction(ui, followingLocation, guidanceFollowsModel)
    }

private fun phoneHikeRouteCameraAction(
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
    return if (point == null) {
        PhoneHikeCameraAction.None
    } else {
        PhoneHikeCameraAction.Pan(point.coordinate, if (inspecting) PhoneHikePanKind.CURSOR else PhoneHikePanKind.ROUTE)
    }
}

/** The map's location and the GPS interval it expects, so the Activity calls a fix fresh exactly when the map does. */
internal data class PhoneHikeLocation(
    val fix: PhoneMapLocation?,
    val expectedIntervalMillis: Long,
)

@Composable
@Suppress("LongParameterList")
internal fun PhoneHikeMapEffects(
    controller: PhoneHikeViewModel?,
    ui: PhoneHikeUiState,
    location: PhoneHikeLocation,
    visible: Boolean,
    followingLocation: Boolean,
    onPan: (PhoneMapCoordinate, PhoneHikePanKind) -> Unit,
    onReturnToLive: () -> Unit,
) {
    val latestUi by rememberUpdatedState(ui)
    val latestFollowing by rememberUpdatedState(followingLocation)
    val latestPan by rememberUpdatedState(onPan)
    val latestReturn by rememberUpdatedState(onReturnToLive)
    var lastPanAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(controller, location) { controller?.updateLocation(location.fix, location.expectedIntervalMillis) }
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
                latestPan(PhoneMapCoordinate(action.point.latitude, action.point.longitude), action.kind)
                lastPanAt = SystemClock.elapsedRealtime()
            }
        }
    }
    // Inspection follows the cursor only when it moves, not on route refreshes or panel resizes. Each move
    // re-centres it, at most every 120 ms, so the native camera never gets a command per profile pixel.
    val inspecting = ui.plan?.inspecting == true
    val cursor = ui.cursor.takeIf { inspecting }
    LaunchedEffect(inspecting, cursor?.segmentIndex, cursor?.fraction, visible) {
        val point = cursor?.coordinate ?: return@LaunchedEffect
        if (!visible) return@LaunchedEffect
        delay((lastPanAt + PHONE_HIKE_FOLLOW_INTERVAL_MS - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
        latestPan(PhoneMapCoordinate(point.latitude, point.longitude), PhoneHikePanKind.FOLLOW)
        lastPanAt = SystemClock.elapsedRealtime()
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
