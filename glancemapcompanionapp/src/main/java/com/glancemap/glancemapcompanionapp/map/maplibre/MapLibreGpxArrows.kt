package com.glancemap.glancemapcompanionapp.map.maplibre

import android.content.res.Resources
import android.graphics.Bitmap
import com.glancemap.glancemapcompanionapp.map.gpx.PHONE_GPX_ARROW_ONLINE_SPACING_DP
import com.glancemap.glancemapcompanionapp.map.gpx.createPhoneGpxArrowIconBitmap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconKeepUpright
import org.maplibre.android.style.layers.PropertyFactory.iconOpacity
import org.maplibre.android.style.layers.PropertyFactory.iconPitchAlignment
import org.maplibre.android.style.layers.PropertyFactory.iconRotationAlignment
import org.maplibre.android.style.layers.PropertyFactory.iconSize
import org.maplibre.android.style.layers.PropertyFactory.symbolPlacement
import org.maplibre.android.style.layers.PropertyFactory.symbolSpacing
import org.maplibre.android.style.layers.PropertyFactory.visibility
import org.maplibre.android.style.layers.SymbolLayer

/** Drawn once per process; every style gets the same chevron image. */
private val arrowIcon: Bitmap by lazy { createPhoneGpxArrowIconBitmap(Resources.getSystem().displayMetrics.density) }

/**
 * Online GPX direction arrows: the chevron icon placed by the map every 90 dp along each arrowed run
 * and turned with it, just above the GPX lines ([trackLayerId]). Called on every style load, so the
 * icon, sources and layers come back after a style change.
 */
internal fun Style.renderGpxDirectionArrows(
    cache: MapLibreGpxFeatureCache,
    isVisible: Boolean,
    trackLayerId: String,
) {
    if (getImage(GPX_ARROW_IMAGE_ID) == null) addImage(GPX_ARROW_IMAGE_ID, arrowIcon)
    val arrows = cache.arrowFeatures
    val tailArrows = cache.tailArrowFeatures
    setGpxFeatures(GPX_ARROW_SOURCE_ID, arrows, cache.changed)
    setGpxFeatures(GPX_TAIL_ARROW_SOURCE_ID, tailArrows, cache.tailChanged)
    val showsArrows = isVisible && arrows.isNotEmpty()
    val showsTailArrows = isVisible && tailArrows.isNotEmpty()
    showArrows(GPX_ARROW_LAYER_ID, GPX_ARROW_SOURCE_ID, showsArrows, trackLayerId)
    showArrows(GPX_TAIL_ARROW_LAYER_ID, GPX_TAIL_ARROW_SOURCE_ID, showsTailArrows, GPX_ARROW_LAYER_ID)
}

private fun Style.showArrows(
    layerId: String,
    sourceId: String,
    isVisible: Boolean,
    aboveLayerId: String,
) {
    val layerVisibility = visibility(if (isVisible) Property.VISIBLE else Property.NONE)
    val layer = getLayerAs<SymbolLayer>(layerId)
    if (layer != null) {
        layer.setProperties(layerVisibility)
        return
    }
    addLayerAbove(
        SymbolLayer(layerId, sourceId).withProperties(
            symbolPlacement(Property.SYMBOL_PLACEMENT_LINE),
            symbolSpacing(PHONE_GPX_ARROW_ONLINE_SPACING_DP),
            iconImage(GPX_ARROW_IMAGE_ID),
            iconSize(Expression.get(GPX_ARROW_SIZE_PROPERTY)),
            iconOpacity(Expression.get(GPX_ARROW_OPACITY_PROPERTY)),
            // Arrows mark the track itself: never hidden by labels, and turned with the map, not the screen.
            iconAllowOverlap(true),
            iconIgnorePlacement(true),
            iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
            iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
            iconKeepUpright(false),
            layerVisibility,
        ),
        aboveLayerId,
    )
}

/** Scale of the chevron icon for one run, from 0 to 1 of the largest arrow. */
internal const val GPX_ARROW_SIZE_PROPERTY = "gpx_arrow_size"
internal const val GPX_ARROW_OPACITY_PROPERTY = "gpx_arrow_opacity"
private const val GPX_ARROW_IMAGE_ID = "companion-gpx-direction-arrow"
private const val GPX_ARROW_SOURCE_ID = "companion-gpx-arrows"
private const val GPX_ARROW_LAYER_ID = "companion-gpx-arrows-symbols"
private const val GPX_TAIL_ARROW_SOURCE_ID = "companion-gpx-recording-tail-arrows"
private const val GPX_TAIL_ARROW_LAYER_ID = "companion-gpx-recording-tail-arrows-symbols"
