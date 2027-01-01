package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.glancemapcompanionapp.refuges.OSM_CLIMBING_CATEGORY_NAME
import com.glancemap.glancemapcompanionapp.refuges.isOsmClimbingSite
import com.glancemap.trailcore.poi.PoiSemantics
import com.glancemap.trailcore.poi.PoiType
import java.util.Locale

/**
 * The phone's marker and badge for a POI. It splits the shared [PoiType] where one type covers
 * places a hiker tells apart, such as an unguarded cabin, a guarded refuge and a gîte, without
 * changing the shared classifier the watch also uses.
 */
internal enum class PhoneMapPoiIcon(
    val type: PoiType,
    val assetName: String,
    val label: String,
    val color: Int,
) {
    PEAK(PoiType.PEAK, "peak.svg", "M", rgb(121, 85, 72)),
    WATER(PoiType.WATER, "water.svg", "W", rgb(3, 169, 244)),
    HUT(PoiType.HUT, "hut.svg", "H", rgb(121, 85, 72)),
    SHELTER(PoiType.HUT, "shelter.svg", "A", rgb(230, 74, 25)),
    LODGING(PoiType.HUT, "lodging.svg", "G", rgb(0, 121, 107)),
    BUILDING(PoiType.HUT, "building.svg", "B", rgb(130, 119, 23)),
    CAMP(PoiType.CAMP, "camp.svg", "C", rgb(76, 175, 80)),
    CAVE(PoiType.VIEWPOINT, "cave.svg", "O", rgb(66, 66, 66)),
    DANGER(PoiType.GENERIC, "danger.svg", "!", rgb(211, 47, 47)),
    FOOD(PoiType.FOOD, "food.svg", "F", rgb(255, 152, 0)),
    TOILET(PoiType.TOILET, "toilet.svg", "T", rgb(156, 39, 176)),
    TRANSPORT(PoiType.TRANSPORT, "transport.svg", "R", rgb(3, 169, 244)),
    BIKE(PoiType.BIKE, "bike.svg", "B", rgb(0, 188, 212)),
    VIEWPOINT(PoiType.VIEWPOINT, "viewpoint.svg", "V", rgb(255, 193, 7)),
    CLIMBING(PoiType.VIEWPOINT, "climbing.svg", "K", rgb(142, 36, 170)),
    PARKING(PoiType.PARKING, "parking.svg", "P", rgb(63, 81, 181)),
    SHOP(PoiType.SHOP, "shop.svg", "S", rgb(96, 125, 139)),
    GENERIC(PoiType.GENERIC, "generic.svg", "•", rgb(96, 125, 139)),
    CUSTOM(PoiType.CUSTOM, "custom.svg", "★", rgb(255, 213, 79)),
}

/** The icon a type has when nothing more precise is known. */
internal val PoiType.defaultPhoneMapPoiIcon: PhoneMapPoiIcon
    get() =
        when (this) {
            PoiType.PEAK -> PhoneMapPoiIcon.PEAK
            PoiType.WATER -> PhoneMapPoiIcon.WATER
            PoiType.HUT -> PhoneMapPoiIcon.HUT
            PoiType.CAMP -> PhoneMapPoiIcon.CAMP
            PoiType.FOOD -> PhoneMapPoiIcon.FOOD
            PoiType.TOILET -> PhoneMapPoiIcon.TOILET
            PoiType.TRANSPORT -> PhoneMapPoiIcon.TRANSPORT
            PoiType.BIKE -> PhoneMapPoiIcon.BIKE
            PoiType.VIEWPOINT -> PhoneMapPoiIcon.VIEWPOINT
            PoiType.PARKING -> PhoneMapPoiIcon.PARKING
            PoiType.SHOP -> PhoneMapPoiIcon.SHOP
            PoiType.GENERIC -> PhoneMapPoiIcon.GENERIC
            PoiType.CUSTOM -> PhoneMapPoiIcon.CUSTOM
        }

/**
 * A Refuges.info type (its `<type>` in a Garmin GPX, or a category named after it) decides first,
 * then OSM tags that name a kind of hut or a cave; otherwise the shared type's own icon.
 */
internal fun phoneMapPoiIcon(
    type: PoiType,
    tags: Map<String, String>,
): PhoneMapPoiIcon {
    val refugesType = tags["refuges_info:type"] ?: tags["gpx:type"]
    val tourism = tags["tourism"]?.lowercase(Locale.ROOT)
    val amenity = tags["amenity"]?.lowercase(Locale.ROOT)
    val fromRefuges = refugesType?.let(::refugesInfoTypeIcon)
    return when {
        type == PoiType.CUSTOM -> PhoneMapPoiIcon.CUSTOM
        fromRefuges != null -> fromRefuges
        tourism == "wilderness_hut" || amenity == "shelter" -> PhoneMapPoiIcon.SHELTER
        tourism in LODGING_TOURISM -> PhoneMapPoiIcon.LODGING
        tags["natural"]?.lowercase(Locale.ROOT) == "cave_entrance" -> PhoneMapPoiIcon.CAVE
        type == PoiType.VIEWPOINT && isOsmClimbingSite(tags) -> PhoneMapPoiIcon.CLIMBING
        else -> type.defaultPhoneMapPoiIcon
    }
}

/** A Library category row's icon, from the category's name. */
internal fun phoneMapPoiCategoryIcon(categoryName: String): PhoneMapPoiIcon {
    if (categoryName.trim().equals(OSM_CLIMBING_CATEGORY_NAME, ignoreCase = true)) return PhoneMapPoiIcon.CLIMBING
    val refugesIcon = refugesInfoTypeIcon(categoryName)
    return refugesIcon ?: PoiSemantics.classifyFromCategory(categoryName).defaultPhoneMapPoiIcon
}

/** The point types Refuges.info exports, matched on their French names without accents. */
private fun refugesInfoTypeIcon(text: String): PhoneMapPoiIcon? {
    val normalized =
        text
            .lowercase(Locale.ROOT)
            .replace('’', '\'')
            .replace('é', 'e')
            .replace('è', 'e')
            .replace('ê', 'e')
            .replace('â', 'a')
            .replace('î', 'i')
            .trim()
    return when {
        "cabane non gardee" in normalized || "abri" in normalized -> PhoneMapPoiIcon.SHELTER
        "refuge garde" in normalized -> PhoneMapPoiIcon.HUT
        "gite d'etape" in normalized || normalized == "gite" -> PhoneMapPoiIcon.LODGING
        "batiment en montagne" in normalized -> PhoneMapPoiIcon.BUILDING
        "grotte" in normalized -> PhoneMapPoiIcon.CAVE
        "passage delicat" in normalized -> PhoneMapPoiIcon.DANGER
        "sommet" in normalized -> PhoneMapPoiIcon.PEAK
        "point d'eau" in normalized -> PhoneMapPoiIcon.WATER
        else -> null
    }
}

/** An opaque ARGB colour, kept free of Android so the icon table runs in JVM tests. */
private fun rgb(
    red: Int,
    green: Int,
    blue: Int,
): Int = (0xFF shl 24) or (red shl 16) or (green shl 8) or blue

private val LODGING_TOURISM = setOf("hostel", "guest_house", "hotel", "motel", "apartment", "chalet")
