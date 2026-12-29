package com.glancemap.glancemapcompanionapp.map.weather

import com.glancemap.glancemapcompanionapp.hike.PhoneHikeForecastLookup
import com.glancemap.glancemapcompanionapp.hike.PhoneHikePlan
import com.glancemap.glancemapcompanionapp.hike.PhoneHikePosition
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeRouteModel
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeTimeline
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeWeatherSample
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxColorMode
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.weather.WeatherHourlyOutlook
import com.glancemap.trailcore.geo.GeoPoint
import java.time.Instant
import java.time.ZoneId
import kotlin.math.ceil

/** Ids of the coloured parts of the route start with this; they get no start and end markers of their own. */
internal const val WEATHER_MAP_ROUTE_OVERLAY_PREFIX = "weather/"

/** The weather may change within a few minutes' walk, but not faster than this. */
private const val STEP_SECONDS = 300.0
private const val MIN_STEPS = 12
private const val MAX_STEPS = 480

/** The open activity as planned: where the hiker is at each moment. Costly to build, so off the main thread. */
internal class WeatherMapWalk(
    val model: PhoneHikeRouteModel,
    private val plan: PhoneHikePlan,
    private val departure: Instant,
    private val zone: ZoneId,
) {
    private val timeline = PhoneHikeTimeline(model, plan)

    /** The route itself, without the margin a forecast is loaded with. */
    val bounds: WeatherMapArea = requireNotNull(weatherMapBounds(model.route.points.map { it.location }))
    val departureEpochSeconds: Long = departure.epochSecond
    val arrivalEpochSeconds: Long = departureEpochSeconds + ceil(timeline.totalSeconds).toLong()

    private val places: List<Pair<Long, PhoneHikePosition>> =
        ceil(timeline.totalSeconds / STEP_SECONDS).toInt().coerceIn(MIN_STEPS, MAX_STEPS).let { count ->
            (0..count).map { index ->
                val seconds = timeline.totalSeconds * index / count
                departureEpochSeconds + seconds.toLong() to timeline.atSeconds(seconds)
            }
        }

    /** Null before the start and after the finish. */
    fun placeAt(epochSeconds: Long): GeoPoint? =
        (epochSeconds - departureEpochSeconds)
            .takeIf { epochSeconds in departureEpochSeconds..arrivalEpochSeconds }
            ?.let { timeline.atSeconds(it.toDouble()).coordinate }

    fun epochSecondsAt(position: PhoneHikePosition): Long {
        val walked = timeline.secondsAt(position).toLong()
        return departureEpochSeconds + walked
    }

    /**
     * The weather met on the way: from the map's [forecast] where it reaches, so the route agrees with the areas drawn
     * around it, else from the activity's own [samples], which are often on the phone when the map's forecast is not.
     */
    fun steps(
        forecast: WeatherMapForecast?,
        samples: List<PhoneHikeWeatherSample>,
    ): List<WeatherMapStep> {
        val lookup = samples.takeIf { it.isNotEmpty() }?.let { PhoneHikeForecastLookup(model, plan, it) }
        return places.map { (time, place) ->
            WeatherMapStep(
                epochSeconds = time,
                meters = place.distanceMeters,
                condition =
                    forecast?.conditionAt(place.coordinate, time)
                        ?: lookup?.at(place, Instant.ofEpochSecond(time), zone)?.outlook?.weatherMapCondition(),
            )
        }
    }

    /** One line per kind of weather met, drawn over the route in the user's own track width. */
    fun overlays(
        steps: List<WeatherMapStep>,
        settings: PhoneMapGpxSettings,
    ): List<PhoneMapGpxOverlay> =
        weatherMapStretches(steps).groupBy(WeatherMapStretch::kind).map { (kind, stretches) ->
            PhoneMapGpxOverlay(
                id = WEATHER_MAP_ROUTE_OVERLAY_PREFIX + kind.name.lowercase(),
                displayName = model.route.title,
                segments =
                    stretches
                        .flatMap { weatherMapLines(model.trackPoints, model.distances, it) }
                        .map { PhoneMapRouteSegment(it) },
                settings =
                    settings.copy(
                        trackColorArgb = kind.routeColor,
                        colorMode = PhoneMapGpxColorMode.SOLID,
                        trackOpacityPercent = FULL_OPACITY_PERCENT,
                        // The route below has them already.
                        directionArrowsEnabled = false,
                    ),
            )
        }

    private companion object {
        const val FULL_OPACITY_PERCENT = 100
    }
}

/** Null when the hour says nothing about rain or snow. */
internal fun WeatherHourlyOutlook.weatherMapCondition(): WeatherMapCondition? {
    if (precipitationMillimeters == null && weatherCode == null) return null
    val rate = precipitationMillimeters?.takeIf(Double::isFinite) ?: 0.0
    val kind = weatherMapKind(rate, snowfallCentimeters, weatherCode)
    val falls = kind == WeatherMapKind.STORM || rate >= WeatherMapLevel.LIGHT.fromMillimetersPerHour
    return if (kind == null || !falls) WeatherMapCondition.DRY else WeatherMapCondition(kind, rate)
}

private const val HOUR = 3_600L

/** A start this close shows the weather from now on; a later one from an hour before. */
private const val SOON_SECONDS = 6 * HOUR

/** With no activity planned, the map shows a day ahead: the longest that still comes in quarter hours. */
private const val PLACE_SPAN_SECONDS = 24 * HOUR

internal fun WeatherMapWalk.target(now: Long): WeatherMapTarget {
    val arrival = arrivalEpochSeconds
    return weatherMapWalkTarget(bounds, departureEpochSeconds, arrival, now)
}

internal fun weatherMapWalkTarget(
    bounds: WeatherMapArea,
    departureEpochSeconds: Long,
    arrivalEpochSeconds: Long,
    nowEpochSeconds: Long,
): WeatherMapTarget {
    val soon = departureEpochSeconds - nowEpochSeconds <= SOON_SECONDS
    val start = if (soon) nowEpochSeconds else departureEpochSeconds - HOUR
    return WeatherMapTarget(bounds, start, maxOf(arrivalEpochSeconds, start) + HOUR)
}

/** The place in the middle of the map and the [view] around it, for the hours ahead. */
internal fun weatherMapPlaceTarget(
    place: GeoPoint,
    nowEpochSeconds: Long,
    view: WeatherMapSpan?,
): WeatherMapTarget =
    WeatherMapTarget(
        bounds = WeatherMapArea(place.latitude, place.longitude, place.latitude, place.longitude),
        startEpochSeconds = nowEpochSeconds,
        endEpochSeconds = nowEpochSeconds + PLACE_SPAN_SECONDS,
        view = view,
    )
