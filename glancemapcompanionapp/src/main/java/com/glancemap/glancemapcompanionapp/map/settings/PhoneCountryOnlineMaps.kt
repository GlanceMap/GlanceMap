package com.glancemap.glancemapcompanionapp.map.settings

import android.content.Context
import android.content.SharedPreferences
import android.telephony.TelephonyManager
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapRegion
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import java.util.Locale

/**
 * The maps to switch on and list first in [country], the most useful one on top. Left out are the Swiss winter map
 * and all regional maps, which wait until the phone is in their region ([addRegionalMapsOnce]). Italy and Australia
 * only have those.
 */
internal fun onlineMapsOfCountry(country: String): List<PhoneOnlineMapSource> =
    when (country.uppercase(Locale.ROOT)) {
        "AT" -> listOf(PhoneOnlineMapSource.BASEMAP_AT, PhoneOnlineMapSource.BASEMAP_AT_ORTHOPHOTO)
        "CH", "LI" ->
            listOf(
                PhoneOnlineMapSource.SWISS_TOPO,
                PhoneOnlineMapSource.SWISS_TOPO_10K,
                PhoneOnlineMapSource.SWISS_IMAGE,
            )
        "CZ" -> listOf(PhoneOnlineMapSource.CUZK_TOPO, PhoneOnlineMapSource.CUZK_ORTHOPHOTO)
        "DE" -> listOf(PhoneOnlineMapSource.BKG_TOPPLUS_OPEN)
        "ES" -> listOf(PhoneOnlineMapSource.IGN_SPAIN_TOPO, PhoneOnlineMapSource.IGN_SPAIN_ORTHOPHOTO)
        // With the overseas departments, whose mobile networks have their own codes.
        "FR", "GF", "GP", "MQ", "RE", "YT" ->
            listOf(
                PhoneOnlineMapSource.PLAN_IGN_V2,
                PhoneOnlineMapSource.IGN_ORTHOPHOTO,
                PhoneOnlineMapSource.IGN_TOPO_1950,
            )
        "JP" -> listOf(PhoneOnlineMapSource.GSI_TOPO, PhoneOnlineMapSource.GSI_ORTHOPHOTO)
        "NO" -> listOf(PhoneOnlineMapSource.KARTVERKET_TOPO)
        "US" -> listOf(PhoneOnlineMapSource.USGS_TOPO, PhoneOnlineMapSource.USGS_IMAGERY)
        else -> emptyList()
    }

/**
 * Switches on the maps of the [country] the phone is in and lists them first, once: from then on the user's own
 * choices stand, also in another country. The map that is open does not change.
 */
internal fun addCountryMapsOnce(
    done: SharedPreferences,
    settings: PhoneMapSettingsPreferences,
    country: String?,
) {
    if (country.isNullOrBlank() || done.getBoolean(KEY_DONE, false)) return
    val maps = onlineMapsOfCountry(country)
    if (maps.isNotEmpty()) {
        val current = settings.load()
        settings.save(current.withMapsOnAndFirst(maps))
    }
    done.edit().putBoolean(KEY_DONE, true).apply()
}

/**
 * Switches on the maps of the [region] the phone is in and lists them first, once per region: from then on the
 * user's own choices stand. Maps that are all on already keep their place in the list. Returns the settings to use
 * from now on, or null when nothing changes. The map that is open does not change.
 */
internal fun addRegionalMapsOnce(
    done: SharedPreferences,
    current: PhoneMapSettings,
    region: PhoneOnlineMapRegion,
): PhoneMapSettings? {
    val key = KEY_REGION_DONE_PREFIX + region.name
    if (done.getBoolean(key, false)) return null
    done.edit().putBoolean(key, true).apply()
    return current
        .takeIf { region.maps.any(it.hiddenOnlineSources::contains) }
        ?.withMapsOnAndFirst(region.maps)
}

private fun PhoneMapSettings.withMapsOnAndFirst(maps: List<PhoneOnlineMapSource>): PhoneMapSettings =
    copy(
        hiddenOnlineSources = hiddenOnlineSources - maps.toSet(),
        onlineSourceOrder = maps + (onlineSourceOrder - maps.toSet()),
    )

internal fun addCountryMapsOnce(
    context: Context,
    settings: PhoneMapSettingsPreferences,
) {
    addCountryMapsOnce(phoneAddedMaps(context), settings, phoneCountry(context))
}

/** Remembers for which country and regions the maps were switched on. */
internal fun phoneAddedMaps(context: Context): SharedPreferences {
    val name = PHONE_COUNTRY_MAPS_PREFERENCES_NAME
    return context.getSharedPreferences(name, Context.MODE_PRIVATE)
}

/**
 * The country of the mobile network around the phone, else of its SIM card, else the phone's region setting. None
 * of these needs a permission, a position or a request.
 */
private fun phoneCountry(context: Context): String? {
    val telephony = context.getSystemService(TelephonyManager::class.java)
    return listOf(telephony?.networkCountryIso, telephony?.simCountryIso, Locale.getDefault().country)
        .firstOrNull { !it.isNullOrBlank() }
}

/** Cleared by the settings reset, which brings the country's and regions' maps back with the other defaults. */
internal const val PHONE_COUNTRY_MAPS_PREFERENCES_NAME = "phone_country_maps"
private const val KEY_DONE = "added"
private const val KEY_REGION_DONE_PREFIX = "added_region_"
