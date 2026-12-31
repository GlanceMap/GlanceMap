package com.glancemap.glancemapcompanionapp.map.layers

import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMbtilesKind
import com.glancemap.glancemapcompanionapp.map.offline.phoneMbtilesDrawsContours
import com.glancemap.glancemapcompanionapp.map.offline.phoneMbtilesSupports3d
import kotlinx.coroutines.delay

/** Why the 3D shortcut is greyed for this base map, or null when 3D can open. Vector MBTiles stay 2D by decision. */
@StringRes
internal fun terrain3dUnavailableReason(mbtilesKind: PhoneMbtilesKind?): Int? {
    val vector = !phoneMbtilesSupports3d(mbtilesKind)
    return if (vector) R.string.map_layer_terrain_unavailable_vector_mbtiles else null
}

/** Why Contours is greyed: only OpenMapTiles MBTiles maps get phone-made lines, from its own area's elevation. */
@StringRes
internal fun contoursUnavailableReason(
    base: PhoneMapSource,
    mbtilesKind: PhoneMbtilesKind?,
    mapHasElevation: Boolean,
): Int? =
    when {
        (base as? PhoneMapSource.Offline)?.map?.isMbtiles != true -> R.string.map_layer_contours_unavailable
        !phoneMbtilesDrawsContours(mbtilesKind) -> R.string.map_layer_contours_unavailable_mbtiles
        !mapHasElevation -> R.string.map_layer_contours_unavailable_no_elevation
        else -> null
    }

/** Why Hillshade is greyed: the map cannot shade, or an offline one has no elevation data to shade from. */
@StringRes
internal fun hillshadeUnavailableReason(
    base: PhoneMapSource,
    hasElevationData: Boolean,
): Int? =
    when {
        !phoneMapCanHillshade(base) -> R.string.map_layer_hillshade_unavailable
        base != PhoneMapSource.Online && !hasElevationData -> LayerOverlayBlock.NO_ELEVATION.reason
        else -> null
    }

/** The sentence of the shortcut tapped last: why it is unavailable, or its note once it is on. */
@StringRes
internal fun layerShortcutMessage(
    visible: List<LayerShortcutSpec>,
    explained: PhoneLayerShortcut?,
): Int? {
    val spec = visible.firstOrNull { it.shortcut == explained } ?: return null
    return if (spec.enabled) spec.note.takeIf { spec.checked } else spec.reason
}

/**
 * The tile whose sentence shows after a tap on [tapped], in place of any other tile's: one that this tap switches on,
 * or a greyed one, unless this tap closes its own reason. Switching a tile off shows none.
 */
internal fun <T> layerExplainedAfterTap(
    explained: T?,
    tapped: T,
    greyed: Boolean,
    turnsOn: Boolean,
): T? = tapped.takeIf { if (greyed) it != explained else turnsOn }

/**
 * Takes the sentence of the [explained] tile away after a few seconds. Another tile starts the time again. It lasts
 * longer where the accessibility settings ask for that.
 */
@Composable
internal fun LayerReasonTimeout(
    explained: Any?,
    onTimeout: () -> Unit,
) {
    val accessibility = LocalAccessibilityManager.current
    val currentOnTimeout by rememberUpdatedState(onTimeout)
    LaunchedEffect(explained) {
        if (explained == null) return@LaunchedEffect
        delay(
            accessibility?.calculateRecommendedTimeoutMillis(LAYER_REASON_MILLIS, containsText = true)
                ?: LAYER_REASON_MILLIS,
        )
        currentOnTimeout()
    }
}

private const val LAYER_REASON_MILLIS = 5_000L

/** The line under the shortcuts, as the Overlays row has for its tiles. */
@Composable
internal fun LayerShortcutMessage(
    @StringRes message: Int?,
) {
    message ?: return
    Text(
        stringResource(message),
        Modifier.testTag("layer-shortcut-reason").semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
