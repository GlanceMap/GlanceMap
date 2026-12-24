package com.glancemap.glancemapwearos.presentation.features.maps.online

import java.util.Locale
import kotlin.math.abs

internal data class TrialView(
    val latitude: Double,
    val longitude: Double,
    val zoom: Int,
)

/** Mountain places far enough apart that no tile of one helps the next. */
internal val LOADING_TEST_VIEWS =
    listOf(
        TrialView(45.9237, 6.8694, 15),
        TrialView(46.0207, 7.7491, 16),
        TrialView(46.6242, 8.0414, 15),
        TrialView(45.7920, 6.9720, 16),
        TrialView(46.5405, 12.1357, 15),
        TrialView(47.2692, 11.4041, 16),
        TrialView(44.8990, 6.6430, 15),
        TrialView(42.6320, 0.6570, 16),
    )

internal const val BATTERY_TEST_STEPS = 120
internal const val BATTERY_TEST_STEP_MS = 5_000L
private const val BATTERY_TEST_ZOOM = 16

/** A straight 15 km from the Chamonix valley north-east, 125 m every five seconds. */
internal val BATTERY_TEST_PATH =
    List(BATTERY_TEST_STEPS) { step ->
        val part = step / (BATTERY_TEST_STEPS - 1.0)
        TrialView(45.8900 + part * 0.0950, 6.8000 + part * 0.1370, BATTERY_TEST_ZOOM)
    }

/** How one view of the loading test went. A null time means it did not happen before the time limit. */
internal data class ViewLoad(
    val firstTileMs: Long?,
    val completeMs: Long?,
)

/** [currentUa] and [chargeUah] are null where the watch does not report them. */
internal data class BatteryReading(
    val atMs: Long,
    val currentUa: Int?,
    val chargeUah: Int?,
)

internal data class BatteryPhase(
    val readings: List<BatteryReading>,
    val incompleteSteps: Int,
)

internal fun loadingReport(
    connection: String,
    views: List<ViewLoad>,
    storedViews: List<ViewLoad>,
    tiles: List<OnlineTileLoad>,
): List<String> {
    val complete = views.mapNotNull { it.completeMs }
    val downloaded = tiles.filter { it.error == null && !it.fromStorage }
    val kilobytes = downloaded.sumOf { it.bytes } / 1000
    return listOf(
        "$connection: ${complete.size} of ${views.size} views complete",
        "Full view: ${seconds(median(complete))} typical, ${seconds(complete.maxOrNull())} slowest",
        "First tile: ${seconds(median(views.mapNotNull { it.firstTileMs }))} typical",
        "Full view from stored tiles: ${seconds(median(storedViews.mapNotNull { it.completeMs }))} typical",
        "One tile: ${seconds(median(downloaded.map { it.totalMs }))}, " +
            "server answer ${seconds(median(downloaded.map { it.firstByteMs }))}",
        "${downloaded.size} tiles, $kilobytes KB, ${tiles.count { it.error != null }} failed",
    )
}

internal fun batteryReport(
    connection: String,
    online: BatteryPhase,
    stored: BatteryPhase,
    tiles: List<OnlineTileLoad>,
): List<String> {
    val downloaded = tiles.filter { it.error == null && !it.fromStorage }
    return listOf(
        "$connection: ${downloaded.size} tiles, ${downloaded.sumOf { it.bytes } / 1000} KB, " +
            "${tiles.count { it.error != null }} failed",
        "Downloading: ${phaseUse(online)}",
        "Same path, stored tiles: ${phaseUse(stored)}",
        "Steps with holes: ${online.incompleteSteps} and ${stored.incompleteSteps} of $BATTERY_TEST_STEPS",
    )
}

private fun phaseUse(phase: BatteryPhase): String =
    "${milliampHours(usedByCounter(phase.readings))} by counter, " +
        "${milliampHours(usedByCurrent(phase.readings))} by current"

/** mAh from the battery's charge counter, which on some watches moves in coarse steps. */
internal fun usedByCounter(readings: List<BatteryReading>): Double? {
    val charges = readings.mapNotNull { it.chargeUah }.filter { it > 0 }
    return if (charges.size < 2) null else (charges.first() - charges.last()) / 1000.0
}

/** mAh from the average current. Some watches report milliamps where Android asks for microamps. */
internal fun usedByCurrent(readings: List<BatteryReading>): Double? {
    val currents = readings.mapNotNull { it.currentUa }.map { abs(it.toDouble()) }.filter { it > 0 }
    if (currents.size < 2) return null
    val average = currents.average()
    val milliamps = if (average < MILLIAMP_READING_LIMIT) average else average / 1000.0
    return milliamps * (readings.last().atMs - readings.first().atMs) / MS_PER_HOUR
}

internal fun median(values: List<Long>): Long? = values.sorted().let { it.getOrNull(it.size / 2) }

private fun seconds(ms: Long?): String = if (ms == null) "–" else String.format(Locale.ROOT, "%.1f s", ms / 1000.0)

private fun milliampHours(value: Double?): String {
    if (value == null) return "not reported"
    return String.format(Locale.ROOT, "%.2f mAh", value)
}

/** A lit watch draws tens of thousands of microamps, never this few. */
private const val MILLIAMP_READING_LIMIT = 2_000.0
private const val MS_PER_HOUR = 3_600_000.0
