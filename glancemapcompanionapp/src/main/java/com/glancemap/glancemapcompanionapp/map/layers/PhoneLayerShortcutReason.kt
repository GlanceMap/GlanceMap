package com.glancemap.glancemapcompanionapp.map.layers

import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMbtilesKind
import com.glancemap.glancemapcompanionapp.map.offline.phoneMbtilesSupports3d

/** Why the 3D shortcut is greyed for this base map, or null when 3D can open. Vector MBTiles stay 2D by decision. */
@StringRes
internal fun terrain3dUnavailableReason(mbtilesKind: PhoneMbtilesKind?): Int? {
    val vector = !phoneMbtilesSupports3d(mbtilesKind)
    return if (vector) R.string.map_layer_terrain_unavailable_vector_mbtiles else null
}

/** Why the greyed shortcut just tapped is unavailable, otherwise the note of a shortcut that is on. */
@StringRes
internal fun layerShortcutMessage(
    visible: List<LayerShortcutSpec>,
    explained: PhoneLayerShortcut?,
): Int? {
    val reason = visible.firstOrNull { it.shortcut == explained && !it.enabled }?.reason
    return reason ?: visible.firstOrNull { it.checked && it.note != null }?.note
}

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
