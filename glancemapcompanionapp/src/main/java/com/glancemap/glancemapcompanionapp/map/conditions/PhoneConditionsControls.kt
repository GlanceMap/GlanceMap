package com.glancemap.glancemapcompanionapp.map.conditions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PhoneConditionsPicker() {
    Column {
        Text(stringResource(R.string.map_conditions_title), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PhoneConditionsLayer.entries.forEach { layer ->
                val label =
                    when (layer) {
                        PhoneConditionsLayer.NONE -> R.string.map_conditions_off
                        PhoneConditionsLayer.RADAR -> R.string.map_conditions_radar
                        PhoneConditionsLayer.FIRE -> R.string.map_conditions_fire
                    }
                FilterChip(
                    selected = PhoneConditionsState.layer == layer,
                    onClick = { PhoneConditionsState.select(layer) },
                    label = { Text(stringResource(label)) },
                )
            }
        }
    }
}

@Composable
internal fun PhoneConditionsStatus(modifier: Modifier = Modifier) {
    val layer = PhoneConditionsState.layer
    if (layer == PhoneConditionsLayer.NONE) return
    val status =
        when {
            !PhoneConditionsState.supported -> stringResource(R.string.map_conditions_unsupported)
            PhoneConditionsState.online == null -> stringResource(R.string.map_conditions_unavailable)
            PhoneConditionsState.online == false -> stringResource(R.string.map_conditions_offline)
            PhoneConditionsState.tileUrl == null -> stringResource(R.string.map_conditions_unavailable)
            layer == PhoneConditionsLayer.RADAR ->
                PhoneConditionsState.frame?.let {
                    stringResource(
                        R.string.map_conditions_radar_status,
                        phoneConditionsFrameLabel(it, PhoneClockFormat.is24Hour, Locale.getDefault()),
                    )
                } ?: stringResource(R.string.map_conditions_unavailable)
            else -> stringResource(R.string.map_conditions_fire_status, PhoneConditionsState.day.toString())
        }
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)) {
        Text(
            status,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

internal fun phoneConditionsAttribution(): String? = PhoneConditionsState.tileUrl?.let(::phoneConditionsTileAttribution)

internal fun phoneConditionsTileAttribution(url: String): String =
    if (url.startsWith("https://opengeo.ncep.noaa.gov/")) {
        "<a href=\"https://www.weather.gov/\">NOAA / NWS</a>"
    } else {
        "<a href=\"https://nasa-gibs.github.io/gibs-api-docs/\">NASA Global Imagery Browse Services " +
            "(GIBS), Earth Science Data and Information System (ESDIS)</a> " +
            "<a href=\"https://www.earthdata.nasa.gov/data/near-real-time-data/" +
            "about-lance/disclaimer\">Disclaimer</a>"
    }
