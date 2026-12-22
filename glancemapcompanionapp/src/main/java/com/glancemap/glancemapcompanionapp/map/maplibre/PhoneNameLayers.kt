package com.glancemap.glancemapcompanionapp.map.maplibre

internal const val PHONE_NAMES_PEAK_ICON = "phone-names-peak"
internal const val PHONE_NAMES_PASS_ICON = "phone-names-pass"

private const val WHITE = "#ffffff"
private const val WATER_BLUE = "#bfe3ff"

/** One text layer of the Names overlay over an OpenMapTiles layer; expressions are MapLibre style JSON. */
internal data class PhoneNameLayer(
    val id: String,
    val sourceLayer: String,
    val minZoom: Float,
    val filter: String,
    val text: String,
    val sizeAtMinZoom: Float,
    val style: PhoneNameStyle = PhoneNameStyle(),
) {
    val layerId: String get() = PHONE_NAMES_LAYER_PREFIX + id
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
    val name = """["coalesce",["get","name:$language"],["get","name:latin"],["get","name"]]"""
    val (field, unit) = if (metric) "ele" to "m" else "ele_ft" to "ft"
    val height = """["case",["has","$field"],["concat","\n",["to-string",["round",["get","$field"]]]," $unit"],""]"""
    val nameAndHeight = """["concat",$name,$height]"""
    val water = PhoneNameStyle(color = WATER_BLUE, italic = true, ranked = false)
    return listOf(
        PhoneNameLayer("towns", "place", 4f, named(classes("city", "town")), name, 12f),
        PhoneNameLayer(
            "peaks",
            "mountain_peak",
            8f,
            named(classes("peak", "volcano")),
            nameAndHeight,
            11f,
            PhoneNameStyle(icon = PHONE_NAMES_PEAK_ICON),
        ),
        PhoneNameLayer(
            "passes",
            "mountain_peak",
            11f,
            named(classes("saddle")),
            nameAndHeight,
            11f,
            PhoneNameStyle(icon = PHONE_NAMES_PASS_ICON),
        ),
        PhoneNameLayer("villages", "place", 10f, named(classes("village")), name, 11f),
        PhoneNameLayer("hamlets", "place", 13f, named(classes("hamlet", "suburb", "quarter")), name, 11f),
        PhoneNameLayer("lakes", "water_name", 8f, named(onGeometry("Point", "MultiPoint")), name, 11f, water),
        PhoneNameLayer(
            "long-lakes",
            "water_name",
            8f,
            named(onGeometry("LineString", "MultiLineString")),
            name,
            11f,
            water.copy(alongLine = true),
        ),
        PhoneNameLayer(
            "rivers",
            "waterway",
            12f,
            named(onGeometry("LineString", "MultiLineString")),
            name,
            11f,
            water.copy(alongLine = true),
        ),
    )
}

private fun named(condition: String) = """["all",["has","name"],$condition]"""

private fun classes(vararg names: String) = matches("""["get","class"]""", names)

private fun onGeometry(vararg types: String) = matches("""["geometry-type"]""", types)

private fun matches(
    value: String,
    accepted: Array<out String>,
): String = """["match",$value,[${accepted.joinToString(",") { "\"$it\"" }}],true,false]"""
