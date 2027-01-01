package com.glancemap.glancemapcompanionapp.map.worldwind

import android.os.SystemClock
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.layers.summary
import earth.worldwind.geom.LookAt
import java.io.Closeable
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicLongArray

private const val PHONE_WORLDWIND_SLOW_FRAME_NANOS = 16_666_667L
private const val PHONE_WORLDWIND_NANOS_PER_MILLI = 1_000_000L
private const val PHONE_WORLDWIND_SLOW_PRELOAD_MS = 200L
private const val PHONE_WORLDWIND_STALE_MOVE_NANOS = 1_000_000_000L

/** Lock-free frame durations, summarized as a count, slow count and worst case. */
internal class PhoneWorldWindFrameStats(
    private val slowNanos: Long = PHONE_WORLDWIND_SLOW_FRAME_NANOS,
    private val bucketMillis: LongArray = LongArray(0),
) {
    private val count = AtomicLong()
    private val slow = AtomicLong()
    private val max = AtomicLong()

    // One count per upper bound, plus a last one for longer times, so a capture shows the spread.
    private val buckets = AtomicLongArray(bucketMillis.size + 1)

    fun record(nanos: Long) {
        count.incrementAndGet()
        if (nanos > slowNanos) slow.incrementAndGet()
        max.accumulateAndGet(nanos, ::maxOf)
        if (bucketMillis.isNotEmpty()) {
            val millis = nanos / PHONE_WORLDWIND_NANOS_PER_MILLI
            val index = bucketMillis.indexOfFirst { millis <= it }.let { if (it < 0) bucketMillis.size else it }
            buckets.incrementAndGet(index)
        }
    }

    fun summary(name: String): String {
        val maxMillis = max.get() / PHONE_WORLDWIND_NANOS_PER_MILLI
        val within = bucketMillis.indices.joinToString("") { " ${name}_le_${bucketMillis[it]}ms=${buckets[it]}" }
        val over = bucketMillis.lastOrNull()?.let { " ${name}_over_${it}ms=${buckets[bucketMillis.size]}" }.orEmpty()
        val spread = within + over
        return "${name}_frames=${count.get()} ${name}_slow=${slow.get()} ${name}_max_ms=$maxMillis$spread"
    }
}

internal fun PhoneWorldWindFrameStats.recordUnlessStale(
    nanos: Long,
    dropped: AtomicInteger,
) {
    if (nanos > PHONE_WORLDWIND_STALE_MOVE_NANOS) dropped.incrementAndGet() else record(nanos)
}

/** Aggregates are inexpensive; detailed events are recorded only during an explicit phone capture. */
@Suppress("TooManyFunctions") // One small recorder per capture event keeps call sites free of counter details.
internal class PhoneWorldWindDiagnostics(
    private val started: Long = SystemClock.elapsedRealtime(),
) : Closeable {
    val hits = AtomicInteger()
    val misses = AtomicInteger()
    val coalesced = AtomicInteger()
    val cancelled = AtomicInteger()
    val evicted = AtomicInteger()
    val renders = AtomicInteger()
    val renderMillis = AtomicLong()
    val rendered256 = AtomicInteger()
    val rendered512 = AtomicInteger()
    val demCacheHits = AtomicInteger()
    val demCacheMisses = AtomicInteger()
    val demMissing = AtomicInteger()
    val demStandard = AtomicInteger()
    val demDetailed = AtomicInteger()
    val elevationRequests = AtomicInteger()
    val elevationMillis = AtomicLong()
    val elevationIncomplete = AtomicInteger()
    val onlineTiles = AtomicInteger()
    private val onlineZoomsSeen = ConcurrentHashMap.newKeySet<Int>()
    val demUnpacks = AtomicInteger()
    val demUnpackMillis = AtomicLong()
    val onlineDemPreloads = AtomicInteger()
    val onlineDemPreloadMillis = AtomicLong()
    val demFailures = AtomicInteger()
    val tileFailures = AtomicInteger()
    val tileRetriesScheduled = AtomicInteger()
    val tileRetriesFired = AtomicInteger()
    val cameraReanchors = AtomicInteger()
    val renderFrames = PhoneWorldWindFrameStats()
    val glFrames = PhoneWorldWindFrameStats()

    /** Time from a finger movement until a frame showing it finishes drawing; slow above two 60 Hz frames. */
    val moveToFrame =
        PhoneWorldWindFrameStats(
            slowNanos = 2 * PHONE_WORLDWIND_SLOW_FRAME_NANOS,
            bucketMillis = longArrayOf(16, 33, 50, 100, 250),
        )
    val moveToFrameDropped = AtomicInteger()

    @Volatile private var reliefStrengthPercent: Int? = null
    private val firstImage = AtomicBoolean()
    private val firstElevation = AtomicBoolean()
    private var summaryProvider: () -> String = { "" }
    private val removeListener = PhoneDebugCapture.addBeforeStopListener { summary() }

    fun setSummaryProvider(provider: () -> String) {
        summaryProvider = provider
    }

    /** Counted only: the periodic summary carries hits, misses, renders and render time, not one line per tile. */
    fun rendered(
        key: PhoneWorldWindTileKey,
        ms: Long,
    ) {
        renders.incrementAndGet()
        renderMillis.addAndGet(ms)
        if (key.resolution == 512) rendered512.incrementAndGet() else rendered256.incrementAndGet()
        if (firstImage.compareAndSet(false, true)) {
            event("first_imagery", "elapsed_ms=${SystemClock.elapsedRealtime() - started}")
        }
    }

    /** Counted in the summary; only a read with no valid height is logged on its own. */
    fun elevation(
        ms: Long,
        samples: Int,
        valid: Int,
    ) {
        elevationRequests.incrementAndGet()
        elevationMillis.addAndGet(ms)
        if (valid == 0) event("elevation", "ms=$ms samples=$samples valid=$valid")
        if (valid > 0 && firstElevation.compareAndSet(false, true)) {
            event("first_elevation", "elapsed_ms=${SystemClock.elapsedRealtime() - started}")
        }
    }

    fun demUnpacked(
        tileId: String,
        ms: Long,
    ) {
        demUnpacks.incrementAndGet()
        demUnpackMillis.addAndGet(ms)
        event("dem_unpack", "tile=$tileId ms=$ms")
    }

    /** Only preloads slow enough to have downloaded are logged; cached ones would flood the capture. */
    fun onlineDemPreloaded(
        tiles: Int,
        ms: Long,
    ) {
        onlineDemPreloads.incrementAndGet()
        onlineDemPreloadMillis.addAndGet(ms)
        if (ms >= PHONE_WORLDWIND_SLOW_PRELOAD_MS) event("online_dem_preload", "tiles=$tiles ms=$ms")
    }

    /** The first imagery download at each zoom level shows whether world-scale levels load at all. */
    fun onlineTileLoaded(
        zoom: Int,
        ms: Long,
    ) {
        onlineTiles.incrementAndGet()
        if (onlineZoomsSeen.add(zoom)) event("online_tile_first", "z=$zoom ms=$ms")
    }

    /**
     * A gap longer than a second means no frame was drawn for the movement, for example while a panel
     * covered the map, so it is counted as dropped instead of skewing the frame times.
     */
    fun movedToFrame(nanos: Long) = moveToFrame.recordUnlessStale(nanos, moveToFrameDropped)

    fun reliefStrengthChanged(percent: Int) {
        if (reliefStrengthPercent == percent) return
        reliefStrengthPercent = percent
        event("settings_3d", "relief_percent=$percent")
    }

    fun elevationIncomplete() {
        elevationIncomplete.incrementAndGet()
        event("elevation_incomplete", "retry=worldwind")
    }

    fun demFailure(
        tileId: String,
        error: Throwable,
    ) {
        demFailures.incrementAndGet()
        event("dem_failed", "tile=$tileId error=${error::class.simpleName}")
    }

    /** [reason] must never contain a URL: online tile URLs can carry provider API keys. */
    fun tileFailed(
        source: String,
        reason: String,
    ) {
        tileFailures.incrementAndGet()
        event("tile_failed", "source=$source reason=$reason")
    }

    fun tileRetryScheduled() {
        tileRetriesScheduled.incrementAndGet()
    }

    fun tileRetryFired() {
        tileRetriesFired.incrementAndGet()
        event("tile_retry", "fired=${tileRetriesFired.get()}")
    }

    fun cameraReanchored(detail: String) {
        cameraReanchors.incrementAndGet()
        event("camera_reanchor", detail)
    }

    fun demAccess(
        cacheHit: Boolean,
        axisLength: Int?,
    ) {
        if (cacheHit) demCacheHits.incrementAndGet() else demCacheMisses.incrementAndGet()
        if (cacheHit) return
        when {
            axisLength == null -> demMissing.incrementAndGet()
            axisLength >= 3600 -> demDetailed.incrementAndGet()
            else -> demStandard.incrementAndGet()
        }
    }

    fun event(
        name: String,
        detail: String,
    ) {
        if (PhoneDebugCapture.isActive()) PhoneDebugCapture.log("PhoneWorldWind", "event=$name $detail")
    }

    fun summary() {
        val runtime = Runtime.getRuntime()
        event(
            "summary",
            "hits=${hits.get()} misses=${misses.get()} coalesced=${coalesced.get()} " +
                "cancelled=${cancelled.get()} evictions=${evicted.get()} renders=${renders.get()} " +
                "render_ms=${renderMillis.get()} tiles256=${rendered256.get()} tiles512=${rendered512.get()} " +
                "dem_hits=${demCacheHits.get()} dem_misses=${demCacheMisses.get()} dem_missing=${demMissing.get()} " +
                "dem_standard=${demStandard.get()} dem_detailed=${demDetailed.get()} " +
                "elevation_requests=${elevationRequests.get()} elevation_ms=${elevationMillis.get()} " +
                "elevation_incomplete=${elevationIncomplete.get()} dem_failures=${demFailures.get()} " +
                "dem_unpacks=${demUnpacks.get()} dem_unpack_ms=${demUnpackMillis.get()} " +
                "online_dem_preloads=${onlineDemPreloads.get()} " +
                "online_dem_preload_ms=${onlineDemPreloadMillis.get()} " +
                "online_tiles=${onlineTiles.get()} tile_failures=${tileFailures.get()} " +
                "tile_retries_scheduled=${tileRetriesScheduled.get()} " +
                "tile_retries_fired=${tileRetriesFired.get()} camera_reanchors=${cameraReanchors.get()} " +
                "${renderFrames.summary("render")} ${glFrames.summary("gl")} " +
                "${moveToFrame.summary("move_to_frame")} move_to_frame_dropped=${moveToFrameDropped.get()} " +
                "relief_percent=$reliefStrengthPercent " +
                "heap_used=${runtime.totalMemory() - runtime.freeMemory()} ${summaryProvider()}",
        )
    }

    override fun close() {
        summary()
        removeListener()
    }
}

/** Coordinates are rounded: the capture needs to compare cameras, not record an exact position. */
internal fun LookAt.captureSummary(): String =
    String.format(
        Locale.ROOT,
        "lat=%.3f lon=%.3f range=%.0f tilt=%.1f heading=%.1f mode=%s",
        position.latitude.inDegrees,
        position.longitude.inDegrees,
        range,
        tilt.inDegrees,
        heading.inDegrees,
        altitudeMode,
    )
