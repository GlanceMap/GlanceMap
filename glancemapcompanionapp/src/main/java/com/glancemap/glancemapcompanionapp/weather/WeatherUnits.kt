package com.glancemap.glancemapcompanionapp.weather

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.roundToLong

/**
 * The General settings units, published like the clock format so every weather, Trips and Library text follows
 * them without threading a flag through each screen. Forecasts stay metric; only the shown text is converted, and
 * weather warnings keep comparing metric values.
 */
internal object WeatherUnits {
    var isMetric by mutableStateOf(true)
        private set

    fun apply(metric: Boolean) {
        isMetric = metric
    }
}

/** "12°" (or "54°" in imperial); [withUnit] adds C or F where the scale is not obvious. */
internal fun weatherTemperature(
    celsius: Double?,
    withUnit: Boolean = false,
    metric: Boolean = WeatherUnits.isMetric,
): String {
    val value = celsius?.let { weatherTemperatureDegrees(it, metric) }
    val suffix =
        when {
            !withUnit -> "°"
            metric -> "°C"
            else -> "°F"
        }
    return weatherNumber(value, suffix)
}

/** The temperature number alone ("12"), for ranges such as "10–14°". */
internal fun weatherTemperatureNumber(
    celsius: Double?,
    metric: Boolean = WeatherUnits.isMetric,
): String = weatherNumber(celsius?.let { weatherTemperatureDegrees(it, metric) }, "")

/** "4–12°C" or "39–54°F". */
internal fun weatherTemperatureRange(
    lowCelsius: Double,
    highCelsius: Double,
    metric: Boolean = WeatherUnits.isMetric,
): String = weatherTemperatureNumber(lowCelsius, metric) + "–" + weatherTemperature(highCelsius, true, metric)

/** Whole degrees in the shown scale, for texts whose number is formatted by a string resource. */
internal fun weatherTemperatureDegrees(
    celsius: Double,
    metric: Boolean = WeatherUnits.isMetric,
): Double = if (metric) celsius else celsius * FAHRENHEIT_PER_CELSIUS + FAHRENHEIT_OFFSET

/** "13 km/h" or "8 mph"; without [withUnit] just the number, as in the hourly tiles. */
internal fun weatherWind(
    kilometersPerHour: Double?,
    withUnit: Boolean = true,
    metric: Boolean = WeatherUnits.isMetric,
): String {
    val value = kilometersPerHour?.let { if (metric) it else it / KILOMETERS_PER_MILE }
    val suffix =
        when {
            !withUnit -> ""
            metric -> " km/h"
            else -> " mph"
        }
    return weatherNumber(value, suffix)
}

/** Rain in millimetres, or inches with two decimals. */
internal fun weatherRain(
    millimeters: Double?,
    decimals: Int = 0,
    metric: Boolean = WeatherUnits.isMetric,
): String =
    if (metric) {
        weatherNumber(millimeters, " mm", decimals)
    } else {
        weatherNumber(millimeters?.div(MILLIMETERS_PER_INCH), " in", 2)
    }

/** Fresh snow in centimetres, or inches with one decimal. */
internal fun weatherSnow(
    centimeters: Double?,
    decimals: Int = 0,
    metric: Boolean = WeatherUnits.isMetric,
): String =
    if (metric) {
        weatherNumber(centimeters, " cm", decimals)
    } else {
        weatherNumber(centimeters?.div(CENTIMETERS_PER_INCH), " in", 1)
    }

/** A height such as the freezing level or a point's elevation, in metres or feet; [roundTo] rounds the shown value. */
internal fun weatherHeight(
    meters: Double?,
    roundTo: Double = 1.0,
    metric: Boolean = WeatherUnits.isMetric,
): String {
    val value = if (metric) meters else meters?.times(FEET_PER_METER)
    return weatherNumber(value?.let { (it / roundTo).roundToLong() * roundTo }, if (metric) " m" else " ft")
}

/** Visibility in kilometres or miles, with a decimal below ten. */
internal fun weatherDistance(
    meters: Double,
    metric: Boolean = WeatherUnits.isMetric,
): String {
    val value = if (metric) meters / METERS_PER_KILOMETER else meters / METERS_PER_MILE
    return weatherNumber(value, if (metric) " km" else " mi", if (value < 10.0) 1 else 0)
}

/** Snow depth in centimetres below one metre, then in metres; inches below a yard, then feet. */
internal fun weatherSnowDepth(
    meters: Double,
    metric: Boolean = WeatherUnits.isMetric,
): String {
    val inches = meters * CENTIMETERS_PER_METER / CENTIMETERS_PER_INCH
    return when {
        metric && meters < 1.0 -> weatherNumber(meters * CENTIMETERS_PER_METER, " cm")
        metric -> weatherNumber(meters, " m", 1)
        inches < INCHES_PER_YARD -> weatherNumber(inches, " in")
        else -> weatherNumber(meters * FEET_PER_METER, " ft")
    }
}

internal const val METERS_PER_KILOMETER = 1000.0
private const val FAHRENHEIT_PER_CELSIUS = 1.8
private const val FAHRENHEIT_OFFSET = 32.0
private const val KILOMETERS_PER_MILE = 1.609344
private const val METERS_PER_MILE = 1609.344
private const val MILLIMETERS_PER_INCH = 25.4
private const val CENTIMETERS_PER_INCH = 2.54
private const val CENTIMETERS_PER_METER = 100.0
private const val FEET_PER_METER = 3.28084
private const val INCHES_PER_YARD = 36.0
