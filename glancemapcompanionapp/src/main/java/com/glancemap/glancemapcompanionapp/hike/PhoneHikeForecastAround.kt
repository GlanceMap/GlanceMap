package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat
import com.glancemap.glancemapcompanionapp.weather.WeatherHourlyOutlook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.ceil

/**
 * The forecast already loaded for the walk, read before the start and after the finish so the graph can zoom out
 * past the walk: the start point's forecast before it, the finish point's after it. Nothing more is fetched; the
 * axis ends where the loaded hours end (about 10 days from the fetch). The walk itself does not move: only the
 * start slider moves it.
 */
internal class PhoneHikeForecastAround(
    /** The whole axis in seconds from departure: from the first loaded hour to the last, around the walk. */
    val axis: ClosedFloatingPointRange<Double>,
    /** Sky tints before, during and after the walk, in order. */
    val bands: List<PhoneHikeWeatherBand>,
    /** Rain bars, freezing level and night before, during and after the walk. */
    val chart: PhoneHikeWeatherChart,
    /** Every loaded hour on the axis, in and around the walk, for the zoomed-out icon row. */
    val marks: List<PhoneHikeHourMark>,
)

/** A loaded forecast hour outside the walk, as the part of the axis it covers. */
private class AroundHour(
    val instant: Instant,
    val from: Double,
    val to: Double,
    val outlook: WeatherHourlyOutlook,
    val sample: PhoneHikeWeatherSample,
)

private const val HALF_HOUR_SECONDS = 1_800.0

/** The forecast around a walk of some length, with the walk's own sky and chart joined in; null without one. */
internal fun phoneHikeForecastAround(
    inputs: PhoneHikeGraphInputs,
    lookup: PhoneHikeForecastLookup,
    departure: Instant,
): PhoneHikeForecastAround? {
    val timeline = inputs.timeline
    val total = timeline.totalSeconds
    val before =
        lookup
            .sampleNear(timeline.atSeconds(0.0))
            ?.aroundHours(departure, inputs.zone) { center ->
                center < 0.0
            }.orEmpty()
            .map { it.clippedTo(Double.NEGATIVE_INFINITY, 0.0) }
    val after =
        lookup
            .sampleNear(timeline.atSeconds(total))
            ?.aroundHours(departure, inputs.zone) { center ->
                center > total
            }.orEmpty()
            .map { it.clippedTo(total, Double.POSITIVE_INFINITY) }
    if (before.isEmpty() && after.isEmpty()) return null
    val walkMarks = phoneHikeHourMarks(timeline, lookup, departure, inputs.zone, maxMarks = Int.MAX_VALUE)
    return PhoneHikeForecastAround(
        axis = (before.firstOrNull()?.from ?: 0.0)..(after.lastOrNull()?.to ?: total),
        bands = before.map { it.band() } + inputs.bands + after.map { it.band() },
        chart = aroundChart(before, inputs.weather, after, inputs.zone),
        marks = (before + after).map { it.mark(departure, inputs.zone) }.plus(walkMarks).sortedBy { it.seconds },
    )
}

private fun PhoneHikeWeatherSample.aroundHours(
    departure: Instant,
    fallbackZone: ZoneId,
    keep: (Double) -> Boolean,
): List<AroundHour> {
    val zone = forecast.timeZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: fallbackZone
    return forecast.hourly
        .mapNotNull { hour ->
            val instant =
                hour.timeIso8601?.let { runCatching { LocalDateTime.parse(it).atZone(zone).toInstant() }.getOrNull() }
                    ?: return@mapNotNull null
            val center = (instant.epochSecond - departure.epochSecond).toDouble()
            if (!keep(center)) return@mapNotNull null
            AroundHour(instant, center - HALF_HOUR_SECONDS, center + HALF_HOUR_SECONDS, hour, this)
        }.sortedBy { it.from }
}

private val AroundHour.freezingLevel: Double? get() = outlook.freezingLevelHeightMeters

private fun AroundHour.clippedTo(
    low: Double,
    high: Double,
) = AroundHour(instant, from.coerceIn(low, high), to.coerceIn(low, high), outlook, sample)

private fun AroundHour.band() = PhoneHikeWeatherBand(from, to, phoneHikeCondition(outlook.weatherCode))

private fun AroundHour.mark(
    departure: Instant,
    zone: ZoneId,
) = PhoneHikeHourMark(
    seconds = (instant.epochSecond - departure.epochSecond).toDouble(),
    instant = instant,
    symbol = phoneHikeSymbol(outlook.weatherCode),
    temperatureCelsius = outlook.temperatureCelsius,
    night = phoneHikeIsDark(sample, instant, zone),
)

/** Each side's hours as chart points at their start, closed by an empty point so its last hour gets its bar. */
private fun aroundChart(
    before: List<AroundHour>,
    walk: PhoneHikeWeatherChart?,
    after: List<AroundHour>,
    zone: ZoneId,
): PhoneHikeWeatherChart {
    fun points(hours: List<AroundHour>) =
        hours
            .map { PhoneHikeChartPoint(it.from, it.outlook.precipitationMillimeters, it.freezingLevel) }
            .plus(listOfNotNull(hours.lastOrNull()?.let { PhoneHikeChartPoint(it.to, null, null) }))

    fun darkness(hours: List<AroundHour>): List<ClosedFloatingPointRange<Double>> {
        val runs = mutableListOf<ClosedFloatingPointRange<Double>>()
        hours.filter { phoneHikeIsDark(it.sample, it.instant, zone) }.forEach { hour ->
            val last = runs.lastOrNull()
            if (last != null && last.endInclusive >= hour.from) {
                runs[runs.lastIndex] = last.start..hour.to
            } else {
                runs += hour.from..hour.to
            }
        }
        return runs
    }
    return PhoneHikeWeatherChart(
        points = points(before) + walk?.points.orEmpty() + points(after),
        darkness =
            (darkness(before) + walk?.darkness.orEmpty() + darkness(after)).filter { it.endInclusive > it.start },
    )
}

/** Hour strides the zoomed-out icon row may take; from a day up, one mark a day at noon. */
private val HOUR_STRIDES = listOf(1, 2, 3, 4, 6, 12, 24, 48, 72, 120, 240)
private const val MAX_AROUND_MARKS = 7
private const val HOURS_PER_DAY = 24
private const val NOON = 12

/**
 * At most [maxMarks] of [marks], on round local hours so the icons do not jump while panning: every 1, 2, 3, 4, 6
 * or 12 hours, then one a day at noon, labelled with the day.
 */
internal fun phoneHikeThinnedMarks(
    marks: List<PhoneHikeHourMark>,
    zone: ZoneId,
    maxMarks: Int = MAX_AROUND_MARKS,
): List<PhoneHikeHourMark> {
    val needed = ceil(marks.size / maxMarks.toDouble()).toInt().coerceAtLeast(1)
    val stride = HOUR_STRIDES.firstOrNull { it >= needed } ?: needed
    return marks.mapNotNull { mark ->
        val local = mark.instant.atZone(zone)
        when {
            local.minute != 0 -> null
            stride < HOURS_PER_DAY -> mark.takeIf { local.hour % stride == 0 }
            local.hour != NOON -> null
            local.toLocalDate().toEpochDay() % (stride / HOURS_PER_DAY) == 0L -> mark.copy(dayLabel = true)
            else -> null
        }
    }
}

private val dayTick: DateTimeFormatter get() = DateTimeFormatter.ofPattern("EEE d")

/** The label above a forecast icon: the clock, or the day for the one-a-day marks. */
internal fun phoneHikeTickText(
    mark: PhoneHikeHourMark,
    zone: ZoneId,
): String = mark.instant.atZone(zone).format(if (mark.dayLabel) dayTick else PhoneClockFormat.time)

/**
 * The forecast around the walk for [inputs], kept while they last, and the [zoom]'s axis widened to it so a zoom out
 * can reach past the walk. It is built off the main thread: reading about ten days of hours (times, night) stalled
 * frames on older phones, so the graph shows the walk first and widens once the hours around it are ready. A result
 * built for older inputs (the start being dragged) is not drawn, so the walk's own sky and rain follow at once; its
 * axis is kept meanwhile so a zoomed-out view does not jump.
 */
@Composable
internal fun rememberPhoneHikeForecastAround(
    inputs: PhoneHikeGraphInputs,
    zoom: PhoneHikeGraphZoom,
): PhoneHikeForecastAround? {
    val build by
        produceState<PhoneHikeForecastAroundBuild?>(
            null,
            inputs.timeline,
            inputs.lookup,
            inputs.departure,
            inputs.zone,
            inputs.bands,
            inputs.weather,
        ) {
            val lookup = inputs.lookup
            val departure = inputs.departure
            val walkWeather = inputs.weather?.takeIf { inputs.timeline.totalSeconds > 0.0 }
            value =
                if (lookup == null || departure == null || walkWeather == null) {
                    PhoneHikeForecastAroundBuild(inputs, null, 0L)
                } else {
                    withContext(Dispatchers.Default) {
                        val startedAt = System.nanoTime()
                        val around = phoneHikeForecastAround(inputs, lookup, departure)
                        PhoneHikeForecastAroundBuild(inputs, around, (System.nanoTime() - startedAt) / NANOS_PER_MS)
                    }
                }
        }
    val around = build?.takeIf { it.isFor(inputs) }?.around
    val axis = build?.around?.axis ?: 0.0..inputs.timeline.totalSeconds
    LaunchedEffect(zoom, axis) {
        zoom.setAxis(axis)
        val reason =
            when {
                around != null -> "forecast"
                inputs.lookup == null -> "no_lookup"
                inputs.departure == null -> "no_departure"
                inputs.weather == null -> "no_weather"
                else -> "no_hours_around"
            }
        PhoneDebugCapture.log(
            "PhoneHike",
            "event=graph_axis start_s=${axis.start.toLong()} end_s=${axis.endInclusive.toLong()} " +
                "walk_s=${inputs.timeline.totalSeconds.toLong()} source=$reason build_ms=${build?.durationMs ?: 0L}",
        )
    }
    return around
}

/** The forecast around the walk, the inputs it was built for, and how long building it took, for the capture. */
private class PhoneHikeForecastAroundBuild(
    private val inputs: PhoneHikeGraphInputs,
    val around: PhoneHikeForecastAround?,
    val durationMs: Long,
) {
    /** Same keys, compared the same way, as the build's restart keys. */
    fun isFor(current: PhoneHikeGraphInputs): Boolean =
        inputs.timeline == current.timeline &&
            inputs.lookup == current.lookup &&
            inputs.departure == current.departure &&
            inputs.zone == current.zone &&
            inputs.bands == current.bands &&
            inputs.weather == current.weather
}

private const val NANOS_PER_MS = 1_000_000L
