package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material.icons.filled.ViewWeek
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.icon

/**
 * The trip overview's actions as one row of equal tiles: open and finish the selected hiking day, then the Trip
 * Plan screen and Rebalance. A tile that does not apply is left out and the others widen.
 */
@Composable
internal fun TripOverviewActionTiles(
    selected: TripOverviewStage?,
    uiState: TripPlanUiState,
    actions: TripOverviewActions,
    onRebalance: (TripStageSplit) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val tile = Modifier.weight(1f).fillMaxHeight()
        selected?.ui?.let { ui ->
            TripActionTile(
                MapTool.HIKE.icon(),
                stringResource(R.string.trip_tab_open_day, ui.day.dayNumber),
                onClick = { actions.onOpenDay(ui) },
                modifier = tile.testTag("trip-open-day"),
                primary = true,
            )
            TripFinishDayTile(selected.day, actions, tile.testTag("trip-day-done"))
        }
        TripActionTile(
            Icons.Default.EditCalendar,
            stringResource(R.string.menu_trip_plan),
            onClick = actions.onOpenPlan,
            modifier = tile.testTag("trip-edit-plan"),
        )
        TripRebalanceAction(uiState, onRebalance) { open ->
            TripActionTile(
                Icons.Default.ViewWeek,
                stringResource(R.string.trip_rebalance_short),
                onClick = open,
                modifier = tile.testTag("trip-rebalance"),
            )
        }
    }
}

/** Finish day asks where the hiker really stopped; once done, the tile says so and reopens the day. */
@Composable
private fun TripFinishDayTile(
    day: TripPlanDay,
    actions: TripOverviewActions,
    modifier: Modifier,
) {
    val done = day.completed
    val description =
        stringResource(
            if (done) R.string.trip_day_finished_description else R.string.trip_day_finish_description,
            day.dayNumber,
        )
    TripActionTile(
        if (done) Icons.Default.CheckCircle else Icons.Default.SportsScore,
        if (done) {
            stringResource(R.string.trip_day_finished, day.dayNumber)
        } else {
            stringResource(R.string.trip_day_finish)
        },
        onClick = { if (done) actions.onReopenDay(day.id) else actions.onMarkDone(day.id) },
        modifier = modifier.semantics { contentDescription = description },
    )
}

@Composable
private fun TripActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
    primary: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.semantics { role = Role.Button },
        shape = RoundedCornerShape(12.dp),
        color = if (primary) colors.primary else colors.surfaceContainerHighest,
        contentColor = if (primary) colors.onPrimary else colors.onSurface,
    ) {
        Column(
            Modifier.heightIn(min = 54.dp).padding(horizontal = 2.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (primary) colors.onPrimary else colors.primary,
            )
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
