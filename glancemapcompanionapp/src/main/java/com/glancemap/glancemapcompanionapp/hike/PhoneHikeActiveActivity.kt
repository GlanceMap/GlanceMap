package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceRouteDraft

/*
 * The Active activity is the one open tab that phone guidance follows: it becomes Active when phone guidance
 * starts on it or when it is sent to the watch from the Activity or a trip day sheet. Only one is Active, and
 * its tab is shown first.
 */

/** Opens [routeId] in a tab if needed, selects it and makes it the only Active activity. */
internal fun PhoneHikeWorkspaceData.activate(routeId: String): PhoneHikeWorkspaceData {
    val opened = openTab(routeId, tabTitle(routeId))
    return opened.copy(activeId = routeId)
}

/**
 * Folds an older version's Today's activity into the tabs. It becomes the Active activity only when phone guidance
 * was following it ([guidedRouteId]); otherwise it is a normal tab. It keeps its place first among the tabs, stays
 * selected if it was, and its plan joins the others, so no tab, plan or checkpoint is lost.
 */
internal fun PhoneHikeWorkspaceData.migratedToday(guidedRouteId: String?): PhoneHikeWorkspaceData {
    val legacy = todayId ?: return copy(todayPlan = null)
    val withPlan = todayPlan?.let(::updatePlan) ?: this
    // Under the Trip tab, an unset previewSelected also meant Today's tab was the route tab behind it.
    val todaySelected = !previewSelected
    return withPlan.copy(
        activeId = legacy.takeIf { it == guidedRouteId } ?: activeId,
        previewTabs =
            listOf(PhoneHikePreviewTab(legacy, routeTitles[legacy].orEmpty())) +
                previewTabs.filterNot { it.routeId == legacy },
        previewSelected = true,
        selectedPreviewTabId = if (todaySelected) legacy else selectedPreviewTabId,
        todayId = null,
        todayPlan = null,
    )
}

/** The hike route id of the route phone guidance is following, read from its saved draft; null when it is off. */
internal fun phoneHikeGuidedRouteId(draft: PhoneGuidanceRouteDraft?): String? =
    draft
        ?.takeIf { it.sessionActive && it.points.size >= 2 }
        ?.let { phoneHikeRouteId(it.trackId, it.points, it.routeOffsetMeters) }

/**
 * Whether making [routeId] Active must first ask to stop phone guidance: it runs ([guidanceRunning]) on another
 * route ([guidesRoute] is false). Starting guidance always needs the old session stopped; otherwise an activity
 * that is already Active changes nothing.
 */
internal fun phoneHikeActivationNeedsStop(
    data: PhoneHikeWorkspaceData,
    routeId: String,
    guidanceRunning: Boolean,
    guidesRoute: Boolean,
    startGuidance: Boolean,
): Boolean = guidanceRunning && !guidesRoute && (startGuidance || routeId != data.activeId)
