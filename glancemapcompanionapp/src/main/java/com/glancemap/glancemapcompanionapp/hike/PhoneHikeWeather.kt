package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.weather.WEATHER_LAPSE_RATE_CELSIUS_PER_METER
import com.glancemap.glancemapcompanionapp.weather.WeatherHourlyOutlook
import com.glancemap.glancemapcompanionapp.weather.placeElevationMeters
import com.glancemap.glancemapcompanionapp.weather.weatherOutlookAt
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/** At most this many places along a route get a forecast. */
private const val MAX_WEATHER_POSITIONS = 8

/** A high or low point this close to a place already sampled adds nothing: it shares its forecast. */
private const val WEATHER_POSITION_MIN_GAP_METERS = 250.0

/**
 * The places along the route that get a forecast: the start, the finish, the highest and the lowest point always,
 * then the middle and the checkpoints, spread evenly when there are too many. The high point is where cold, wind
 * and snow matter most, and the low point is where the valley weather is, so neither is left to chance.
 */
internal fun phoneHikeWeatherPositions(
    model: PhoneHikeRouteModel,
    plan: PhoneHikePlan,
): List<PhoneHikePosition> {
    val total = model.totalDistanceMeters
    val fixed = mutableListOf(0.0, total)
    model.graphPoints.elevationExtremes().forEach { meters ->
        if (fixed.none { abs(it - meters) < WEATHER_POSITION_MIN_GAP_METERS }) fixed += meters
    }
    val others =
        (listOf(total / 2.0) + model.orderedCheckpoints(plan).map { it.second.distanceMeters })
            .filter { meters -> fixed.none { it == meters } }
            .distinct()
            .sorted()
    val room = MAX_WEATHER_POSITIONS - fixed.size
    val kept =
        if (others.size <= room) {
            others
        } else {
            (0 until room).map { others[(it * others.lastIndex / (room - 1).toDouble()).roundToInt()] }
        }
    return (fixed + kept).distinct().sorted().mapNotNull(model::atDistance)
}

/** Where the route is highest and where it is lowest, the first of each on a tie. */
private fun List<PhoneHikeGraphPoint>.elevationExtremes(): List<Double> {
    val known = filter { it.elevationMeters?.isFinite() == true }
    return listOfNotNull(
        known.maxByOrNull { it.elevationMeters ?: 0.0 }?.distanceMeters,
        known.minByOrNull { it.elevationMeters ?: 0.0 }?.distanceMeters,
    )
}

internal fun PhoneHikeUiState.routeZone(): ZoneId =
    sequenceOf(plan?.zoneId, weather.firstOrNull()?.forecast?.timeZoneId)
        .mapNotNull { id -> id?.let { runCatching { ZoneId.of(it) }.getOrNull() } }
        .firstOrNull() ?: ZoneId.systemDefault()

@Suppress("LongParameterList") // Keeps the existing explicit inputs unchanged.
internal fun phoneHikeArrivalInstant(
    model: PhoneHikeRouteModel,
    plan: PhoneHikePlan,
    position: PhoneHikePosition,
    zone: ZoneId,
    current: PhoneHikePosition? = null,
    now: Instant? = null,
): Instant? {
    if (current != null && now != null && position.distanceMeters >= current.distanceMeters) {
        val futureStops =
            model
                .orderedCheckpoints(plan)
                .filter {
                    it.second.distanceMeters > current.distanceMeters + 0.01 &&
                        it.second.distanceMeters < position.distanceMeters - 0.01
                }.sumOf { it.first.stopMinutes * 60L }
        return now.plusSeconds(
            (position.elapsedSeconds - current.elapsedSeconds).toLong().coerceAtLeast(0L) + futureStops,
        )
    }
    return plan.departureInstant(zone)?.plusSeconds(model.plannedSecondsAt(position, plan).toLong())
}

internal fun PhoneHikeWeatherSample.outlookAt(
    instant: Instant,
    fallbackZone: ZoneId,
): WeatherHourlyOutlook? = hourInstants(fallbackZone).outlookAt(instant)

/** The forecast hours with their parsed instants, in forecast order; parsing them is the costly part of a lookup. */
private fun PhoneHikeWeatherSample.hourInstants(fallbackZone: ZoneId): List<Pair<WeatherHourlyOutlook, Instant>> {
    val zone = forecast.timeZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: fallbackZone
    return forecast.hourly.mapNotNull { hour ->
        hour.timeIso8601
            ?.let { runCatching { LocalDateTime.parse(it).atZone(zone).toInstant() }.getOrNull() }
            ?.let { hour to it }
    }
}

/** The forecast at [instant]: see [weatherOutlookAt] for which hour each value comes from. */
private fun List<Pair<WeatherHourlyOutlook, Instant>>.outlookAt(instant: Instant): WeatherHourlyOutlook? {
    val stamp = { hour: Pair<WeatherHourlyOutlook, Instant> -> hour.second.epochSecond }
    return weatherOutlookAt(this, instant.epochSecond, stamp, { it.first })
}

/**
 * The temperatures moved from the forecast's own height to the trail's at this moment, by the standard 0.65 °C per
 * 100 m that Open-Meteo itself uses, so a summit between two forecast places reads colder than either of them.
 * The rest is left as forecast: rain, wind and the freezing level do not follow that rule.
 */
internal fun WeatherHourlyOutlook.atTrailHeight(
    forecastElevationMeters: Double?,
    trailElevationMeters: Double?,
): WeatherHourlyOutlook {
    val from = forecastElevationMeters?.takeIf(Double::isFinite)
    val to = trailElevationMeters?.takeIf(Double::isFinite)
    val shift = if (from == null || to == null) 0.0 else (from - to) * WEATHER_LAPSE_RATE_CELSIUS_PER_METER
    return if (shift == 0.0) {
        this
    } else {
        copy(
            temperatureCelsius = temperatureCelsius?.plus(shift),
            apparentTemperatureCelsius = apparentTemperatureCelsius?.plus(shift),
        )
    }
}

internal data class PhoneHikeForecastMatch(
    val sample: PhoneHikeWeatherSample,
    val outlook: WeatherHourlyOutlook,
)

internal class PhoneHikeForecastLookup(
    model: PhoneHikeRouteModel,
    plan: PhoneHikePlan,
    samples: List<PhoneHikeWeatherSample>,
) {
    private val locations =
        phoneHikeWeatherPositions(model, plan).map { expected ->
            expected.distanceMeters to
                samples.firstOrNull {
                    it.segmentIndex == expected.segmentIndex && abs(it.fraction - expected.fraction) < 0.000001
                }
        }

    fun at(
        position: PhoneHikePosition,
        instant: Instant,
        zone: ZoneId,
    ): PhoneHikeForecastMatch? {
        val index = locations.indices.minByOrNull { abs(locations[it].first - position.distanceMeters) }
        val sample = index?.let { locations[it].second } ?: return null
        val forecastHeight = sample.forecast.placeElevationMeters()
        return hoursAt(index, sample, zone).outlookAt(instant)?.let { outlook ->
            PhoneHikeForecastMatch(sample, outlook.atTrailHeight(forecastHeight, position.elevationMeters))
        }
    }

    // The weather bands, summary and chart each look up hundreds of moments, so each location's hours are parsed once
    // per zone instead of on every lookup.
    private val parsedHours = arrayOfNulls<Pair<ZoneId, List<Pair<WeatherHourlyOutlook, Instant>>>>(locations.size)

    private fun hoursAt(
        index: Int,
        sample: PhoneHikeWeatherSample,
        zone: ZoneId,
    ): List<Pair<WeatherHourlyOutlook, Instant>> =
        parsedHours[index]?.takeIf { it.first == zone }?.second
            ?: sample.hourInstants(zone).also { parsedHours[index] = zone to it }

    /**
     * The loaded forecast nearest to [position], whatever the hour; a location whose forecast failed is skipped, so a
     * missing start or finish forecast does not leave the graph without the forecast around the walk.
     */
    fun sampleNear(position: PhoneHikePosition): PhoneHikeWeatherSample? {
        val meters = position.distanceMeters
        return locations.filter { it.second != null }.minByOrNull { abs(it.first - meters) }?.second
    }
}

internal enum class PhoneHikeCondition { CLEAR, CLOUDY, RAIN, SNOW, STORM }

internal fun phoneHikeCondition(code: Int?): PhoneHikeCondition? =
    when (code) {
        0, 1 -> PhoneHikeCondition.CLEAR
        2, 3, 45, 48 -> PhoneHikeCondition.CLOUDY
        51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> PhoneHikeCondition.RAIN
        71, 73, 75, 77, 85, 86 -> PhoneHikeCondition.SNOW
        95, 96, 99 -> PhoneHikeCondition.STORM
        else -> null
    }

internal data class PhoneHikeWeatherBand(
    val startSeconds: Double,
    val endSeconds: Double,
    val condition: PhoneHikeCondition?,
)

internal fun phoneHikeWeatherBands(
    timeline: PhoneHikeTimeline,
    lookup: PhoneHikeForecastLookup,
    departure: Instant?,
    zone: ZoneId,
): List<PhoneHikeWeatherBand> {
    if (departure == null || timeline.totalSeconds <= 0.0) return emptyList()
    val count = (timeline.totalSeconds / 600.0).roundToInt().coerceIn(64, 384)
    val bands = mutableListOf<PhoneHikeWeatherBand>()
    repeat(count) { index ->
        val start = timeline.totalSeconds * index / count
        val end = timeline.totalSeconds * (index + 1) / count
        val middle = (start + end) / 2.0
        val position = timeline.atSeconds(middle)
        val code = lookup.at(position, departure.plusSeconds(middle.toLong()), zone)?.outlook?.weatherCode
        val condition = phoneHikeCondition(code)
        val previous = bands.lastOrNull()
        if (previous != null && previous.condition == condition) {
            bands[bands.lastIndex] = previous.copy(endSeconds = end)
        } else {
            bands += PhoneHikeWeatherBand(start, end, condition)
        }
    }
    return bands
}
