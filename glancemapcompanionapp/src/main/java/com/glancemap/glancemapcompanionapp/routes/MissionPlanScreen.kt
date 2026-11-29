@file:Suppress(
    "CyclomaticComplexMethod",
    "FunctionNaming",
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
import com.glancemap.glancemapcompanionapp.map.PhoneClockFormat
import com.glancemap.glancemapcompanionapp.weather.weatherConditionText
import com.glancemap.glancemapcompanionapp.weather.weatherDistance
import com.glancemap.glancemapcompanionapp.weather.weatherTemperature
import com.glancemap.glancemapcompanionapp.weather.weatherWind
import java.text.DateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun MissionDayWeatherSampleRow(
    sample: MissionDayWeatherSampleUi,
    plannedDate: String,
) {
    val textResources = LocalResources.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text =
                if (sample.target.position ==
                    MissionDayWeatherSamplePosition.STAY
                ) {
                    sample.target.location.label
                } else {
                    "${textResources.getString(
                        sample.target.position.labelResource(),
                    ).uppercase()} • ${sample.target.distanceFromDayStartMeters.toMissionPlanDistance()}"
                },
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelMedium,
        )
        when {
            sample.forecast == null -> {
                Text(
                    text = sample.message ?: textResources.getString(R.string.mission_plan_forecast_unavailable),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            sample.dailyOutlook == null && sample.scheduledOutlook == null -> {
                Text(
                    text =
                        textResources.getString(
                            R.string.mission_plan_no_forecast_is_available_for_value_at,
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
                                R.string.mission_plan_around_value,
                                sample.scheduledTimeIso8601?.toMissionWeatherTimeText()
                                    ?: textResources.getString(R.string.mission_plan_planned_time),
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
                                textResources.getString(R.string.mission_plan_rain_value, value.roundToInt())
                            },
                            scheduled.windGustKilometersPerHour?.let { value ->
                                textResources.getString(R.string.mission_plan_gusts_value, weatherWind(value))
                            },
                            scheduled.visibilityMeters?.let { value ->
                                textResources.getString(
                                    R.string.mission_plan_visibility_value,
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
                                textResources.getString(R.string.mission_plan_daily_outlook)
                            } else {
                                textResources.getString(R.string.mission_plan_day_range)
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
                                    R.string.mission_plan_low_value,
                                    value.toMissionWeatherTemperature(),
                                )
                            },
                            daily.maximumTemperatureCelsius?.let { value ->
                                textResources.getString(
                                    R.string.mission_plan_high_value,
                                    value.toMissionWeatherTemperature(),
                                )
                            },
                            daily.precipitationProbabilityPercent?.let { value ->
                                textResources.getString(R.string.mission_plan_rain_value, value.roundToInt())
                            },
                            daily.windGustKilometersPerHour?.let { value ->
                                textResources.getString(R.string.mission_plan_gusts_value, weatherWind(value))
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
                            R.string.mission_plan_updated_value,
                            sample.forecast.fetchedAtEpochMillis.toMissionWeatherUpdatedText(),
                        ) +
                            textResources.getQuantityString(
                                R.plurals.weather_saved_snapshots,
                                sample.savedSnapshotCount,
                                sample.savedSnapshotCount,
                            ) +
                            when {
                                sample.isStale -> textResources.getString(R.string.mission_plan_cached_unable_to_update)
                                sample.isCached -> textResources.getString(R.string.mission_plan_cached)
                                else -> ""
                            },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

fun MissionPlanDayUi.missionPlanTodaySummary(): String = briefing.missionPlanBriefingSummary()

private fun com.glancemap.trailcore.profile.TrailWindow.missionPlanBriefingSummary(): String =
    listOf(
        distanceMeters.toMissionPlanDistance(),
        "+${ascentMeters.roundToInt()} m",
        estimatedDurationSeconds.toMissionPlanDuration(),
    ).joinToString("  •  ")

internal fun Double.toMissionPlanDistance(): String =
    if (
        this < 1_000.0
    ) {
        "${roundToInt()} m"
    } else {
        "%.1f km".format(this / 1_000.0)
    }

internal fun Double.toMissionPlanDuration(): String {
    val totalMinutes = (this / 60.0).roundToInt().coerceAtLeast(0)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours == 0) "$minutes min" else "$hours h ${minutes.toString().padStart(2, '0')} min"
}

internal fun Double.toMissionPlanKilometers(): String = "%.2f".format(Locale.ROOT, this / 1_000.0)

private fun String.toMissionPlanDate(): LocalDate? = runCatching { LocalDate.parse(this) }.getOrNull()

internal fun String.missionPlanDateLabel(): String? = toMissionPlanDate()?.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()))

internal fun Double.toMissionWeatherTemperature(): String = weatherTemperature(this, withUnit = true)

internal fun Long.toMissionWeatherUpdatedText(): String =
    DateFormat
        .getDateTimeInstance(
            DateFormat.SHORT,
            DateFormat.SHORT,
        ).format(Date(this))

internal fun String.toMissionWeatherTimeText(): String =
    runCatching {
        java.time.LocalDateTime
            .parse(this)
            .format(PhoneClockFormat.time)
    }.getOrDefault(this)
