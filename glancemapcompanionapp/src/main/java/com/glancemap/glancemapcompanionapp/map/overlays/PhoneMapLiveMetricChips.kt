@file:Suppress("MatchingDeclarationName") // The overlay holder belongs beside the chips it positions.

package com.glancemap.glancemapcompanionapp.map.overlays

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.map.recording.elevationLabel
import com.glancemap.glancemapcompanionapp.map.tools.LocalMapToolPanelEndInset
import com.glancemap.glancemapcompanionapp.map.tools.icon

/**
 * Bottom edges of the floating cards open at the top of the map, in the map box's pixels, so the
 * live metric chips can sit below them instead of underneath.
 */
@Stable
internal class PhoneMapTopOverlays {
    private val bottoms = mutableStateMapOf<Any, Float>()

    val lowestBottomPx: Float?
        get() = bottoms.values.maxOrNull()

    fun report(
        key: Any,
        bottomPx: Float,
    ) {
        if (bottoms[key] != bottomPx) bottoms[key] = bottomPx
    }

    fun clear(key: Any) {
        bottoms.remove(key)
    }
}

/** One per map screen in practice; a provider can scope it, for example in tests. */
internal val LocalPhoneMapTopOverlays = staticCompositionLocalOf { PhoneMapTopOverlays() }

/** The chips' top edge: their usual place under the menu row, or just below the lowest top card. */
internal fun phoneMapLiveChipsTopPx(
    restingTopPx: Float,
    lowestOverlayBottomPx: Float?,
    gapPx: Float,
): Float = maxOf(restingTopPx, (lowestOverlayBottomPx ?: Float.NEGATIVE_INFINITY) + gapPx)

/** Live elevation and distance at the map pointer, as one centred row of chips near the top. */
@Composable
internal fun BoxScope.PhoneMapLiveMetricChips(
    elevation: String?,
    distance: String?,
    elevationLabel: String,
    distanceLabel: String,
    /** Shown centred under the chips, such as the live-distance start-point controls. */
    below: (@Composable () -> Unit)? = null,
) {
    if (elevation == null && distance == null) return
    val density = LocalDensity.current
    val overlays = LocalPhoneMapTopOverlays.current
    val restingTopPx = WindowInsets.statusBars.getTop(density) + with(density) { RESTING_TOP.dp.toPx() }
    val topPx = phoneMapLiveChipsTopPx(restingTopPx, overlays.lowestBottomPx, with(density) { GAP.dp.toPx() })
    val top by animateDpAsState(targetValue = with(density) { topPx.toDp() }, label = "liveChipsTop")
    Column(
        // Over the crosshair: centred in the map a half-screen panel leaves.
        modifier = Modifier.align(Alignment.TopCenter).padding(top = top, end = LocalMapToolPanelEndInset.current),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.testTag("map-live-metric-chips"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            elevation?.let { PhoneMapLiveMetricChip(Icons.Filled.Terrain, elevationLabel, it) }
            distance?.let { PhoneMapLiveMetricChip(Icons.Filled.Straighten, distanceLabel, it) }
        }
        below?.invoke()
    }
}

@Composable
private fun PhoneMapLiveMetricChip(
    icon: ImageVector,
    label: String,
    value: String,
) {
    Surface(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(text = value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Below the menu, search and compass row. */
private const val RESTING_TOP = 72
private const val GAP = 8
