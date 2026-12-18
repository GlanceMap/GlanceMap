package com.glancemap.glancemapcompanionapp.map.terrain

import android.os.SystemClock
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import java.io.Closeable
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

private const val PHONE_RELIEF_DIAGNOSTICS_TAG = "PhoneRelief"
private const val PHONE_RELIEF_SUMMARY_INTERVAL_MS = 10_000L
private const val PHONE_RELIEF_NANOS_PER_MILLI = 1_000_000L

/**
 * Counts for the slope overlay, logged as one `[PhoneRelief] event=summary` line per 10 s window while a
 * capture runs: counts and durations only. Counting is a few atomic increments, so it runs at all times.
 */
internal class PhoneReliefOverlayDiagnostics : Closeable {
    private val cacheHits = AtomicInteger()
    private val cacheMisses = AtomicInteger()
    private val queued = AtomicInteger()
    private val queueFull = AtomicInteger()
    private val staleSkipped = AtomicInteger()
    private val rendered = AtomicInteger()
    private val empty = AtomicInteger()
    private val failed = AtomicInteger()
    private val renderNanos = AtomicLong()
    private val renderMaxNanos = AtomicLong()
    private val demMisses = AtomicInteger()
    private val zoomMin = AtomicInteger(Int.MAX_VALUE)
    private val zoomMax = AtomicInteger(Int.MIN_VALUE)
    private val windowStartedAt = AtomicLong(SystemClock.elapsedRealtime())

    @Volatile private var zoom = 0
    private val removeListener = PhoneDebugCapture.addBeforeStopListener { summary("stop") }

    /** One draw's tile lookups; a tile still being computed counts as a miss on every frame. */
    fun drawn(
        zoomLevel: Int,
        hits: Int,
        misses: Int,
    ) {
        zoom = zoomLevel
        zoomMin.accumulateAndGet(zoomLevel, ::minOf)
        zoomMax.accumulateAndGet(zoomLevel, ::maxOf)
        if (hits > 0) cacheHits.addAndGet(hits)
        if (misses > 0) cacheMisses.addAndGet(misses)
    }

    fun queued() {
        queued.incrementAndGet()
    }

    fun queueFull() {
        queueFull.incrementAndGet()
    }

    /** A queued tile of a zoom no longer drawn, dropped before it was computed. */
    fun staleSkipped() {
        staleSkipped.incrementAndGet()
    }

    fun built(
        nanos: Long,
        colored: Boolean?,
    ) {
        when (colored) {
            true -> rendered.incrementAndGet()
            false -> empty.incrementAndGet()
            null -> failed.incrementAndGet()
        }
        renderNanos.addAndGet(nanos)
        renderMaxNanos.accumulateAndGet(nanos, ::maxOf)
        summaryIfDue()
    }

    fun demAccess(cacheHit: Boolean) {
        if (!cacheHit) demMisses.incrementAndGet()
    }

    /** Called from the relief worker after each tile, so the UI thread never formats the line. */
    private fun summaryIfDue() {
        if (SystemClock.elapsedRealtime() - windowStartedAt.get() >= PHONE_RELIEF_SUMMARY_INTERVAL_MS) {
            summary("periodic")
        }
    }

    @Synchronized
    fun summary(reason: String) {
        val now = SystemClock.elapsedRealtime()
        val windowMs = now - windowStartedAt.getAndSet(now)
        val lastZoom = zoom
        val minZoom = zoomMin.getAndSet(Int.MAX_VALUE).takeIf { it != Int.MAX_VALUE } ?: lastZoom
        val maxZoom = zoomMax.getAndSet(Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE } ?: lastZoom
        val line =
            "event=summary reason=$reason window_ms=$windowMs zoom=$lastZoom zoom_min=$minZoom zoom_max=$maxZoom " +
                "sample_step_px=${phoneReliefSampleStepPx(lastZoom)} " +
                "tiles_rendered=${rendered.getAndSet(0)} tiles_empty=${empty.getAndSet(0)} " +
                "tiles_failed=${failed.getAndSet(0)} " +
                "render_ms=${renderNanos.getAndSet(0) / PHONE_RELIEF_NANOS_PER_MILLI} " +
                "render_max_ms=${renderMaxNanos.getAndSet(0) / PHONE_RELIEF_NANOS_PER_MILLI} " +
                "cache_hits=${cacheHits.getAndSet(0)} cache_misses=${cacheMisses.getAndSet(0)} " +
                "queued=${queued.getAndSet(0)} queue_full=${queueFull.getAndSet(0)} " +
                "stale_skipped=${staleSkipped.getAndSet(0)} dem_misses=${demMisses.getAndSet(0)}"
        if (PhoneDebugCapture.isActive()) PhoneDebugCapture.log(PHONE_RELIEF_DIAGNOSTICS_TAG, line)
    }

    override fun close() {
        summary("detached")
        removeListener()
    }
}
