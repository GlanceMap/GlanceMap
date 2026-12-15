package com.glancemap.glancemapcompanionapp.weather

import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherForecastModelTest {
    @Test
    fun `the chosen model wins and Automatic fills its missing hours and values`() {
        val root = JsonParser.parseString(TWO_MODEL_REPLY).asJsonObject

        mergeOpenMeteoModels(root, "meteofrance_seamless")

        val hourly = root.getAsJsonObject("hourly")
        assertEquals(setOf("time", "temperature_2m", "precipitation_probability"), hourly.keySet())
        assertEquals(listOf(1.5, 2.5, 9.0), hourly.getAsJsonArray("temperature_2m").map { it.asDouble })
        assertEquals(listOf(10.0, 20.0, 30.0), hourly.getAsJsonArray("precipitation_probability").map { it.asDouble })
        val dailyMax = root.getAsJsonObject("daily").getAsJsonArray("temperature_2m_max")
        assertEquals(listOf(4.0), dailyMax.map { it.asDouble })
        assertEquals(1.0, root.getAsJsonObject("current").get("temperature_2m").asDouble, 0.0)
    }

    @Test
    fun `the provider asks for the chosen model with Automatic and records it on the forecast`() =
        runBlocking {
            var requestedUrl: String? = null
            val client =
                OkHttpClient
                    .Builder()
                    .addInterceptor { chain ->
                        requestedUrl = chain.request().url.toString()
                        Response
                            .Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(TWO_MODEL_REPLY.toResponseBody("application/json".toMediaType()))
                            .build()
                    }.build()
            val provider =
                OpenMeteoWeatherForecastProvider(
                    httpClient = client,
                    nowEpochMillis = { 1_000L },
                    model = { WeatherForecastModel.METEO_FRANCE },
                )

            val forecast = provider.forecast(WeatherForecastLocation(45.9, 6.9, null, "Point"))

            assertTrue(checkNotNull(requestedUrl).contains("models=meteofrance_seamless%2Cbest_match"))
            assertEquals("meteofrance_seamless", forecast.model)
            assertEquals(listOf(1.5, 2.5, 9.0), forecast.hourly.map { it.temperatureCelsius })
            assertEquals(30.0, forecast.hourly.last().precipitationProbabilityPercent)
        }

    @Test
    fun `a saved forecast from another model is fetched again`() =
        runBlocking {
            var chosen = WeatherForecastModel.AUTOMATIC
            var requests = 0
            val repository =
                WeatherForecastRepository(
                    provider =
                        object : WeatherForecastProvider {
                            override val requestedModel: String?
                                get() = chosen.apiModel

                            override suspend fun forecast(location: WeatherForecastLocation): WeatherForecast {
                                requests += 1
                                return minimalForecast(location).copy(model = chosen.apiModel)
                            }
                        },
                    store = null,
                    nowEpochMillis = { 2_000L },
                )
            val location = WeatherForecastLocation(45.9, 6.9, null, "Point")

            repository.forecast(location, forceRefresh = false)
            repository.forecast(location, forceRefresh = false)
            chosen = WeatherForecastModel.ECMWF
            val switched = repository.forecast(location, forceRefresh = false)

            assertEquals(2, requests)
            assertEquals("ecmwf_ifs", switched.forecast.model)
        }

    @Test
    fun `stored and saved model values read back, unknown ones as Automatic`() {
        WeatherForecastModel.entries.forEach { model ->
            assertEquals(model, WeatherForecastModel.fromStorageValue(model.storageValue))
            assertEquals(model, WeatherForecastModel.fromApiModel(model.apiModel))
        }
        assertEquals(WeatherForecastModel.AUTOMATIC, WeatherForecastModel.fromStorageValue("retired"))
        assertNull(WeatherForecastModel.AUTOMATIC.apiModel)
        assertFalse(WeatherForecastModel.entries.drop(1).any { it.apiModel == null })
    }

    private fun minimalForecast(location: WeatherForecastLocation) =
        WeatherForecast(
            location = location,
            fetchedAtEpochMillis = 1_500L,
            current = WeatherCurrentConditions(null, null, null, null, null),
            nextHour = null,
        )

    private companion object {
        val TWO_MODEL_REPLY =
            """
            {
              "timezone": "Europe/Paris",
              "current": {"time": "2026-11-28T10:00", "temperature_2m": 1.0},
              "hourly": {
                "time": ["2026-11-28T10:00", "2026-11-28T11:00", "2026-11-28T12:00"],
                "temperature_2m_meteofrance_seamless": [1.5, 2.5, null],
                "precipitation_probability_meteofrance_seamless": [null, null, null],
                "temperature_2m_best_match": [8.0, 8.5, 9.0],
                "precipitation_probability_best_match": [10, 20, 30]
              },
              "daily": {
                "time": ["2026-11-28"],
                "temperature_2m_max_best_match": [4.0]
              }
            }
            """.trimIndent()
    }
}
