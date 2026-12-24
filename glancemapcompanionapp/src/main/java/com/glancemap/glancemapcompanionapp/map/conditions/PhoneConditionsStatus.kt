package com.glancemap.glancemapcompanionapp.map.conditions

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** One short line over the map about the chosen live overlay; a tap opens the details. */
@Composable
internal fun PhoneConditionsStatus(modifier: Modifier = Modifier) {
    val layer = PhoneConditionsState.layer
    if (layer == PhoneConditionsLayer.NONE) return
    var detailsOpen by rememberSaveable { mutableStateOf(false) }
    Surface(
        onClick = { detailsOpen = true },
        modifier = modifier.testTag("map-conditions-status"),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
    ) {
        Text(
            conditionsStatusLine(layer, PhoneConditionsState.image, PhoneConditionsState.issue),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
        )
    }
    if (detailsOpen) PhoneConditionsDetails(layer) { detailsOpen = false }
}

@Composable
private fun conditionsStatusLine(
    layer: PhoneConditionsLayer,
    image: PhoneConditionsImage?,
    issue: PhoneConditionsIssue?,
): String {
    val frame = image?.frame
    val day = image?.day
    return when {
        issue != null -> stringResource(issue.lineFor(layer), stringResource(layer.label))
        frame != null -> stringResource(image.frameLine, conditionsFrameTime(frame))
        day != null -> stringResource(image.dayLine, conditionsDayLabel(day))
        else -> stringResource(PhoneConditionsIssue.LOADING.lineFor(layer), stringResource(layer.label))
    }
}

@Composable
private fun PhoneConditionsDetails(
    layer: PhoneConditionsLayer,
    onDismiss: () -> Unit,
) {
    val image = PhoneConditionsState.image
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(layer.label)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PhoneConditionsState.issue?.let { Text(stringResource(it.lineFor(layer), stringResource(layer.label))) }
                image?.frame?.let {
                    Text(stringResource(R.string.map_conditions_radar_time, conditionsFrameTime(it)))
                }
                image?.day?.let {
                    Text(stringResource(image.dayDetail, conditionsDayLabel(it)))
                }
                Text(stringResource(layer.source(PhoneConditionsState.radarRegion)))
                Text(stringResource(layer.limits))
                Text(stringResource(R.string.map_conditions_where))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_close)) } },
        dismissButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    PhoneConditionsState.select(PhoneConditionsLayer.NONE)
                },
            ) { Text(stringResource(R.string.map_conditions_turn_off)) }
        },
    )
}

@get:StringRes
internal val PhoneConditionsLayer.label: Int
    get() =
        when (this) {
            PhoneConditionsLayer.RADAR -> R.string.map_conditions_radar
            PhoneConditionsLayer.LIGHTNING -> R.string.map_conditions_lightning
            PhoneConditionsLayer.SNOW -> R.string.map_conditions_snow
            PhoneConditionsLayer.NONE, PhoneConditionsLayer.HOTSPOTS -> R.string.map_conditions_hotspots
        }

/** Who saw it, how, and where. */
@StringRes
private fun PhoneConditionsLayer.source(radarRegion: PhoneRadarRegion?): Int =
    when {
        this == PhoneConditionsLayer.LIGHTNING -> R.string.map_conditions_lightning_source
        this == PhoneConditionsLayer.SNOW -> R.string.map_conditions_snow_source
        this != PhoneConditionsLayer.RADAR -> R.string.map_conditions_hotspots_source
        radarRegion == PhoneRadarRegion.US -> R.string.map_conditions_radar_source
        else -> R.string.map_conditions_radar_source_europe
    }

/** What the image cannot tell. */
@get:StringRes
private val PhoneConditionsLayer.limits: Int
    get() =
        when (this) {
            PhoneConditionsLayer.RADAR -> R.string.map_conditions_radar_warning
            PhoneConditionsLayer.LIGHTNING -> R.string.map_conditions_lightning_warning
            PhoneConditionsLayer.SNOW -> R.string.map_conditions_snow_warning
            PhoneConditionsLayer.NONE, PhoneConditionsLayer.HOTSPOTS -> R.string.map_conditions_hotspots_warning
        }

@get:StringRes
private val PhoneConditionsImage.frameLine: Int
    get() =
        when {
            layer == PhoneConditionsLayer.LIGHTNING -> R.string.map_conditions_lightning_line
            region == PhoneRadarRegion.EUROPE -> R.string.map_conditions_radar_line_europe
            else -> R.string.map_conditions_radar_line
        }

@get:StringRes
private val PhoneConditionsImage.dayLine: Int
    get() =
        when (layer) {
            PhoneConditionsLayer.SNOW -> R.string.map_conditions_snow_line
            else -> R.string.map_conditions_hotspots_line
        }

@get:StringRes
private val PhoneConditionsImage.dayDetail: Int
    get() =
        when (layer) {
            PhoneConditionsLayer.SNOW -> R.string.map_conditions_snow_day
            else -> R.string.map_conditions_hotspots_day
        }

@StringRes
private fun PhoneConditionsIssue.lineFor(layer: PhoneConditionsLayer): Int =
    if (this == PhoneConditionsIssue.OUTSIDE_COVERAGE && layer == PhoneConditionsLayer.LIGHTNING) {
        R.string.map_conditions_lightning_line_coverage
    } else {
        line
    }

@get:StringRes
private val PhoneConditionsIssue.line: Int
    get() =
        when (this) {
            PhoneConditionsIssue.MAP_UNSUPPORTED -> R.string.map_conditions_line_map
            PhoneConditionsIssue.NO_INTERNET -> R.string.map_conditions_line_offline
            PhoneConditionsIssue.COVERED -> R.string.map_conditions_line_covered
            PhoneConditionsIssue.OUTSIDE_COVERAGE -> R.string.map_conditions_line_coverage
            PhoneConditionsIssue.LOADING -> R.string.map_conditions_line_loading
            PhoneConditionsIssue.UNAVAILABLE -> R.string.map_conditions_line_unavailable
        }

/** The image time on the phone's own clock, in the user's 12- or 24-hour style. */
internal fun conditionsFrameTime(
    frame: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
    format: DateTimeFormatter = PhoneClockFormat.time,
): String = format.format(frame.atZone(zone))

/** The provider's UTC day as it is: converting it to local time could name another day. */
private fun conditionsDayLabel(day: LocalDate): String {
    val format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    return format.format(day)
}

internal fun phoneConditionsAttribution(): String? {
    val image = PhoneConditionsState.image
    return image?.let(::phoneConditionsAttribution)
}

internal fun phoneConditionsAttribution(image: PhoneConditionsImage): String =
    when {
        image.region == PhoneRadarRegion.EUROPE ->
            "<a href=\"https://www.eumetnet.eu/\">EUMETNET OPERA</a> " +
                "<a href=\"https://creativecommons.org/licenses/by/4.0/\">CC BY 4.0</a>"
        // The words the EUMETSAT data policy asks for, with the year of the image.
        image.layer == PhoneConditionsLayer.LIGHTNING ->
            "<a href=\"https://www.eumetsat.int/\">EUMETSAT Meteosat product " +
                "${image.frame?.atZone(ZoneOffset.UTC)?.year}</a> " +
                "<a href=\"https://creativecommons.org/licenses/by/4.0/\">CC BY 4.0</a>"
        image.layer == PhoneConditionsLayer.RADAR -> "<a href=\"https://www.weather.gov/\">NOAA / NWS</a>"
        // The full names NASA asks for are in the details; here they would cover the scale bar.
        else ->
            "<a href=\"https://nasa-gibs.github.io/gibs-api-docs/\">NASA GIBS / ESDIS</a> " +
                "<a href=\"https://www.earthdata.nasa.gov/data/near-real-time-data/" +
                "about-lance/disclaimer\">Disclaimer</a>"
    }
