package com.glancemap.glancemapwearos.presentation.features.maps

import kotlin.math.min

private const val CONSTRAINED_MEMORY_CLASS_MB = 128
private const val CONSTRAINED_MAX_HEAP_BYTES = 160L * 1024L * 1024L // 160MB
private const val CONSTRAINED_MEMORY_BUDGET_FRACTION = 1.0 / 20.0
private const val MEMORY_BUDGET_FRACTION = 1.0 / 16.0
private const val CONSTRAINED_MEMORY_BUDGET_CAP_BYTES = 8L * 1024L * 1024L // 8MB
private const val MEMORY_BUDGET_CAP_BYTES = 32L * 1024L * 1024L // 32MB
private const val CONSTRAINED_FIRST_LEVEL_MIN_TILES = 24
private const val FIRST_LEVEL_MIN_TILES = 64
private const val CONSTRAINED_FIRST_LEVEL_MAX_TILES = 80
private const val FIRST_LEVEL_MAX_TILES = 256
private const val CONSTRAINED_STARTUP_PREWARM_ZOOM_STEPS = 2
private const val STARTUP_PREWARM_ZOOM_STEPS = 2
private const val CONSTRAINED_STARTUP_PREWARM_TILE_MARGIN = 0
private const val STARTUP_PREWARM_TILE_MARGIN = 1
private const val CONSTRAINED_STARTUP_PREWARM_DURATION_MS = 4_000L
private const val STARTUP_PREWARM_DURATION_MS = 8_000L

/**
 * Sizes [MapRenderer]'s in-memory tile cache and startup prewarm from the device's heap and memory
 * class. Watches at or under the constrained limits get a smaller budget and a shorter prewarm.
 */
internal fun computeTileCacheConfig(
    tileSize: Int,
    bytesPerPixel: Int,
    maxHeapBytes: Long,
    memoryClassMb: Int,
): TileCacheConfig {
    val approxTileBytes = tileSize.toLong() * tileSize.toLong() * bytesPerPixel.toLong()
    val maxHeap = maxHeapBytes
    val constrainedMemory =
        (memoryClassMb in 1..CONSTRAINED_MEMORY_CLASS_MB) ||
            maxHeap <= CONSTRAINED_MAX_HEAP_BYTES
    val memoryBudgetFraction =
        if (constrainedMemory) {
            CONSTRAINED_MEMORY_BUDGET_FRACTION
        } else {
            MEMORY_BUDGET_FRACTION
        }
    val memoryBudgetCapBytes =
        if (constrainedMemory) {
            CONSTRAINED_MEMORY_BUDGET_CAP_BYTES
        } else {
            MEMORY_BUDGET_CAP_BYTES
        }
    val memoryBudget = min((maxHeap * memoryBudgetFraction).toLong(), memoryBudgetCapBytes)
    val minTiles =
        if (constrainedMemory) {
            CONSTRAINED_FIRST_LEVEL_MIN_TILES
        } else {
            FIRST_LEVEL_MIN_TILES
        }
    val maxTiles =
        if (constrainedMemory) {
            CONSTRAINED_FIRST_LEVEL_MAX_TILES
        } else {
            FIRST_LEVEL_MAX_TILES
        }
    val computedTiles =
        if (approxTileBytes > 0) (memoryBudget / approxTileBytes).toInt() else minTiles
    val firstLevelTiles = computedTiles.coerceIn(minTiles, maxTiles)
    val startupPrewarmZoomSteps =
        if (constrainedMemory) {
            CONSTRAINED_STARTUP_PREWARM_ZOOM_STEPS
        } else {
            STARTUP_PREWARM_ZOOM_STEPS
        }
    val startupPrewarmTileMargin =
        if (constrainedMemory) {
            CONSTRAINED_STARTUP_PREWARM_TILE_MARGIN
        } else {
            STARTUP_PREWARM_TILE_MARGIN
        }
    val startupPrewarmDurationMs =
        if (constrainedMemory) {
            CONSTRAINED_STARTUP_PREWARM_DURATION_MS
        } else {
            STARTUP_PREWARM_DURATION_MS
        }
    return TileCacheConfig(
        firstLevelTiles = firstLevelTiles,
        memoryBudgetBytes = memoryBudget,
        constrainedMemory = constrainedMemory,
        startupPrewarmEnabled = true,
        startupPrewarmZoomPlus = startupPrewarmZoomSteps,
        startupPrewarmZoomMinus = startupPrewarmZoomSteps,
        startupPrewarmTileMargin = startupPrewarmTileMargin,
        startupPrewarmDurationMs = startupPrewarmDurationMs,
        memoryClassMb = memoryClassMb,
        maxHeapBytes = maxHeap,
    )
}

internal data class TileCacheConfig(
    val firstLevelTiles: Int,
    val memoryBudgetBytes: Long,
    val constrainedMemory: Boolean,
    val startupPrewarmEnabled: Boolean,
    val startupPrewarmZoomPlus: Int,
    val startupPrewarmZoomMinus: Int,
    val startupPrewarmTileMargin: Int,
    val startupPrewarmDurationMs: Long,
    val memoryClassMb: Int,
    val maxHeapBytes: Long,
)
