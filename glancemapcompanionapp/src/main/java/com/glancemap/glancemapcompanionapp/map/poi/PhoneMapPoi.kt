package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.glancemapcompanionapp.map.tools.icon
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteCategory
import com.glancemap.glancemapcompanionapp.refuges.PoiSqlitePoint
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.poi.PoiDetails
import com.glancemap.trailcore.poi.PoiSemantics
import com.glancemap.trailcore.poi.PoiType
import com.google.gson.JsonParser

/** A renderer-independent phone map POI prepared from one stored phone POI source. */
internal data class PhoneMapPoi(
    val id: String,
    val sourceId: String,
    val location: GeoPoint,
    val type: PoiType,
    val label: String?,
    val details: PoiDetails?,
    /** The marker and Library badge, finer than [type] for kinds of huts, caves and hazards. */
    val icon: PhoneMapPoiIcon = type.defaultPhoneMapPoiIcon,
    val openBetaRoutes: List<String>? = null,
)

/** A canonical companion POI database that the current viewport reader can use. */
internal data class PhoneMapPoiSource(
    val fileName: String,
    val isReadable: Boolean,
    val isEnabled: Boolean = true,
    val poiCount: Int? = null,
    val categories: List<PoiSqliteCategory> = emptyList(),
    val disabledCategoryIds: Set<Int> = emptySet(),
    /** POIs hidden one by one inside shown categories, with the categories each is filed under. */
    val hiddenPois: Map<Long, Set<Int>> = emptyMap(),
    /** POIs shown one by one inside hidden categories, with the categories each is filed under. */
    val shownPois: Map<Long, Set<Int>> = emptyMap(),
)

/** POIs switched one by one against their category, by file: hidden in shown ones, shown in hidden ones. */
internal data class PhoneMapPoiOneByOne(
    val hidden: Map<String, Set<Long>> = emptyMap(),
    val shown: Map<String, Set<Long>> = emptyMap(),
)

internal fun List<PhoneMapPoiSource>.enabledFileNames(): Set<String> =
    asSequence()
        .filter { source -> source.isReadable && source.isEnabled }
        .map(PhoneMapPoiSource::fileName)
        .toSet()

/** Geographic camera bounds passed from either phone map renderer to the shared POI controller. */
internal data class PhoneMapViewport(
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double,
    val zoom: Double,
) {
    init {
        require(minLat.isFinite() && maxLat.isFinite() && minLon.isFinite() && maxLon.isFinite())
        require(zoom.isFinite() && zoom >= 0.0)
        require(minLat <= maxLat && minLon <= maxLon)
    }
}

internal fun PoiSqlitePoint.toPhoneMapPoi(sourceKey: String): PhoneMapPoi? {
    val source = sourceKey.takeIf { it.isNotBlank() }
    val storedId = sourceId
    return if (source != null && storedId != null && hasValidLocation()) {
        val type = PoiSemantics.classify(tags = tags, categoryName = categoryName, rawData = rawData)
        PhoneMapPoi(
            id = "$source#$storedId",
            sourceId = source,
            location = GeoPoint(latitude = lat, longitude = lon),
            type = type,
            label = PoiSemantics.displayName(tags),
            details = phoneMapPoiDetails(tags, categoryName),
            icon = phoneMapPoiIcon(type, tags),
            openBetaRoutes = openBetaRoutes(tags),
        )
    } else {
        null
    }
}

private fun openBetaRoutes(tags: Map<String, String>): List<String>? {
    if (tags["source"] != "OpenBeta (CC0)") return null
    return runCatching {
        JsonParser.parseString(tags["openbeta:routes"] ?: "[]").asJsonArray.map { it.asString }
    }.getOrDefault(emptyList())
}

private fun phoneMapPoiDetails(
    tags: Map<String, String>,
    categoryName: String,
) = PoiSemantics.details(tags = tags, categoryName = categoryName)?.let { details ->
    if (tags["free_flying:site"] == null) return@let details
    val restrictions =
        listOf("access", "free_flying:paragliding", "free_flying:official")
            .mapNotNull { key -> tags[key]?.takeIf(String::isNotBlank)?.let { "$key=$it" } }
    val description = listOfNotNull(details.shortDescription, restrictions.joinToString(" · ").ifBlank { null })
    details.copy(shortDescription = description.joinToString(" · ").ifBlank { null })
}

private fun PoiSqlitePoint.hasValidLocation(): Boolean = lat.isValidLatitude() && lon.isValidLongitude()

private fun Double.isValidLatitude(): Boolean = isFinite() && this in -90.0..90.0

private fun Double.isValidLongitude(): Boolean = isFinite() && this in -180.0..180.0

/** The id stored in the POI file, taken from the `source#id` map id. */
internal fun PhoneMapPoi.storedId(): Long? = id.substringAfterLast('#', "").toLongOrNull()
