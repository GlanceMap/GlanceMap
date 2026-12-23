package com.glancemap.glancemapcompanionapp.discovery

/** What a value may be, both ends included; null leaves an end open. */
internal data class TrailRange(
    val min: Double? = null,
    val max: Double? = null,
) {
    val isActive: Boolean
        get() = min != null || max != null

    /** Null when [value] is not known. */
    fun fits(value: Double?): Boolean? =
        when {
            !isActive -> true
            value == null -> null
            else -> value >= (min ?: 0.0) && value <= (max ?: Double.POSITIVE_INFINITY)
        }
}

/** Which of the listed trails the hiker wants to see. */
internal data class TrailFilters(
    val distanceMeters: TrailRange = TrailRange(),
    val seconds: TrailRange = TrailRange(),
    val ascentMeters: TrailRange = TrailRange(),
    /** The hardest part of the trail lies between these grades; null leaves that end open. */
    val easiest: TrailDifficulty? = null,
    val hardest: TrailDifficulty? = null,
) {
    /** Time and climb take one more request per trail than the rest. */
    val needsHeights: Boolean
        get() = seconds.isActive || ascentMeters.isActive
    private val needsLine: Boolean
        get() = distanceMeters.isActive || filtersGrade
    private val filtersGrade: Boolean
        get() = easiest != null || hardest != null
    val isActive: Boolean
        get() = needsHeights || needsLine

    /** Null when what is known about [trail] does not settle it. */
    fun fits(
        trail: PublishedTrail,
        summary: TrailSummary?,
    ): Boolean? {
        // Its length is not read, but it is longer than any walk the filters can ask for.
        val endless = Double.POSITIVE_INFINITY.takeIf { trail.longDistance || summary?.tooLong == true }
        val checks =
            listOf(
                distanceMeters.fits(endless ?: summary?.distanceMeters),
                seconds.fits(endless ?: summary?.climb?.seconds),
                ascentMeters.fits(endless ?: summary?.climb?.ascentMeters),
                if (filtersGrade) summary?.difficulty?.let(::fitsGrade) else true,
            )
        return if (false in checks) false else true.takeUnless { null in checks }
    }

    private fun fitsGrade(grade: TrailDifficulty): Boolean {
        val grades = (easiest ?: TrailDifficulty.entries.first())..(hardest ?: TrailDifficulty.entries.last())
        return grade in grades
    }

    /** The next thing to ask about [trail], the cheaper request first; null when nothing more would settle it. */
    fun reading(
        trail: PublishedTrail,
        summary: TrailSummary?,
    ): TrailReading? =
        when {
            trail.longDistance || fits(trail, summary) != null -> null
            summary == null -> TrailReading(trail, heights = !needsLine)
            needsHeights && !summary.heightsRead && !summary.tooLong -> TrailReading(trail, heights = true)
            else -> null
        }
}

internal data class TrailReading(
    val trail: PublishedTrail,
    val heights: Boolean,
)

/** The listed trails as the filters leave them. */
internal data class FilteredTrails(
    val matching: List<NearbyTrail> = emptyList(),
    /** Trails the filters cannot judge, as the provider does not say enough about them. */
    val unknown: List<NearbyTrail> = emptyList(),
    /** How many are still being asked about. */
    val pending: Int = 0,
    val total: Int = 0,
) {
    /** What the list shows, and so the map. */
    val listed: List<NearbyTrail>
        get() = matching + unknown
}
