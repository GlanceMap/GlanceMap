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
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection

/** Drawn once per process; every style gets the same chevron image. */
private val arrowIcon: Bitmap by lazy { createPhoneGpxArrowIconBitmap(Resources.getSystem().displayMetrics.density) }

/**
 * Online GPX direction arrows: the chevron icon placed by the map every 90 dp along each arrowed run
 * and turned with it, just above the GPX lines ([trackLayerId]). Called on every style load, so the
 * icon, source and layer come back after a style change.
 */
internal fun Style.renderGpxDirectionArrows(
    features: List<Feature>,
    isVisible: Boolean,
    trackLayerId: String,
) {
    if (getImage(GPX_ARROW_IMAGE_ID) == null) addImage(GPX_ARROW_IMAGE_ID, arrowIcon)
    val collection = FeatureCollection.fromFeatures(features)
    val source = getSourceAs<GeoJsonSource>(GPX_ARROW_SOURCE_ID)
    if (source == null) {
        addSource(GeoJsonSource(GPX_ARROW_SOURCE_ID, collection))
    } else {
        source.setGeoJson(collection)
    }
    val layerVisibility = visibility(if (isVisible && features.isNotEmpty()) Property.VISIBLE else Property.NONE)
    val layer = getLayerAs<SymbolLayer>(GPX_ARROW_LAYER_ID)
    if (layer != null) {
        layer.setProperties(layerVisibility)
        return
    }
    addLayerAbove(
        SymbolLayer(GPX_ARROW_LAYER_ID, GPX_ARROW_SOURCE_ID).withProperties(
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
        trackLayerId,
    )
}

/** Scale of the chevron icon for one run, from 0 to 1 of the largest arrow. */
internal const val GPX_ARROW_SIZE_PROPERTY = "gpx_arrow_size"
internal const val GPX_ARROW_OPACITY_PROPERTY = "gpx_arrow_opacity"
private const val GPX_ARROW_IMAGE_ID = "companion-gpx-direction-arrow"
private const val GPX_ARROW_SOURCE_ID = "companion-gpx-arrows"
private const val GPX_ARROW_LAYER_ID = "companion-gpx-arrows-symbols"
