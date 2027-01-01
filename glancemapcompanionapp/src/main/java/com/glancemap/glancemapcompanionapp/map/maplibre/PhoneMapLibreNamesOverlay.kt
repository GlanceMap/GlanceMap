package com.glancemap.glancemapcompanionapp.map.maplibre

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.glancemap.glancemapcompanionapp.map.layers.PhoneNamesOverlayState
import com.glancemap.glancemapcompanionapp.map.layers.rememberPhoneTileOverlayPreferences
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.VectorSource

/** Under the app's own layers and above the other tile overlays, which look for this prefix. */
internal const val PHONE_NAMES_LAYER_PREFIX = "phone-overlay-names-"
private const val NAMES_SOURCE_ID = "phone-overlay-names"

/** The current tile address changes with every weekly build, so it is always read from this description. */
internal const val PHONE_NAMES_TILES_URL = "https://tiles.openfreemap.org/planet"

/** Peak, pass, place and water names from OpenFreeMap over an online map made of images. */
@Composable
internal fun SynchronizePhoneNamesOverlay(runtime: MapRuntime) {
    val names = rememberShownPhoneNameLayers()
    val density = LocalDensity.current.density
    val currentRuntime by rememberUpdatedState(runtime)
    var drawn by remember(runtime.map) { mutableStateOf(false) }
    LaunchedEffect(runtime.map, runtime.generation.styleReplayKey, names) {
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { _, _, style ->
            style.removePhoneNames()
            // Only this app's image-map style has this layer and the fonts the names need.
            drawn = names.isNotEmpty() && style.getLayer(PHONE_MAPLIBRE_ONLINE_RASTER_LAYER_ID) != null
            if (drawn) style.addPhoneNames(names, density)
        }
    }
    DisposableEffect(drawn) {
        val counted = if (drawn) 1 else 0
        PhoneNamesOverlayState.mapsDrawing += counted
        onDispose { PhoneNamesOverlayState.mapsDrawing -= counted }
    }
}

/** The names to draw in the app's language and units, none while the overlay is off. */
@Composable
internal fun rememberShownPhoneNameLayers(): List<PhoneNameLayer> {
    val context = LocalContext.current
    val enabled = rememberPhoneTileOverlayPreferences().namesEnabled
    val language = LocalConfiguration.current.locales[0].language
    return remember(context, enabled, language) {
        if (!enabled) return@remember emptyList()
        phoneNameLayers(language, PhoneGeneralSettingsPreferences(context).load().isMetric)
    }
}

private fun Style.removePhoneNames() {
    layers.map { it.id }.filter { it.startsWith(PHONE_NAMES_LAYER_PREFIX) }.forEach { removeLayer(it) }
    removeSource(NAMES_SOURCE_ID)
}

private fun Style.addPhoneNames(
    names: List<PhoneNameLayer>,
    density: Float,
) {
    addImage(PHONE_NAMES_PEAK_ICON, phoneNamesIcon(density, peak = true))
    addImage(PHONE_NAMES_PASS_ICON, phoneNamesIcon(density, peak = false))
    addSource(VectorSource(NAMES_SOURCE_ID, PHONE_NAMES_TILES_URL))
    // Each layer goes under the one before it, so the first keeps the first choice of space.
    names.forEach { name ->
        val above = firstPhoneAnnotationLayerId(layers.map { it.id })
        if (above == null) addLayer(name.toSymbolLayer()) else addLayerBelow(name.toSymbolLayer(), above)
    }
}

private fun PhoneNameLayer.toSymbolLayer(): SymbolLayer =
    SymbolLayer(layerId, NAMES_SOURCE_ID).also { layer ->
        layer.sourceLayer = sourceLayer
        layer.minZoom = minZoom
        layer.setFilter(Expression.raw(filter))
        layer.setProperties(
            PropertyFactory.textField(Expression.raw(text)),
            PropertyFactory.textFont(arrayOf(if (style.italic) "Noto Sans Italic" else "Noto Sans Regular")),
            PropertyFactory.textSize(
                Expression.interpolate(
                    Expression.linear(),
                    Expression.zoom(),
                    Expression.stop(minZoom, sizeAtMinZoom),
                    Expression.stop(fullSizeZoom, fullSize),
                ),
            ),
            PropertyFactory.textColor(style.color),
            PropertyFactory.textHaloColor(HALO_COLOR),
            PropertyFactory.textHaloWidth(HALO_WIDTH),
            PropertyFactory.textMaxWidth(MAX_WIDTH_EMS),
            PropertyFactory.textPadding(TEXT_PADDING),
        )
        if (style.ranked) layer.setProperties(PropertyFactory.symbolSortKey(Expression.get("rank")))
        if (style.alongLine) layer.setProperties(PropertyFactory.symbolPlacement(Property.SYMBOL_PLACEMENT_LINE))
        style.icon?.let { icon ->
            layer.setProperties(
                PropertyFactory.iconImage(icon),
                PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
                PropertyFactory.textOffset(arrayOf(0f, ICON_TEXT_OFFSET_EMS)),
            )
        }
    }

/** A small triangle for a peak, a dot for a pass, outlined to stand out on any imagery. */
private fun phoneNamesIcon(
    density: Float,
    peak: Boolean,
): Bitmap {
    val size = (ICON_SIZE_DP * density).toInt().coerceAtLeast(1)
    val inset = density
    val far = size - inset
    val shape =
        Path().apply {
            if (peak) {
                moveTo(size / 2f, inset)
                lineTo(far, far)
                lineTo(inset, far)
                close()
            } else {
                addCircle(size / 2f, size / 2f, size / 2f - 2 * inset, Path.Direction.CW)
            }
        }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    Canvas(bitmap).apply {
        paint.color = Color.WHITE
        drawPath(shape, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = density
        paint.strokeJoin = Paint.Join.ROUND
        paint.color = Color.parseColor(ICON_OUTLINE_COLOR)
        drawPath(shape, paint)
    }
    return bitmap
}

private const val HALO_COLOR = "rgba(20,24,28,0.85)"
private const val ICON_OUTLINE_COLOR = "#14181C"
private const val HALO_WIDTH = 1.4f
private const val MAX_WIDTH_EMS = 9f
private const val TEXT_PADDING = 6f
private const val ICON_TEXT_OFFSET_EMS = 0.5f
private const val ICON_SIZE_DP = 11
