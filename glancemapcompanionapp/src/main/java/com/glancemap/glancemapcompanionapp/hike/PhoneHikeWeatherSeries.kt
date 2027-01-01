package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.weather.WeatherHourlyOutlook
import com.glancemap.glancemapcompanionapp.weather.weatherDetailStepHours
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

private const val STEP_SECONDS = 600.0
private const val MIN_STEPS = 16
private const val MAX_STEPS = 384
private const val DEFAULT_MAX_MARKS = 7

/** One point of the planned timeline with the forecast the profile would show there. */
internal data class PhoneHikeWeatherStep(
    val seconds: Double,
    val meters: Double,
    val sample: PhoneHikeWeatherSample?,
    val outlook: WeatherHourlyOutlook?,
    /** The trail's height at this moment, when the GPX has heights. */
    val elevationMeters: Double? = null,
)

/**
 * Walks the planned timeline about every ten minutes using the nearest route sample and forecast hour,
 * so warnings, chart overlays and bands all read the same forecast at the same moment.
 */
internal fun phoneHikeWeatherSteps(
    timeline: PhoneHikeTimeline,
    lookup: PhoneHikeForecastLookup,
    departure: Instant,
    zone: ZoneId,
): List<PhoneHikeWeatherStep> {
    if (timeline.totalSeconds <= 0.0) return emptyList()
    val count = ceil(timeline.totalSeconds / STEP_SECONDS).toInt().coerceIn(MIN_STEPS, MAX_STEPS)
    return (0..count).map { index ->
        val seconds = timeline.totalSeconds * index / count
        val position = timeline.atSeconds(seconds)
        val match = lookup.at(position, departure.plusSeconds(seconds.toLong()), zone)
        PhoneHikeWeatherStep(seconds, position.distanceMeters, match?.sample, match?.outlook, position.elevationMeters)
    }
}

internal data class PhoneHikeChartPoint(
    val seconds: Double,
    val precipitationMillimeters: Double?,
    val freezingLevelMeters: Double?,
)

/** Background series for the planned-timeline chart, in timeline seconds. */
internal data class PhoneHikeWeatherChart(
    val points: List<PhoneHikeChartPoint>,
    /** Planned-time ranges between sunset and sunrise at the matched route sample. */
    val darkness: List<ClosedFloatingPointRange<Double>>,
) {
    val hasRain: Boolean get() = points.any { (it.precipitationMillimeters ?: 0.0) > 0.0 }
    val hasFreezingLevel: Boolean get() = points.any { it.freezingLevelMeters != null }
}

internal fun phoneHikeWeatherChart(
    steps: List<PhoneHikeWeatherStep>,
    departure: Instant,
    zone: ZoneId,
): PhoneHikeWeatherChart {
    val points =
        steps.map {
            PhoneHikeChartPoint(
                it.seconds,
                it.outlook?.precipitationMillimeters,
                it.outlook?.freezingLevelHeightMeters,
            )
        }
    val darkness = mutableListOf<ClosedFloatingPointRange<Double>>()
    steps.forEachIndexed { index, step ->
        if (!phoneHikeIsDark(step.sample, departure.plusSeconds(step.seconds.toLong()), zone)) return@forEachIndexed
        val end = steps.getOrNull(index + 1)?.seconds ?: step.seconds
        val last = darkness.lastOrNull()
        if (last != null && last.endInclusive >= step.seconds) {
            darkness[darkness.lastIndex] = last.start..end
        } else {
            darkness += step.seconds..end
        }
    }
    return PhoneHikeWeatherChart(points, darkness.filter { it.endInclusive > it.start })
}

/** False when the forecast has no sunrise/sunset for that local day. */
internal fun phoneHikeIsDark(
    sample: PhoneHikeWeatherSample?,
    instant: Instant,
    fallbackZone: ZoneId,
): Boolean {
    val forecast = sample?.forecast
    val zone = forecast?.timeZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: fallbackZone
    val local = instant.atZone(zone)
    val day = forecast?.daily?.firstOrNull { it.date == local.toLocalDate().toString() }
    val sunrise = day?.sunriseIso8601?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
    val sunset = day?.sunsetIso8601?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
    val time = local.toLocalDateTime()
    return sunrise != null && time.isBefore(sunrise) || sunset != null && time.isAfter(sunset)
}

internal enum class PhoneHikeStopKind { START, CHECKPOINT, FINISH }

/** One row of the Stops list: the start, a checkpoint or break, or the finish, at its planned arrival. */
internal data class PhoneHikeRouteWeatherStop(
    val kind: PhoneHikeStopKind,
    val name: String?,
    val meters: Double,
    val seconds: Double,
    val arrival: Instant?,
    val outlook: WeatherHourlyOutlook?,
    val checkpoint: PhoneHikeCheckpoint? = null,
    val position: PhoneHikePosition? = null,
)

/** Start, every checkpoint in route order, then the finish, each with the forecast on arrival when known. */
internal fun phoneHikeRouteWeatherStops(
    model: PhoneHikeRouteModel,
    plan: PhoneHikePlan,
    lookup: PhoneHikeForecastLookup,
    departure: Instant?,
    zone: ZoneId,
): List<PhoneHikeRouteWeatherStop> {
    val timeline = PhoneHikeTimeline(model, plan)
    val ends =
        listOfNotNull(
            model.atDistance(0.0)?.let { Triple(PhoneHikeStopKind.START, null, it) },
            model.atDistance(model.totalDistanceMeters)?.let { Triple(PhoneHikeStopKind.FINISH, null, it) },
        )
    val checkpoints = model.orderedCheckpoints(plan).map { Triple(PhoneHikeStopKind.CHECKPOINT, it.first, it.second) }
    return (ends.take(1) + checkpoints + ends.drop(1)).map { (kind, checkpoint, position) ->
        val seconds = timeline.secondsAt(position)
        val arrival = departure?.plusSeconds(seconds.toLong())
        PhoneHikeRouteWeatherStop(
            kind,
            checkpoint?.name,
            position.distanceMeters,
            seconds,
            arrival,
            arrival?.let { lookup.at(position, it, zone)?.outlook },
            checkpoint,
            position,
        )
    }
}

/** Weather symbol drawn on the timeline; finer than [PhoneHikeCondition] so partly cloudy and fog read apart. */
internal enum class PhoneHikeSymbol { CLEAR, PARTLY_CLOUDY, CLOUDY, FOG, RAIN, SNOW, STORM }

internal fun phoneHikeSymbol(code: Int?): PhoneHikeSymbol? =
    when (code) {
        0 -> PhoneHikeSymbol.CLEAR
        1, 2 -> PhoneHikeSymbol.PARTLY_CLOUDY
        3 -> PhoneHikeSymbol.CLOUDY
        45, 48 -> PhoneHikeSymbol.FOG
        else ->
            when (phoneHikeCondition(code)) {
                PhoneHikeCondition.RAIN -> PhoneHikeSymbol.RAIN
                PhoneHikeCondition.SNOW -> PhoneHikeSymbol.SNOW
                PhoneHikeCondition.STORM -> PhoneHikeSymbol.STORM
                else -> null
            }
    }

/** One icon of the timeline's top row: the forecast at a whole hour of the planned hike. */
internal data class PhoneHikeHourMark(
    val seconds: Double,
    val instant: Instant,
    val symbol: PhoneHikeSymbol?,
    val temperatureCelsius: Double?,
    val night: Boolean,
    /** Zoomed out over days, one mark a day: the time axis names the day rather than the hour. */
    val dayLabel: Boolean = false,
)

/**
 * Whole local hours inside the planned hike, thinned to at most [maxMarks] so icons never crowd. Further ahead
 * than two days only every third hour shows, and beyond five days every sixth ([weatherDetailStepHours]).
 * A hike shorter than an hour, or than that step, gets one mark at its midpoint.
 */
internal fun phoneHikeHourMarks(
    timeline: PhoneHikeTimeline,
    lookup: PhoneHikeForecastLookup,
    departure: Instant,
    zone: ZoneId,
    maxMarks: Int = DEFAULT_MAX_MARKS,
): List<PhoneHikeHourMark> {
    if (timeline.totalSeconds <= 0.0) return emptyList()
    val finish = departure.plusSeconds(timeline.totalSeconds.toLong())
    val startHour = departure.atZone(zone).truncatedTo(ChronoUnit.HOURS).toInstant()
    val every = weatherDetailStepHours(Duration.between(Instant.now(), departure).toDays())
    val hours =
        generateSequence(if (startHour < departure) startHour.plus(1, ChronoUnit.HOURS) else startHour) {
            it.plus(1, ChronoUnit.HOURS)
        }.takeWhile { it <= finish }
            .filter { it.atZone(zone).hour % every == 0 }
            .toList()
            .ifEmpty { listOf(departure.plusSeconds((timeline.totalSeconds / 2).toLong())) }
    val stride = ceil(hours.size / maxMarks.toDouble()).toInt().coerceAtLeast(1)
    return hours.filterIndexed { index, _ -> index % stride == 0 }.map { instant ->
        val seconds = (instant.epochSecond - departure.epochSecond).toDouble()
        val match = lookup.at(timeline.atSeconds(seconds), instant, zone)
        PhoneHikeHourMark(
            seconds,
            instant,
            phoneHikeSymbol(match?.outlook?.weatherCode),
            match?.outlook?.temperatureCelsius,
            phoneHikeIsDark(match?.sample, instant, zone),
        )
    }
}
