package com.glancemap.glancemapcompanionapp.map.weather

import com.glancemap.glancemapcompanionapp.weather.OPEN_METEO_FALLBACK_MODEL
import com.glancemap.glancemapcompanionapp.weather.OpenMeteoWeatherForecastProvider
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastModelSelection
import com.glancemap.glancemapcompanionapp.weather.mergeOpenMeteoModels
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max

/** Where and when to forecast; the frames are [stepSeconds] apart. */
internal data class WeatherMapRequest(
    val area: WeatherMapArea,
    val startEpochSeconds: Long,
    val endEpochSeconds: Long,
    val stepSeconds: Long,
) {
    init {
        require(endEpochSeconds > startEpochSeconds)
        require(stepSeconds == WEATHER_MAP_QUARTER_SECONDS || stepSeconds == WEATHER_MAP_HOUR_SECONDS)
    }
}

internal const val WEATHER_MAP_QUARTER_SECONDS = 900L
internal const val WEATHER_MAP_HOUR_SECONDS = 3_600L

/** A storm without rain at its point is still drawn, as the lightest shower: in mm per hour. */
internal const val WEATHER_MAP_STORM_MIN_RATE = 0.5f

internal fun interface WeatherMapProvider {
    suspend fun forecast(request: WeatherMapRequest): WeatherMapForecast
}

/** One Open-Meteo request for every point of the area, on the same terms as the app's other forecasts. */
internal class OpenMeteoWeatherMapProvider(
    private val httpClient: OkHttpClient = OpenMeteoWeatherForecastProvider.defaultHttpClient,
    private val nowEpochMillis: () -> Long = System::currentTimeMillis,
    private val model: () -> String? = { WeatherForecastModelSelection.current.apiModel },
) : WeatherMapProvider {
    override suspend fun forecast(request: WeatherMapRequest): WeatherMapForecast =
        withContext(Dispatchers.IO) {
            val chosenModel = model()
            val grid = weatherMapGridOver(request.area)
            val call =
                Request
                    .Builder()
                    .url(weatherMapForecastUrl(request, grid, chosenModel))
                    .get()
                    .build()
            httpClient.newCall(call).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Open-Meteo weather map request failed (${response.code}).")
                }
                OpenMeteoWeatherMapParser.parse(
                    root = JsonParser.parseString(response.body.string()),
                    grid = grid,
                    stepSeconds = request.stepSeconds,
                    fetchedAtEpochMillis = nowEpochMillis(),
                    model = chosenModel,
                )
            }
        }
}

private const val VARIABLES = "precipitation,snowfall,weather_code"

internal fun weatherMapForecastUrl(
    request: WeatherMapRequest,
    grid: WeatherMapGrid,
    chosenModel: String?,
): HttpUrl {
    val quarterly = request.stepSeconds == WEATHER_MAP_QUARTER_SECONDS
    // The stamp closes its step, so the first one needed is one step after the start.
    val firstStamp = Math.floorDiv(request.startEpochSeconds, request.stepSeconds) + 1
    val lastStamp = max(firstStamp, -Math.floorDiv(-request.endEpochSeconds, request.stepSeconds))
    val points = 0 until grid.size
    val block = if (quarterly) "minutely_15" else "hour"
    return OpenMeteoWeatherForecastProvider.FORECAST_ENDPOINT
        .toHttpUrl()
        .newBuilder()
        .addQueryParameter("latitude", points.joinToString(",") { grid.latitudeAt(it).coordinate() })
        .addQueryParameter("longitude", points.joinToString(",") { grid.longitudeAt(it).coordinate() })
        .addQueryParameter(if (quarterly) "minutely_15" else "hourly", VARIABLES)
        .addQueryParameter("start_$block", stamp(firstStamp * request.stepSeconds))
        .addQueryParameter("end_$block", stamp(lastStamp * request.stepSeconds))
        .addQueryParameter("timeformat", "unixtime")
        .addQueryParameter("timezone", "GMT")
        // The cell each point falls in, sea included, so a coast does not bend the picture.
        .addQueryParameter("cell_selection", "nearest")
        .apply { chosenModel?.let { addQueryParameter("models", "$it,$OPEN_METEO_FALLBACK_MODEL") } }
        .build()
}

/** Three decimals, about 100 m: far finer than a forecast cell. */
private fun Double.coordinate(): String = String.format(Locale.ROOT, "%.3f", this)

private val stampFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm", Locale.ROOT).withZone(ZoneOffset.UTC)

private fun stamp(epochSeconds: Long): String = stampFormat.format(Instant.ofEpochSecond(epochSeconds))

internal object OpenMeteoWeatherMapParser {
    /** One forecast from Open-Meteo's list of places, which keeps the order they were asked in. */
    fun parse(
        root: JsonElement,
        grid: WeatherMapGrid,
        stepSeconds: Long,
        fetchedAtEpochMillis: Long,
        model: String?,
    ): WeatherMapForecast {
        val places = (root as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
        requireReply(places.size == grid.size) { "Expected ${grid.size} places, got ${places.size}." }
        val block = if (stepSeconds == WEATHER_MAP_HOUR_SECONDS) "hourly" else "minutely_15"
        val series =
            places.map { place ->
                model?.let { mergeOpenMeteoModels(place, it) }
                PlaceSeries.of(place.getAsJsonObject(block))
            }
        val stamps = series.first().stamps
        requireReply(series.all { it.stamps == stamps }) { "Places have different times." }
        // Models end at different hours: a frame with a place missing would show unknown weather as dry.
        val frames = stamps.indices.takeWhile { frame -> series.all { it.millimeters[frame] != null } }.size
        requireReply(frames > 0) { "No precipitation forecast." }
        val rates = FloatArray(frames * grid.size)
        val kinds = ByteArray(frames * grid.size)
        val stepsPerHour = WEATHER_MAP_HOUR_SECONDS.toDouble() / stepSeconds
        repeat(frames) { frame ->
            series.forEachIndexed { index, place ->
                val millimeters = place.millimeters[frame] ?: 0.0
                val code = place.codes.getOrNull(frame)?.toInt()
                val kind = weatherMapKind(millimeters, place.snowfall.getOrNull(frame), code)
                val rate = (millimeters * stepsPerHour).toFloat()
                val at = frame * grid.size + index
                rates[at] = if (kind == WeatherMapKind.STORM) max(rate, WEATHER_MAP_STORM_MIN_RATE) else rate
                kinds[at] = kind?.ordinal?.toByte() ?: WeatherMapValues.NO_KIND
            }
        }
        val values = WeatherMapValues(rates, kinds)
        return WeatherMapForecast(grid, fetchedAtEpochMillis, stamps.first(), stepSeconds, values, model)
    }

    private class PlaceSeries(
        val stamps: List<Long>,
        val millimeters: List<Double?>,
        val snowfall: List<Double?>,
        val codes: List<Double?>,
    ) {
        companion object {
            fun of(block: JsonObject?): PlaceSeries {
                val times = block?.numbers("time").orEmpty()
                val stamps = times.mapNotNull { it?.toLong() }
                requireReply(stamps.isNotEmpty() && stamps.size == times.size) { "Forecast times are missing." }
                val millimeters = block?.numbers("precipitation").orEmpty()
                requireReply(millimeters.size == stamps.size) { "No precipitation forecast." }
                return PlaceSeries(
                    stamps,
                    millimeters,
                    snowfall = block?.numbers("snowfall").orEmpty(),
                    codes = block?.numbers("weather_code").orEmpty(),
                )
            }

            private fun JsonObject.numbers(key: String): List<Double?> =
                (get(key) as? JsonArray)
                    ?.map { value -> value.takeIf { it.isJsonPrimitive }?.asDouble?.takeIf(Double::isFinite) }
                    .orEmpty()
        }
    }
}

/** Refuses a reply that would draw wrong weather. */
private inline fun requireReply(
    valid: Boolean,
    message: () -> String,
) {
    if (!valid) throw JsonParseException(message())
}
