package com.glancemap.glancemapcompanionapp.map.layers

import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Anchor
import androidx.compose.material.icons.filled.DownhillSkiing
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Snowshoeing
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Umbrella
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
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

    /** Slope over an offline map or No map is worked out from downloaded elevation files. */
    NO_ELEVATION(R.string.map_layer_overlay_unavailable_no_elevation),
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

/** The Overlays row: tap toggles, long-press opens the same edit mode as the shortcuts. */
@Composable
internal fun LayerOverlays(
    state: MapToolsLayerState,
    onSettings: (PhoneMapSettings) -> Unit,
    onPreferencesChanged: (PhoneLayerPreferencesState) -> Unit,
) {
    val tileOverlays = rememberPhoneTileOverlayPreferences()
    val online = rememberValidatedInternet()
    val block = layerOverlayBlock(state.terrain3dEnabled, online)
    val conditions = conditionsOverlaySpecs(conditionsOverlayBlock(state.base, block))
    val slopeBlock = slopeOverlayBlock(state.base, state.terrain3dEnabled, online, state.hasElevationData)
    val slope = slopeOverlaySpec(state.mapSettings, slopeBlock, onSettings)
    val specs = (listOf(slope) + tileOverlaySpecs(tileOverlays, block) + conditions).associateBy { it.id }
    var editing by rememberSaveable { mutableStateOf(false) }
    val preferences = state.layerPreferences
    if (editing) {
        val editor =
            PhoneLayerTileEditor(
                tag = "layer-overlays",
                order = preferences.visibleOverlays,
                hidden = preferences.hiddenOverlays,
                onOrder = { changed -> onPreferencesChanged(preferences.copy(visibleOverlays = changed)) },
            ) { overlay, badge, modifier, onClick ->
                val spec = specs[overlay.id]
                if (spec == null) Spacer(modifier) else LayerOverlayTile(spec, modifier, onClick, badge = badge)
            }
        LayerOverlayRowFrame { LayerTileEditor(editor) { editing = false } }
        return
    }
    LayerOverlayRow(preferences.visibleOverlays.mapNotNull { specs[it.id] }) { editing = true }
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

/** One tile per tile overlay, in [PhoneTileOverlay] order: land overlays first, sea marks last. */
internal fun tileOverlaySpecs(
    preferences: PhoneTileOverlayPreferences,
    block: LayerOverlayBlock?,
): List<LayerOverlaySpec> =
    PhoneTileOverlay.entries.map { overlay ->
        LayerOverlaySpec(
            id = overlay.id,
            label = overlay.label,
            icon = overlay.icon(),
            chosen = preferences.isEnabled(overlay),
            block = block,
            note = overlay.note,
            onChange = { on -> preferences.update(overlay, on) },
        )
    }

private fun PhoneTileOverlay.icon(): ImageVector =
    when (this) {
        PhoneTileOverlay.HIKING_ROUTES -> Icons.Filled.Hiking
        PhoneTileOverlay.WINTER_ROUTES -> Icons.Filled.Snowshoeing
        PhoneTileOverlay.SKI_PISTES -> Icons.Filled.DownhillSkiing
        PhoneTileOverlay.GPS_TRACES -> Icons.Filled.Timeline
        PhoneTileOverlay.PROTECTED_AREAS_FR -> Icons.Filled.Park
        PhoneTileOverlay.WILDLIFE_ZONES_CH -> Icons.Filled.Pets
        PhoneTileOverlay.SEAMARKS -> Icons.Filled.Anchor
    }

/** The row's title above its [content]. */
@Composable
private fun LayerOverlayRowFrame(content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(layerShortcutSpacing)) {
        Text(
            stringResource(R.string.map_layer_overlays_title),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
        )
        content()
    }
}

/** The visible overlays in one row that scrolls sideways; [onEdit] (a long press) opens edit mode. */
@Composable
internal fun LayerOverlayRow(
    specs: List<LayerOverlaySpec>,
    onEdit: (() -> Unit)? = null,
) {
    var explainedId by rememberSaveable { mutableStateOf<String?>(null) }
    LayerOverlayRowFrame {
        if (specs.isEmpty()) {
            TextButton(onClick = { onEdit?.invoke() }, modifier = Modifier.testTag("layer-overlays-edit")) {
                Text(stringResource(R.string.map_layer_overlays_add))
            }
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // As wide as a shortcut above, so the two rows line up.
                val gaps = layerShortcutSpacing * (LAYER_SHORTCUT_COLUMNS - 1)
                val tileWidth = (maxWidth - gaps) / LAYER_SHORTCUT_COLUMNS
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(layerShortcutSpacing),
                ) {
                    specs.forEach { spec ->
                        LayerOverlayTile(
                            spec,
                            Modifier.width(tileWidth),
                            onClick = {
                                explainedId = spec.id.takeIf { spec.block != null }
                                if (spec.block == null) spec.onChange(!spec.chosen)
                            },
                            onLongClick = onEdit,
                        )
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

/** An overlay tile; in edit mode it carries a [badge] and its tap hides or adds it back instead of toggling. */
@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun LayerOverlayTile(
    spec: LayerOverlaySpec,
    modifier: Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    badge: ImageVector? = null,
) {
    val label = stringResource(spec.label)
    val reason = spec.block?.let { stringResource(it.reason) }.takeIf { badge == null }
    val editLabel = stringResource(R.string.map_layer_overlays_edit)
    val online = PhoneLayerOverlay.ofId(spec.id)?.needsInternet == true
    val description = if (online) "$label, ${stringResource(R.string.map_layer_group_online)}" else label
    LayerTile(
        icon = spec.icon,
        label = label,
        state = LayerTileState(active = spec.active && badge == null, dimmed = reason != null),
        modifier =
            modifier
                .testTag("layer-overlay-${spec.id}")
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                    onLongClickLabel = onLongClick?.let { editLabel },
                ).semantics {
                    contentDescription = description
                    if (badge == null) {
                        role = Role.Checkbox
                        selected = spec.active
                        if (reason != null) {
                            stateDescription = reason
                            disabled()
                        }
                    }
                },
    ) {
        when {
            badge != null -> LayerTileBadge(badge)
            online -> LayerTileOnlineBadge()
        }
    }
}
