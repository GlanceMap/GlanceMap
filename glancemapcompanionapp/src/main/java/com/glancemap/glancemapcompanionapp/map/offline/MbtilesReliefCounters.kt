package com.glancemap.glancemapcompanionapp.map.offline

import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

internal const val MBTILES_RELIEF_TAG = "PhoneMbtilesRelief"

/**
 * Work done for MBTiles contours and hill shading, written as one `[PhoneMbtilesRelief]` debug line per refresh
 * (each time the camera settles): tiles made, cache hits and milliseconds. Never coordinates or tile numbers.
 * Contour tiles are counted on MapLibre's worker threads, so the line holds those finished since the last one.
 */
internal class MbtilesReliefCounters {
    private val contoursTraced = AtomicInteger()
    private val contourHits = AtomicInteger()
    private val contourMillis = AtomicLong()

    fun contourHit() {
        contourHits.incrementAndGet()
    }

    fun contourTraced(millis: Long) {
        contoursTraced.incrementAndGet()
        contourMillis.addAndGet(millis)
    }

    /** The line for one refresh, or null when nothing was done; resets the contour counts. */
    fun line(
        pass: MbtilesHillshadePass,
        hillshadeMillis: Long,
        refreshed: Boolean,
    ): String? {
        val traced = contoursTraced.getAndSet(0)
        val hits = contourHits.getAndSet(0)
        val millis = contourMillis.getAndSet(0)
        val tiles = traced + hits + pass.generated
        if (tiles == 0 && !refreshed) return null
        return "contours traced=$traced hits=$hits ms=$millis " +
            "hillshade generated=${pass.generated} cached=${pass.cached} ms=$hillshadeMillis refreshed=$refreshed"
    }

    fun log(
        pass: MbtilesHillshadePass,
        hillshadeMillis: Long,
        refreshed: Boolean,
    ) {
        // Drained either way, so a capture started later does not report older work.
        val line = line(pass, hillshadeMillis, refreshed) ?: return
        if (PhoneDebugCapture.isActive()) PhoneDebugCapture.log(MBTILES_RELIEF_TAG, line)
    }
}
