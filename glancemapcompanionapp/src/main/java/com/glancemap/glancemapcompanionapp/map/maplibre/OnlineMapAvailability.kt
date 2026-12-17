package com.glancemap.glancemapcompanionapp.map.maplibre

import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.mappicker.hasNativeMapPickerGraphicsSupport

/**
 * MapLibre draws with Vulkan, which many Android 7 phones lack. Only Android 7 is checked: newer phones keep
 * starting the online map whatever they report.
 */
internal fun Context.canDrawOnlineMap(): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) return true
    return hasNativeMapPickerGraphicsSupport()
}

/** Stands in for the online map on a phone that cannot draw it. */
@Composable
internal fun OnlineMapUnsupportedMessage(modifier: Modifier = Modifier) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceVariant) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(32.dp)) {
            Text(
                text = stringResource(R.string.map_online_needs_vulkan),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
        }
    }
}
