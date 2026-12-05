package com.glancemap.glancemapcompanionapp.map.worldwind

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import kotlinx.coroutines.delay

@Composable
internal fun PhoneWorldWindOnlineElevationBanner(status: PhoneWorldWindOnlineElevationStatus) {
    val notice by status.notice.collectAsStateWithLifecycle()
    LaunchedEffect(status, notice) {
        while (notice == PhoneWorldWindOnlineElevationNotice.RETRYING) {
            delay(PHONE_WORLDWIND_ONLINE_DEM_NOTICE_MS)
            status.expireStale()
        }
    }
    when (notice) {
        PhoneWorldWindOnlineElevationNotice.NONE -> Unit
        PhoneWorldWindOnlineElevationNotice.RETRYING ->
            PhoneWorldWindNotice(R.string.phone_worldwind_online_dem_retrying, error = false)
        PhoneWorldWindOnlineElevationNotice.NO_DATA ->
            PhoneWorldWindNotice(R.string.phone_worldwind_online_dem_unavailable)
    }
}

/** An opaque card, because plain text is unreadable over imagery. */
@Composable
internal fun PhoneWorldWindNotice(
    @StringRes message: Int,
    error: Boolean = true,
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surface,
        contentColor = if (error) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            stringResource(message),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
