@file:Suppress("FunctionNaming")

package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun MissionSheetNight(
    day: MissionPlanDay,
    actions: MissionDaySheetActions,
) {
    val types = MissionOvernight.entries.filterNot { it == MissionOvernight.UNPLANNED }
    val bookings = listOf(MissionBooking.TO_BOOK, MissionBooking.BOOKED, MissionBooking.NOT_REQUIRED)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.adventure_overnight), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            types.forEach { type ->
                val selected = day.accommodation == type
                val next = if (selected) MissionOvernight.UNPLANNED else type
                FilterChip(
                    selected = selected,
                    onClick = { actions.onUpdate { it.toUpdate().copy(overnightType = next) } },
                    label = { Text(stringResource(type.labelResource())) },
                )
            }
        }
        TextButton(onClick = actions.onDetails) {
            Text(
                day.overnight ?: stringResource(R.string.adventure_place_name),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (day.accommodation.isBookable()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                bookings.forEach { booking ->
                    FilterChip(
                        selected = (day.booking ?: MissionBooking.NOT_REQUIRED) == booking,
                        onClick = { actions.onUpdate { it.toUpdate().copy(booking = booking) } },
                        label = { Text(stringResource(booking.labelResource())) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun MissionSheetActionRow(
    hasRoute: Boolean,
    selected: Boolean,
    actions: MissionDaySheetActions,
) {
    Row(Modifier.fillMaxWidth()) {
        MissionSheetAction(Icons.Default.EditNote, stringResource(R.string.day_sheet_notes), actions.onDetails)
        if (hasRoute) {
            MissionSheetAction(
                Icons.Default.Terrain,
                stringResource(R.string.mission_plan_elevation_weather_profile),
                actions.onOpenHike,
            )
            MissionSheetAction(
                Icons.Default.Today,
                stringResource(if (selected) R.string.mission_plan_today_2 else R.string.mission_plan_set_today),
                actions.onSetToday,
                enabled = !selected,
            )
        }
    }
}

@Composable
private fun RowScope.MissionSheetAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.weight(1f)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, contentDescription = null)
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
internal fun RowScope.MissionStatTile(
    label: String,
    value: String,
    highlighted: Boolean = false,
    /** A small icon after the label, such as (i) for a tile that explains itself when tapped. */
    labelIcon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
) {
    val color =
        if (highlighted) {
            MaterialTheme.colorScheme.tertiaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    val content: @Composable () -> Unit = {
        Column(Modifier.padding(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    label,
                    Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                labelIcon?.let { Icon(it, null, Modifier.padding(start = 2.dp).size(14.dp)) }
            }
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
    if (onClick == null) {
        Surface(Modifier.weight(1f), shape = MaterialTheme.shapes.small, color = color, content = content)
    } else {
        Surface(onClick, Modifier.weight(1f), shape = MaterialTheme.shapes.small, color = color, content = content)
    }
}

@Composable
internal fun MissionStopReviewWarning(day: MissionPlanDay) {
    if (day.stopReviewRequired) {
        Text(
            stringResource(R.string.stage_review_stay),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

/** Rounds to the nearest 10 kcal: the estimate is not more precise than that. */
internal fun Double.toKcalText(): String = "%,d".format(Locale.getDefault(), (this / 10.0).roundToInt() * 10)

@Composable
internal fun Double.kcalOrDash(): String {
    val kcal = takeIf { it > 0.0 } ?: return "—"
    return stringResource(R.string.recap_kcal, kcal.toKcalText())
}
