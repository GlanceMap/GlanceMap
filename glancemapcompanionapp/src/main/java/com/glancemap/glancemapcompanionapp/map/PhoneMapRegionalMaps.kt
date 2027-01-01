package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.ui.platform.LocalContext
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapRegion
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.settings.addRegionalMapsOnce
import com.glancemap.glancemapcompanionapp.map.settings.phoneAddedMaps
import kotlin.math.roundToInt

/**
 * Switches on the maps of the region around [location], such as Bavaria's, the first time the phone is there. It only
 * uses the position the map already shows: no permission, location request or network request is added.
 */
@Composable
internal fun PhoneMapRegionalMapsEffect(
    location: PhoneMapLocation?,
    settings: MutableState<PhoneMapSettings>,
    preferences: PhoneMapSettingsPreferences,
) {
    val context = LocalContext.current.applicationContext
    // About a kilometre: the borders are rough, so there is no need to look again on every GPS fix.
    val area = location?.let { it.latitude.toHundredths() to it.longitude.toHundredths() }
    LaunchedEffect(area) {
        val region = location?.let { PhoneOnlineMapRegion.at(it.latitude, it.longitude) } ?: return@LaunchedEffect
        addRegionalMapsOnce(phoneAddedMaps(context), settings.value, region)?.let {
            settings.value = preferences.save(it)
        }
    }
}

private fun Double.toHundredths(): Int = (this * 100).roundToInt()
