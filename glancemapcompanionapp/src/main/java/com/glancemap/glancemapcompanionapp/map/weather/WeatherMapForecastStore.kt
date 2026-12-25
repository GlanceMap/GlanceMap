package com.glancemap.glancemapcompanionapp.map.weather

import android.content.Context
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/** Weather maps kept on the phone, so one loaded with a plan still shows without a connection. */
internal interface WeatherMapForecastStore {
    /**
     * The newest saved forecast over the whole of [area] and the whole time range, else the newest that reaches some
     * of the time.
     */
    suspend fun newest(
        area: WeatherMapArea,
        startEpochSeconds: Long,
        endEpochSeconds: Long,
    ): WeatherMapForecast?

    suspend fun save(forecast: WeatherMapForecast)
}

/** File names start with this, which also lets clearing the weather history find them. */
internal const val WEATHER_MAP_FILE_PREFIX = "map_"

/**
 * One file per forecast in the weather folder, next to the point forecasts. The name holds the time it was fetched, so
 * the newest are found by listing the folder; at most [MAX_FILES] are kept.
 */
internal class FileWeatherMapForecastStore(
    private val directory: () -> File,
) : WeatherMapForecastStore {
    constructor(context: Context) : this(PhoneOfflineStorage(context)::weatherDirectory)

    override suspend fun newest(
        area: WeatherMapArea,
        startEpochSeconds: Long,
        endEpochSeconds: Long,
    ): WeatherMapForecast? =
        locked {
            val usable =
                files()
                    .asSequence()
                    // A damaged or older-format file is skipped, never shown as dry weather.
                    .mapNotNull { file -> runCatching { weatherMapForecastFromJson(file.readText()) }.getOrNull() }
                    .filter { it.reaches(area, startEpochSeconds, endEpochSeconds) }
            var partial: WeatherMapForecast? = null
            usable.firstOrNull { saved ->
                if (partial == null) partial = saved
                saved.covers(startEpochSeconds, endEpochSeconds)
            } ?: partial
        }

    override suspend fun save(forecast: WeatherMapForecast) {
        locked {
            val folder = directory().apply { mkdirs() }
            val file = File(folder, "$WEATHER_MAP_FILE_PREFIX${forecast.fetchedAtEpochMillis}.json")
            val temporary = File(folder, "${file.name}.tmp")
            temporary.writeText(forecast.toJson())
            if (!temporary.renameTo(file)) {
                temporary.copyTo(file, overwrite = true)
                temporary.delete()
            }
            files().drop(MAX_FILES).forEach(File::delete)
        }
    }

    /** Newest first. */
    private fun files(): List<File> =
        directory()
            .listFiles()
            .orEmpty()
            .mapNotNull { file -> NAME.matchEntire(file.name)?.let { file to it.groupValues[1].toLong() } }
            .sortedByDescending { it.second }
            .map { it.first }

    private companion object {
        val NAME = Regex("""map_(\d{1,18})\.json""")
        const val MAX_FILES = 12
        val mutex = Mutex()

        suspend fun <T> locked(op: () -> T): T = withContext(Dispatchers.IO) { mutex.withLock { op() } }
    }
}

private const val FORMAT = 1
private const val RATE_SCALE = 100f
private const val KIND_DRY = '.'

/** Written by hand rather than by reflection, so release builds need no keep rules for it. */
internal fun WeatherMapForecast.toJson(): String {
    val rates = JsonArray()
    val kinds = StringBuilder()
    repeat(frameCount) { frame ->
        repeat(grid.size) { index ->
            rates.add((rate(frame, index) * RATE_SCALE).roundToInt())
            kinds.append(kind(frame, index)?.ordinal?.digitToChar() ?: KIND_DRY)
        }
    }
    val root = JsonObject()
    root.addProperty("format", FORMAT)
    root.addProperty("fetchedAt", fetchedAtEpochMillis)
    root.addProperty("firstStamp", firstStampEpochSeconds)
    root.addProperty("step", stepSeconds)
    model?.let { root.addProperty("model", it) }
    root.addProperty("south", grid.south)
    root.addProperty("west", grid.west)
    root.addProperty("latitudeStep", grid.latitudeStep)
    root.addProperty("longitudeStep", grid.longitudeStep)
    root.addProperty("rows", grid.rows)
    root.addProperty("columns", grid.columns)
    root.add("rates", rates)
    root.addProperty("kinds", kinds.toString())
    return root.toString()
}

internal fun weatherMapForecastFromJson(json: String): WeatherMapForecast {
    val root = JsonParser.parseString(json).asJsonObject
    require(root["format"].asInt == FORMAT) { "Unknown weather map format" }
    val rates = root["rates"].asJsonArray
    val kinds = root["kinds"].asString
    return WeatherMapForecast(
        grid =
            WeatherMapGrid(
                south = root["south"].asDouble,
                west = root["west"].asDouble,
                latitudeStep = root["latitudeStep"].asDouble,
                longitudeStep = root["longitudeStep"].asDouble,
                rows = root["rows"].asInt,
                columns = root["columns"].asInt,
            ),
        fetchedAtEpochMillis = root["fetchedAt"].asLong,
        firstStampEpochSeconds = root["firstStamp"].asLong,
        stepSeconds = root["step"].asLong,
        values =
            WeatherMapValues(
                rates = FloatArray(rates.size()) { rates[it].asInt / RATE_SCALE },
                kinds =
                    ByteArray(kinds.length) { index ->
                        if (kinds[index] == KIND_DRY) WeatherMapValues.NO_KIND else kinds[index].digitToInt().toByte()
                    },
            ),
        model = root["model"]?.asString,
    )
}
