package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun TripSheetActionRow(
    hasRoute: Boolean,
    selected: Boolean,
    actions: TripDaySheetActions,
) {
    Row(Modifier.fillMaxWidth()) {
        TripSheetAction(Icons.Default.EditNote, stringResource(R.string.day_sheet_notes), actions.onDetails)
        if (hasRoute) {
            TripSheetAction(
                Icons.Default.Terrain,
                stringResource(R.string.trip_plan_elevation_weather_profile),
                actions.onOpenHike,
            )
            TripSheetAction(
                Icons.Default.Today,
                stringResource(if (selected) R.string.trip_plan_today_2 else R.string.trip_plan_set_today),
                actions.onSetToday,
                enabled = !selected,
            )
        }
    }
}

@Composable
private fun RowScope.TripSheetAction(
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
internal fun TripStopReviewWarning(day: TripPlanDay) {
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
