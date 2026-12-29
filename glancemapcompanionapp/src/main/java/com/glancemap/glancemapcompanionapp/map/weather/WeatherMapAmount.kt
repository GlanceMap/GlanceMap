package com.glancemap.glancemapcompanionapp.map.weather

import com.glancemap.glancemapcompanionapp.weather.WeatherUnits
import com.glancemap.glancemapcompanionapp.weather.weatherRain
import com.glancemap.glancemapcompanionapp.weather.weatherSnow

/**
 * How much falls in an hour, such as "2.4 mm/h": rain as water, snow as the fresh snow it makes. Null when it is dry,
 * and for a storm the forecast gives no rain for.
 */
internal fun WeatherMapCondition.amountText(metric: Boolean = WeatherUnits.isMetric): String? {
    val amount =
        when (kind) {
            WeatherMapKind.RAIN -> weatherRain(millimetersPerHour, 1, metric)
            WeatherMapKind.SNOW -> weatherSnow(millimetersPerHour * SNOW_CENTIMETERS_PER_MILLIMETER, 1, metric)
            WeatherMapKind.STORM ->
                weatherRain(millimetersPerHour, 1, metric).takeIf { millimetersPerHour > WEATHER_MAP_STORM_MIN_RATE }
            null -> null
        }
    return amount?.let { "$it/h" }
}

/** Open-Meteo's own rule: 10 mm of water make 7 cm of snow. */
private const val SNOW_CENTIMETERS_PER_MILLIMETER = 0.7
