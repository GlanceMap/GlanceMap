package com.glancemap.glancemapcompanionapp.weather

import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

data class WeatherForecastLocation(
    @field:SerializedName(value = "latitude", alternate = ["a"])
    val latitude: Double,
    @field:SerializedName(value = "longitude", alternate = ["b"])
    val longitude: Double,
    @field:SerializedName(value = "elevationMeters", alternate = ["c"])
    val elevationMeters: Double?,
    @field:SerializedName(value = "label", alternate = ["d"])
    val label: String,
    /** Town or area around the point when online search could name it; kept with saved snapshots. */
    @field:SerializedName("placeName")
    val placeName: String? = null,
) {
    init {
        require(latitude.isFinite() && latitude in -90.0..90.0)
        require(longitude.isFinite() && longitude in -180.0..180.0)
        require(elevationMeters == null || elevationMeters.isFinite())
        require(label.isNotBlank())
    }
}

// Keep field names stable across release builds and read snapshots from earlier minified versions.
data class WeatherForecast(
    @field:SerializedName(value = "location", alternate = ["a"])
    val location: WeatherForecastLocation,
    @field:SerializedName(value = "fetchedAtEpochMillis", alternate = ["b"])
    val fetchedAtEpochMillis: Long,
    @field:SerializedName(value = "current", alternate = ["c"])
    val current: WeatherCurrentConditions,
    @field:SerializedName(value = "nextHour", alternate = ["d"])
    val nextHour: WeatherHourlyOutlook?,
    @field:SerializedName(value = "hourly", alternate = ["e"])
    val hourly: List<WeatherHourlyOutlook> = emptyList(),
    @field:SerializedName(value = "daily", alternate = ["f"])
    val daily: List<WeatherDailyOutlook> = emptyList(),
    @field:SerializedName(value = "timeZoneId", alternate = ["g"])
    val timeZoneId: String? = null,
    /** Height of the terrain Open-Meteo used for this point; absent in older saved forecasts. */
    @field:SerializedName("modelElevationMeters")
    val modelElevationMeters: Double? = null,
    /** Open-Meteo model chosen for this forecast ([WeatherForecastModel.apiModel]); null for Automatic. */
    @field:SerializedName("model")
    val model: String? = null,
) {
    init {
        require(fetchedAtEpochMillis >= 0L)
    }
}

data class WeatherCurrentConditions(
    @field:SerializedName(value = "temperatureCelsius", alternate = ["a"])
    val temperatureCelsius: Double?,
    @field:SerializedName(value = "apparentTemperatureCelsius", alternate = ["b"])
    val apparentTemperatureCelsius: Double?,
    @field:SerializedName(value = "weatherCode", alternate = ["c"])
    val weatherCode: Int?,
    @field:SerializedName(value = "windSpeedKilometersPerHour", alternate = ["d"])
    val windSpeedKilometersPerHour: Double?,
    @field:SerializedName(value = "windGustKilometersPerHour", alternate = ["e"])
    val windGustKilometersPerHour: Double?,
    /** Direction the wind blows from, in degrees. */
    @field:SerializedName("windDirectionDegrees")
    val windDirectionDegrees: Double? = null,
)

data class WeatherHourlyOutlook(
    @field:SerializedName(value = "precipitationProbabilityPercent", alternate = ["a"])
    val precipitationProbabilityPercent: Double?,
    @field:SerializedName(value = "precipitationMillimeters", alternate = ["b"])
    val precipitationMillimeters: Double?,
    @field:SerializedName(value = "weatherCode", alternate = ["c"])
    val weatherCode: Int?,
    @field:SerializedName(value = "windSpeedKilometersPerHour", alternate = ["d"])
    val windSpeedKilometersPerHour: Double?,
    @field:SerializedName(value = "windGustKilometersPerHour", alternate = ["e"])
    val windGustKilometersPerHour: Double?,
    @field:SerializedName(value = "visibilityMeters", alternate = ["f"])
    val visibilityMeters: Double?,
    @field:SerializedName(value = "freezingLevelHeightMeters", alternate = ["g"])
    val freezingLevelHeightMeters: Double?,
    /** Local ISO-8601 time returned for this location by Open-Meteo. */
    @field:SerializedName(value = "timeIso8601", alternate = ["h"])
    val timeIso8601: String? = null,
    @field:SerializedName(value = "temperatureCelsius", alternate = ["i"])
    val temperatureCelsius: Double? = null,
    @field:SerializedName(value = "apparentTemperatureCelsius", alternate = ["j"])
    val apparentTemperatureCelsius: Double? = null,
    /** Direction the wind blows from, in degrees. */
    @field:SerializedName("windDirectionDegrees")
    val windDirectionDegrees: Double? = null,
    @field:SerializedName("uvIndex")
    val uvIndex: Double? = null,
    /** Convective available potential energy, in J/kg: the fuel for thunderstorms. */
    @field:SerializedName("capeJoulesPerKilogram")
    val capeJoulesPerKilogram: Double? = null,
    @field:SerializedName("lowCloudCoverPercent")
    val lowCloudCoverPercent: Double? = null,
    @field:SerializedName("snowDepthMeters")
    val snowDepthMeters: Double? = null,
    @field:SerializedName("snowfallCentimeters")
    val snowfallCentimeters: Double? = null,
    /** Conditions on the 700 hPa pressure level, about 3000 m above sea level. */
    @field:SerializedName("upper")
    val upper: WeatherUpperAirOutlook? = null,
)

/** Free-air conditions on one pressure level, above the terrain-following surface values. */
data class WeatherUpperAirOutlook(
    @field:SerializedName("heightMeters")
    val heightMeters: Double?,
    @field:SerializedName("temperatureCelsius")
    val temperatureCelsius: Double?,
    @field:SerializedName("windSpeedKilometersPerHour")
    val windSpeedKilometersPerHour: Double?,
    @field:SerializedName("windDirectionDegrees")
    val windDirectionDegrees: Double?,
)

data class WeatherDailyOutlook(
    @field:SerializedName(value = "date", alternate = ["a"])
    val date: String,
    @field:SerializedName(value = "weatherCode", alternate = ["b"])
    val weatherCode: Int?,
    @field:SerializedName(value = "minimumTemperatureCelsius", alternate = ["c"])
    val minimumTemperatureCelsius: Double?,
    @field:SerializedName(value = "maximumTemperatureCelsius", alternate = ["d"])
    val maximumTemperatureCelsius: Double?,
    @field:SerializedName(value = "precipitationProbabilityPercent", alternate = ["e"])
    val precipitationProbabilityPercent: Double?,
    @field:SerializedName(value = "precipitationMillimeters", alternate = ["f"])
    val precipitationMillimeters: Double?,
    @field:SerializedName(value = "windGustKilometersPerHour", alternate = ["g"])
    val windGustKilometersPerHour: Double?,
    @field:SerializedName(value = "sunriseIso8601", alternate = ["h"])
    val sunriseIso8601: String?,
    @field:SerializedName(value = "sunsetIso8601", alternate = ["i"])
    val sunsetIso8601: String?,
    @field:SerializedName("snowfallCentimeters")
    val snowfallCentimeters: Double? = null,
)

interface WeatherForecastProvider {
    suspend fun forecast(location: WeatherForecastLocation): WeatherForecast

    /** The model new forecasts are made with; a cached forecast from another model is fetched again. */
    val requestedModel: String?
        get() = null
}

internal data class WeatherForecastLoad(
    val forecast: WeatherForecast,
    val source: WeatherForecastSource,
)

internal enum class WeatherForecastSource {
    NETWORK,
    MEMORY_CACHE,
    PERSISTED_CACHE,
    STALE_CACHE,
}

/** Keeps weather available through transient connection loss without continuously re-querying a route. */
internal class WeatherForecastRepository(
    private val provider: WeatherForecastProvider,
    private val store: WeatherForecastStore? = null,
    private val nowEpochMillis: () -> Long = System::currentTimeMillis,
    private val elapsedMillis: () -> Long = { System.nanoTime() / NANOS_PER_MILLI },
    private val captureLog: (String) -> Unit = { line -> PhoneDebugCapture.log(WEATHER_CAPTURE_TAG, line) },
    /** Whether a request can reach the network now; callers use it to skip a request that would only fail. */
    val isOnline: () -> Boolean = { true },
) {
    private val cache = mutableMapOf<WeatherForecastCacheKey, WeatherForecast>()

    suspend fun forecast(
        location: WeatherForecastLocation,
        forceRefresh: Boolean,
        requireHourlyForecast: Boolean = false,
    ): WeatherForecastLoad {
        val cacheKey = WeatherForecastCacheKey.from(location)
        val memoryCached = synchronized(cache) { cache[cacheKey] }
        val persistedCached = memoryCached ?: runStoreOperation("latest") { latest(location) }
        val freshCached =
            persistedCached?.takeIf { forecast ->
                forecast.isFresh(nowEpochMillis()) && forecast.model == provider.requestedModel
            }
        val cachedForecastHasRequiredCoverage =
            freshCached?.let { forecast -> !requireHourlyForecast || forecast.hourly.isNotEmpty() } == true
        if (!forceRefresh && cachedForecastHasRequiredCoverage) {
            val forecast = checkNotNull(freshCached)
            val source =
                if (memoryCached != null) {
                    WeatherForecastSource.MEMORY_CACHE
                } else {
                    WeatherForecastSource.PERSISTED_CACHE
                }
            captureLog("event=forecast source=${source.captureLabel}")
            return WeatherForecastLoad(forecast, source)
        } else {
            return requestForecast(location, cacheKey, persistedCached)
        }
    }

    /**
     * The newest saved forecast with hourly data for a point near [location], without any request; null when
     * none is saved. Trip days and the Activity sample one day at slightly different points (the nearest GPX
     * point, or a point between two), so a point within [SAVED_NEAR_MAX_METERS] and
     * [SAVED_NEAR_MAX_ELEVATION_METERS] stands for the same forecast. Fresh is a cache hit, older is stale.
     * [savedHistory] reads the saved forecasts; [savedNearReader] passes one that reads them once.
     */
    suspend fun savedNear(
        location: WeatherForecastLocation,
        savedHistory: suspend () -> List<WeatherForecast> = { history() },
    ): WeatherForecastLoad? {
        val memory = synchronized(cache) { cache[WeatherForecastCacheKey.from(location)] }
        val forecast =
            memory?.takeIf { it.hourly.isNotEmpty() && it.model == provider.requestedModel }
                ?: savedHistory()
                    .filter { saved ->
                        saved.hourly.isNotEmpty() &&
                            saved.model == provider.requestedModel &&
                            saved.location.isNear(location)
                    }.maxByOrNull(WeatherForecast::fetchedAtEpochMillis)
                ?: return null
        val source =
            when {
                !forecast.isFresh(nowEpochMillis()) -> WeatherForecastSource.STALE_CACHE
                forecast === memory -> WeatherForecastSource.MEMORY_CACHE
                else -> WeatherForecastSource.PERSISTED_CACHE
            }
        captureLog("event=forecast_saved_near source=${source.captureLabel}")
        return WeatherForecastLoad(forecast, source)
    }

    /** Cache history is supplementary; a broken local cache must never hide live weather. */
    suspend fun history(location: WeatherForecastLocation): List<WeatherForecast> {
        val saved = runStoreOperation("history_place") { history(location) }
        return saved.orEmpty()
    }

    suspend fun history(): List<WeatherForecast> = runStoreOperation("history_all") { history() }.orEmpty()

    /**
     * Loads a forecast and names its place. A name saved with this or the previous snapshot of the
     * point wins, so a refreshed forecast keeps it; otherwise [lookupName] runs alongside the forecast
     * request and a found name is saved with the snapshot.
     */
    suspend fun forecastWithPlaceName(
        location: WeatherForecastLocation,
        forceRefresh: Boolean,
        lookupName: suspend () -> String?,
    ): WeatherForecastLoad =
        coroutineScope {
            val cacheKey = WeatherForecastCacheKey.from(location)
            val previous = synchronized(cache) { cache[cacheKey] } ?: runStoreOperation("latest") { latest(location) }
            val previousName = previous?.location?.placeName
            val lookup = if (previousName == null) async { lookupName() } else null
            val load = forecast(location, forceRefresh, requireHourlyForecast = true)
            val loadedName = load.forecast.location.placeName
            if (loadedName != null) lookup?.cancel()
            val placeName = loadedName ?: previousName ?: lookup?.let { awaitPlaceName(it) }
            if (placeName == null || placeName == loadedName) {
                load
            } else {
                val named = load.forecast.copy(location = load.forecast.location.copy(placeName = placeName))
                synchronized(cache) { cache[cacheKey] = named }
                runStoreOperation("record") { record(named) }
                load.copy(forecast = named)
            }
        }

    /** Forgets saved and in-memory forecasts; returns false when the saved history could not be deleted. */
    suspend fun clearHistory(): Boolean {
        synchronized(cache) { cache.clear() }
        return runStoreOperation("clear") { clear() } != null
    }

    /** Waits for the place-name lookup and records how long the forecast had to wait for it. */
    private suspend fun awaitPlaceName(lookup: Deferred<String?>): String? {
        val startedAt = elapsedMillis()
        val name = lookup.await()
        val outcome = if (name == null) "none" else "found"
        captureLog("event=place_name_wait outcome=$outcome duration_ms=${elapsedMillis() - startedAt}")
        return name
    }

    private suspend fun requestForecast(
        location: WeatherForecastLocation,
        cacheKey: WeatherForecastCacheKey,
        cached: WeatherForecast?,
    ): WeatherForecastLoad {
        val startedAt = elapsedMillis()
        return runCatching { provider.forecast(location) }
            .fold(
                onSuccess = { forecast ->
                    captureLog("event=forecast source=network duration_ms=${elapsedMillis() - startedAt}")
                    synchronized(cache) { cache[cacheKey] = forecast }
                    runStoreOperation("record") { record(forecast) }
                    WeatherForecastLoad(forecast, WeatherForecastSource.NETWORK)
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    val outcome = if (cached == null) "failed" else WeatherForecastSource.STALE_CACHE.captureLabel
                    captureLog(
                        "event=forecast source=$outcome duration_ms=${elapsedMillis() - startedAt} " +
                            "reason=${error.weatherDiagnosticReason()}",
                    )
                    cached?.let { forecast ->
                        WeatherForecastLoad(forecast, WeatherForecastSource.STALE_CACHE)
                    } ?: throw error
                },
            )
    }

    /** Runs [operation] on the saved snapshots and records how long it took, so a slow store shows in captures. */
    @Suppress("TooGenericExceptionCaught") // Any store failure must leave live weather usable; its class is logged.
    private suspend fun <T> runStoreOperation(
        name: String,
        operation: suspend WeatherForecastStore.() -> T,
    ): T? {
        val store = store ?: return null
        val startedAt = elapsedMillis()
        var outcome = "ok"
        // The class only: messages can carry file paths.
        var failure = ""
        val result =
            try {
                store.operation()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                outcome = "failed"
                failure = " error=${error.javaClass.simpleName.ifEmpty { "unknown" }}"
                null
            }
        captureLog("event=store op=$name outcome=$outcome duration_ms=${elapsedMillis() - startedAt}$failure")
        return result
    }

    private fun WeatherForecast.isFresh(now: Long): Boolean = now - fetchedAtEpochMillis in 0L..FRESH_CACHE_MILLIS

    private data class WeatherForecastCacheKey(
        val latitudeBucket: Int,
        val longitudeBucket: Int,
        val elevationBucket: Int?,
    ) {
        companion object {
            fun from(location: WeatherForecastLocation): WeatherForecastCacheKey =
                WeatherForecastCacheKey(
                    latitudeBucket = (location.latitude * CACHE_COORDINATE_SCALE).toInt(),
                    longitudeBucket = (location.longitude * CACHE_COORDINATE_SCALE).toInt(),
                    elevationBucket = location.elevationMeters?.toInt(),
                )
        }
    }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
        const val CACHE_COORDINATE_SCALE = 1_000.0
        const val FRESH_CACHE_MILLIS = 30L * 60L * 1_000L
    }
}

private const val WEATHER_CAPTURE_TAG = "Weather"

/** How far apart two route points may be and still share a saved forecast; well inside one forecast cell. */
internal const val SAVED_NEAR_MAX_METERS = 250.0

/** How far apart in height they may be: Open-Meteo corrects temperature for the point's elevation. */
internal const val SAVED_NEAR_MAX_ELEVATION_METERS = 30.0

private const val EARTH_RADIUS_METERS = 6_371_000.0

/** At most [SAVED_NEAR_MAX_METERS] apart and, with both heights known, [SAVED_NEAR_MAX_ELEVATION_METERS] in height. */
internal fun WeatherForecastLocation.isNear(other: WeatherForecastLocation): Boolean {
    val meanLatitude = Math.toRadians((latitude + other.latitude) / 2.0)
    val north = Math.toRadians(other.latitude - latitude) * EARTH_RADIUS_METERS
    val east = Math.toRadians(other.longitude - longitude) * EARTH_RADIUS_METERS * cos(meanLatitude)
    val heightGap = elevationMeters?.let { own -> other.elevationMeters?.let { abs(it - own) } } ?: 0.0
    return hypot(north, east) <= SAVED_NEAR_MAX_METERS && heightGap <= SAVED_NEAR_MAX_ELEVATION_METERS
}

/** How a forecast source appears in debug capture lines. */
private val WeatherForecastSource.captureLabel: String
    get() = name.lowercase()

fun weatherConditionText(
    resources: android.content.res.Resources,
    weatherCode: Int?,
): String =
    when (weatherCode) {
        0 -> resources.getString(R.string.weather_condition_clear_sky)
        1 -> resources.getString(R.string.weather_condition_mainly_clear)
        2 -> resources.getString(R.string.weather_condition_partly_cloudy)
        3 -> resources.getString(R.string.weather_condition_overcast)
        45, 48 -> resources.getString(R.string.weather_condition_fog)
        51, 53, 55, 56, 57 -> resources.getString(R.string.weather_condition_drizzle)
        61, 63, 65, 66, 67 -> resources.getString(R.string.weather_condition_rain)
        71, 73, 75, 77 -> resources.getString(R.string.weather_condition_snow)
        80, 81, 82 -> resources.getString(R.string.weather_condition_rain_showers)
        85, 86 -> resources.getString(R.string.weather_condition_snow_showers)
        95, 96, 99 -> resources.getString(R.string.weather_condition_thunderstorm)
        else -> resources.getString(R.string.trip_plan_forecast_unavailable)
    }

/**
 * [WeatherForecastRepository.savedNear] for the several points of one route preview: the saved history is read at
 * most once, at the first point the memory cache does not answer, and reused for the others. Results are the
 * same as calling `savedNear` for each point.
 */
internal fun WeatherForecastRepository.savedNearReader(): suspend (WeatherForecastLocation) -> WeatherForecastLoad? {
    var saved: List<WeatherForecast>? = null
    return { location -> savedNear(location) { saved ?: history().also { saved = it } } }
}
