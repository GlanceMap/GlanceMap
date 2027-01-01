package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceMessage
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceRouteDraft
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceUiState

/** Starts phone navigation on the open route; [startingKey] is the track being prepared, if any. */
internal class PhoneHikeStartAction(
    val startingKey: String?,
    val onStart: (PhoneHikeRoute) -> Unit,
)

internal fun phoneHikeStartState(
    action: PhoneHikeStartAction?,
    route: PhoneHikeRoute,
    guided: Boolean,
    guidance: PhoneGuidanceUiState,
): PhoneHikeStartState =
    when {
        action == null || guided -> PhoneHikeStartState.HIDDEN
        action.startingKey == route.trackId -> PhoneHikeStartState.STARTING
        // Running on another route, Start stays: it asks to stop that guidance first (rememberPhoneHikeStart).
        action.startingKey != null ||
            (guidance.session == null && guidance.message == PhoneGuidanceMessage.LOADING) -> PhoneHikeStartState.BUSY
        else -> PhoneHikeStartState.READY
    }

/**
 * Navigation for the route as the Hike tab has it: same track id, points and offset as Start on its Library GPX,
 * so the guided route is recognised here, with the pace and activity chosen in this tab.
 */
internal fun phoneHikeGuidanceDraft(route: PhoneHikeRoute): PhoneGuidanceRouteDraft =
    PhoneGuidanceRouteDraft(
        trackId = route.trackId,
        trackTitle = route.title,
        points = route.points,
        routeOffsetMeters = route.routeOffsetMeters,
        activityProfile = route.etaConfig.activityProfile,
        etaConfig = route.etaConfig,
    )
