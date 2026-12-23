package com.glancemap.glancemapcompanionapp.hike

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Signpost
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** The Activity panel with nothing open. The header already says so; this offers the ways to get an activity. */
@Composable
internal fun PhoneHikeEmptyState(
    actions: PhoneHikeEmptyActions,
    onFindTrails: () -> Unit,
) {
    EmptyStateButton(R.string.hike_empty_open_route, Icons.Filled.FolderOpen, actions.onOpenRoute)
    EmptyStateButton(R.string.hike_empty_create_route, Icons.Filled.Route, actions.onCreateRoute)
    EmptyStateButton(R.string.menu_trip_plan, Icons.Filled.EditCalendar, actions.onTripPlan)
    EmptyStateButton(R.string.trails_title, Icons.Filled.Signpost, onFindTrails)
}

@Composable
private fun EmptyStateButton(
    @StringRes label: Int,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    OutlinedButton(onClick = onClick) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(stringResource(label), modifier = Modifier.padding(start = 8.dp))
    }
}
