package com.glancemap.glancemapcompanionapp.activehike

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat
import com.glancemap.shared.transfer.ActiveHikePhase
import com.glancemap.shared.transfer.ActiveHikeSnapshot
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun LiveHikeDashboardWaitingScreen(
    syncEnabled: Boolean,
    watchIdle: Boolean,
    onSyncEnabledChanged: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val textResources = LocalResources.current
    WatchRecScreen(onBack) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text =
                        textResources.getString(
                            when {
                                !syncEnabled -> R.string.live_hike_live_hike_sync_is_off
                                watchIdle -> R.string.live_hike_no_active_hike
                                else -> R.string.live_hike_waiting_for_a_watch_update
                            },
                        ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text =
                        if (syncEnabled) {
                            textResources.getString(R.string.live_hike_progress_will_appear_here_as_soon_as)
                        } else {
                            textResources.getString(R.string.live_hike_turn_it_on_to_receive_watch_progress)
                        },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        WatchRecSyncRow(enabled = syncEnabled, onEnabledChanged = onSyncEnabledChanged)
        if (syncEnabled) {
            Text(
                text = textResources.getString(R.string.live_hike_start_turn_by_turn_navigation_or_recording),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (!watchIdle) {
            Text(
                text = textResources.getString(R.string.live_hike_if_this_stays_empty_install_a_watch),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

internal fun ActiveHikePhase.isRecording(): Boolean =
    this == ActiveHikePhase.RECORDING ||
        this == ActiveHikePhase.RECORDING_PAUSED

@Composable
internal fun ActiveHikeSnapshot.liveStatusText(): String {
    val textResources = LocalResources.current
    return when {
        offRoute -> textResources.getString(R.string.live_hike_off_route_check_the_watch)
        phase == ActiveHikePhase.RECORDING_PAUSED -> textResources.getString(R.string.live_hike_recording_paused)
        phase == ActiveHikePhase.RECORDING -> textResources.getString(R.string.live_hike_recording)
        phase == ActiveHikePhase.PAUSED -> textResources.getString(R.string.live_hike_navigation_paused)
        phase == ActiveHikePhase.FOLLOWING_ROUTE -> textResources.getString(R.string.live_hike_on_route)
        phase == ActiveHikePhase.TO_START -> textResources.getString(R.string.live_hike_heading_to_the_start)
        phase == ActiveHikePhase.WAITING_FOR_LOCATION -> textResources.getString(R.string.live_hike_waiting_for_gps)
        phase == ActiveHikePhase.FINISHED -> textResources.getString(R.string.live_hike_route_complete)
        phase == ActiveHikePhase.IDLE -> textResources.getString(R.string.live_hike_no_active_hike)
        else -> textResources.getString(R.string.live_hike_active_hike)
    }
}

internal fun Long.toLiveTimeText(): String = PhoneClockFormat.time.format(toLocalDateTime())

/** The clock time with seconds, for the last sync, when a few seconds matter. */
internal fun Long.toLiveTimeWithSecondsText(): String =
    DateTimeFormatter
        .ofPattern(if (PhoneClockFormat.is24Hour) "HH:mm:ss" else "h:mm:ss a")
        .format(toLocalDateTime())

internal fun Long.toLiveDateTimeText(): String = PhoneClockFormat.shortDateTime(toLocalDateTime())

private fun Long.toLocalDateTime() = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault())

internal fun String.toLivePlannedTimeText(): String = substringAfter('T', missingDelimiterValue = this).take(5)
