package com.glancemap.glancemapcompanionapp.hike

import android.net.Uri

/** Open activities, the Active one included, are kept to this many tabs. */
internal const val PHONE_HIKE_MAX_TABS = 6

/** The Active activity first, then the other tabs in the order they were opened. */
internal val PhoneHikeWorkspaceData.openRouteIds: List<String>
    get() {
        val ids = previewTabs.map(PhoneHikePreviewTab::routeId)
        val active = activeId?.takeIf { it in ids } ?: return ids
        return listOf(active) + (ids - active)
    }

internal fun PhoneHikeWorkspaceData.tabTitle(routeId: String): String =
    previewTabs
        .firstOrNull { it.routeId == routeId }
        ?.title
        ?.takeIf(String::isNotBlank)
        ?: routeTitles[routeId].orEmpty()

/**
 * Folds the old single "Route preview" slot into the tab list, drops tabs that duplicate the old Today's
 * activity (folded later by [migratedToday]), keeps whichever tab was selected and forgets an Active activity
 * that is not open.
 */
internal fun PhoneHikeWorkspaceData.migratedTabs(): PhoneHikeWorkspaceData {
    val legacy = previewId?.takeIf { it != todayId }
    val tabs =
        (listOfNotNull(legacy?.let { PhoneHikePreviewTab(it, routeTitles[it].orEmpty()) }) + previewTabs)
            .filterNot { it.routeId == todayId }
            .distinctBy(PhoneHikePreviewTab::routeId)
    val selected = if (previewSelected) selectedPreviewTabId ?: legacy else null
    return copy(
        activeId = activeId?.takeIf { id -> tabs.any { it.routeId == id } },
        previewId = null,
        previewTabs = tabs,
        previewSelected = selected != null && tabs.any { it.routeId == selected },
        selectedPreviewTabId = selected?.takeIf { id -> tabs.any { it.routeId == id } },
    )
}

/** Opens [routeId] in a tab and selects it; an open route just has its tab selected and renamed. */
internal fun PhoneHikeWorkspaceData.openTab(
    routeId: String,
    title: String,
): PhoneHikeWorkspaceData {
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
        trailsSelected = false,
    ).withinTabLimit()
}

/**
 * Closes one tab, the Active one included, which leaves no Active activity. Plans stay archived so a reopened
 * route keeps its checkpoints, stops, start time and pacing. A closed selected tab hands the selection to its
 * right neighbour, else the left one, as the tabs are shown.
 */
internal fun PhoneHikeWorkspaceData.closeTab(routeId: String): PhoneHikeWorkspaceData {
    val open = openRouteIds
    val index = open.indexOf(routeId)
    if (index < 0) return this
    val wasSelected = selectedId == routeId
    val closed =
        copy(
            activeId = activeId.takeUnless { it == routeId },
            previewTabs = previewTabs.filterNot { it.routeId == routeId },
            selectedPreviewTabId = selectedPreviewTabId.takeUnless { it == routeId },
        )
    val remaining = open - routeId
    val next = remaining.getOrNull(index) ?: remaining.getOrNull(index - 1)
    return when {
        !wasSelected -> closed.copy(previewSelected = closed.previewSelected && closed.selectedPreviewTabId != null)
        next == null -> closed.copy(previewSelected = false, selectedPreviewTabId = null)
        else -> closed.copy(previewSelected = true, selectedPreviewTabId = next)
    }
}

/** Closes every tab, the Active one included; all plans stay archived. */
internal fun PhoneHikeWorkspaceData.closeAllTabs(): PhoneHikeWorkspaceData =
    copy(
        activeId = null,
        previewId = null,
        previewTabs = emptyList(),
        previewSelected = false,
        selectedPreviewTabId = null,
        trailsOpen = false,
        trailsSelected = false,
    ).closeTrip()

/** Drops the oldest tabs other than the selected and the Active one until at most [PHONE_HIKE_MAX_TABS] are open. */
private fun PhoneHikeWorkspaceData.withinTabLimit(): PhoneHikeWorkspaceData {
    if (previewTabs.size <= PHONE_HIKE_MAX_TABS) return this
    val keep = previewTabs.toMutableList()
    while (keep.size > PHONE_HIKE_MAX_TABS) {
        val oldest =
            keep.indexOfFirst {
                it.routeId != activeId && !(previewSelected && it.routeId == selectedPreviewTabId)
            }
        if (oldest < 0) break
        keep.removeAt(oldest)
    }
    return copy(previewTabs = keep)
}

/** What follows once a route is open in its tab. */
internal enum class PhoneHikeOpened {
    SHOW,

    /** It becomes the Active activity, as sending it to the watch does. */
    ACTIVATE,

    /** Phone guidance starts on it, as with the Activity's own Start. */
    START,
}

/** What the "+" menu of the hike tab row can open; the Library picker and file import live with the host. */
internal class PhoneHikeTabActions(
    val onOpenNewTab: () -> Unit,
    val onImport: (Uri) -> Unit,
    val importing: Boolean,
    val onFindTrails: () -> Unit,
    /** Set while the Trip tab is shown: whether its GPX and checkpoints are drawn on the map. */
    val tripOnMap: PhoneHikeMapToggle? = null,
)

/** A checked menu row that shows or hides something on the map. */
internal class PhoneHikeMapToggle(
    val shown: Boolean,
    val onToggle: () -> Unit,
)
