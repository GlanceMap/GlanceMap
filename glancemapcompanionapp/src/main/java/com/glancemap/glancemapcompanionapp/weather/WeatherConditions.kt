package com.glancemap.glancemapcompanionapp.weather

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToInt

/** CAPE from which showers can grow into thunderstorms. */
internal const val WEATHER_STORM_MEDIUM_CAPE = 300.0

/** CAPE from which thunderstorms are likely when something triggers them. */
internal const val WEATHER_STORM_HIGH_CAPE = 1_000.0

/** Day rows mention gusts from this speed. */
internal const val WEATHER_DAY_GUST_NOTE_KMH = 40.0

/** The pressure level is shown only when it is at least this far above the forecast point. */
internal const val WEATHER_UPPER_MIN_GAP_METERS = 300.0

private const val POOR_VISIBILITY_METERS = 1_000.0
private const val MODERATE_VISIBILITY_METERS = 5_000.0
private const val DAY_NOTE_MIN_AMOUNT = 1.0
private const val COMPASS_SECTOR_DEGREES = 45.0

internal enum class WeatherLevel { LOW, MEDIUM, HIGH }

internal enum class WeatherUvLevel { LOW, MODERATE, HIGH, VERY_HIGH, EXTREME }

internal enum class WeatherVisibilityLevel { POOR, MODERATE, GOOD }

internal enum class WeatherCompassPoint { N, NE, E, SE, S, SW, W, NW }

internal val weatherThunderstormCodes = setOf(95, 96, 99)
internal val weatherSnowCodes = setOf(71, 73, 75, 77, 85, 86)
internal val weatherWetCodes =
    setOf(51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82) + weatherSnowCodes + weatherThunderstormCodes

/** A thunderstorm code is always high; otherwise CAPE decides, and no CAPE means unknown. */
internal fun weatherStormRisk(
    capeJoulesPerKilogram: Double?,
    weatherCode: Int?,
): WeatherLevel? =
    when {
        weatherCode in weatherThunderstormCodes -> WeatherLevel.HIGH
        capeJoulesPerKilogram == null || !capeJoulesPerKilogram.isFinite() -> null
        capeJoulesPerKilogram >= WEATHER_STORM_HIGH_CAPE -> WeatherLevel.HIGH
        capeJoulesPerKilogram >= WEATHER_STORM_MEDIUM_CAPE -> WeatherLevel.MEDIUM
        else -> WeatherLevel.LOW
    }

internal fun WeatherHourlyOutlook.stormRisk(): WeatherLevel? = weatherStormRisk(capeJoulesPerKilogram, weatherCode)

/** WHO UV index bands. */
internal fun weatherUvLevel(index: Double?): WeatherUvLevel? {
    val uv = index?.takeIf(Double::isFinite)?.roundToInt() ?: return null
    return when {
        uv < 3 -> WeatherUvLevel.LOW
        uv < 6 -> WeatherUvLevel.MODERATE
        uv < 8 -> WeatherUvLevel.HIGH
        uv < 11 -> WeatherUvLevel.VERY_HIGH
        else -> WeatherUvLevel.EXTREME
    }
}

internal fun weatherVisibilityLevel(meters: Double?): WeatherVisibilityLevel? {
    val visibility = meters?.takeIf(Double::isFinite) ?: return null
    return when {
        visibility < POOR_VISIBILITY_METERS -> WeatherVisibilityLevel.POOR
        visibility < MODERATE_VISIBILITY_METERS -> WeatherVisibilityLevel.MODERATE
        else -> WeatherVisibilityLevel.GOOD
    }
}

/** The 8-point compass sector of a direction in degrees. */
internal fun weatherCompassPoint(degrees: Double?): WeatherCompassPoint? {
    val finite = degrees?.takeIf(Double::isFinite) ?: return null
    val normalized = ((finite % 360.0) + 360.0) % 360.0
    val sector = ((normalized + COMPASS_SECTOR_DEGREES / 2) / COMPASS_SECTOR_DEGREES).toInt() % 8
    return WeatherCompassPoint.entries[sector]
}

/** The elevation the forecast is for: the GPX height when given, otherwise the provider's terrain height. */
internal fun WeatherForecast.placeElevationMeters(): Double? {
    val gpx = location.elevationMeters?.takeIf(Double::isFinite)
    return gpx ?: modelElevationMeters?.takeIf(Double::isFinite)
}

/** The pressure level, only when it is clearly above the place; at or below it adds nothing. */
internal fun WeatherHourlyOutlook.upperAboveOrNull(placeElevationMeters: Double?): WeatherUpperAirOutlook? =
    upper?.takeIf { level ->
        val height = level.heightMeters?.takeIf(Double::isFinite)
        height != null &&
            (placeElevationMeters == null || height >= placeElevationMeters + WEATHER_UPPER_MIN_GAP_METERS)
    }

internal data class WeatherUvPeak(
    val index: Double,
    val timeIso8601: String?,
)

/** The highest UV of a calendar day, from the hourly series. */
internal fun WeatherForecast.uvPeak(date: LocalDate): WeatherUvPeak? =
    timedHours()
        .filter { (time, _) -> time.toLocalDate() == date }
        .mapNotNull { (_, hour) -> hour.uvIndex?.takeIf(Double::isFinite)?.let { WeatherUvPeak(it, hour.timeIso8601) } }
        .maxByOrNull(WeatherUvPeak::index)

/** Sunrise and sunset of a day, and the daylight left at [now] when the sun is up. */
internal data class WeatherDaylight(
    val sunrise: LocalDateTime?,
    val sunset: LocalDateTime?,
    val minutesLeft: Long?,
)

internal fun WeatherForecast.daylight(now: LocalDateTime): WeatherDaylight? {
    val day = daily.firstOrNull { weatherDate(it.date) == now.toLocalDate() } ?: return null
    val sunrise = weatherTime(day.sunriseIso8601)
    val sunset = weatherTime(day.sunsetIso8601)
    val left =
        sunset
            ?.takeIf { now.isBefore(it) && (sunrise == null || !now.isBefore(sunrise)) }
            ?.let { Duration.between(now, it).toMinutes() }
    return WeatherDaylight(sunrise, sunset, left)
}

/** What a day row says next to its temperatures. */
internal data class WeatherDayNote(
    val storm: Boolean,
    val snowCentimeters: Double?,
    val rainMillimeters: Double?,
    val gustKilometersPerHour: Double?,
) {
    val isDry: Boolean get() = !storm && snowCentimeters == null && rainMillimeters == null
}

/** Storm first, then snow, then rain, each only when it matters; gusts are added from 40 km/h. */
internal fun WeatherForecast.dayNote(day: WeatherDailyOutlook): WeatherDayNote {
    val date = weatherDate(day.date)
    val storm =
        day.weatherCode in weatherThunderstormCodes ||
            timedHours().any { (time, hour) ->
                time.toLocalDate() == date && (hour.stormRisk() ?: WeatherLevel.LOW) >= WeatherLevel.MEDIUM
            }
    val snow = day.snowfallCentimeters?.takeIf { it.isFinite() && it >= DAY_NOTE_MIN_AMOUNT }
    return WeatherDayNote(
        storm = storm,
        snowCentimeters = snow.takeUnless { storm },
        rainMillimeters =
            day.precipitationMillimeters
                ?.takeIf { it.isFinite() && it >= DAY_NOTE_MIN_AMOUNT && !storm && snow == null },
        gustKilometersPerHour =
            day.windGustKilometersPerHour?.takeIf { it.isFinite() && it >= WEATHER_DAY_GUST_NOTE_KMH },
    )
}
