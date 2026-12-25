@file:Suppress(
    "CyclomaticComplexMethod",
    "LongMethod",
    "LongParameterList",
    "MaxLineLength",
    "TooManyFunctions",
)

package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.measure.formatPhoneMapMeasuredDistance
import com.glancemap.glancemapcompanionapp.map.overlays.elevationNumber
import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat
import com.glancemap.glancemapcompanionapp.weather.WeatherUnits
import com.glancemap.glancemapcompanionapp.weather.weatherConditionText
import com.glancemap.glancemapcompanionapp.weather.weatherDistance
import com.glancemap.glancemapcompanionapp.weather.weatherHeight
import com.glancemap.glancemapcompanionapp.weather.weatherTemperature
import com.glancemap.glancemapcompanionapp.weather.weatherWind
import java.text.DateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun TripDayWeatherSampleRow(
    sample: TripDayWeatherSampleUi,
    plannedDate: String,
) {
    val textResources = LocalResources.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text =
                if (sample.target.position ==
                    TripDayWeatherSamplePosition.STAY
                ) {
                    sample.target.location.label
                } else {
                    "${textResources.getString(
                        sample.target.position.labelResource(),
                    ).uppercase()} • ${sample.target.distanceFromDayStartMeters.toTripPlanDistance()}"
                },
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelMedium,
        )
        when {
            sample.forecast == null -> {
                Text(
                    text = sample.message ?: textResources.getString(R.string.trip_plan_forecast_unavailable),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            sample.dailyOutlook == null && sample.scheduledOutlook == null -> {
                Text(
                    text =
                        textResources.getString(
                            R.string.trip_plan_no_forecast_is_available_for_value_at,
                            plannedDate,
                        ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            else -> {
                val outlook = sample.dailyOutlook
                sample.scheduledOutlook?.let { scheduled ->
                    Text(
                        text =
                            textResources.getString(
                                R.string.trip_plan_around_value,
                                sample.scheduledTimeIso8601?.toTripWeatherTimeText()
                                    ?: textResources.getString(R.string.trip_plan_planned_time),
                            ),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Text(
                        text = weatherConditionText(textResources, scheduled.weatherCode),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    val scheduledMetrics =
                        listOfNotNull(
                            scheduled.precipitationProbabilityPercent?.let { value ->
                                textResources.getString(R.string.trip_plan_rain_value, value.roundToInt())
                            },
                            scheduled.windGustKilometersPerHour?.let { value ->
                                textResources.getString(R.string.trip_plan_gusts_value, weatherWind(value))
                            },
                            scheduled.visibilityMeters?.let { value ->
                                textResources.getString(
                                    R.string.trip_plan_visibility_value,
                                    weatherDistance(value),
                                )
                            },
                        )
                    if (scheduledMetrics.isNotEmpty()) {
                        Text(
                            text = scheduledMetrics.joinToString("  •  "),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                outlook?.let { daily ->
                    Text(
                        text =
                            if (sample.scheduledOutlook ==
                                null
                            ) {
                                textResources.getString(R.string.trip_plan_daily_outlook)
                            } else {
                                textResources.getString(R.string.trip_plan_day_range)
                            },
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    if (sample.scheduledOutlook == null) {
                        Text(
                            text = weatherConditionText(textResources, daily.weatherCode),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    val dailyMetrics =
                        listOfNotNull(
                            daily.minimumTemperatureCelsius?.let { value ->
                                textResources.getString(
                                    R.string.trip_plan_low_value,
                                    value.toTripWeatherTemperature(),
                                )
                            },
                            daily.maximumTemperatureCelsius?.let { value ->
                                textResources.getString(
                                    R.string.trip_plan_high_value,
                                    value.toTripWeatherTemperature(),
                                )
                            },
                            daily.precipitationProbabilityPercent?.let { value ->
                                textResources.getString(R.string.trip_plan_rain_value, value.roundToInt())
                            },
                            daily.windGustKilometersPerHour?.let { value ->
                                textResources.getString(R.string.trip_plan_gusts_value, weatherWind(value))
                            },
                        )
                    if (dailyMetrics.isNotEmpty()) {
                        Text(
                            text = dailyMetrics.joinToString("  •  "),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                Text(
                    text =
                        textResources.getString(
                            R.string.trip_plan_updated_value,
                            sample.forecast.fetchedAtEpochMillis.toTripWeatherUpdatedText(),
                        ) +
                            textResources.getQuantityString(
                                R.plurals.weather_saved_snapshots,
                                sample.savedSnapshotCount,
                                sample.savedSnapshotCount,
                            ) +
                            when {
                                sample.isStale -> textResources.getString(R.string.trip_plan_cached_unable_to_update)
                                sample.isCached -> textResources.getString(R.string.trip_plan_cached)
                                else -> ""
                            },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

fun TripPlanDayUi.tripPlanTodaySummary(): String = briefing.tripPlanBriefingSummary()

private fun com.glancemap.trailcore.profile.TrailWindow.tripPlanBriefingSummary(): String =
    listOf(
        distanceMeters.toTripPlanDistance(),
        "+${weatherHeight(ascentMeters)}",
        estimatedDurationSeconds.toTripPlanDuration(),
    ).joinToString("  •  ")

/** "850 m" or "12.3 km", or feet and miles. */
internal fun Double.toTripPlanDistance(metric: Boolean = WeatherUnits.isMetric): String =
    when {
        !metric -> formatPhoneMapMeasuredDistance(this, isMetric = false)
        this < 1_000.0 -> "${roundToInt()} m"
        else -> "%.1f km".format(this / 1_000.0)
    }

/** "↑2310 ↓2280 m", or feet; "—" for a height that is not known. */
internal fun climbAndDescent(
    ascentMeters: Double?,
    descentMeters: Double?,
    metric: Boolean = WeatherUnits.isMetric,
): String {
    val ascent = ascentMeters?.let { elevationNumber(it, metric).toString() } ?: "—"
    val descent = descentMeters?.let { elevationNumber(it, metric).toString() } ?: "—"
    return "↑$ascent ↓$descent ${if (metric) "m" else "ft"}"
}

internal fun Double.toTripPlanDuration(): String {
    val totalMinutes = (this / 60.0).roundToInt().coerceAtLeast(0)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours == 0) "$minutes min" else "$hours h ${minutes.toString().padStart(2, '0')} min"
}

/** Metres in the unit a distance is typed in: a kilometre, or a mile. */
internal fun typedDistanceUnitMeters(metric: Boolean = WeatherUnits.isMetric): Double =
    if (metric) {
        1_000.0
    } else {
        1_609.344
    }

/** A distance as text to edit, in kilometres or miles. */
internal fun Double.toTypedDistance(metric: Boolean = WeatherUnits.isMetric): String {
    val distance = this / typedDistanceUnitMeters(metric)
    return "%.2f".format(Locale.ROOT, distance)
}

/** Metres from a distance typed in kilometres or miles; [unchangedMeters] when its text was not edited. */
internal fun typedDistanceMeters(
    text: String,
    unchangedMeters: Double?,
    metric: Boolean = WeatherUnits.isMetric,
): Double? =
    if (unchangedMeters != null && text == unchangedMeters.toTypedDistance(metric)) {
        unchangedMeters
    } else {
        text.replace(',', '.').toDoubleOrNull()?.times(typedDistanceUnitMeters(metric))
    }

private fun String.toTripPlanDate(): LocalDate? = runCatching { LocalDate.parse(this) }.getOrNull()

internal fun String.tripPlanDateLabel(): String? = toTripPlanDate()?.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()))

internal fun Double.toTripWeatherTemperature(): String = weatherTemperature(this, withUnit = true)

internal fun Long.toTripWeatherUpdatedText(): String =
    DateFormat
        .getDateTimeInstance(
            DateFormat.SHORT,
            DateFormat.SHORT,
        ).format(Date(this))

internal fun String.toTripWeatherTimeText(): String =
    runCatching {
        java.time.LocalDateTime
            .parse(this)
            .format(PhoneClockFormat.time)
    }.getOrDefault(this)
