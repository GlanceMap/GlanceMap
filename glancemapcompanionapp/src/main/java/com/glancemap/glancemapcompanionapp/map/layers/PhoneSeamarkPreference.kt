package com.glancemap.glancemapcompanionapp.map.layers

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.glancemap.glancemapcompanionapp.map.conditions.PhoneOverlayDiagnostics
import com.glancemap.glancemapcompanionapp.map.conditions.PhoneOverlayKind

internal const val PHONE_SEAMARK_TILE_URL = "https://tiles.openseamap.org/seamark/{z}/{x}/{y}.png"
internal const val PHONE_SEAMARK_ATTRIBUTION =
    "<a href=\"https://www.openseamap.org/\">© OpenSeaMap contributors</a> " +
        "(<a href=\"https://creativecommons.org/licenses/by-sa/2.0/\">CC BY-SA 2.0</a>) | " +
        "<a href=\"https://www.openstreetmap.org/copyright\">© OpenStreetMap contributors</a> | " +
        "Not for navigational use"

/** The saved choice to show sea marks. It is kept while the overlay cannot be shown. */
@Stable
internal class PhoneSeamarkPreference(
    private val preferences: SharedPreferences,
) {
    var enabled by mutableStateOf(preferences.getBoolean("enabled", false))
        private set

    fun update(value: Boolean) {
        if (value != enabled) PhoneOverlayDiagnostics.layer(PhoneOverlayKind.SEAMARKS, on = value)
        enabled = value
        preferences.edit().putBoolean("enabled", value).apply()
    }

    companion object {
        @Volatile private var instance: PhoneSeamarkPreference? = null

        fun get(context: Context): PhoneSeamarkPreference =
            instance ?: synchronized(this) {
                instance ?: PhoneSeamarkPreference(
                    context.applicationContext.getSharedPreferences("phone_seamark_overlay", Context.MODE_PRIVATE),
                ).also { instance = it }
            }
    }
}

@Composable
internal fun rememberPhoneSeamarkPreference(): PhoneSeamarkPreference {
    val context = LocalContext.current
    return remember(context) { PhoneSeamarkPreference.get(context) }
}

@Composable
internal fun phoneSeamarkAttributions(available: Boolean): List<String> {
    val enabled = rememberPhoneSeamarkPreference().enabled
    return if (available && enabled) listOf(PHONE_SEAMARK_ATTRIBUTION) else emptyList()
}
