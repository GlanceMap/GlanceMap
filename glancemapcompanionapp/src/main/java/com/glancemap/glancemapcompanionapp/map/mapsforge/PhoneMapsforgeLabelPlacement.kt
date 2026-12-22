package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeConfig
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.layer.Layer
import org.mapsforge.map.layer.Layers
import org.mapsforge.map.layer.labels.LabelLayer
import org.mapsforge.map.layer.renderer.TileRendererLayer

/**
 * Where an offline (Mapsforge) base map draws its names, peak and hut symbols. See "Upright names (experimental)" in
 * docs/architecture/phone-offline-map-data.md.
 */
internal enum class PhoneMapsforgeLabelPlacement(
    val renderLabelsInTiles: Boolean,
    val cacheLabels: Boolean,
) {
    /** The default: names are part of each tile image, so they turn with the map. */
    IN_TILES(renderLabelsInTiles = true, cacheLabels = false),

    /**
     * Tiles without names, plus a [LabelLayer] over them. Mapsforge draws each name counter-rotated inside the frame
     * that the rotation matrix then turns, so names read upright, and resolves collisions for the whole view.
     */
    LABEL_LAYER(renderLabelsInTiles = false, cacheLabels = true),
}

internal fun phoneMapsforgeLabelPlacement(config: PhoneOfflineThemeConfig): PhoneMapsforgeLabelPlacement {
    val upright = config.uprightLabels
    return if (upright) PhoneMapsforgeLabelPlacement.LABEL_LAYER else PhoneMapsforgeLabelPlacement.IN_TILES
}

/** The layer that draws [tileLayer]'s names, or null when they stay in the tiles. */
internal fun phoneMapsforgeLabelLayer(
    tileLayer: TileRendererLayer,
    placement: PhoneMapsforgeLabelPlacement,
): LabelLayer? =
    if (placement == PhoneMapsforgeLabelPlacement.LABEL_LAYER) {
        tileLayer.labelStore?.let { store -> PhoneUprightLabelLayer(AndroidGraphicFactory.INSTANCE, store) }
    } else {
        null
    }

/**
 * Right above the tiles. Hillshade and relief are inserted between the two, so they do not shade the names; GPX
 * tracks go above the label layer (it is the renderer's overlay base).
 */
internal fun Layers.addPhoneMapsforgeLabelLayer(
    tileLayer: Layer,
    labelLayer: LabelLayer?,
) {
    labelLayer ?: return
    add(phoneMapsforgeLabelLayerIndex(indexOf(tileLayer), size()), labelLayer)
}

/** Just above the tile layer at [tileIndex]; on top when the tile layer is not attached. */
internal fun phoneMapsforgeLabelLayerIndex(
    tileIndex: Int,
    layerCount: Int,
): Int = if (tileIndex < 0) layerCount else (tileIndex + 1).coerceAtMost(layerCount)
