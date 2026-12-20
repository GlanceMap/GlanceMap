package com.glancemap.glancemapcompanionapp.map.layers

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Anchor
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Umbrella
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.conditions.PhoneConditionsLayer
import com.glancemap.glancemapcompanionapp.map.conditions.PhoneConditionsState
import com.glancemap.glancemapcompanionapp.map.conditions.label
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsLayerState
import com.glancemap.glancemapcompanionapp.weather.rememberValidatedInternet
import java.util.Locale

/** Why an overlay cannot be shown now, in the words its tile explains it with. */
internal enum class LayerOverlayBlock(
    @param:StringRes val reason: Int,
) {
    TERRAIN_3D(R.string.map_layer_overlay_unavailable_3d),
    NO_INTERNET(R.string.map_layer_overlay_unavailable_offline),

    /** Rain radar and heat hotspots are drawn on the online base map. */
    OFFLINE_BASE(R.string.map_layer_overlay_unavailable_offline_base),
    US_ONLY(R.string.map_layer_overlay_unavailable_us_only),
}

/** One tile of the Overlays row: an online layer drawn over the chosen map. */
internal data class LayerOverlaySpec(
    val id: String,
    @param:StringRes val label: Int,
    val icon: ImageVector,
    /** The saved choice, kept while [block] stops the overlay from being shown. */
    val chosen: Boolean,
    val block: LayerOverlayBlock?,
    /** What to know about the overlay while it is shown. */
    @param:StringRes val note: Int,
    val onChange: (Boolean) -> Unit,
) {
    val active: Boolean get() = chosen && block == null
}

/** Going online does not help in the 3D view, so that reason comes first. */
internal fun layerOverlayBlock(
    terrain3d: Boolean,
    online: Boolean,
): LayerOverlayBlock? =
    when {
        terrain3d -> LayerOverlayBlock.TERRAIN_3D
        !online -> LayerOverlayBlock.NO_INTERNET
        else -> null
    }

/** The line under the tiles: why the tapped overlay is unavailable, otherwise the shown overlays' notes. */
internal fun layerOverlayMessages(
    specs: List<LayerOverlaySpec>,
    explainedId: String?,
): List<Int> {
    val block = specs.firstOrNull { it.id == explainedId }?.block
    return if (block != null) listOf(block.reason) else specs.filter { it.active }.map { it.note }
}

@Composable
internal fun LayerOverlays(state: MapToolsLayerState) {
    val seamarks = rememberPhoneSeamarkPreference()
    val block = layerOverlayBlock(state.terrain3dEnabled, rememberValidatedInternet())
    val conditions = conditionsOverlaySpecs(conditionsOverlayBlock(state.base, block))
    LayerOverlayRow(listOf(seamarkOverlaySpec(seamarks, block)) + conditions)
}

/** Any offline base map stops them, MBTiles included, although MapLibre draws that one too. */
internal fun conditionsOverlayBlock(
    base: PhoneMapSource,
    block: LayerOverlayBlock?,
): LayerOverlayBlock? = block ?: LayerOverlayBlock.OFFLINE_BASE.takeIf { base is PhoneMapSource.Offline }

/** Rain radar and heat hotspots: choosing one turns the other off. */
internal fun conditionsOverlaySpecs(block: LayerOverlayBlock?): List<LayerOverlaySpec> {
    fun spec(
        layer: PhoneConditionsLayer,
        icon: ImageVector,
        blockedBy: LayerOverlayBlock?,
        @StringRes note: Int,
    ) = LayerOverlaySpec(
        id = layer.name.lowercase(Locale.ROOT),
        label = layer.label,
        icon = icon,
        chosen = PhoneConditionsState.layer == layer,
        block = blockedBy,
        note = note,
        onChange = { on -> PhoneConditionsState.select(if (on) layer else PhoneConditionsLayer.NONE) },
    )
    val outsideUs = LayerOverlayBlock.US_ONLY.takeIf { !PhoneConditionsState.radarInView }
    return listOf(
        spec(PhoneConditionsLayer.RADAR, Icons.Filled.Umbrella, block ?: outsideUs, R.string.map_conditions_radar_note),
        spec(
            PhoneConditionsLayer.HOTSPOTS,
            Icons.Filled.LocalFireDepartment,
            block,
            R.string.map_conditions_hotspots_note,
        ),
    )
}

internal fun seamarkOverlaySpec(
    preference: PhoneSeamarkPreference,
    block: LayerOverlayBlock?,
): LayerOverlaySpec =
    LayerOverlaySpec(
        id = "seamarks",
        label = R.string.map_layer_overlay_seamarks,
        icon = Icons.Filled.Anchor,
        chosen = preference.enabled,
        block = block,
        note = R.string.map_layer_overlay_seamarks_note,
        onChange = preference::update,
    )

@Composable
internal fun LayerOverlayRow(specs: List<LayerOverlaySpec>) {
    var explainedId by rememberSaveable { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(layerShortcutSpacing)) {
        Text(
            stringResource(R.string.map_layer_overlays_title),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
        )
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // As wide as a shortcut above, so the two rows line up.
            val tileWidth = (maxWidth - layerShortcutSpacing * (LAYER_SHORTCUT_COLUMNS - 1)) / LAYER_SHORTCUT_COLUMNS
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(layerShortcutSpacing),
            ) {
                specs.forEach { spec ->
                    LayerOverlayTile(spec, Modifier.width(tileWidth)) {
                        explainedId = spec.id.takeIf { spec.block != null }
                        if (spec.block == null) spec.onChange(!spec.chosen)
                    }
                }
            }
        }
        layerOverlayMessages(specs, explainedId).forEach { message ->
            Text(
                stringResource(message),
                Modifier.testTag("layer-overlay-message").semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LayerOverlayTile(
    spec: LayerOverlaySpec,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val label = stringResource(spec.label)
    val reason = spec.block?.let { stringResource(it.reason) }
    LayerTile(
        icon = spec.icon,
        label = label,
        state = LayerTileState(active = spec.active, dimmed = reason != null),
        modifier =
            modifier
                .testTag("layer-overlay-${spec.id}")
                .clickable(onClick = onClick)
                .semantics {
                    contentDescription = label
                    role = Role.Checkbox
                    selected = spec.active
                    if (reason != null) {
                        stateDescription = reason
                        disabled()
                    }
                },
    )
}
