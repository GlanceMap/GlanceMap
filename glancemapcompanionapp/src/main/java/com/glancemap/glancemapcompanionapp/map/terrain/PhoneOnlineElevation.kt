package com.glancemap.glancemapcompanionapp.map.terrain

import android.content.Context
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.phoneMapDistanceMeters
import com.glancemap.trailcore.dem.MAPTERHORN_ATTRIBUTION_URL
import com.glancemap.trailcore.dem.MAPTERHORN_TILE_SIZE
import com.glancemap.trailcore.dem.MAPTERHORN_TILE_URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.tan

internal const val PHONE_ONLINE_DEM_TILE_URL = MAPTERHORN_TILE_URL
internal const val PHONE_ONLINE_DEM_ATTRIBUTION_URL = MAPTERHORN_ATTRIBUTION_URL
internal const val PHONE_ONLINE_DEM_TILE_SIZE = MAPTERHORN_TILE_SIZE

/**
 * Mapterhorn's finest zoom (about 1 m per pixel), served only where high-resolution data exists. Readings ask for
 * the zoom their scale needs up to this and fall back to coarser tiles where the server has none.
 */
internal const val PHONE_ONLINE_DEM_MAX_ZOOM = 17
private const val ONLINE_DEM_EARTH_CIRCUMFERENCE_METERS = 40_075_016.686
private const val ONLINE_DEM_MERCATOR_LIMIT = 85.05112878

/**
 * Each 512 px tile holds 1 MB of pixels. Sixteen cover four WorldWind grids of four tiles, or a measured line of
 * about 35 km at the detailed zoom, in 16 MB (the 32 tiles of 256 px used before took 8 MB).
 */
private const val ONLINE_DEM_CACHE_ENTRIES = 16

private const val ONLINE_DEM_PARALLEL_LOADS = 4
private const val ONLINE_DEM_LOAD_STRIPES = 16
internal const val PHONE_ONLINE_DEM_FAILURE_RETRY_MS = 30_000L

/** Shorter than WorldWind's five seconds between attempts, so each of those reaches the network. */
internal const val PHONE_ONLINE_DEM_FIRST_RETRY_MS = 4_000L
private const val ONLINE_DEM_FAST_RETRIES = 3
internal const val PHONE_MAP_LIVE_ELEVATION_RESAMPLE_DISTANCE_METERS = 3.0

internal data class PhoneOnlineDemTileId(
    val zoom: Int,
    val x: Int,
    val y: Int,
) {
    fun url(): String =
        PHONE_ONLINE_DEM_TILE_URL
            .replace("{z}", zoom.toString())
            .replace("{x}", x.toString())
            .replace("{y}", y.toString())

    /** The tile one zoom out that contains this one, or null at zoom 0. */
    fun parent(): PhoneOnlineDemTileId? = if (zoom == 0) null else PhoneOnlineDemTileId(zoom - 1, x shr 1, y shr 1)
}

/** Thrown by a tile fetch when the server has no tile there (HTTP 404), as opposed to failing to answer. */
internal class PhoneOnlineDemTileNotFoundException : Exception("No online elevation tile here")

internal data class PhoneOnlineDemPoint(
    val tile: PhoneOnlineDemTileId,
    val pixelX: Double,
    val pixelY: Double,
)

internal fun phoneOnlineDemPoint(
    point: PhoneMapCoordinate,
    zoom: Int = PHONE_ONLINE_DEM_MAX_ZOOM,
): PhoneOnlineDemPoint? {
    if (!point.latitude.isFinite() ||
        !point.longitude.isFinite() ||
        point.latitude !in -ONLINE_DEM_MERCATOR_LIMIT..ONLINE_DEM_MERCATOR_LIMIT
    ) {
        return null
    }
    val safeZoom = zoom.coerceIn(0, PHONE_ONLINE_DEM_MAX_ZOOM)
    val tileCount = 1 shl safeZoom
    val longitude = ((point.longitude + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
    val worldX = (longitude + 180.0) / 360.0 * tileCount
    val latitudeRadians = point.latitude * PI / 180.0
    val worldY = (1.0 - ln(tan(PI / 4.0 + latitudeRadians / 2.0)) / PI) / 2.0 * tileCount
    val tileX = floor(worldX).toInt().coerceIn(0, tileCount - 1)
    val tileY = floor(worldY).toInt().coerceIn(0, tileCount - 1)
    return PhoneOnlineDemPoint(
        tile = PhoneOnlineDemTileId(safeZoom, tileX, tileY),
        pixelX = (worldX - tileX) * PHONE_ONLINE_DEM_TILE_SIZE - 0.5,
        pixelY = (worldY - tileY) * PHONE_ONLINE_DEM_TILE_SIZE - 0.5,
    )
}

/**
 * The coarsest online DEM zoom whose pixels are no larger than one screen pixel at [latitude], so a zoomed-out
 * map reads its centre from a few large tiles instead of downloading a new detailed tile at every step. Hiking
 * scales still read the detailed tiles, and so does a map that does not know its scale.
 */
internal fun phoneOnlineDemReadingZoom(
    latitude: Double,
    metersPerScreenPixel: Double?,
): Int {
    val zoomZeroPixelMeters =
        ONLINE_DEM_EARTH_CIRCUMFERENCE_METERS * cos(latitude * PI / 180.0) / PHONE_ONLINE_DEM_TILE_SIZE
    val ratio = zoomZeroPixelMeters / (metersPerScreenPixel ?: return PHONE_ONLINE_DEM_MAX_ZOOM)
    return if (ratio.isFinite() && ratio > 0.0) {
        ceil(log2(ratio)).toInt().coerceIn(0, PHONE_ONLINE_DEM_MAX_ZOOM)
    } else {
        PHONE_ONLINE_DEM_MAX_ZOOM
    }
}

internal fun phoneTerrariumElevation(argb: Int): Double? {
    if ((argb ushr 24) == 0 || (argb and 0x00ffffff) == 0) return null
    val red = (argb ushr 16) and 0xff
    val green = (argb ushr 8) and 0xff
    val blue = argb and 0xff
    return red * 256.0 + green + blue / 256.0 - 32768.0
}

internal class PhoneTerrariumTile(
    private val pixels: IntArray,
    private val size: Int = PHONE_ONLINE_DEM_TILE_SIZE,
) {
    init {
        require(size > 0 && pixels.size == size * size)
    }

    fun elevationAt(
        x: Double,
        y: Double,
    ): Double? {
        val safeX = x.coerceIn(0.0, (size - 1).toDouble())
        val safeY = y.coerceIn(0.0, (size - 1).toDouble())
        val x0 = floor(safeX).toInt()
        val y0 = floor(safeY).toInt()
        val x1 = minOf(x0 + 1, size - 1)
        val y1 = minOf(y0 + 1, size - 1)
        val dx = safeX - x0
        val dy = safeY - y0
        val samples =
            listOf(
                pixels[y0 * size + x0] to (1.0 - dx) * (1.0 - dy),
                pixels[y0 * size + x1] to dx * (1.0 - dy),
                pixels[y1 * size + x0] to (1.0 - dx) * dy,
                pixels[y1 * size + x1] to dx * dy,
            )
        var height = 0.0
        var weight = 0.0
        samples.forEach { (pixel, sampleWeight) ->
            phoneTerrariumElevation(pixel)?.let { elevation ->
                height += elevation * sampleWeight
                weight += sampleWeight
            }
        }
        return if (weight > 0.0) height / weight else null
    }
}

/**
 * Loads of different tiles run in parallel, up to [ONLINE_DEM_PARALLEL_LOADS]; callers wanting the same tile
 * share one load, so A/B and live reads still coalesce. Success and failure caching stay bounded. Each load
 * stays cancellable: a cancelled load caches nothing and the next caller loads again.
 *
 * A tile the server does not have (it throws [PhoneOnlineDemTileNotFoundException]) is not a failure: the read
 * falls back to the parent tile, one zoom out, and [PhoneMapterhornMissingTiles] makes readings under it start coarser.
 */
internal class PhoneOnlineElevationRepository(
    private val fetchTile: suspend (PhoneOnlineDemTileId) -> PhoneTerrariumTile?,
    private val clockMillis: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    constructor(context: Context) : this({ tile -> PhoneOnlineDemHttp.loadTile(context.applicationContext, tile) })

    private data class Entry(
        val tile: PhoneTerrariumTile?,
        val loadedAtMillis: Long,
        val failures: Int,
        val notFound: Boolean = false,
    )

    private val notFoundEntry = Entry(null, 0L, failures = 0, notFound = true)

    private val cacheLock = Any()

    // A tile always maps to the same lock, so its waiters share one load while other tiles load alongside.
    private val tileLocks = Array(ONLINE_DEM_LOAD_STRIPES) { Mutex() }
    private val loads = Semaphore(ONLINE_DEM_PARALLEL_LOADS)
    private val tiles = boundedLruMap<PhoneOnlineDemTileId, Entry>(ONLINE_DEM_CACHE_ENTRIES)

    /** Kept apart from the tile cache, so 404s never push loaded tiles out. */
    private val missing = PhoneMapterhornMissingTiles()

    suspend fun elevationAt(
        point: PhoneMapCoordinate,
        zoom: Int = PHONE_ONLINE_DEM_MAX_ZOOM,
        retryFailed: Boolean = true,
    ): Double? {
        var sample = phoneOnlineDemPoint(point, startZoom(point, zoom))
        var elevation: Double? = null
        while (sample != null) {
            val entry = tile(sample.tile, retryFailed)
            if (!entry.notFound) {
                elevation = entry.tile?.elevationAt(sample.pixelX, sample.pixelY)
                break
            }
            val parentZoom = sample.tile.zoom - 1
            sample = if (parentZoom < 0) null else phoneOnlineDemPoint(point, parentZoom)
        }
        return elevation
    }

    /** Loads every tile in [ids] at once, so a later sampling pass finds them in memory. */
    suspend fun preload(ids: Collection<PhoneOnlineDemTileId>) =
        coroutineScope {
            ids.distinct().forEach { id -> launch { tileWithFallback(id) } }
        }

    private suspend fun tileWithFallback(id: PhoneOnlineDemTileId) {
        var current = missing.startTile(id)
        while (tile(current).notFound) current = current.parent() ?: return
    }

    private suspend fun tile(
        id: PhoneOnlineDemTileId,
        retryFailed: Boolean = true,
    ): Entry {
        cached(id, retryFailed)?.let { return it }
        return tileLocks[Math.floorMod(id.hashCode(), ONLINE_DEM_LOAD_STRIPES)].withLock {
            cached(id, retryFailed) ?: loads.withPermit { load(id) }.also { entry -> store(id, entry) }
        }
    }

    private suspend fun load(id: PhoneOnlineDemTileId): Entry =
        try {
            Entry(fetchTile(id), clockMillis(), failures = 0)
        } catch (_: PhoneOnlineDemTileNotFoundException) {
            Entry(null, clockMillis(), failures = 0, notFound = true)
        }

    private fun store(
        id: PhoneOnlineDemTileId,
        loaded: Entry,
    ) = synchronized(cacheLock) {
        if (loaded.notFound) {
            missing.markMissing(id)
            tiles.remove(id)
            return@synchronized
        }
        val failed = loaded.tile == null
        tiles[id] = loaded.copy(failures = if (failed) (tiles[id]?.failures ?: 0) + 1 else 0)
    }

    /**
     * A loaded tile is kept until evicted, and a missing one is remembered in [missing]. A failed load is retried after
     * [PHONE_ONLINE_DEM_FIRST_RETRY_MS] at first, then only after [PHONE_ONLINE_DEM_FAILURE_RETRY_MS].
     */
    private fun cached(
        id: PhoneOnlineDemTileId,
        retryFailed: Boolean,
    ): Entry? =
        synchronized(cacheLock) {
            if (missing.isMissing(id)) return@synchronized notFoundEntry
            tiles[id]?.takeIf { entry ->
                val retryMillis =
                    if (entry.failures <= ONLINE_DEM_FAST_RETRIES) {
                        PHONE_ONLINE_DEM_FIRST_RETRY_MS
                    } else {
                        PHONE_ONLINE_DEM_FAILURE_RETRY_MS
                    }
                entry.tile != null ||
                    !retryFailed ||
                    clockMillis() - entry.loadedAtMillis in 0 until retryMillis
            }
        }

    private fun startZoom(
        point: PhoneMapCoordinate,
        zoom: Int,
    ): Int = phoneOnlineDemPoint(point, zoom)?.tile?.let { missing.startTile(it).zoom } ?: zoom

    /** True while the tile covering [point] failed to load, as opposed to loading with no data there. */
    fun isTileUnavailable(
        point: PhoneMapCoordinate,
        zoom: Int = PHONE_ONLINE_DEM_MAX_ZOOM,
    ): Boolean {
        val current = phoneOnlineDemPoint(point, startZoom(point, zoom))?.tile ?: return false
        return synchronized(cacheLock) { tiles[current]?.let { entry -> entry.tile == null } == true }
    }
}

private fun <K, V> boundedLruMap(maxEntries: Int): LinkedHashMap<K, V> =
    object : LinkedHashMap<K, V>(maxEntries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean = size > maxEntries
    }

internal suspend fun phoneMapElevationAt(
    point: PhoneMapCoordinate,
    local: PhoneElevationRepository,
    online: PhoneOnlineElevationRepository?,
): Double? =
    withContext(Dispatchers.IO) { local.elevationAt(point.latitude, point.longitude) }
        ?: online?.elevationAt(point)

internal fun phoneMapElevationTargetIsCurrent(
    sampled: PhoneMapCoordinate,
    current: PhoneMapCoordinate?,
): Boolean =
    current != null &&
        phoneMapDistanceMeters(sampled, current) < PHONE_MAP_LIVE_ELEVATION_RESAMPLE_DISTANCE_METERS

internal fun phoneMapLiveElevation(
    demElevation: Double?,
    target: PhoneMapCoordinate,
    location: PhoneMapLocation?,
): Double? =
    demElevation ?: location
        ?.takeIf {
            phoneMapDistanceMeters(PhoneMapCoordinate(it.latitude, it.longitude), target) <= 100.0
        }?.altitudeMeters
