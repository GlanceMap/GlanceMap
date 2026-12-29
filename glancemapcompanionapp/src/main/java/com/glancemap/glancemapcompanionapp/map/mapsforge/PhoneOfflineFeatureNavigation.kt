package com.glancemap.glancemapcompanionapp.map.mapsforge

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.brouter.PhoneBRouterRoutePlanner
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxToolPreferences
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.phoneNewRouteActivity
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceDraftStore
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceMessage
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceRouteDraft
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceSessionStore
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceUiState
import com.glancemap.glancemapcompanionapp.map.guidance.phoneGuidanceEtaConfig
import com.glancemap.glancemapcompanionapp.map.guidance.placeRoutePreset
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.recording.PhoneMapLocationContext
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingService
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchResult
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfileSwitch
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRepository
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.guidance.TrailGuidanceSession
import com.glancemap.trailcore.routing.BRouterRouteRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Where "Navigate" routes to: a tapped map feature or a search result. */
internal data class PhoneMapNavigationTarget(
    val name: String,
    val location: GeoPoint,
)

internal fun PhoneOfflineMapFeature.navigationTarget() = PhoneMapNavigationTarget(name, location)

internal fun PhoneMapSearchResult.navigationTarget(): PhoneMapNavigationTarget {
    val destination = GeoPoint(point.latitude, point.longitude)
    return PhoneMapNavigationTarget(label, destination)
}

internal data class PhoneOfflineFeatureNavigation(
    val location: PhoneMapLocation?,
    val locationAvailable: Boolean,
    val general: PhoneGeneralSettings,
    val gpx: PhoneMapGpxSettings,
)

@Composable
@Suppress("TooGenericExceptionCaught") // Planner, storage and service startup expose different failure types.
internal fun rememberOfflineFeatureNavigation(
    context: Context,
    inputs: PhoneOfflineFeatureNavigation,
    onRouteSaved: () -> Unit,
): (PhoneMapNavigationTarget) -> Unit {
    val scope = rememberCoroutineScope()
    var asked by remember { mutableStateOf<PhoneMapNavigationRequest?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val start: (PhoneMapNavigationRequest, PhoneActivityProfile) -> Unit = { request, activity ->
        if (!busy) {
            busy = true
            scope.launch {
                try {
                    startOfflineFeatureGuidance(context, inputs, request, activity, onRouteSaved)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    failure = error.message ?: context.getString(R.string.offline_feature_routing_failed)
                } finally {
                    busy = false
                }
            }
        }
    }
    asked?.let { request ->
        PhoneMapNavigationDialog(
            request = request,
            onDismiss = { asked = null },
            onStart = { activity ->
                asked = null
                start(request, activity)
            },
        )
    }
    failure?.let { message ->
        AlertDialog(
            onDismissRequest = { failure = null },
            title = { Text(stringResource(R.string.offline_feature_navigation_failed)) },
            text = { Text(message + "\n\n" + stringResource(R.string.offline_feature_routing_failed)) },
            confirmButton = {
                TextButton(onClick = { failure = null }) { Text(stringResource(R.string.common_action_close)) }
            },
        )
    }
    return { feature ->
        val current = PhoneGuidanceSessionStore.state.value
        if (!busy && current.message != PhoneGuidanceMessage.LOADING) {
            asked = PhoneMapNavigationRequest(feature, replaces = current.session)
        }
    }
}

/** A place to go to, and the guidance that would stop for it. */
internal data class PhoneMapNavigationRequest(
    val target: PhoneMapNavigationTarget,
    val replaces: TrailGuidanceSession?,
)

/** Asks for the route's Hike | Bike, starting on the last new route's, and whether to replace current guidance. */
@Composable
internal fun PhoneMapNavigationDialog(
    request: PhoneMapNavigationRequest,
    onDismiss: () -> Unit,
    onStart: (PhoneActivityProfile) -> Unit,
) {
    val context = LocalContext.current
    val routes = remember(context) { PhoneGpxToolPreferences(context) }
    var activity by remember(routes) {
        mutableStateOf(phoneNewRouteActivity(routes, PhoneGeneralSettingsPreferences(context)))
    }
    val replaces = request.replaces != null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            val title = if (replaces) R.string.offline_feature_replace_title else R.string.offline_feature_navigate
            Text(stringResource(title))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(request.target.name)
                if (replaces) Text(stringResource(R.string.offline_feature_replace_message))
                PhoneActivityProfileSwitch(activity, tagPrefix = "navigate", onSelect = { activity = it })
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    routes.saveLastRouteActivity(activity)
                    onStart(activity)
                },
            ) {
                val label = if (replaces) R.string.offline_feature_replace_action else R.string.phone_rec_start
                Text(stringResource(label))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
}

private suspend fun startOfflineFeatureGuidance(
    context: Context,
    inputs: PhoneOfflineFeatureNavigation,
    request: PhoneMapNavigationRequest,
    activity: PhoneActivityProfile,
    onRouteSaved: () -> Unit,
) {
    val (feature, previous) = request
    check(inputs.locationAvailable && inputs.location != null && PhoneMapLocationContext.hasPermission(context)) {
        context.getString(R.string.map_route_tools_current_location_missing)
    }
    val location = requireNotNull(inputs.location)
    val route =
        PhoneBRouterRoutePlanner(context).createRoute(
            BRouterRouteRequest(
                origin = GeoPoint(location.latitude, location.longitude),
                destination = feature.location,
                preset = activity.placeRoutePreset(),
            ),
        )
    require(route.points.size >= 2)
    checkOfflineFeatureGuidanceSession(context, previous)
    val saved = withContext(Dispatchers.IO) { RouteLibraryRepository(context).saveGeneratedRoute(route, activity) }
    val routeId = requireNotNull(saved.selectedRouteId)
    onRouteSaved()
    checkOfflineFeatureGuidanceSession(context, previous)
    if (previous != null) {
        PhoneRecordingService.request(context, PhoneRecordingService.ACTION_GUIDANCE_STOP)
        val stopped = withTimeoutOrNull(10_000) { PhoneGuidanceSessionStore.state.first { it.session == null } }
        check(stopped != null) { context.getString(R.string.offline_feature_stop_failed) }
    }
    checkOfflineFeatureGuidanceSession(context, null)
    val draft =
        PhoneGuidanceRouteDraft(
            trackId = "gpx/$routeId",
            trackTitle = feature.name,
            points = route.points,
            routeOffsetMeters = 0.0,
            activityProfile = activity.storageValue,
            etaConfig = phoneGuidanceEtaConfig(inputs.gpx, inputs.general, activity),
        )
    PhoneGuidanceSessionStore.publish(PhoneGuidanceUiState(message = PhoneGuidanceMessage.LOADING))
    var requested = false
    try {
        withContext(Dispatchers.IO) { PhoneGuidanceDraftStore(context).saveRoute(draft) }
        PhoneRecordingService.request(context, PhoneRecordingService.ACTION_GUIDANCE_START)
        requested = true
    } finally {
        if (!requested && PhoneGuidanceSessionStore.state.value.session == null) {
            PhoneGuidanceSessionStore.publish(PhoneGuidanceUiState(message = PhoneGuidanceMessage.FAILED))
        }
    }
}

private fun checkOfflineFeatureGuidanceSession(
    context: Context,
    expected: TrailGuidanceSession?,
) {
    val current = PhoneGuidanceSessionStore.state.value
    check(current.session == expected && current.message != PhoneGuidanceMessage.LOADING) {
        context.getString(R.string.offline_feature_session_changed)
    }
}
