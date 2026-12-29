package com.glancemap.glancemapcompanionapp.map.weather

import com.glancemap.glancemapcompanionapp.weather.weatherDiagnosticReason
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the map should show weather for. */
internal data class WeatherMapTarget(
    /** The route, or the place on the map: a saved forecast must cover all of it. */
    val bounds: WeatherMapArea,
    val startEpochSeconds: Long,
    val endEpochSeconds: Long,
    /** What the map shows around a place, which sizes a new forecast; null around a walk. */
    val view: WeatherMapSpan? = null,
)

internal enum class WeatherMapFailure {
    /** No reply; a saved forecast may still show. */
    UNAVAILABLE,

    /** The planned day is further ahead than forecasts go. */
    TOO_FAR_AHEAD,

    /** Near a pole or the 180° meridian. */
    AREA,
}

internal data class WeatherMapUiState(
    val forecast: WeatherMapForecast? = null,
    val loading: Boolean = false,
    val failure: WeatherMapFailure? = null,
    /** The moment chosen with the slider; null follows the activity, or now. */
    val pickedEpochSeconds: Long? = null,
)

/**
 * Loads the weather drawn on the map: a forecast already saved on the phone first, then a new one when that is old or
 * does not reach. It asks the network only when [show] or [refresh] is called for something the user did, never on a
 * timer.
 */
internal class WeatherMapController(
    private val scope: CoroutineScope,
    private val provider: WeatherMapProvider,
    private val store: WeatherMapForecastStore,
    private val nowEpochMillis: () -> Long = System::currentTimeMillis,
    private val log: (String) -> Unit = {},
) {
    private val mutableState = MutableStateFlow(WeatherMapUiState())
    val state = mutableState.asStateFlow()
    private var job: Job? = null

    /** Shows [target], reusing what is loaded or saved while it is fresh. */
    fun show(target: WeatherMapTarget) {
        val shown = state.value.forecast
        val usable = shown?.takeIf { it.reaches(target.bounds, target.startEpochSeconds, target.endEpochSeconds) }
        if (usable != null && usable.isFreshFor(target)) {
            job?.cancel()
            mutableState.update { it.copy(loading = false, failure = null) }
            return
        }
        // Another area's weather must not stay on the map while this one loads.
        mutableState.update { it.copy(forecast = usable, failure = null, pickedEpochSeconds = null) }
        load(target, forceRequest = false)
    }

    /** Asks for a new forecast even when the shown one is fresh. */
    fun refresh(target: WeatherMapTarget) = load(target, forceRequest = true)

    fun pickTime(epochSeconds: Long?) = mutableState.update { it.copy(pickedEpochSeconds = epochSeconds) }

    /** Ends a running request; what is shown stays loaded for the next time. */
    fun hide() {
        job?.cancel()
        mutableState.update { it.copy(loading = false, pickedEpochSeconds = null) }
    }

    private fun load(
        target: WeatherMapTarget,
        forceRequest: Boolean,
    ) {
        job?.cancel()
        mutableState.update { it.copy(loading = true, failure = null) }
        job =
            scope.launch {
                val saved = saved(target)
                if (saved != null && state.value.forecast == null) mutableState.update { it.copy(forecast = saved) }
                val needsRequest = forceRequest || saved?.isFreshFor(target) != true
                val failure = if (needsRequest) request(target) else null
                mutableState.update { it.copy(loading = false, failure = failure) }
            }
    }

    @Suppress("TooGenericExceptionCaught") // A damaged saved file must not hide live weather.
    private suspend fun saved(target: WeatherMapTarget): WeatherMapForecast? =
        try {
            store.newest(target.bounds, target.startEpochSeconds, target.endEpochSeconds)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            log("event=map_store op=read reason=${error.weatherDiagnosticReason()}")
            null
        }

    @Suppress("TooGenericExceptionCaught") // Any failure keeps the saved forecast; its class is logged.
    private suspend fun request(target: WeatherMapTarget): WeatherMapFailure? {
        val request =
            when (val plan = weatherMapRequest(target, nowEpochMillis() / MILLIS_PER_SECOND)) {
                is WeatherMapRequestPlan.Ready -> plan.request
                is WeatherMapRequestPlan.Refused -> return plan.failure
            }
        val startedAt = nowEpochMillis()
        return try {
            val forecast = provider.forecast(request)
            log(
                "event=map_forecast outcome=ok points=${forecast.grid.size} frames=${forecast.frameCount} " +
                    "step=${forecast.stepSeconds} duration_ms=${nowEpochMillis() - startedAt}",
            )
            mutableState.update { it.copy(forecast = forecast) }
            save(forecast)
            null
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            log(
                "event=map_forecast outcome=failed reason=${error.weatherDiagnosticReason()} " +
                    "duration_ms=${nowEpochMillis() - startedAt}",
            )
            WeatherMapFailure.UNAVAILABLE
        }
    }

    @Suppress("TooGenericExceptionCaught") // The forecast is on the map already; only its offline copy is lost.
    private suspend fun save(forecast: WeatherMapForecast) {
        try {
            store.save(forecast)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            log("event=map_store op=save reason=${error.weatherDiagnosticReason()}")
        }
    }

    /** Zoomed out since, the smaller area stays on the map while a larger one loads. */
    private fun WeatherMapForecast.isFreshFor(target: WeatherMapTarget): Boolean =
        nowEpochMillis() - fetchedAtEpochMillis in 0L..WEATHER_MAP_FRESH_MILLIS &&
            covers(maxOf(target.startEpochSeconds, fetchedAtEpochMillis / MILLIS_PER_SECOND), target.endEpochSeconds) &&
            target.view?.let(grid.area::isLargeEnoughFor) != false

    private companion object {
        const val MILLIS_PER_SECOND = 1_000L
    }
}

/** The same half hour as the app's other forecasts. */
internal const val WEATHER_MAP_FRESH_MILLIS = 30L * 60L * 1_000L

internal sealed interface WeatherMapRequestPlan {
    data class Ready(
        val request: WeatherMapRequest,
    ) : WeatherMapRequestPlan

    data class Refused(
        val failure: WeatherMapFailure,
    ) : WeatherMapRequestPlan
}

/** Quarter hours only mean something this far ahead; the models behind them run for two days. */
private const val QUARTER_HOUR_AHEAD_SECONDS = 48L * 3_600L

/** Longer than this, quarter hours would only make the download and the slider longer. */
private const val QUARTER_HOUR_SPAN_SECONDS = 24L * 3_600L

/** The app's other forecasts stop here too. */
private const val FORECAST_AHEAD_SECONDS = 9L * 24L * 3_600L

internal fun weatherMapRequest(
    target: WeatherMapTarget,
    nowEpochSeconds: Long,
): WeatherMapRequestPlan {
    val area = weatherMapAreaAround(target.bounds, target.view)
    val end = minOf(target.endEpochSeconds, nowEpochSeconds + FORECAST_AHEAD_SECONDS)
    return when {
        area == null -> WeatherMapRequestPlan.Refused(WeatherMapFailure.AREA)
        end <= target.startEpochSeconds -> WeatherMapRequestPlan.Refused(WeatherMapFailure.TOO_FAR_AHEAD)
        else -> {
            val quarterly =
                end - nowEpochSeconds <= QUARTER_HOUR_AHEAD_SECONDS &&
                    end - target.startEpochSeconds <= QUARTER_HOUR_SPAN_SECONDS
            val step = if (quarterly) WEATHER_MAP_QUARTER_SECONDS else WEATHER_MAP_HOUR_SECONDS
            WeatherMapRequestPlan.Ready(WeatherMapRequest(area, target.startEpochSeconds, end, step))
        }
    }
}
