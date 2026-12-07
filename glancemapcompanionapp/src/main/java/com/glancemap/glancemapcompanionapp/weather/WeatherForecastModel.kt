package com.glancemap.glancemapcompanionapp.weather

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.glancemap.glancemapcompanionapp.R

/**
 * The forecast model chosen in General settings, all served by Open-Meteo. Automatic lets Open-Meteo pick the
 * best model for each place; any other choice is asked for together with Automatic, which fills the hours,
 * days and values the chosen model does not cover (see [mergeOpenMeteoModels]).
 */
internal enum class WeatherForecastModel(
    val storageValue: String,
    /** Open-Meteo's `models` value; null asks for its default selection. */
    val apiModel: String?,
    @StringRes val nameRes: Int,
    /** What the model is best at, shown beside its name in settings. */
    @StringRes val hintRes: Int,
) {
    AUTOMATIC("automatic", null, R.string.weather_model_automatic, R.string.weather_model_automatic_hint),
    ECMWF("ecmwf", "ecmwf_ifs", R.string.weather_model_ecmwf, R.string.weather_model_ecmwf_hint),
    METEO_FRANCE(
        "meteofrance",
        "meteofrance_seamless",
        R.string.weather_model_meteo_france,
        R.string.weather_model_meteo_france_hint,
    ),
    DWD_ICON("dwd_icon", "dwd_icon_seamless", R.string.weather_model_dwd_icon, R.string.weather_model_dwd_icon_hint),
    METEOSWISS(
        "meteoswiss",
        "meteoswiss_icon_seamless",
        R.string.weather_model_meteoswiss,
        R.string.weather_model_meteoswiss_hint,
    ),
    ;

    companion object {
        fun fromStorageValue(
            value: String?,
        ): WeatherForecastModel = entries.firstOrNull { it.storageValue == value } ?: AUTOMATIC

        /** The model a saved forecast was made with; null and unknown values read as Automatic. */
        fun fromApiModel(value: String?): WeatherForecastModel {
            val match = entries.firstOrNull { it.apiModel == value }
            return match ?: AUTOMATIC
        }
    }
}

/** The chosen model, published by General settings like the clock format so providers need no context. */
internal object WeatherForecastModelSelection {
    /** Snapshot state, so screens holding a copy of General settings can follow a change made elsewhere. */
    var current: WeatherForecastModel by mutableStateOf(WeatherForecastModel.AUTOMATIC)
        private set

    fun apply(model: WeatherForecastModel) {
        current = model
    }
}
