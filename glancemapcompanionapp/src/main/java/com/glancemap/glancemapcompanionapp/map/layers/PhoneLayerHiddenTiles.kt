package com.glancemap.glancemapcompanionapp.map.layers

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.RemoveCircle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

// Hidden Layers panel tiles: the panel itself says nothing about them, so these are the ways back to them.

/** What a tap does to a tile in the editor; a hidden tile is dashed. */
internal enum class LayerTileEditMark(
    val icon: ImageVector,
) {
    HIDE(Icons.Filled.RemoveCircle),
    ADD(Icons.Filled.AddCircle),
}

/** Whether one row of tiles is being edited. */
internal class LayerTileEditMode(
    val active: Boolean,
    val onChange: (Boolean) -> Unit,
)

/** The tiles in the panel: the visible ones, then hidden ones that are on, so a layer can always be switched off. */
internal fun <K> shownLayerTiles(
    visible: List<K>,
    hidden: List<K>,
    isOn: (K) -> Boolean,
): List<K> = visible + hidden.filter(isOn)

/** The tile the user just hid and the [before] order that Undo puts back. */
internal data class JustHiddenLayerTile<K>(
    val key: K,
    val before: List<K>,
)

/** The tile that was hidden between two orders, or null when the change was any other one. */
internal fun <K> justHiddenLayerTile(
    before: List<K>,
    after: List<K>,
): JustHiddenLayerTile<K>? =
    (before - after.toSet())
        .singleOrNull()
        ?.takeIf { after == before - it }
        ?.let { JustHiddenLayerTile(it, before) }

/** Remembers the tile hidden last for the message under the row, which goes away by itself. */
@Stable
internal class LayerTileHiding<K> {
    var last by mutableStateOf<JustHiddenLayerTile<K>?>(null)
        private set

    fun orderChanged(
        before: List<K>,
        after: List<K>,
    ) {
        last = justHiddenLayerTile(before, after)
    }

    fun clear() {
        last = null
    }
}

@Composable
internal fun <K> rememberLayerTileHiding(): LayerTileHiding<K> {
    val hiding = remember { LayerTileHiding<K>() }
    LayerReasonTimeout(hiding.last) { hiding.clear() }
    return hiding
}

/** Says how a tile that was just hidden comes back, or why it stays: a layer that is on keeps its tile. */
@Composable
internal fun LayerTileHiddenMessage(
    @StringRes label: Int,
    isOn: Boolean,
    onUndo: () -> Unit,
) {
    val message = if (isOn) R.string.map_layer_tile_hidden_still_on else R.string.map_layer_tile_hidden
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("layer-tile-hidden-message")) {
        Text(
            stringResource(message, stringResource(label)),
            Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = onUndo, modifier = Modifier.testTag("layer-tile-hidden-undo")) {
            Text(stringResource(R.string.map_layer_tile_undo))
        }
    }
}

/** Shown under the tiles until it is read once: [count] more tiles are hidden and how to add them. */
@Composable
internal fun LayerHiddenTilesHint(
    count: Int,
    onSeen: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = layerShortcutShape,
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth().testTag("layer-hidden-tiles-hint"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        ) {
            Text(
                pluralStringResource(R.plurals.map_layer_hidden_tiles_hint, count, count),
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
            )
            TextButton(onClick = onSeen, modifier = Modifier.testTag("layer-hidden-tiles-hint-seen")) {
                Text(stringResource(R.string.map_measure_hint_got_it))
            }
        }
    }
}
