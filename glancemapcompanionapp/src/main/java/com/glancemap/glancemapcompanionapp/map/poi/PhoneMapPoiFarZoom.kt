package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteCategory
import com.glancemap.trailcore.poi.PoiFolder
import com.glancemap.trailcore.poi.PoiSubfolder
import java.text.Normalizer
import java.util.Locale
import kotlin.math.min

/**
 * What the map shows at a zoom: from [PHONE_MAP_POI_NEAR_MIN_ZOOM] every shown POI as before, from
 * [PHONE_MAP_POI_FAR_MIN_ZOOM] only POIs in categories shown from far away plus POIs switched on one by one,
 * and below that none.
 */
internal enum class PhoneMapPoiZoomBand {
    NONE,
    FAR,
    NEAR,
}

internal const val PHONE_MAP_POI_FAR_MIN_ZOOM = 7.0
internal const val PHONE_MAP_POI_NEAR_MIN_ZOOM = 10.0

/** The far-zoom marker cap: fewer markers keep a zoomed-out map readable and its queries quick. */
internal const val PHONE_MAP_POI_FAR_RESULT_LIMIT = 60

internal fun phoneMapPoiZoomBand(zoom: Double): PhoneMapPoiZoomBand =
    when {
        zoom >= PHONE_MAP_POI_NEAR_MIN_ZOOM -> PhoneMapPoiZoomBand.NEAR
        zoom >= PHONE_MAP_POI_FAR_MIN_ZOOM -> PhoneMapPoiZoomBand.FAR
        else -> PhoneMapPoiZoomBand.NONE
    }

internal fun PhoneMapPoiZoomBand.resultLimit(requested: Int): Int =
    when (this) {
        PhoneMapPoiZoomBand.NONE -> 0
        PhoneMapPoiZoomBand.FAR -> min(requested, PHONE_MAP_POI_FAR_RESULT_LIMIT)
        PhoneMapPoiZoomBand.NEAR -> requested
    }

/**
 * What the map's viewport query reads, by file; [farCategoryIds] only matters at far zoom. The ids are those in
 * the file, not of the shared folders the Library lists.
 */
internal data class PhoneMapPoiViewportFilter(
    /** `null` reads every file. */
    val enabledSourceFileNames: Set<String>? = null,
    val disabledCategoryIds: Map<String, Set<Int>> = emptyMap(),
    val oneByOne: PhoneMapPoiOneByOne = PhoneMapPoiOneByOne(),
    val farCategoryIds: Map<String, Set<Int>> = emptyMap(),
)

/**
 * One file's viewport filter: hidden categories, POIs switched one by one against them and, at far zoom,
 * the only categories read ([requiredCategoryIds]; `null` reads every shown category).
 */
internal data class PhoneMapPoiSourceFilter(
    val excludedCategoryIds: Set<Int>,
    val hidden: Set<Long>,
    val shown: Set<Long>,
    val requiredCategoryIds: Set<Int>? = null,
)

/**
 * [fileName]'s filter in [band], or `null` when it has nothing to show there. At far zoom a file shows its
 * far categories that are not hidden and its POIs switched on one by one; POIs hidden one by one stay hidden.
 */
internal fun PhoneMapPoiViewportFilter.sourceFilter(
    fileName: String,
    band: PhoneMapPoiZoomBand,
): PhoneMapPoiSourceFilter? {
    val excluded = disabledCategoryIds[fileName].orEmpty()
    val hidden = oneByOne.hidden[fileName].orEmpty()
    val shown = oneByOne.shown[fileName].orEmpty()
    return when (band) {
        PhoneMapPoiZoomBand.NONE -> null
        PhoneMapPoiZoomBand.NEAR -> PhoneMapPoiSourceFilter(excluded, hidden, shown)
        PhoneMapPoiZoomBand.FAR -> {
            val far = farCategoryIds[fileName].orEmpty() - excluded
            // The far categories left are all switched on, so there is nothing more to leave out.
            if (far.isEmpty() && shown.isEmpty()) null else PhoneMapPoiSourceFilter(emptySet(), hidden, shown, far)
        }
    }
}

/**
 * The categories of a file shown from far away: the user's choice where there is one, otherwise huts,
 * refuges, shelters and summits by name, also for sub-categories of such a category. The shared folders have a
 * fixed list instead, as "Huts and camping" is also the parent of campsites and hotels.
 */
internal fun phoneMapPoiFarCategoryIds(
    categories: List<PoiSqliteCategory>,
    forcedOn: Set<Int>,
    forcedOff: Set<Int>,
): Set<Int> {
    val byId = categories.associateBy(PoiSqliteCategory::id)
    val defaults = mutableMapOf<Int, Boolean>()

    fun isDefaultFar(category: PoiSqliteCategory): Boolean =
        defaults.getOrPut(category.id) {
            // Seeded before the walk up, so a malformed parent loop ends instead of recursing.
            defaults[category.id] = false
            val subfolder = PoiSubfolder.ofId(category.id)
            when {
                subfolder != null -> subfolder in FAR_SUBFOLDERS
                PoiFolder.ofId(category.id) != null -> false
                isDefaultFarPoiCategoryName(category.name) -> true
                else -> category.parentId?.let(byId::get)?.let(::isDefaultFar) == true
            }
        }
    return categories
        .filter { it.id in forcedOn || (it.id !in forcedOff && isDefaultFar(it)) }
        .mapTo(mutableSetOf(), PoiSqliteCategory::id)
}

/**
 * Hut, refuge, shelter and summit categories as the phone's importers and common POI files name them: the
 * OpenStreetMap import's "Alpine Huts" and "Peaks", Refuges.info types such as "cabane non gardée", "refuge
 * gardé" and "sommet", Mapsforge tags such as `wilderness_hut` or `peak`, and their usual translations.
 * Words are matched from their start, so "Huts" matches but "Shutters" does not.
 */
internal fun isDefaultFarPoiCategoryName(name: String): Boolean {
    val words = normalizedCategoryWords(name)
    return words.any { word -> FAR_CATEGORY_WORD_PREFIXES.any(word::startsWith) } ||
        words.any { word -> FAR_CATEGORY_WORD_ENDINGS.any(word::endsWith) }
}

private fun normalizedCategoryWords(name: String): List<String> =
    Normalizer
        .normalize(name, Normalizer.Form.NFD)
        .replace(COMBINING_MARKS, "")
        .lowercase(Locale.ROOT)
        .split(NON_LETTERS)
        .filter(String::isNotBlank)

private val FAR_SUBFOLDERS =
    setOf(PoiSubfolder.ALPINE_HUTS, PoiSubfolder.WILDERNESS_HUTS, PoiSubfolder.SHELTERS, PoiSubfolder.PEAKS)

private val COMBINING_MARKS = Regex("\\p{Mn}+")
private val NON_LETTERS = Regex("[^\\p{L}]+")

private val FAR_CATEGORY_WORD_PREFIXES =
    listOf(
        "hut",
        "refug",
        "rifugi",
        "shelter",
        "cabane",
        "abri",
        "bivouac",
        "bivacc",
        "biwak",
        "schronisk",
        "peak",
        "summit",
        "sommet",
        "gipfel",
        "volcano",
        "szczyt",
    )

/** Compound words such as "Berghütte" or "Almhütten", matched at the end so "Shutters" stays out. */
private val FAR_CATEGORY_WORD_ENDINGS = listOf("hutte", "hutten")
