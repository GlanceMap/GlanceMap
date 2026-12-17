package com.glancemap.glancemapcompanionapp.map.layers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The look shared by the Layers panel's shortcut and overlay tiles; taps and semantics come with [modifier]. */
@Composable
internal fun LayerTile(
    icon: ImageVector,
    label: String,
    state: LayerTileState,
    modifier: Modifier,
    corner: @Composable BoxScope.() -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = layerShortcutShape,
        color = if (state.active) colors.secondaryContainer else colors.surface,
        contentColor =
            when {
                state.dimmed -> colors.onSurface.copy(alpha = 0.38f)
                state.active -> colors.onSecondaryContainer
                else -> colors.onSurfaceVariant
            },
        border = BorderStroke(1.dp, if (state.active) colors.secondary else colors.outlineVariant),
        modifier = modifier,
    ) {
        Box {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    // Keeps the longest labels whole at a quarter of the panel's width.
                    autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 11.sp, stepSize = 0.5.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
            corner()
        }
    }
}
