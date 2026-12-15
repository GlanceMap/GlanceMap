package com.glancemap.glancemapcompanionapp.hike

import android.net.Uri

/** Open hikes, Today's hike included, are kept to this many tabs. */
internal const val PHONE_HIKE_MAX_TABS = 6

/** Today's hike first, then the other tabs in the order they were opened. */
internal val PhoneHikeWorkspaceData.openRouteIds: List<String>
    get() = listOfNotNull(todayId) + previewTabs.map(PhoneHikePreviewTab::routeId)

internal fun PhoneHikeWorkspaceData.tabTitle(routeId: String): String =
    previewTabs
        .firstOrNull { it.routeId == routeId }
        ?.title
        ?.takeIf(String::isNotBlank)
        ?: routeTitles[routeId].orEmpty()

/**
 * Folds the old single "Route preview" slot into the tab list and drops tabs that duplicate Today's hike,
 * keeping whichever tab was selected.
 */
internal fun PhoneHikeWorkspaceData.migratedTabs(): PhoneHikeWorkspaceData {
    val legacy = previewId?.takeIf { it != todayId }
    val tabs =
        (listOfNotNull(legacy?.let { PhoneHikePreviewTab(it, routeTitles[it].orEmpty()) }) + previewTabs)
            .filterNot { it.routeId == todayId }
            .distinctBy(PhoneHikePreviewTab::routeId)
    val selected = if (previewSelected) selectedPreviewTabId ?: legacy else null
    return copy(
        previewId = null,
        previewTabs = tabs,
        previewSelected = selected != null && tabs.any { it.routeId == selected },
        selectedPreviewTabId = selected?.takeIf { id -> tabs.any { it.routeId == id } },
    )
}

/** Opens [routeId] in a tab and selects it; Today's route just selects Today's tab. */
internal fun PhoneHikeWorkspaceData.openTab(
    routeId: String,
    title: String,
): PhoneHikeWorkspaceData {
    if (routeId == todayId) return selectToday()
    val tabs =
        if (previewTabs.any { it.routeId == routeId }) {
            previewTabs.map { if (it.routeId == routeId) it.copy(title = title) else it }
        } else {
            previewTabs + PhoneHikePreviewTab(routeId, title)
        }
    return copy(
        previewTabs = tabs,
        previewSelected = true,
        selectedPreviewTabId = routeId,
        tripSelected = false,
    ).withinTabLimit()
}

internal fun PhoneHikeWorkspaceData.selectToday(): PhoneHikeWorkspaceData =
    if (todayId == null) {
        this
    } else {
        copy(previewSelected = false, selectedPreviewTabId = null, tripSelected = false)
    }

/**
 * Makes [routeId] Today's hike and selects it. The previous Today's hike stays open as a tab where the new one
 * was, so nothing is lost; its plan is archived exactly as before.
 */
internal fun PhoneHikeWorkspaceData.makeToday(routeId: String): PhoneHikeWorkspaceData {
    if (routeId == todayId) return selectToday().copy(todayChosen = true)
    val previous = todayId
    val position = previewTabs.indexOfFirst { it.routeId == routeId }.takeIf { it >= 0 } ?: 0
    val others = previewTabs.filterNot { it.routeId == routeId }.toMutableList()
    if (previous != null) {
        others.add(position.coerceAtMost(others.size), PhoneHikePreviewTab(previous, routeTitles[previous].orEmpty()))
    }
    return useForToday(routeId).copy(previewTabs = others, todayChosen = true).withinTabLimit()
}

/**
 * Closes one tab, Today's hike included. Plans stay archived so a reopened route keeps its checkpoints, stops,
 * start time and pacing. A closed selected tab hands the selection to its right neighbour, else the left one.
 */
internal fun PhoneHikeWorkspaceData.closeTab(routeId: String): PhoneHikeWorkspaceData {
    val open = openRouteIds
    val index = open.indexOf(routeId)
    if (index < 0) return this
    val wasSelected = selectedId == routeId
    val closed =
        if (routeId == todayId) {
            (todayPlan?.let(::updatePlan) ?: this).copy(todayId = null, todayPlan = null, todayChosen = true)
        } else {
            copy(
                previewTabs = previewTabs.filterNot { it.routeId == routeId },
                selectedPreviewTabId = selectedPreviewTabId.takeUnless { it == routeId },
            )
        }
    val remaining = open - routeId
    val next = remaining.getOrNull(index) ?: remaining.getOrNull(index - 1)
    return when {
        !wasSelected -> closed.copy(previewSelected = closed.previewSelected && closed.selectedPreviewTabId != null)
        next == null -> closed.copy(previewSelected = false, selectedPreviewTabId = null)
        next == closed.todayId -> closed.selectToday()
        else -> closed.copy(previewSelected = true, selectedPreviewTabId = next)
    }
}

/** Closes every tab, Today's hike included; all plans stay archived. */
internal fun PhoneHikeWorkspaceData.closeAllTabs(): PhoneHikeWorkspaceData =
    (todayPlan?.let(::updatePlan) ?: this)
        .copy(
            todayId = null,
            todayPlan = null,
            previewId = null,
            previewTabs = emptyList(),
            previewSelected = false,
            selectedPreviewTabId = null,
            todayChosen = true,
        ).closeTrip()

/** Drops the oldest unselected tabs other than Today's hike until at most [PHONE_HIKE_MAX_TABS] are open. */
private fun PhoneHikeWorkspaceData.withinTabLimit(): PhoneHikeWorkspaceData {
    val room = PHONE_HIKE_MAX_TABS - listOfNotNull(todayId).size
    if (previewTabs.size <= room) return this
    val keep = previewTabs.toMutableList()
    while (keep.size > room) {
        val oldest = keep.indexOfFirst { !(previewSelected && it.routeId == selectedPreviewTabId) }
        if (oldest < 0) break
        keep.removeAt(oldest)
    }
    return copy(previewTabs = keep)
}

/** What the "+" menu of the hike tab row can open; the Library picker and file import live with the host. */
internal class PhoneHikeTabActions(
    val onOpenAsToday: () -> Unit,
    val onOpenNewTab: () -> Unit,
    val onImport: (Uri) -> Unit,
    val importing: Boolean,
    /** Set while the Trip tab is shown: whether its GPX and checkpoints are drawn on the map. */
    val tripOnMap: PhoneHikeMapToggle? = null,
)

/** A checked menu row that shows or hides something on the map. */
internal class PhoneHikeMapToggle(
    val shown: Boolean,
    val onToggle: () -> Unit,
)
