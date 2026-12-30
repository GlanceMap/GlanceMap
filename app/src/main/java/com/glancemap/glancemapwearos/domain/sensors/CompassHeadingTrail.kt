package com.glancemap.glancemapwearos.domain.sensors

/** One heading with the time the sensor measured it and the time it reached the app. */
data class CompassHeadingSample(
    val headingDeg: Float,
    val measuredAtMs: Long,
    val arrivedAtMs: Long,
)

/**
 * The newest headings of one sensor request without a gap, also those that publication skips. The rotation loop
 * reads them on each frame of a turn; nothing here changes which heading is published or trusted.
 */
class CompassHeadingTrail {
    @Volatile var samples: List<CompassHeadingSample> = emptyList()
        private set
    private var requestGeneration = 0L

    /** A held heading is not a movement, so the trail starts again after it. */
    @Synchronized
    internal fun record(
        sample: CompassHeadingSample,
        generation: Long,
        held: Boolean,
    ) {
        val previous = samples.lastOrNull()
        val continues =
            previous != null &&
                generation == requestGeneration &&
                sample.measuredAtMs - previous.measuredAtMs in 1L..MAX_GAP_MS
        requestGeneration = generation
        samples =
            when {
                held -> emptyList()
                continues -> samples.takeLast(MAX_SAMPLES - 1) + sample
                else -> listOf(sample)
            }
    }

    companion object {
        const val MAX_SAMPLES = 8
        const val MAX_GAP_MS = 45L
    }
}
