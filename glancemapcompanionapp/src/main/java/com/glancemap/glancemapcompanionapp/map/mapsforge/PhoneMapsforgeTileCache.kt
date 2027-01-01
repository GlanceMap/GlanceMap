package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapRendererRole
import org.mapsforge.core.graphics.TileBitmap
import org.mapsforge.map.layer.cache.InMemoryTileCache
import org.mapsforge.map.layer.cache.TileCache
import org.mapsforge.map.layer.cache.TwoLevelTileCache
import org.mapsforge.map.layer.queue.Job
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.min

private const val PHONE_MAP_CACHE_MAX_TILES = 256
private const val PHONE_MAP_CONSTRAINED_CACHE_MAX_TILES = 80
private const val PHONE_MAP_MEMORY_BUDGET_FRACTION = 1.0 / 16.0
private const val PHONE_MAP_MEMORY_BUDGET_CAP_BYTES = 32L * 1024L * 1024L
private const val PHONE_MAP_CONSTRAINED_MEMORY_BUDGET_FRACTION = 1.0 / 20.0
private const val PHONE_MAP_CONSTRAINED_MEMORY_BUDGET_CAP_BYTES = 8L * 1024L * 1024L
private const val PHONE_MAP_CONSTRAINED_MEMORY_CLASS_MB = 128
private const val PHONE_MAP_CONSTRAINED_MAX_HEAP_BYTES = 160L * 1024L * 1024L

/**
 * Mapsforge pins the visible tiles in memory and evicts everything else beyond the first-level
 * capacity. Dense phone tiles (about 672-896 px) made the heap-fraction budget hold one screen or
 * less, so panning back or zooming out and in reread or re-rendered tiles. Regular-memory phones
 * keep at least this many screens, within [PHONE_MAP_SCREEN_FLOOR_CAP_BYTES] of tile pixels.
 */
private const val PHONE_MAP_SCREENS_RETAINED = 2
private const val PHONE_MAP_SCREEN_FLOOR_CAP_BYTES = 64L * 1024L * 1024L

/**
 * Tile bitmaps live in native memory on every supported Android version (API 26+), so the Java heap
 * says little about what the device can hold. With its total RAM known, a regular phone keeps this
 * many screens: about the levels of a zoom out and back in. Two screens on a Galaxy S8 Active (4 GB)
 * meant every return to an earlier zoom decoded its tiles from disk on the draw thread. The pixels are
 * limited to [PHONE_MAP_RAM_SHARE] of total RAM and [PHONE_MAP_RAM_FLOOR_CAP_BYTES], and never to less
 * than the two-screen floor. Memory pressure drops the cache back to that floor.
 */
private const val PHONE_MAP_SCREENS_RETAINED_WITH_RAM = 6
private const val PHONE_MAP_RAM_SHARE = 1.0 / 32.0
private const val PHONE_MAP_RAM_FLOOR_CAP_BYTES = 96L * 1024L * 1024L

internal data class PhoneMapsforgeTileCacheConfig(
    val firstLevelTiles: Int,
    val memoryBudgetBytes: Long,
    val constrainedMemory: Boolean,
    val tileSizePx: Int,
    val bytesPerPixel: Int,
    val tilesPerScreen: Int = 0,
    /** First-level capacity after memory pressure: the two-screen floor without the RAM-based share. */
    val pressureFirstLevelTiles: Int = firstLevelTiles,
    val totalRamBytes: Long = 0L,
) {
    val estimatedFirstLevelBitmapBytes: Long
        get() = phoneMapsforgeEstimatedFirstLevelBitmapBytes(tileSizePx, bytesPerPixel, firstLevelTiles)
}

internal fun phoneMapsforgeEstimatedFirstLevelBitmapBytes(
    tileSizePx: Int,
    bytesPerPixel: Int,
    firstLevelCapacity: Int,
): Long {
    require(tileSizePx > 0 && bytesPerPixel > 0 && firstLevelCapacity >= 0) {
        "Tile dimensions, pixel format, and capacity must be valid."
    }
    val tileBytes =
        Math.multiplyExact(
            Math.multiplyExact(tileSizePx.toLong(), tileSizePx.toLong()),
            bytesPerPixel.toLong(),
        )
    return Math.multiplyExact(tileBytes, firstLevelCapacity.toLong())
}

/** What the device reports about its memory; [totalRamBytes] is 0 when unknown. */
internal data class PhoneMapsforgeDeviceMemory(
    val memoryClassMb: Int,
    val maxHeapBytes: Long,
    val totalRamBytes: Long = 0L,
)

internal fun phoneMapsforgeTileCacheConfig(
    tileSize: Int,
    bytesPerPixel: Int,
    memoryClassMb: Int,
    maxHeapBytes: Long,
    tilesPerScreen: Int = 0,
): PhoneMapsforgeTileCacheConfig =
    phoneMapsforgeTileCacheConfig(
        tileSize,
        bytesPerPixel,
        PhoneMapsforgeDeviceMemory(memoryClassMb, maxHeapBytes),
        tilesPerScreen,
    )

internal fun phoneMapsforgeTileCacheConfig(
    tileSize: Int,
    bytesPerPixel: Int,
    memory: PhoneMapsforgeDeviceMemory,
    tilesPerScreen: Int = 0,
): PhoneMapsforgeTileCacheConfig {
    require(tileSize > 0 && bytesPerPixel > 0) { "Tile and pixel sizes must be positive." }
    require(tilesPerScreen >= 0) { "Tiles per screen must not be negative." }
    val (memoryClassMb, maxHeapBytes, totalRamBytes) = memory
    val constrained =
        (memoryClassMb in 1..PHONE_MAP_CONSTRAINED_MEMORY_CLASS_MB) ||
            maxHeapBytes <= PHONE_MAP_CONSTRAINED_MAX_HEAP_BYTES
    val budget =
        min(
            (
                maxHeapBytes *
                    if (constrained) {
                        PHONE_MAP_CONSTRAINED_MEMORY_BUDGET_FRACTION
                    } else {
                        PHONE_MAP_MEMORY_BUDGET_FRACTION
                    }
            ).toLong(),
            if (constrained) {
                PHONE_MAP_CONSTRAINED_MEMORY_BUDGET_CAP_BYTES
            } else {
                PHONE_MAP_MEMORY_BUDGET_CAP_BYTES
            },
        )
    val maximum =
        if (constrained) PHONE_MAP_CONSTRAINED_CACHE_MAX_TILES else PHONE_MAP_CACHE_MAX_TILES
    val tileBytes = tileSize.toLong() * tileSize * bytesPerPixel
    require(tileBytes in 1..budget) { "A map tile must fit within the cache memory budget." }
    val heapTiles = budget / tileBytes
    // Constrained devices keep the heap-fraction budget only; the floor would outgrow it there.
    val twoScreenTiles =
        if (constrained) {
            0L
        } else {
            phoneMapScreenTiles(tilesPerScreen, PHONE_MAP_SCREENS_RETAINED, PHONE_MAP_SCREEN_FLOOR_CAP_BYTES, tileBytes)
        }
    val ramScreenTiles =
        if (constrained || totalRamBytes <= 0L) {
            0L
        } else {
            val ramCap = min((totalRamBytes * PHONE_MAP_RAM_SHARE).toLong(), PHONE_MAP_RAM_FLOOR_CAP_BYTES)
            phoneMapScreenTiles(
                tilesPerScreen,
                PHONE_MAP_SCREENS_RETAINED_WITH_RAM,
                maxOf(ramCap, PHONE_MAP_SCREEN_FLOOR_CAP_BYTES),
                tileBytes,
            )
        }
    val screenFloorTiles = maxOf(twoScreenTiles, ramScreenTiles)
    val calculated = maxOf(heapTiles, screenFloorTiles).coerceAtMost(maximum.toLong()).toInt()
    return PhoneMapsforgeTileCacheConfig(
        firstLevelTiles = calculated,
        memoryBudgetBytes = maxOf(budget, screenFloorTiles * tileBytes),
        constrainedMemory = constrained,
        tileSizePx = tileSize,
        bytesPerPixel = bytesPerPixel,
        tilesPerScreen = tilesPerScreen,
        pressureFirstLevelTiles = maxOf(heapTiles, twoScreenTiles).coerceAtMost(calculated.toLong()).toInt(),
        totalRamBytes = totalRamBytes,
    )
}

private fun phoneMapScreenTiles(
    tilesPerScreen: Int,
    screens: Int,
    pixelCapBytes: Long,
    tileBytes: Long,
): Long = min(tilesPerScreen.toLong() * screens, pixelCapBytes / tileBytes)

/** Reads disk-backed visible tiles even when the memory budget cannot retain the full working set. */
internal class PhoneMapsforgeTileCache(
    firstLevel: TileCache,
    secondLevel: TileCache,
    val tileSizePx: Int = 0,
    val bytesPerPixel: Int = 0,
    val configuredMemoryBudgetBytes: Long = 0L,
    private val bucket: PhoneMapsforgePersistentBucket? = null,
) : TwoLevelTileCache(firstLevel, secondLevel) {
    private val destroyed = AtomicBoolean(false)
    private val diskTileReader = bucket?.reader
    private val clockMs = bucket?.clockMs ?: { 0L }
    private val openedAtMs = clockMs()
    private val renderedTilesStored = AtomicInteger(0)
    private val diskFallbackReads = AtomicInteger(0)
    private val diskFallbackFailures = AtomicInteger(0)
    private val unreadableDiskKeys = ConcurrentHashMap.newKeySet<String>()

    val estimatedFirstLevelBitmapBytes: Long
        get() =
            if (tileSizePx > 0 && bytesPerPixel > 0) {
                phoneMapsforgeEstimatedFirstLevelBitmapBytes(tileSizePx, bytesPerPixel, capacityFirstLevel)
            } else {
                0L
            }

    val renderedTileCount: Int
        get() = renderedTilesStored.get()

    val stats: PhoneMapsforgeTileCacheStats
        get() =
            PhoneMapsforgeTileCacheStats(
                persistent = diskTileReader != null,
                renderedTilesStored = renderedTilesStored.get(),
                diskFallbackReads = diskFallbackReads.get(),
                diskFallbackFailures = diskFallbackFailures.get(),
                diskFallbackActive = isDiskFallbackActive(),
            )

    override fun containsKey(key: Job): Boolean = super.containsKey(key) || canReadFromDisk(key)

    override fun get(key: Job): TileBitmap? = super.get(key) ?: readFromDisk(key)

    override fun getImmediately(key: Job): TileBitmap? = get(key)

    /**
     * Only render workers store tiles through this entry point; level promotions bypass it. A tile whose map could
     * not be read is blank: it stays in memory so an open map does not draw it over and over, but is never saved.
     */
    override fun put(
        key: Job,
        bitmap: TileBitmap,
    ) {
        if (bucket?.takeReadFailure?.invoke() != true) {
            super.put(key, bitmap)
        } else if (!destroyed.get()) {
            firstLevelTileCache.put(key, bitmap)
        }
        renderedTilesStored.incrementAndGet()
    }

    private fun isDiskFallbackActive(): Boolean {
        val windowMs = bucket?.fallbackWindowMs ?: return false
        return !destroyed.get() && clockMs() - openedAtMs < windowMs
    }

    private fun canReadFromDisk(key: Job): Boolean {
        val reader = diskTileReader ?: return false
        return isDiskFallbackActive() && key.key !in unreadableDiskKeys && reader.hasTile(key)
    }

    private fun readFromDisk(key: Job): TileBitmap? {
        val bitmap = if (canReadFromDisk(key)) decodeOrMarkUnreadable(key) else null
        if (bitmap != null) {
            // Same ownership as TwoLevelTileCache.get: the first level keeps one reference.
            firstLevelTileCache.put(key, bitmap)
            diskFallbackReads.incrementAndGet()
        }
        return bitmap
    }

    private fun decodeOrMarkUnreadable(key: Job): TileBitmap? =
        runCatching { diskTileReader?.read(key) }.getOrNull().also { bitmap ->
            if (bitmap == null) {
                // A partial or corrupt file must not block rendering of that tile.
                unreadableDiskKeys += key.key
                diskFallbackFailures.incrementAndGet()
            }
        }

    /**
     * Lowers the memory level to [tiles], evicting the least recently drawn tiles; they stay in the disk
     * bucket. Returns the capacity before, or null when nothing changed.
     */
    fun shrinkFirstLevel(tiles: Int): Int? {
        val memory = (firstLevelTileCache as? InMemoryTileCache)?.takeUnless { destroyed.get() }
        val before = memory?.capacity ?: return null
        return before.takeIf { tiles < it }?.also { memory.capacity = tiles }
    }

    override fun destroy() {
        if (!destroyed.compareAndSet(false, true)) return
        try {
            super.destroy()
        } finally {
            bucket?.onReleased?.invoke()
        }
    }
}

internal fun phoneMapsforgeTileCacheId(
    identity: PhoneMapsforgeBaseLayerIdentity,
    role: PhoneOfflineMapRendererRole = PhoneOfflineMapRendererRole.BASE,
    renderSignature: String = "",
): String {
    val themeIdentity =
        buildString {
            append(identity.themeConfig.themeId)
            append(':')
            append(identity.themeConfig.styleId)
            identity.themeConfig.externalRevision?.let { append(':').append(it) }
            identity.themeConfig.enabledOverlayLayerIds?.let { overlayIds ->
                append(':')
                append(overlayIds.sorted().joinToString(","))
            }
            // Only other sizes change the key, so existing tiles at the default size stay valid.
            if (identity.themeConfig.labelScale != 1f) append(":labels=").append(identity.themeConfig.labelScale)
            // Tiles drawn without names share Mapsforge's tile keys, so they need their own cache.
            if (identity.themeConfig.uprightLabels) append(":upright-labels")
            if (renderSignature.isNotEmpty()) append('|').append(renderSignature)
        }
    val id =
        "$PHONE_MAP_TILE_CACHE_DIR_PREFIX${phoneMapsforgeIdentityHash(identity.mapIdentity)}-" +
            phoneMapsforgeIdentityHash(themeIdentity)
    return if (role == PhoneOfflineMapRendererRole.COMPARISON) "$id-comparison" else id
}

internal fun phoneMapsforgeIdentityHash(value: String): String = value.hashCode().toUInt().toString(16)
