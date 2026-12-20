package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture

private const val NANOS_PER_MS = 1_000_000L

internal fun phoneMapPoiElapsedMs(
    startedAtNanos: Long,
    endedAtNanos: Long = System.nanoTime(),
): Long = (endedAtNanos - startedAtNanos) / NANOS_PER_MS

/**
 * Adds up where re-reading the POI sources spends its time, so a slow Library delete or rename shows which part to
 * fix: checking each file, counting its POIs, reading its categories, or reading the one-by-one hidden and shown POIs.
 * `reused` counts the unchanged files that were not opened again.
 * The line carries counts and durations only, never a file name.
 */
internal class PhoneMapPoiSourceReadTiming {
    private val startedAtNanos = System.nanoTime()
    private var validateNanos = 0L
    private var countNanos = 0L
    private var categoriesNanos = 0L
    private var filedNanos = 0L
    private var slowestFileNanos = 0L
    private var reusedFiles = 0

    fun <T> validate(block: () -> T): T = timed(block) { validateNanos += it }

    fun <T> count(block: () -> T): T = timed(block) { countNanos += it }

    fun <T> categories(block: () -> T): T = timed(block) { categoriesNanos += it }

    fun <T> filed(block: () -> T): T = timed(block) { filedNanos += it }

    /** A file whose size and modified time had not changed, so what was read last time was used. */
    fun reused() {
        reusedFiles += 1
    }

    fun <T> file(block: () -> T): T = timed(block) { slowestFileNanos = maxOf(slowestFileNanos, it) }

    fun log(files: Int) {
        PhoneDebugCapture.log(
            "PhoneMapPoi",
            "event=sources_read files=$files reused=$reusedFiles duration_ms=${phoneMapPoiElapsedMs(startedAtNanos)} " +
                "validate_ms=${validateNanos / NANOS_PER_MS} count_ms=${countNanos / NANOS_PER_MS} " +
                "categories_ms=${categoriesNanos / NANOS_PER_MS} filed_ms=${filedNanos / NANOS_PER_MS} " +
                "slowest_file_ms=${slowestFileNanos / NANOS_PER_MS}",
        )
    }

    private inline fun <T> timed(
        block: () -> T,
        add: (Long) -> Unit,
    ): T {
        val started = System.nanoTime()
        try {
            return block()
        } finally {
            add(System.nanoTime() - started)
        }
    }
}
