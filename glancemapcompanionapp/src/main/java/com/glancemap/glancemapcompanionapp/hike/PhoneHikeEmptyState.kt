package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/**
 * The Activity panel with nothing open. The header already says so; this says how to open a GPX
 * and offers the multi-day way, which plans the trip and opens each day as its activity.
 */
@Composable
internal fun PhoneHikeEmptyState(onPlanMultiDayHike: (() -> Unit)?) {
    Text(stringResource(R.string.hike_choose_route), style = MaterialTheme.typography.bodyMedium)
    if (onPlanMultiDayHike != null) {
        OutlinedButton(onClick = onPlanMultiDayHike) {
            Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.adventure_empty_title), modifier = Modifier.padding(start = 8.dp))
        }
    }
}
