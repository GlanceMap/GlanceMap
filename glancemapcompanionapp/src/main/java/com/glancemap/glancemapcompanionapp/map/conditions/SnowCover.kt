package com.glancemap.glancemapcompanionapp.map.conditions

import com.glancemap.glancemapcompanionapp.map.layers.IN_APP_TILE_DOMAIN
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

// Snow on the ground as two satellites see it, one picture each a day. Clouds hide most of any single day, so
// [SnowCoverTiles] looks back over [SNOW_DAYS] days and shows the last clear views of every spot.

/** Never resolved: [SnowCoverTiles] makes these tiles itself. */
internal const val SNOW_TILE_HOST = "snow-cover$IN_APP_TILE_DOMAIN"

/** NASA draws no finer tiles; closer in, the map enlarges these. */
internal const val SNOW_MAX_ZOOM = 8

/** In December 2026 one day left 95% of the Mont Blanc area unseen, seven days 24% and ten days 1%. */
internal const val SNOW_DAYS = 10L

/** NASA is asked for the days of the first one. Both are looked at: they pass at different moments of the day. */
internal val snowSatellites = listOf("VIIRS_NOAA20_NDSI_Snow_Cover", "VIIRS_NOAA21_NDSI_Snow_Cover")

private const val NASA_SNOW_TILES = "https://gibs.earthdata.nasa.gov/wmts/epsg3857/best"
private const val NASA_SNOW_GRID = "GoogleMapsCompatible_Level8"

internal const val SNOW_DAYS_URL =
    "$NASA_SNOW_TILES/wmts.cgi?SERVICE=WMTS&REQUEST=DescribeDomains&VERSION=1.0.0&" +
        "LAYER=VIIRS_NOAA20_NDSI_Snow_Cover&TILEMATRIXSET=$NASA_SNOW_GRID&TIME=2020-01-01/"

internal fun snowSourceUrl(
    satellite: String,
    day: LocalDate,
    tile: RadarMapTile,
): String = "$NASA_SNOW_TILES/$satellite/default/$day/$NASA_SNOW_GRID/${tile.zoom}/${tile.y}/${tile.x}.png"

internal fun snowTileTemplate(day: LocalDate): String = "https://$SNOW_TILE_HOST/$day/{z}/{x}/{y}.png"

private val snowPath = Regex("""/(\d{4}-\d{2}-\d{2})/(\d)/(\d{1,3})/(\d{1,3})\.png""")

internal fun snowTilePath(path: String): Pair<LocalDate, RadarMapTile>? {
    val parts = snowPath.matchEntire(path)?.groupValues?.drop(1) ?: return null
    val (zoom, x, y) = parts.drop(1).map(String::toInt)
    val day = runCatching { LocalDate.parse(parts.first()) }.getOrNull()
    return day?.takeIf { zoom <= SNOW_MAX_ZOOM }?.let { it to RadarMapTile(zoom, x, y) }
}

internal fun snowImage(
    day: LocalDate?,
    now: Instant,
): PhoneConditionsImage? =
    usableNasaDay(day, now.atZone(ZoneOffset.UTC).toLocalDate())?.let {
        PhoneConditionsImage(
            layer = PhoneConditionsLayer.SNOW,
            tileUrl = snowTileTemplate(it),
            expiresAt = nasaDayExpiry(it),
            day = it,
        )
    }

/** What one satellite's picture says about one spot. */
internal const val SNOW_UNSEEN: Byte = 0
internal const val SNOW_NONE: Byte = 1
internal const val SNOW_SEEN: Byte = 2
internal const val SNOW_WATER: Byte = 3

/**
 * Whether the sun climbs high enough at noon to tell snow from cloud. Below [LOWEST_NOON_SUN_DEGREES] the pictures
 * show snow everywhere: in December 2026 on three quarters of Scotland's snow-free ground.
 */
internal fun snowCanBeSeen(
    latitudeRadians: Double,
    day: LocalDate,
): Boolean {
    val daysSinceSolstice = day.dayOfYear + DAYS_FROM_SOLSTICE_TO_NEW_YEAR
    val sunLatitude = -EARTH_TILT_DEGREES * cos(2 * PI * daysSinceSolstice / DAYS_IN_YEAR)
    return 90.0 - abs(Math.toDegrees(latitudeRadians) - sunLatitude) >= LOWEST_NOON_SUN_DEGREES
}

/**
 * The spots of one map tile, filled in from the newest day backwards. Thin cloud and low sun can pass for snow on a
 * single day, so only snow that the last two clear days agree on gets the dark colour.
 */
internal class SnowLookBack(
    private val tile: RadarMapTile,
) {
    private val spots = ByteArray(tile.size * tile.size)
    private var open = spots.size

    /** Older pictures can no longer change anything. */
    val decided: Boolean get() = open == 0

    /** On at least one row of the tile. */
    fun canBeSeenOn(day: LocalDate): Boolean = listOf(0, tile.size - 1).any { snowCanBeSeen(tile.latitude(it), day) }

    /** Adds the pictures of [day], which must be older than the days before it. */
    fun add(
        day: LocalDate,
        pictures: List<ByteArray>,
    ) {
        for (row in 0 until tile.size) {
            if (!snowCanBeSeen(tile.latitude(row), day)) continue
            for (index in row * tile.size until (row + 1) * tile.size) {
                val before = spots[index]
                if (before >= CLEAR) continue
                spots[index] = afterDay(before, pictures, index)
                if (spots[index] >= CLEAR) open--
            }
        }
    }

    /** One satellite that sees bare ground outweighs one that sees snow. */
    private fun afterDay(
        before: Byte,
        pictures: List<ByteArray>,
        index: Int,
    ): Byte {
        val water = pictures.any { it[index] == SNOW_WATER }
        val bare = pictures.any { it[index] == SNOW_NONE }
        val snow = pictures.any { it[index] == SNOW_SEEN }
        return when {
            water -> CLEAR
            bare -> if (before == SEEN_ONCE) MAYBE_SNOW else CLEAR
            snow -> if (before == SEEN_ONCE) SNOW else SEEN_ONCE
            else -> before
        }
    }

    fun colors(): IntArray =
        IntArray(spots.size) { index ->
            when (spots[index]) {
                SNOW -> SNOW_COLOR
                SEEN_ONCE, MAYBE_SNOW -> MAYBE_SNOW_COLOR
                CLEAR -> 0
                else -> NO_RADAR_COLOR
            }
        }

    private companion object {
        /** Nothing seen yet is 0. From [CLEAR] on, a spot is decided. */
        const val SEEN_ONCE: Byte = 1
        const val CLEAR: Byte = 2
        const val MAYBE_SNOW: Byte = 3
        const val SNOW: Byte = 4
    }
}

/** Violet, because topographic maps already use blue for water and glaciers. */
internal const val SNOW_COLOR = 0xFF4B50E6.toInt()
internal const val MAYBE_SNOW_COLOR = 0xFFB4A5FF.toInt()

private const val LOWEST_NOON_SUN_DEGREES = 10.0
private const val EARTH_TILT_DEGREES = 23.44
private const val DAYS_FROM_SOLSTICE_TO_NEW_YEAR = 10
private const val DAYS_IN_YEAR = 365.25
