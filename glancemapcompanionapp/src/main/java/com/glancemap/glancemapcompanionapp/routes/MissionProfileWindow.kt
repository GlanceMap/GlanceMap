package com.glancemap.glancemapcompanionapp.routes

/**
 * The stretch of the whole-trip profile on screen, on the trip axis. At full zoom-out it is the whole trip;
 * zooming in keeps the point under the fingers (or the given focus) in place.
 */
internal data class MissionProfileWindow(
    val startMeters: Double,
    val lengthMeters: Double,
) {
    val endMeters: Double get() = startMeters + lengthMeters

    /** Trip distance at [fraction] (0–1) of the profile's width. */
    fun metersAt(fraction: Float): Double = startMeters + fraction.coerceIn(0f, 1f) * lengthMeters

    /** Where [tripMeters] falls across the width, 0 at the left edge and 1 at the right; may be outside 0–1. */
    fun fractionOf(tripMeters: Double): Double = (tripMeters - startMeters) / lengthMeters

    fun isZoomed(totalMeters: Double): Boolean = lengthMeters < totalMeters - EPSILON_METERS

    /** Zoomed by [factor] (above 1 zooms in) around [focusMeters], kept inside the trip and the zoom limits. */
    fun zoomedBy(
        factor: Double,
        focusMeters: Double,
        totalMeters: Double,
    ): MissionProfileWindow {
        val length = (lengthMeters / factor).coerceIn(minLength(totalMeters), totalMeters)
        val focusFraction = ((focusMeters - startMeters) / lengthMeters).coerceIn(0.0, 1.0)
        return MissionProfileWindow(focusMeters - focusFraction * length, length).clampedTo(totalMeters)
    }

    /** Slid by [deltaMeters] (positive moves later along the trip), kept inside the trip. */
    fun pannedBy(
        deltaMeters: Double,
        totalMeters: Double,
    ): MissionProfileWindow = copy(startMeters = startMeters + deltaMeters).clampedTo(totalMeters)

    /** The same zoom, slid just enough to show [fromMeters]..[toMeters], or centred on it if it is wider. */
    fun showing(
        fromMeters: Double,
        toMeters: Double,
        totalMeters: Double,
    ): MissionProfileWindow =
        when {
            toMeters - fromMeters >= lengthMeters -> copy(startMeters = (fromMeters + toMeters - lengthMeters) / 2.0)
            fromMeters < startMeters -> copy(startMeters = fromMeters)
            toMeters > endMeters -> copy(startMeters = toMeters - lengthMeters)
            else -> this
        }.clampedTo(totalMeters)

    private fun clampedTo(totalMeters: Double): MissionProfileWindow {
        val length = lengthMeters.coerceIn(minLength(totalMeters), totalMeters)
        return MissionProfileWindow(startMeters.coerceIn(0.0, totalMeters - length), length)
    }

    companion object {
        fun whole(totalMeters: Double) = MissionProfileWindow(0.0, totalMeters)

        /** Zoomed in, the window still shows at least 2 km, or the whole trip when it is shorter. */
        private fun minLength(totalMeters: Double) = minOf(totalMeters, MIN_WINDOW_METERS)

        private const val MIN_WINDOW_METERS = 2_000.0
        private const val EPSILON_METERS = 1.0
    }
}
