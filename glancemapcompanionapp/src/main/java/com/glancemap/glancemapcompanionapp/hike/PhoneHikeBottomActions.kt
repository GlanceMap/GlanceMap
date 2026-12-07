package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/**
 * The end of the plan: on a mission day, All days and Done; then Send to Watch, with Plan as a mission beside it on a
 * whole GPX. They come once planning is finished, so they stay out of the header.
 */
@Composable
internal fun PhoneHikeBottomActions(
    actions: PhoneHikeRouteActions,
    missionRoute: PhoneHikeMissionRoute,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        actions.onMissionOverview?.let { PhoneHikeMissionDayBar(it, actions.missionDayDone) }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (actions.sendToWatch != PhoneHikeSendToWatchState.HIDDEN) {
                SendToWatchButton(actions.sendToWatch, actions.onSendToWatch, Modifier.weight(1f))
            }
            // A mission day already belongs to a mission; its All days button sits above.
            if (actions.onMissionOverview == null) PhoneHikePlanMissionChip(missionRoute, actions.onPlanMission)
        }
    }
}

/** Sends what the tab shows to the watch: the whole GPX, or the mission day cut from it. */
@Composable
private fun SendToWatchButton(
    state: PhoneHikeSendToWatchState,
    onSendToWatch: () -> Unit,
    modifier: Modifier,
) {
    val preparing = state == PhoneHikeSendToWatchState.PREPARING
    FilledTonalButton(
        onClick = onSendToWatch,
        enabled = !preparing,
        modifier = modifier.testTag("hike-send-to-watch"),
    ) {
        if (preparing) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
            Icon(Icons.Default.Watch, contentDescription = null, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.transfer_title_send_to_watch), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
