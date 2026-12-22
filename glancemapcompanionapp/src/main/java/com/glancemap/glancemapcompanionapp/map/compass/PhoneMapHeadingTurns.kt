package com.glancemap.glancemapcompanionapp.map.compass

/**
 * Decides which headings MapLibre gets for its marker. Each one makes it redraw the whole map, and a still phone's
 * smoothed heading keeps creeping by fractions of a degree. As on the offline map, a turn of up to
 * [PHONE_MAP_BEARING_TOLERANCE_DEGREES] is not drawn; it is measured from the last heading that was, so a slow
 * drift still shows.
 */
internal class PhoneMapHeadingTurns {
    private var drawn: Float? = null

    /** [heading] when the marker must turn to it, else null. A null [heading] means there is none to show now. */
    fun next(heading: Float?): Float? {
        val last = drawn
        val turns = heading != null && (last == null || phoneMapBearingNeedsSync(last, heading))
        if (turns || heading == null) drawn = heading
        return heading.takeIf { turns }
    }

    /** The next heading is drawn however small its turn, for a marker that may have missed some. */
    fun reset() {
        drawn = null
    }
}
