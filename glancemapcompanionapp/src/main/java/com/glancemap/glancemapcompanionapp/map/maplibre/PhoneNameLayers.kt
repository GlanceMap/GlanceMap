package com.glancemap.glancemapcompanionapp.map.maplibre

import kotlin.math.roundToLong

internal const val PHONE_NAMES_PEAK_ICON = "phone-names-peak"
internal const val PHONE_NAMES_PASS_ICON = "phone-names-pass"

private const val WHITE = "#ffffff"
private const val WATER_BLUE = "#bfe3ff"
private const val ZOOMS_TO_FULL_SIZE = 5f
private const val EXTRA_SIZE = 3f

/**
 * One text layer of the Names overlay over an OpenMapTiles layer. The 2D map reads it as MapLibre style JSON
 * ([filter] and [text]); the 3D view reads the tiles itself, with [features] and [label].
 */
internal data class PhoneNameLayer(
    val id: String,
    val sourceLayer: String,
    val minZoom: Float,
    val features: PhoneNameFeatures,
    val label: PhoneNameText,
    val sizeAtMinZoom: Float,
    val style: PhoneNameStyle = PhoneNameStyle(),
) {
    val layerId: String get() = PHONE_NAMES_LAYER_PREFIX + id
    val filter: String get() = """["all",["has","name"],${features.condition}]"""
    val text: String get() = label.expression

    /** The text grows evenly from [sizeAtMinZoom] until this zoom, where it has [fullSize]. */
    val fullSizeZoom: Float get() = minZoom + ZOOMS_TO_FULL_SIZE
    val fullSize: Float get() = sizeAtMinZoom + EXTRA_SIZE

    fun sizeAt(zoom: Double): Double {
        val grown = ((zoom - minZoom) / ZOOMS_TO_FULL_SIZE).coerceIn(0.0, 1.0)
        return sizeAtMinZoom + EXTRA_SIZE * grown
    }
}

/** The features of a tile layer that get a name: those of some classes, or all its points or lines. */
internal sealed interface PhoneNameFeatures {
    val condition: String

    data class OfClass(
        val classes: List<String>,
    ) : PhoneNameFeatures {
        override val condition get() = matches("""["get","class"]""", classes)
    }

    data object Points : PhoneNameFeatures {
        override val condition get() = matches("""["geometry-type"]""", listOf("Point", "MultiPoint"))
    }

    data object Lines : PhoneNameFeatures {
        override val condition get() = matches("""["geometry-type"]""", listOf("LineString", "MultiLineString"))
    }
}

/** A name in [language] where OpenStreetMap has it, otherwise in the local language, and [height] under it. */
internal data class PhoneNameText(
    val language: String,
    val height: PhoneNameHeight? = null,
) {
    private val nameFields get() = listOf("name:$language", "name:latin", "name")

    val expression: String
        get() {
            val name = """["coalesce",${nameFields.joinToString(",") { """["get","$it"]""" }}]"""
            val field = height?.field ?: return name
            val rounded = """["to-string",["round",["get","$field"]]]"""
            val shown = """["case",["has","$field"],["concat","\n",$rounded," ${height.unit}"],""]"""
            return """["concat",$name,$shown]"""
        }

    /** What [expression] gives for a feature with these [properties]. */
    fun of(properties: Map<String, Any?>): String? {
        val name = nameFields.firstNotNullOfOrNull { properties[it] as? String } ?: return null
        val heightLine =
            height?.let { shown ->
                (properties[shown.field] as? Number)?.let { "\n${it.toDouble().roundToLong()} ${shown.unit}" }
            }
        return name + heightLine.orEmpty()
    }
}

internal enum class PhoneNameHeight(
    val field: String,
    val unit: String,
) {
    METERS("ele", "m"),
    FEET("ele_ft", "ft"),
}

internal data class PhoneNameStyle(
    val color: String = WHITE,
    val italic: Boolean = false,
    /** A marker at the exact point, with the name under it. */
    val icon: String? = null,
    val alongLine: Boolean = false,
    /** Orders names by the tiles' own importance; water has none. */
    val ranked: Boolean = true,
)

/**
 * The overlay's layers, the most important first: MapLibre places the names of a higher layer first, and leaves
 * out the ones that no longer fit. Unnamed features are left out. Names are in [language] where OpenStreetMap has
 * them, otherwise in the local language. Heights follow the app's units.
 */
internal fun phoneNameLayers(
    language: String,
    metric: Boolean,
): List<PhoneNameLayer> {
    val name = PhoneNameText(language)
    val nameAndHeight = PhoneNameText(language, if (metric) PhoneNameHeight.METERS else PhoneNameHeight.FEET)
    val water = PhoneNameStyle(color = WATER_BLUE, italic = true, ranked = false)
    return listOf(
        PhoneNameLayer("towns", "place", 4f, classes("city", "town"), name, 12f),
        PhoneNameLayer(
            "peaks",
            "mountain_peak",
            8f,
            classes("peak", "volcano"),
            nameAndHeight,
            11f,
            PhoneNameStyle(icon = PHONE_NAMES_PEAK_ICON),
        ),
        PhoneNameLayer(
            "passes",
            "mountain_peak",
            11f,
            classes("saddle"),
            nameAndHeight,
            11f,
            PhoneNameStyle(icon = PHONE_NAMES_PASS_ICON),
        ),
        PhoneNameLayer("villages", "place", 10f, classes("village"), name, 11f),
        PhoneNameLayer("hamlets", "place", 13f, classes("hamlet", "suburb", "quarter"), name, 11f),
        PhoneNameLayer("lakes", "water_name", 8f, PhoneNameFeatures.Points, name, 11f, water),
        PhoneNameLayer(
            "long-lakes",
            "water_name",
            8f,
            PhoneNameFeatures.Lines,
            name,
            11f,
            water.copy(alongLine = true),
        ),
        PhoneNameLayer(
            "rivers",
            "waterway",
            12f,
            PhoneNameFeatures.Lines,
            name,
            11f,
            water.copy(alongLine = true),
        ),
    )
}

private fun classes(vararg names: String) = PhoneNameFeatures.OfClass(names.toList())

private fun matches(
    value: String,
    accepted: List<String>,
): String = """["match",$value,[${accepted.joinToString(",") { "\"$it\"" }}],true,false]"""
