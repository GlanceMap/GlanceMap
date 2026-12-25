package com.glancemap.glancemapcompanionapp.map.weather

import com.glancemap.trailcore.geo.GeoPoint
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** What falls. A thunderstorm wins over rain and snow, since it is what a hiker must avoid. */
internal enum class WeatherMapKind { RAIN, SNOW, STORM }

/** How hard it falls, from this rate in mm of water per hour; the limits are the German weather service's. */
internal enum class WeatherMapLevel(
    val fromMillimetersPerHour: Double,
) {
    LIGHT(0.2),
    MODERATE(2.5),
    HEAVY(10.0),
}

/** The weather at one place and moment; a null [kind] is dry. */
internal data class WeatherMapCondition(
    val kind: WeatherMapKind?,
    val millimetersPerHour: Double,
) {
    val isWet: Boolean get() = kind != null

    companion object {
        val DRY = WeatherMapCondition(kind = null, millimetersPerHour = 0.0)
    }
}

/** What falls in every frame, point by point in the grid's order. */
internal class WeatherMapValues(
    /** In mm of water per hour. */
    val rates: FloatArray,
    /** The [WeatherMapKind] ordinal of each of [rates], or [NO_KIND]. */
    val kinds: ByteArray,
) {
    init {
        require(rates.size == kinds.size)
    }

    val size: Int get() = rates.size

    companion object {
        const val NO_KIND: Byte = -1
    }
}

/**
 * Rain, snow and storms over a grid of places for a run of moments.
 *
 * Like Open-Meteo's, each time stamp describes the [stepSeconds] before it: with 15-minute steps the 14:15 frame is
 * the rain from 14:00 to 14:15.
 */
internal class WeatherMapForecast(
    val grid: WeatherMapGrid,
    val fetchedAtEpochMillis: Long,
    /** The stamp of the first frame. */
    val firstStampEpochSeconds: Long,
    val stepSeconds: Long,
    private val values: WeatherMapValues,
    /** Open-Meteo model chosen for this forecast; null for Automatic. */
    val model: String? = null,
) {
    init {
        require(stepSeconds > 0L)
        require(values.size > 0 && values.size % grid.size == 0)
    }

    val frameCount: Int get() = values.size / grid.size

    /** The first moment the forecast describes. */
    val startEpochSeconds: Long get() = firstStampEpochSeconds - stepSeconds

    /** The moment after the last one it describes. */
    val endEpochSeconds: Long get() = startEpochSeconds + frameCount * stepSeconds

    /** Tells two forecasts apart without comparing every value. */
    val identity: String
        get() = "$fetchedAtEpochMillis:$firstStampEpochSeconds:$stepSeconds:$frameCount:${grid.hashCode()}"

    /** True over the whole of [area] for at least some of the time range. */
    fun reaches(
        area: WeatherMapArea,
        fromEpochSeconds: Long,
        untilEpochSeconds: Long,
    ): Boolean = grid.area.contains(area) && startEpochSeconds < untilEpochSeconds && endEpochSeconds > fromEpochSeconds

    fun covers(
        fromEpochSeconds: Long,
        untilEpochSeconds: Long,
    ): Boolean = startEpochSeconds <= fromEpochSeconds && endEpochSeconds >= untilEpochSeconds

    /** The frame that describes [epochSeconds], or null outside the forecast. */
    fun frameAt(epochSeconds: Long): Int? =
        Math
            .floorDiv(epochSeconds - startEpochSeconds, stepSeconds)
            .toInt()
            .takeIf { it in 0 until frameCount }

    fun rate(
        frame: Int,
        index: Int,
    ): Float = values.rates[frame * grid.size + index]

    fun kind(
        frame: Int,
        index: Int,
    ): WeatherMapKind? = WeatherMapKind.entries.getOrNull(values.kinds[frame * grid.size + index].toInt())

    /** The weather at [point], or null where or when the forecast does not reach. */
    fun conditionAt(
        point: GeoPoint,
        epochSeconds: Long,
    ): WeatherMapCondition? {
        val frame = frameAt(epochSeconds)
        return if (frame == null || !grid.area.contains(point)) {
            null
        } else {
            val row = (point.latitude - grid.south) / grid.latitudeStep
            val column = (point.longitude - grid.west) / grid.longitudeStep
            conditionAtCell(frame, row, column)
        }
    }

    /** The rate between grid points, which is what the map draws, with the kind of the nearest point. */
    fun conditionAtCell(
        frame: Int,
        row: Double,
        column: Double,
    ): WeatherMapCondition {
        val rate = rateAtCell(frame, row, column)
        val kind = if (rate < WeatherMapLevel.LIGHT.fromMillimetersPerHour) null else kindAtCell(frame, row, column)
        return if (kind == null) WeatherMapCondition.DRY else WeatherMapCondition(kind, rate)
    }

    fun rateAtCell(
        frame: Int,
        row: Double,
        column: Double,
    ): Double {
        val south = floor(row).toInt().coerceIn(0, grid.rows - 2)
        val west = floor(column).toInt().coerceIn(0, grid.columns - 2)
        val north = (row - south).coerceIn(0.0, 1.0)
        val east = (column - west).coerceIn(0.0, 1.0)
        val southRate = lerp(rateAt(frame, south, west), rateAt(frame, south, west + 1), east)
        val northRate = lerp(rateAt(frame, south + 1, west), rateAt(frame, south + 1, west + 1), east)
        return lerp(southRate, northRate, north)
    }

    /**
     * The kind at the nearest grid point, or when that one is dry, at the nearest wet one of the four around: the
     * edge of a shower reaches a little past its last wet point.
     */
    fun kindAtCell(
        frame: Int,
        row: Double,
        column: Double,
    ): WeatherMapKind? {
        val nearest =
            kind(
                frame,
                row.roundToInt().coerceIn(0, grid.rows - 1) * grid.columns +
                    column.roundToInt().coerceIn(0, grid.columns - 1),
            )
        if (nearest != null) return nearest
        val south = floor(row).toInt().coerceIn(0, grid.rows - 2)
        val west = floor(column).toInt().coerceIn(0, grid.columns - 2)
        return listOf(south to west, south to west + 1, south + 1 to west, south + 1 to west + 1)
            .sortedBy { (r, c) -> abs(row - r) + abs(column - c) }
            .firstNotNullOfOrNull { (r, c) -> kind(frame, r * grid.columns + c) }
    }

    private fun rateAt(
        frame: Int,
        row: Int,
        column: Int,
    ): Double = rate(frame, row * grid.columns + column).toDouble()
}

private fun lerp(
    from: Double,
    to: Double,
    fraction: Double,
): Double = from + (to - from) * fraction

/** 1 cm of fresh snow is about 7 mm of water, as Open-Meteo counts it. */
private const val SNOW_CENTIMETERS_PER_WATER_MILLIMETER = 0.7

private val stormCodes = setOf(95, 96, 99)
private val snowCodes = setOf(71, 73, 75, 77, 85, 86)

/** What falls, from Open-Meteo's own weather code first, else from how much of the water is snow. */
internal fun weatherMapKind(
    millimeters: Double,
    snowfallCentimeters: Double?,
    weatherCode: Int?,
): WeatherMapKind? {
    val snowWater = (snowfallCentimeters ?: 0.0) / SNOW_CENTIMETERS_PER_WATER_MILLIMETER
    return when {
        weatherCode in stormCodes -> WeatherMapKind.STORM
        millimeters <= 0.0 -> null
        weatherCode in snowCodes || snowWater >= millimeters / 2.0 -> WeatherMapKind.SNOW
        else -> WeatherMapKind.RAIN
    }
}
