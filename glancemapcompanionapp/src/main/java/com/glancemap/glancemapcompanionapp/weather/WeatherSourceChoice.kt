package com.glancemap.glancemapcompanionapp.weather

import android.content.Context

/** The last place source the user picked on the Weather page; Map and Search keep their place. */
internal data class WeatherSourceChoice(
    val source: WeatherSource,
    val location: WeatherForecastLocation? = null,
)

/** What the Weather page opens on when it has nothing to show, such as after the app restarted. */
internal sealed interface WeatherStartup {
    data object Here : WeatherStartup

    data class Place(
        val location: WeatherForecastLocation,
        val source: WeatherSource,
    ) : WeatherStartup

    data class Saved(
        val forecast: WeatherForecast,
    ) : WeatherStartup

    data object Nothing : WeatherStartup
}

/** The remembered source wins; without one, the newest saved forecast opens as before. */
internal fun weatherStartup(
    remembered: WeatherSourceChoice?,
    newestSaved: WeatherForecast?,
): WeatherStartup {
    val location = remembered?.location
    return when {
        remembered?.source == WeatherSource.HERE -> WeatherStartup.Here
        remembered != null && location != null -> WeatherStartup.Place(location, remembered.source)
        newestSaved != null -> WeatherStartup.Saved(newestSaved)
        else -> WeatherStartup.Nothing
    }
}

private const val KEY_SOURCE = "source"
private const val KEY_LATITUDE = "latitude"
private const val KEY_LONGITUDE = "longitude"
private const val KEY_LABEL = "label"

/** Flat string values for preferences; Here keeps no place, so it never stores a position. */
internal fun WeatherSourceChoice.encode(): Map<String, String> =
    buildMap {
        put(KEY_SOURCE, source.name)
        val place = location?.takeIf { source != WeatherSource.HERE } ?: return@buildMap
        put(KEY_LATITUDE, place.latitude.toString())
        put(KEY_LONGITUDE, place.longitude.toString())
        put(KEY_LABEL, place.label)
    }

/** `null` for nothing saved, an unknown source, or a Map/Search choice without a usable place. */
internal fun decodeWeatherSourceChoice(values: Map<String, String?>): WeatherSourceChoice? {
    val source = WeatherSource.entries.firstOrNull { it.name == values[KEY_SOURCE] }
    val latitude = values[KEY_LATITUDE]?.toDoubleOrNull()?.takeIf { it.isFinite() && it in -90.0..90.0 }
    val longitude = values[KEY_LONGITUDE]?.toDoubleOrNull()?.takeIf { it.isFinite() && it in -180.0..180.0 }
    val label = values[KEY_LABEL]?.takeIf(String::isNotBlank)
    val place =
        if (latitude != null && longitude != null && label != null) {
            WeatherForecastLocation(latitude, longitude, null, label)
        } else {
            null
        }
    return when {
        source == WeatherSource.HERE -> WeatherSourceChoice(source)
        source != null && place != null -> WeatherSourceChoice(source, place)
        else -> null
    }
}

internal class WeatherSourcePreferences(
    context: Context,
) {
    private val preferences = context.getSharedPreferences("weather_source", Context.MODE_PRIVATE)

    fun load(): WeatherSourceChoice? =
        decodeWeatherSourceChoice(
            listOf(KEY_SOURCE, KEY_LATITUDE, KEY_LONGITUDE, KEY_LABEL).associateWith {
                preferences.getString(it, null)
            },
        )

    /** The freezing-level line on the Activity graph; off by default. */
    var freezingLevelOnGraphs: Boolean
        get() = preferences.getBoolean(KEY_FREEZING_LEVEL, false)
        set(value) = preferences.edit().putBoolean(KEY_FREEZING_LEVEL, value).apply()

    fun save(choice: WeatherSourceChoice) {
        val editor = preferences.edit()
        listOf(KEY_SOURCE, KEY_LATITUDE, KEY_LONGITUDE, KEY_LABEL).forEach(editor::remove)
        choice.encode().forEach { (key, value) -> editor.putString(key, value) }
        editor.apply()
    }
}

private const val KEY_FREEZING_LEVEL = "freezing_level_on_graphs"
