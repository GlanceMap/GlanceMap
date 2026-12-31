package com.glancemap.glancemapcompanionapp.map.layers

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Anchor
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DownhillSkiing
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Snowshoeing
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Umbrella
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.conditions.PhoneConditionsLayer
import com.glancemap.glancemapcompanionapp.map.conditions.PhoneConditionsState
import com.glancemap.glancemapcompanionapp.map.conditions.label
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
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

    /** Names are drawn over online maps only. */
    OFFLINE_BASE(R.string.map_layer_overlay_unavailable_offline_base),
    RADAR_AREA(R.string.map_layer_overlay_unavailable_radar_area),
    LIGHTNING_AREA(R.string.map_layer_overlay_unavailable_lightning_area),

    /** No colour would look like "no rules", so these name the countries that are covered. */
    PARKS_AREA(R.string.map_layer_overlay_unavailable_parks_area),
    QUIET_ZONES_AREA(R.string.map_layer_overlay_unavailable_quiet_zones_area),

    /** Names over a vector map would repeat the map's own. */
    OWN_NAMES(R.string.map_layer_overlay_unavailable_own_names),

    /** Only OpenFreeMap draws buildings in 3D. */
    OPEN_FREE_MAP_ONLY(R.string.map_layer_buildings_unavailable),

    /** Slope over an offline map or No map is worked out from downloaded elevation files. */
    NO_ELEVATION(R.string.map_layer_overlay_unavailable_no_elevation),
}

/** One tile of the Overlays row: a layer fetched online and drawn over the chosen map. */
internal data class LayerOverlaySpec(
    val id: String,
    @param:StringRes val label: Int,
    val icon: ImageVector,
    /** The saved choice, kept while [block] stops the overlay from being shown. */
    val chosen: Boolean,
    val block: LayerOverlayBlock?,
    /** What to know about the overlay, shown under the tiles for a moment after it is switched on. */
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

/** Tile overlays also lie on the 3D terrain, except over a vector online map, where the 3D view cannot open. */
internal fun tileOverlayBlock(
    state: MapToolsLayerState,
    online: Boolean,
): LayerOverlayBlock? {
    val provider = PhoneMapRendererCatalog.providerForOnlineSource(state.baseOnlineSource)
    val vectorBase = state.base == PhoneMapSource.Online && provider?.styleUrl != null
    return layerOverlayBlock(terrain3d = state.terrain3dEnabled && vectorBase, online)
}

/** The sentence of the overlay tapped last: why it is unavailable, or its note once it is on. */
@StringRes
internal fun layerOverlayMessage(
    specs: List<LayerOverlaySpec>,
    explainedId: String?,
): Int? {
    val spec = specs.firstOrNull { it.id == explainedId } ?: return null
    return spec.block?.reason ?: spec.note.takeIf { spec.active }
}

/** The Overlays row: tap toggles, long-press opens the same edit mode as the shortcuts. */
@Composable
internal fun LayerOverlays(
    state: MapToolsLayerState,
    edit: LayerTileEditMode,
    onSettings: (PhoneMapSettings) -> Unit,
    onPreferencesChanged: (PhoneLayerPreferencesState) -> Unit,
) {
    val tileOverlays = rememberPhoneTileOverlayPreferences()
    val online = rememberValidatedInternet()
    val block = layerOverlayBlock(state.terrain3dEnabled, online)
    val conditions = conditionsOverlaySpecs(block)
    val shownOnline = shownOnlineSources(state.base, state.baseOnlineSource, state.comparison.layer)
    val names = namesOverlaySpec(tileOverlays, namesOverlayBlock(shownOnline, block))
    val onMap = listOf(names, buildingsOverlaySpec(state, onSettings))
    val forecast = forecastOverlaySpec(state, onSettings)
    val specs =
        (onMap + tileOverlaySpecs(tileOverlays, tileOverlayBlock(state, online)) + forecast + conditions)
            .associateBy { it.id }
    val preferences = state.layerPreferences
    val hiding = rememberLayerTileHiding<PhoneLayerOverlay>()
    val saveOrder = { order: List<PhoneLayerOverlay> ->
        hiding.orderChanged(preferences.visibleOverlays, order)
        onPreferencesChanged(preferences.copy(visibleOverlays = order))
    }
    val hiddenMessage: @Composable () -> Unit = {
        hiding.last?.let { hidden ->
            specs[hidden.key.id]?.let { spec ->
                LayerTileHiddenMessage(spec.label, spec.active) { saveOrder(hidden.before) }
            }
        }
    }
    if (edit.active) {
        val editor =
            PhoneLayerTileEditor(
                tag = "layer-overlays",
                order = preferences.visibleOverlays,
                hidden = preferences.hiddenOverlays,
                defaultOrder = defaultLayerOverlays,
                onOrder = saveOrder,
            ) { overlay, mark, modifier, onClick ->
                val spec = specs[overlay.id]
                if (spec == null) Spacer(modifier) else LayerOverlayTile(spec, modifier, onClick, mark = mark)
            }
        LayerOverlayRowFrame { LayerTileEditor(editor) { edit.onChange(false) } }
        hiddenMessage()
        return
    }
    val shown =
        shownLayerTiles(preferences.visibleOverlays, preferences.hiddenOverlays) { specs[it.id]?.active == true }
    val row =
        LayerOverlayRowState(
            specs = shown.mapNotNull { specs[it.id] },
            expanded = preferences.overlaysExpanded,
        )
    LayerOverlayRow(
        row,
        onExpanded = { expanded -> onPreferencesChanged(preferences.copy(overlaysExpanded = expanded)) },
        onEdit = { edit.onChange(true) },
    )
    hiddenMessage()
}

/** The live overlays, over online and offline maps alike: choosing one turns the others off. */
internal fun conditionsOverlaySpecs(block: LayerOverlayBlock?): List<LayerOverlaySpec> {
    fun spec(
        layer: PhoneConditionsLayer,
        icon: ImageVector,
        outsideBlock: LayerOverlayBlock?,
        @StringRes note: Int,
    ) = LayerOverlaySpec(
        id = layer.name.lowercase(Locale.ROOT),
        label = layer.label,
        icon = icon,
        chosen = PhoneConditionsState.layer == layer,
        block = block ?: outsideBlock.takeIf { !PhoneConditionsState.covers(layer) },
        note = note,
        onChange = { on -> PhoneConditionsState.select(if (on) layer else PhoneConditionsLayer.NONE) },
    )
    return listOf(
        spec(
            PhoneConditionsLayer.RADAR,
            Icons.Filled.Umbrella,
            LayerOverlayBlock.RADAR_AREA,
            R.string.map_conditions_radar_note,
        ),
        spec(
            PhoneConditionsLayer.LIGHTNING,
            Icons.Filled.Bolt,
            LayerOverlayBlock.LIGHTNING_AREA,
            R.string.map_conditions_lightning_note,
        ),
        spec(
            PhoneConditionsLayer.SNOW,
            Icons.Filled.AcUnit,
            outsideBlock = null,
            note = R.string.map_conditions_snow_note,
        ),
        spec(
            PhoneConditionsLayer.HOTSPOTS,
            Icons.Filled.LocalFireDepartment,
            outsideBlock = null,
            note = R.string.map_conditions_hotspots_note,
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
            block = block ?: overlay.outsideBlock.takeIf { overlay.sources.none(PhoneOverlayCoverage::covers) },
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
        PhoneTileOverlay.PARKS -> Icons.Filled.Park
        PhoneTileOverlay.QUIET_ZONES -> Icons.Filled.Pets
        PhoneTileOverlay.SEAMARKS -> Icons.Filled.Anchor
    }
