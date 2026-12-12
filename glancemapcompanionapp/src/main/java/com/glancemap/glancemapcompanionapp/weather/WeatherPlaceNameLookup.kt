package com.glancemap.glancemapcompanionapp.weather

import com.glancemap.glancemapcompanionapp.map.search.readPhoneMapSearchResponse
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong

/**
 * Names the town or area around a weather point with Photon's reverse lookup, the service online
 * place search already uses. Coordinates are rounded to about 100 m before they are sent, and a
 * failed lookup simply leaves the point unnamed.
 */
internal class WeatherPlaceNameLookup {
    private val client =
        OkHttpClient
            .Builder()
            .callTimeout(LOOKUP_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    private val cache = linkedMapOf<String, String?>()

    suspend fun placeName(
        latitude: Double,
        longitude: Double,
    ): String? {
        val language = Locale.getDefault().toLanguageTag()
        val url = weatherPlaceNameUrl(latitude, longitude)
        val cacheKey = "$language|$url"
        synchronized(cache) { if (cacheKey in cache) return cache[cacheKey] }
        return fetchPlaceName(url, language)
            .onSuccess { name ->
                synchronized(cache) {
                    if (cache.size >= CACHE_SIZE) cache.remove(cache.keys.first())
                    cache[cacheKey] = name
                }
            }.getOrNull()
    }

    /** A failed request is not cached, so the next forecast of the point asks again. */
    private suspend fun fetchPlaceName(
        url: HttpUrl,
        language: String,
    ): Result<String?> =
        try {
            val request =
                Request
                    .Builder()
                    .url(url)
                    .header("User-Agent", "GlanceMapCompanion/1 (+https://github.com/GlanceMap/GlanceMap)")
                    .header("Accept-Language", language)
                    .build()
            Result.success(parseWeatherPlaceName(client.newCall(request).readPhoneMapSearchResponse()))
        } catch (error: IOException) {
            Result.failure(error)
        }
}

internal fun weatherPlaceNameUrl(
    latitude: Double,
    longitude: Double,
): HttpUrl =
    "https://photon.komoot.io/reverse"
        .toHttpUrl()
        .newBuilder()
        .addQueryParameter("lat", roundedCoordinate(latitude))
        .addQueryParameter("lon", roundedCoordinate(longitude))
        .addQueryParameter("limit", "1")
        .build()

/** The town first, then the nearest named place or area; null when the answer names nothing useful. */
internal fun parseWeatherPlaceName(json: String): String? {
    val properties =
        runCatching {
            JsonParser
                .parseString(json)
                .asJsonObject
                .getAsJsonArray("features")
                ?.firstOrNull()
                ?.asJsonObject
                ?.getAsJsonObject("properties")
        }.getOrNull() ?: return null
    val placeTypeName = properties.text("name").takeIf { properties.text("type") in PLACE_TYPES }
    return listOf(
        properties.text("city"),
        placeTypeName.orEmpty(),
        properties.text("locality"),
        properties.text("district"),
        properties.text("county"),
        properties.text("state"),
    ).firstOrNull(String::isNotBlank)?.take(MAX_PLACE_NAME_LENGTH)
}

private fun JsonObject.text(key: String): String =
    get(key)
        ?.takeIf { it.isJsonPrimitive }
        ?.asString
        ?.trim()
        .orEmpty()

private fun roundedCoordinate(value: Double): String {
    val rounded = (value * COORDINATE_SCALE).roundToLong() / COORDINATE_SCALE
    return rounded.toString()
}

private val PLACE_TYPES = setOf("city", "town", "village", "hamlet", "locality", "district", "suburb")
private const val COORDINATE_SCALE = 1_000.0
private const val LOOKUP_TIMEOUT_SECONDS = 6L
private const val CACHE_SIZE = 32
private const val MAX_PLACE_NAME_LENGTH = 80
