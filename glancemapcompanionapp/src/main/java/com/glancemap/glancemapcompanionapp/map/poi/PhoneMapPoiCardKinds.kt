package com.glancemap.glancemapcompanionapp.map.poi

import androidx.annotation.StringRes
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.refuges.OSM_CLIMBING_CATEGORY_NAME
import com.glancemap.glancemapcompanionapp.refuges.OSM_FREE_FLYING_LANDING_CATEGORY_NAME
import com.glancemap.glancemapcompanionapp.refuges.OSM_FREE_FLYING_TAKEOFF_CATEGORY_NAME
import com.glancemap.trailcore.poi.PoiType
import java.util.Locale

/** The activity categories the OSM download files a place under, which say more than its OSM type. */
internal enum class PhoneMapPoiActivity(
    val categoryName: String,
    @param:StringRes val label: Int,
) {
    CLIMBING(OSM_CLIMBING_CATEGORY_NAME, R.string.refuges_osm_category_climbing),
    FREE_FLYING_TAKEOFF(OSM_FREE_FLYING_TAKEOFF_CATEGORY_NAME, R.string.refuges_osm_category_free_flying_takeoff),
    FREE_FLYING_LANDING(OSM_FREE_FLYING_LANDING_CATEGORY_NAME, R.string.refuges_osm_category_free_flying_landing),
}

/** What a POI card names a place by, before anything else about it. */
internal data class PhoneMapPoiCardKinds(
    /** Shown first when the place was filed under an activity category. */
    val activity: PhoneMapPoiActivity?,
    /** The OSM type, such as Viewpoint, unless an activity makes it say nothing more. */
    val type: PoiType?,
    /** The file's own category name, shown as it is stored. */
    val category: String?,
)

/** The file's category first, then a free flying site's OpenStreetMap tag, then the climbing marker. */
internal fun phoneMapPoiActivity(
    categoryName: String,
    tags: Map<String, String>,
    icon: PhoneMapPoiIcon,
): PhoneMapPoiActivity? =
    PhoneMapPoiActivity.entries.firstOrNull { it.categoryName.equals(categoryName.trim(), ignoreCase = true) }
        ?: when (tags["free_flying:site"]?.trim()?.lowercase(Locale.ROOT)) {
            "takeoff" -> PhoneMapPoiActivity.FREE_FLYING_TAKEOFF
            "landing" -> PhoneMapPoiActivity.FREE_FLYING_LANDING
            else -> PhoneMapPoiActivity.CLIMBING.takeIf { icon == PhoneMapPoiIcon.CLIMBING }
        }

/**
 * A free-flying takeoff is often also tagged as a viewpoint, which the shared classification files it under, so the
 * card led with "Viewpoint". The activity category the download chose now comes first. A climbing site's type is
 * only the viewpoint bucket climbing is drawn in, so it is not shown.
 */
internal fun PhoneMapPoi.cardKinds(): PhoneMapPoiCardKinds =
    when (activity) {
        null -> PhoneMapPoiCardKinds(null, type, details?.typeLabel?.trim())
        PhoneMapPoiActivity.CLIMBING -> PhoneMapPoiCardKinds(activity, null, null)
        else -> PhoneMapPoiCardKinds(activity, type.takeUnless { it == PoiType.GENERIC }, null)
    }

/** The words of a POI card: its name, what it is, and its facts such as the elevation. */
internal data class PhoneMapPoiCardTexts(
    val title: String,
    val kinds: String,
    /** On a line of its own, which wraps, so the elevation is never cut off behind the kinds. */
    val facts: String?,
)
