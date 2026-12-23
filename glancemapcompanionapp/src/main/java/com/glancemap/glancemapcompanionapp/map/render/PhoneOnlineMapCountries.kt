package com.glancemap.glancemapcompanionapp.map.render

import java.text.Collator
import java.util.Locale

/** The ISO country a national or regional map belongs to; null for a worldwide map. */
internal val PhoneOnlineMapSource.countryCode: String?
    get() =
        when (this) {
            PhoneOnlineMapSource.CYCLOSM,
            PhoneOnlineMapSource.ESRI_WORLD_IMAGERY,
            PhoneOnlineMapSource.OPEN_WATERS_SEAMAP,
            PhoneOnlineMapSource.OPEN_FREE_MAP,
            PhoneOnlineMapSource.OPEN_STREET_MAP,
            PhoneOnlineMapSource.OPEN_TOPO,
            PhoneOnlineMapSource.SATELLITE,
            PhoneOnlineMapSource.TRACESTRACK_TOPO,
            PhoneOnlineMapSource.BKG_TOPPLUS_OPEN,
            -> null
            PhoneOnlineMapSource.NSW_TOPO -> "AU"
            PhoneOnlineMapSource.BASEMAP_AT, PhoneOnlineMapSource.BASEMAP_AT_ORTHOPHOTO -> "AT"
            PhoneOnlineMapSource.CUZK_ORTHOPHOTO, PhoneOnlineMapSource.CUZK_TOPO -> "CZ"
            PhoneOnlineMapSource.IGN_ORTHOPHOTO,
            PhoneOnlineMapSource.IGN_TOPO_1950,
            PhoneOnlineMapSource.PLAN_IGN_V2,
            -> "FR"
            PhoneOnlineMapSource.BAYERN_ORTHOPHOTO, PhoneOnlineMapSource.BAYERN_TOPO -> "DE"
            PhoneOnlineMapSource.PIEDMONT_TOPO, PhoneOnlineMapSource.SOUTH_TYROL_TOPO -> "IT"
            PhoneOnlineMapSource.GSI_ORTHOPHOTO, PhoneOnlineMapSource.GSI_TOPO -> "JP"
            PhoneOnlineMapSource.KARTVERKET_TOPO -> "NO"
            PhoneOnlineMapSource.ICGC_TOPO,
            PhoneOnlineMapSource.IGN_SPAIN_TOPO,
            PhoneOnlineMapSource.IGN_SPAIN_ORTHOPHOTO,
            -> "ES"
            PhoneOnlineMapSource.SWISS_IMAGE,
            PhoneOnlineMapSource.SWISS_TOPO,
            PhoneOnlineMapSource.SWISS_TOPO_10K,
            PhoneOnlineMapSource.SWISS_TOPO_WINTER,
            -> "CH"
            PhoneOnlineMapSource.USGS_IMAGERY, PhoneOnlineMapSource.USGS_TOPO -> "US"
        }

/** The maps of one country, or the worldwide ones when [countryName] is null. */
internal data class PhoneOnlineMapGroup(
    val countryName: String?,
    val sources: List<PhoneOnlineMapSource>,
)

/**
 * Worldwide maps first, then countries in alphabetical order in [locale]; each group keeps the given order. The
 * country whose map leads [sources] goes on top, as it does on the map: that is the user's own country.
 */
internal fun phoneOnlineMapGroups(
    sources: List<PhoneOnlineMapSource>,
    locale: Locale,
): List<PhoneOnlineMapGroup> {
    val collator = Collator.getInstance(locale)
    val leading = sources.firstOrNull()?.countryCode?.let { countryName(it, locale) }
    return sources
        .groupBy { it.countryCode }
        .map { (code, maps) -> PhoneOnlineMapGroup(code?.let { countryName(it, locale) }, maps) }
        .sortedWith(
            compareBy<PhoneOnlineMapGroup> { leading == null || it.countryName != leading }
                .thenBy { it.countryName != null }
                .then { first, second -> collator.compare(first.countryName.orEmpty(), second.countryName.orEmpty()) },
        )
}

private fun countryName(
    code: String,
    locale: Locale,
): String =
    Locale
        .Builder()
        .setRegion(code)
        .build()
        .getDisplayCountry(locale)
