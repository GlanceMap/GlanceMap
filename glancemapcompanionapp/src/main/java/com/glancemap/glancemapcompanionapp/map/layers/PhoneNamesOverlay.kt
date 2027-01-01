package com.glancemap.glancemapcompanionapp.map.layers

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TextFields
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsLayerState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer

/** The names come from the same service as the OpenFreeMap base map. */
internal fun phoneNamesOverlayAttributions(shown: Boolean): List<String> {
    val provider = PhoneMapRendererCatalog.providerForOnlineSource(PhoneOnlineMapSource.OPEN_FREE_MAP)
    return if (shown) listOfNotNull(provider?.attribution) else emptyList()
}

/** The online maps shown as map A or map B. */
internal fun shownOnlineSources(
    base: PhoneMapSource,
    baseOnlineSource: PhoneOnlineMapSource,
    comparison: PhoneMapComparisonLayer?,
): List<PhoneOnlineMapSource> =
    listOfNotNull(
        baseOnlineSource.takeIf { base == PhoneMapSource.Online },
        (comparison as? PhoneMapComparisonLayer.Online)?.source,
    )

/** Names go over online maps made of images; vector maps draw their own names, and offline maps have them too. */
internal fun namesOverlayBlock(
    shownOnline: List<PhoneOnlineMapSource>,
    block: LayerOverlayBlock?,
): LayerOverlayBlock? =
    when {
        block != null -> block
        shownOnline.isEmpty() -> LayerOverlayBlock.OFFLINE_BASE
        shownOnline.all { PhoneMapRendererCatalog.providerForOnlineSource(it)?.styleUrl != null } ->
            LayerOverlayBlock.OWN_NAMES
        else -> null
    }

/** In the 3D view the names stand on the relief of the base map; a comparison map is not drawn there. */
internal fun namesOverlayBlock(
    state: MapToolsLayerState,
    online: Boolean,
): LayerOverlayBlock? {
    val comparison = state.comparison.layer.takeUnless { state.terrain3dEnabled }
    return namesOverlayBlock(
        shownOnlineSources(state.base, state.baseOnlineSource, comparison),
        tileOverlayBlock(state, online),
    )
}

internal fun namesOverlaySpec(
    preferences: PhoneTileOverlayPreferences,
    block: LayerOverlayBlock?,
): LayerOverlaySpec =
    LayerOverlaySpec(
        id = PhoneLayerOverlay.NAMES.id,
        label = R.string.map_layer_overlay_names,
        icon = Icons.Filled.TextFields,
        chosen = preferences.namesEnabled,
        block = block,
        note = R.string.map_layer_overlay_names_note,
        onChange = preferences::updateNames,
    )
