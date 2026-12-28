package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.glancemapcompanionapp.gpxopen.isPhoneGpxOpenPoiSource
import com.glancemap.glancemapcompanionapp.map.tools.icon
import com.glancemap.glancemapcompanionapp.refuges.POI_FULL_DESCRIPTION_TAG
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteCategory
import com.glancemap.glancemapcompanionapp.refuges.PoiSqlitePoint
import com.glancemap.glancemapcompanionapp.refuges.decodePoiFullDescription
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.poi.PoiDetails
import com.glancemap.trailcore.poi.PoiPlaceCounts
import com.glancemap.trailcore.poi.PoiSemantics
import com.glancemap.trailcore.poi.PoiType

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
    /** The text the card shows: the whole imported text with line breaks, else the short one-line description. */
    val description: String? = details?.shortDescription,
    /** What a climbing or free flying site's OpenStreetMap tags say, for the card. */
    val notes: PhoneMapPoiNotes? = null,
    /** The climbing or free flying category the place was filed under, which its card names first. */
    val activity: PhoneMapPoiActivity? = null,
    /** The Library folders the place is filed under; only known in the Library's lists. */
    val categoryIds: Set<Int>? = null,
)

/** A canonical companion POI database that the current viewport reader can use. */
internal data class PhoneMapPoiSource(
    val fileName: String,
    val isReadable: Boolean,
    val isEnabled: Boolean = true,
    val poiCount: Int? = null,
    val categories: List<PoiSqliteCategory> = emptyList(),
    val disabledCategoryIds: Set<Int> = emptySet(),
    /** POIs for each combination of [categories], so one filed under several is counted once. */
    val places: PoiPlaceCounts = categories.directPlaces(),
    /** The file's own categories that never show, whatever is switched on. */
    val leftOutCategoryIds: Set<Int> = emptySet(),
    /** POIs hidden one by one inside shown categories, with the categories each is filed under. */
    val hiddenPois: Map<Long, Set<Int>> = emptyMap(),
    /** POIs shown one by one inside hidden categories, with the categories each is filed under. */
    val shownPois: Map<Long, Set<Int>> = emptyMap(),
    /** Categories shown from far away (zoom 7 to 10): the saved switches, otherwise the defaults by name. */
    val farCategoryIds: Set<Int> = emptySet(),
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
        val details = PoiSemantics.details(tags = tags, categoryName = categoryName)
        PhoneMapPoi(
            id = "$source#$storedId",
            sourceId = source,
            location = GeoPoint(latitude = lat, longitude = lon),
            type = type,
            label = PoiSemantics.displayName(tags),
            details = details,
            icon = phoneMapPoiIcon(type, tags),
            // Files imported before the full-text tag existed show their one-line description.
            description = decodePoiFullDescription(tags[POI_FULL_DESCRIPTION_TAG]) ?: details?.shortDescription,
            notes = phoneMapPoiNotes(tags),
        ).let { it.copy(activity = phoneMapPoiActivity(categoryName, tags, it.icon)) }
    } else {
        null
    }
}

private fun PoiSqlitePoint.hasValidLocation(): Boolean = lat.isValidLatitude() && lon.isValidLongitude()

private fun Double.isValidLatitude(): Boolean = isFinite() && this in -90.0..90.0

private fun Double.isValidLongitude(): Boolean = isFinite() && this in -180.0..180.0

/**
 * Save copies a point into the user's own POIs. Only points in none of the POI files offer it,
 * such as waypoints of a GPX opened for preview; saving a POI from a file would duplicate it.
 */
internal val PhoneMapPoi.canSaveAsUserPoi: Boolean get() = isPhoneGpxOpenPoiSource(sourceId)

/** The id stored in the POI file, taken from the `source#id` map id. */
internal fun PhoneMapPoi.storedId(): Long? = id.substringAfterLast('#', "").toLongOrNull()
