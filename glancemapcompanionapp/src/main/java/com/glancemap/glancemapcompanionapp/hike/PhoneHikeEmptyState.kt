package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Signpost
import androidx.compose.runtime.Composable
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.layout.PhoneActionRow

/** The Activity panel with nothing open. The header already says so; this offers the ways to get an activity. */
@Composable
internal fun PhoneHikeEmptyState(
    actions: PhoneHikeEmptyActions,
    onFindTrails: () -> Unit,
) {
    PhoneActionRow(R.string.hike_empty_open_route, Icons.Filled.FolderOpen, onClick = actions.onOpenRoute)
    PhoneActionRow(R.string.hike_empty_create_route, Icons.Filled.Route, onClick = actions.onCreateRoute)
    PhoneActionRow(R.string.menu_trip_plan, Icons.Filled.EditCalendar, onClick = actions.onTripPlan)
    PhoneActionRow(R.string.trails_title, Icons.Filled.Signpost, onClick = onFindTrails)
}
