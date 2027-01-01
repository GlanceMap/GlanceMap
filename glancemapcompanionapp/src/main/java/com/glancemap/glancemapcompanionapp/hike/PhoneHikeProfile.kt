@file:Suppress("MatchingDeclarationName") // The cursor model belongs beside the profile that shows it.

package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Dehaze
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.weather.WeatherHourlyOutlook
import com.glancemap.glancemapcompanionapp.weather.weatherDistance
import com.glancemap.glancemapcompanionapp.weather.weatherNumber
import com.glancemap.glancemapcompanionapp.weather.weatherRain
import com.glancemap.glancemapcompanionapp.weather.weatherTemperature
import com.glancemap.glancemapcompanionapp.weather.weatherWind
import kotlin.math.roundToInt

/**
 * What the cursor points at: where and when, then the forecast there, or [emptyMessage] without one. [daylightLeft],
 * set only when the hike finishes before sunset, ends the first line when there is room for it.
 */
internal class PhoneHikeCursor(
    val positionLabel: String,
    val forecast: WeatherHourlyOutlook?,
    val emptyMessage: String,
    val daylightLeft: PhoneHikeDaylight? = null,
)

/**
 * The profile graph under its cursor card: the position and forecast at the cursor with the [weather] refresh at the
 * card's right, then [add] beside the card, so neither needs a row of its own and the graph starts higher in the
 * half-open panel.
 */
@Composable
internal fun PhoneHikeProfile(
    inputs: PhoneHikeGraphInputs,
    cursor: PhoneHikeCursor,
    onInspect: (Double) -> Unit,
    weather: @Composable () -> Unit,
    add: @Composable () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f),
        ) {
            Box(Modifier.padding(start = 8.dp, end = 4.dp)) { PhoneHikeCursorLine(cursor, weather) }
        }
        add()
    }
    PhoneHikeGraph(inputs, onInspect)
}

/** Always as high as its tallest content, so the graph does not move under the finger that slides the cursor. */
@Composable
private fun PhoneHikeCursorLine(
    cursor: PhoneHikeCursor,
    trailing: @Composable () -> Unit,
) {
    val forecast = cursor.forecast
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("hike-inspection-weather"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            phoneHikeCondition(forecast?.weatherCode)?.let(::phoneHikeConditionIcon) ?: Icons.Default.Cloud,
            null,
            Modifier.size(22.dp),
            tint = if (forecast == null) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            PositionText(cursor.positionLabel, cursor.daylightLeft?.let { daylightPart(it) })
            if (forecast == null) {
                Text(
                    cursor.emptyMessage,
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = FORECAST_LINE_HEIGHT),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                ForecastText(forecastParts(forecast))
            }
        }
        trailing()
    }
}

/**
 * The position, then the daylight left with the sun icon when the whole line fits; on a narrow line the daylight part
 * is left out rather than the line wrapped or the position cut.
 */
@Composable
private fun PositionText(
    position: String,
    daylight: ForecastPart?,
) {
    val style = MaterialTheme.typography.labelLarge
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val withDaylight =
            daylight
                ?.let { forecastLine(listOf(ForecastPart(position), it), compact = false) }
                ?.takeUnless { (text, placeholders) ->
                    measurer
                        .measure(
                            text,
                            style,
                            maxLines = 1,
                            constraints = Constraints(maxWidth = constraints.maxWidth),
                            placeholders = placeholders,
                        ).hasVisualOverflow
                }
        val icon = Icons.Default.WbTwilight
        val sun = InlineTextContent(FORECAST_ICON) { Icon(icon, null, Modifier.fillMaxSize(), tint = tint) }
        val spokenDaylight = daylight?.description?.takeIf { withDaylight != null }
        val spoken = listOfNotNull(position, spokenDaylight).joinToString(" · ")
        Text(
            withDaylight?.first ?: AnnotatedString(position),
            style = style,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            inlineContent = mapOf(icon.name to sun),
            modifier = Modifier.testTag("hike-inspection-summary").semantics { contentDescription = spoken },
        )
    }
}

/** Daylight left at the finish, as the route numbers under the graph showed it before. */
@Composable
private fun daylightPart(left: PhoneHikeDaylight): ForecastPart {
    val duration = hikeDuration(left.minutes * 60.0)
    return if (left.isEstimated) {
        ForecastPart(
            stringResource(R.string.hike_estimated_short, duration),
            stringResource(R.string.hike_daylight_left_estimated, duration),
            Icons.Default.WbTwilight,
        )
    } else {
        ForecastPart(duration, stringResource(R.string.hike_daylight_left, duration), Icons.Default.WbTwilight)
    }
}

/**
 * One number of the forecast: an icon stands for its word on screen, and a screen reader says [description].
 * [compact] is a shorter text used when the whole forecast does not fit on one line.
 */
private class ForecastPart(
    val text: String,
    val description: String = text,
    val icon: ImageVector? = null,
    val compact: String? = null,
)

/** Always one line: the full forecast when it fits, otherwise its compact form, cut at the end if still too long. */
@Composable
private fun ForecastText(parts: List<ForecastPart>) {
    val spoken = parts.joinToString(" · ") { it.description }
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val style = MaterialTheme.typography.bodySmall.copy(lineHeight = FORECAST_LINE_HEIGHT)
    val icons =
        parts.mapNotNull(ForecastPart::icon).associate { icon ->
            icon.name to InlineTextContent(FORECAST_ICON) { Icon(icon, null, Modifier.fillMaxSize(), tint = color) }
        }
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val full = forecastLine(parts, compact = false)
        val fits =
            !measurer
                .measure(
                    full.first,
                    style,
                    maxLines = 1,
                    constraints = Constraints(maxWidth = constraints.maxWidth),
                    placeholders = full.second,
                ).hasVisualOverflow
        Text(
            (if (fits) full else forecastLine(parts, compact = true)).first,
            style = style,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            inlineContent = icons,
            modifier = Modifier.semantics { contentDescription = spoken },
        )
    }
}

/** The forecast text with its icons, and where those icons sit for measuring. */
private fun forecastLine(
    parts: List<ForecastPart>,
    compact: Boolean,
): Pair<AnnotatedString, List<AnnotatedString.Range<Placeholder>>> {
    val placeholders = mutableListOf<AnnotatedString.Range<Placeholder>>()
    val text =
        buildAnnotatedString {
            parts.forEachIndexed { index, part ->
                if (index > 0) append(" · ")
                part.icon?.let {
                    val start = length
                    appendInlineContent(it.name)
                    placeholders += AnnotatedString.Range(FORECAST_ICON, start, length)
                }
                val shown = if (compact) part.compact ?: part.text else part.text
                // A number stays on the same line as its unit.
                append(shown.replace(' ', NO_BREAK_SPACE))
            }
        }
    return text to placeholders
}

@Composable
private fun forecastParts(forecast: WeatherHourlyOutlook): List<ForecastPart> {
    val temperature =
        listOfNotNull(
            forecast.temperatureCelsius?.let { weatherTemperature(it) },
            forecast.apparentTemperatureCelsius?.let {
                stringResource(R.string.hike_feels_like, weatherTemperature(it))
            },
        )
    return listOfNotNull(
        temperature.takeIf { it.isNotEmpty() }?.let { ForecastPart(it.joinToString(" "), compact = it.first()) },
        rainPart(forecast),
        forecast.windGustKilometersPerHour?.let {
            val gusts = weatherWind(it)
            ForecastPart(gusts, stringResource(R.string.hike_weather_gust_only, gusts), Icons.Default.Air)
        },
        forecast.visibilityMeters?.takeIf { it < LOW_VISIBILITY_METERS }?.let {
            val visibility = weatherDistance(it)
            ForecastPart(
                stringResource(R.string.hike_weather_visibility, visibility),
                stringResource(R.string.hike_weather_visibility_description, visibility),
                Icons.Default.Dehaze,
            )
        },
    )
}

/** The chance of rain, with the amount when some is expected. */
@Composable
private fun rainPart(forecast: WeatherHourlyOutlook): ForecastPart? {
    val probability = forecast.precipitationProbabilityPercent ?: return null
    val amount = forecast.precipitationMillimeters?.takeIf { it > 0.0 }?.let { weatherRain(it, 1) }
    val percent = probability.roundToInt()
    return ForecastPart(
        text = listOfNotNull(weatherNumber(probability, "%"), amount).joinToString(" "),
        description =
            amount?.let { stringResource(R.string.hike_bubble_rain_amount, percent, it) }
                ?: stringResource(R.string.hike_bubble_rain, percent),
        icon = Icons.Default.WaterDrop,
        compact = weatherNumber(probability, "%"),
    )
}

/** Visibility is only worth a mention in the cursor line when it is poor. */
private const val LOW_VISIBILITY_METERS = 5_000.0
private const val NO_BREAK_SPACE = ' '
private val FORECAST_LINE_HEIGHT = 14.sp
private val FORECAST_ICON = Placeholder(13.sp, 12.sp, PlaceholderVerticalAlign.TextCenter)
