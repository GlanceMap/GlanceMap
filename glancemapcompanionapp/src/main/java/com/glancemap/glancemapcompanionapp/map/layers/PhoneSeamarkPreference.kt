package com.glancemap.glancemapcompanionapp.map.layers

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

internal const val PHONE_SEAMARK_TILE_URL = "https://tiles.openseamap.org/seamark/{z}/{x}/{y}.png"
internal const val PHONE_SEAMARK_ATTRIBUTION =
    "<a href=\"https://www.openseamap.org/\">© OpenSeaMap contributors</a> " +
        "(<a href=\"https://creativecommons.org/licenses/by-sa/2.0/\">CC BY-SA 2.0</a>) | " +
        "<a href=\"https://www.openstreetmap.org/copyright\">© OpenStreetMap contributors</a>"

@Stable
internal class PhoneSeamarkPreference private constructor(
    context: Context,
) {
    private val preferences =
        context.applicationContext.getSharedPreferences("phone_seamark_overlay", Context.MODE_PRIVATE)
    var enabled by mutableStateOf(preferences.getBoolean("enabled", false))
        private set

    fun update(value: Boolean) {
        enabled = value
        preferences.edit().putBoolean("enabled", value).apply()
    }

    companion object {
        @Volatile private var instance: PhoneSeamarkPreference? = null

        fun get(context: Context): PhoneSeamarkPreference =
            instance ?: synchronized(this) {
                instance ?: PhoneSeamarkPreference(context).also { instance = it }
            }
    }
}

@Composable
internal fun rememberPhoneSeamarkPreference(): PhoneSeamarkPreference {
    val context = LocalContext.current
    return remember(context) { PhoneSeamarkPreference.get(context) }
}

@Composable
internal fun PhoneSeamarkToggle(available: Boolean) {
    val preference = rememberPhoneSeamarkPreference()
    val label = stringResource(R.string.map_seamark_overlay)
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(
            checked = preference.enabled && available,
            enabled = available,
            onCheckedChange = preference::update,
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

@Composable
internal fun phoneSeamarkAttributions(available: Boolean): List<String> {
    val enabled = rememberPhoneSeamarkPreference().enabled
    return if (available && enabled) listOf(PHONE_SEAMARK_ATTRIBUTION) else emptyList()
}
