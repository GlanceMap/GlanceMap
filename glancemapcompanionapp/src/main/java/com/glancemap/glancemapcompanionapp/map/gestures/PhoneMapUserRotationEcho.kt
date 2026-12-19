package com.glancemap.glancemapcompanionapp.map.gestures

import com.glancemap.glancemapcompanionapp.map.compass.PHONE_MAP_BEARING_TOLERANCE_DEGREES
import com.glancemap.glancemapcompanionapp.map.compass.normalizePhoneHeadingDegrees
import com.glancemap.glancemapcompanionapp.map.compass.shortestPhoneHeadingDelta
import kotlin.math.abs

/**
 * Bearings that the user's own rotation reported to the map screen state, in order, until the state
 * has shown the latest of them. The map rotates at once, but each report reaches the state later, so
 * a requested bearing equal to an older report is the state lagging behind the fingers, not a new
 * request: applying it would turn the map back and then forward again (the jiggle after a pinch).
 *
 * A requested bearing that matches no pending report is a new request (compass, north-up button,
 * camera command): it applies, and the pending reports are dropped.
 */
internal class PhoneMapUserRotationEcho {
    private val pending = ArrayDeque<Float>()

    /** Records a bearing just reported as the user's rotation. */
    fun onUserBearingReported(bearingDegrees: Float) {
        val bearing = normalizePhoneHeadingDegrees(bearingDegrees)
        if (pending.lastOrNull() == bearing) return
        pending.addLast(bearing)
        while (pending.size > MAX_PENDING_REPORTS) pending.removeFirst()
    }

    /** True when [bearing] differs from the latest report, so the final bearing still needs reporting. */
    fun needsFinalReport(bearing: Float): Boolean = pending.lastOrNull() != normalizePhoneHeadingDegrees(bearing)

    /**
     * Returns true when [requestedBearingDegrees], from the state now being applied, is an older report
     * that must not pull the map back. Drops the reports before it, which the state has moved past; the
     * matched one stays, since the same state can be applied again.
     */
    fun isStale(requestedBearingDegrees: Float): Boolean {
        val index = matchingIndex(requestedBearingDegrees)
        if (index < 0 || index == pending.lastIndex) {
            // A new request, or the state has caught up with the last report.
            pending.clear()
            return false
        }
        repeat(index) { pending.removeFirst() }
        return true
    }

    /** Like [isStale], without consuming reports. */
    fun wouldBeStale(requestedBearingDegrees: Float): Boolean {
        val index = matchingIndex(requestedBearingDegrees)
        return index >= 0 && index < pending.lastIndex
    }

    fun reset() {
        pending.clear()
    }

    private fun matchingIndex(requestedBearingDegrees: Float): Int {
        val requested = normalizePhoneHeadingDegrees(requestedBearingDegrees)
        // The latest match wins: reports lie at least the sync tolerance apart.
        return pending.indexOfLast { reported ->
            abs(shortestPhoneHeadingDelta(reported, requested)) <= PHONE_MAP_BEARING_TOLERANCE_DEGREES
        }
    }

    private companion object {
        const val MAX_PENDING_REPORTS = 64
    }
}
