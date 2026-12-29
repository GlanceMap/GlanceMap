package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Signpost
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.layout.PhoneActionRow

/**
 * The Activity panel with nothing open. The header already says so; this offers the ways to get an activity. On a
 * short screen the rows are lower, so that all four fit the panel's opening height.
 */
@Composable
internal fun PhoneHikeEmptyState(
    actions: PhoneHikeEmptyActions,
    onFindTrails: () -> Unit,
) {
    val compact = LocalConfiguration.current.screenHeightDp < SHORT_SCREEN_DP
    val rows =
        listOf(
            Triple(R.string.hike_empty_open_route, Icons.Filled.FolderOpen, actions.onOpenRoute),
            Triple(R.string.hike_empty_create_route, Icons.Filled.Route, actions.onCreateRoute),
            Triple(R.string.menu_trip_plan, Icons.Filled.EditCalendar, actions.onTripPlan),
            Triple(R.string.trails_title, Icons.Filled.Signpost, onFindTrails),
        )
    Column(
        Modifier.padding(top = 8.dp).testTag("hike-empty-actions"),
        verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
    ) {
        rows.forEach { (label, icon, onClick) -> PhoneActionRow(label, icon, compact = compact, onClick = onClick) }
    }
}

/** Below this, four 48 dp rows do not fit the 40 % of the screen the panel first opens at. */
private const val SHORT_SCREEN_DP = 800
