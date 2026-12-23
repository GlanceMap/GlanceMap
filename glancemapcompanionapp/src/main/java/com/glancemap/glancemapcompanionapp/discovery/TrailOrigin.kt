package com.glancemap.glancemapcompanionapp.discovery

import androidx.annotation.StringRes
import com.glancemap.glancemapcompanionapp.R

/** A source of trails, which the hiker can switch off. Its name is the same in every language. */
internal enum class TrailOrigin(
    val label: String,
    @param:StringRes val credit: Int,
    private val covers: (TrailDiscoveryQuery) -> Boolean,
) {
    OPEN_STREET_MAP("OpenStreetMap", R.string.trails_credit, { true }),
    SWITZERLAND("SchweizMobil", R.string.trails_credit_swiss, ::touchesSwissTrails),
    ;

    companion object {
        /** The sources that have trails in the searched area; the others are never asked there. */
        fun covering(query: TrailDiscoveryQuery): Set<TrailOrigin> = entries.filter { it.covers(query) }.toSet()
    }
}

/** What is left without the sources that are switched [off]. An area only those cover would be empty, so they count. */
internal fun Set<TrailOrigin>.without(off: Set<TrailOrigin>): Set<TrailOrigin> = (this - off).ifEmpty { this }

internal fun Set<TrailOrigin>.names() = joinToString(" + ") { it.label }

/** Switches one of the [offered] sources off or on. Without any there would be no trails, so then all are on again. */
internal fun TrailFilters.toggled(
    origin: TrailOrigin,
    offered: Set<TrailOrigin>,
): TrailFilters {
    val used = offered.without(sourcesOff)
    val next = if (origin in used) used - origin else used + origin
    return copy(sourcesOff = sourcesOff - offered + if (next.isEmpty()) emptySet() else offered - next)
}
