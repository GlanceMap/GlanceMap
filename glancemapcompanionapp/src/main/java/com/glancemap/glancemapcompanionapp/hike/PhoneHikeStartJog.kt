package com.glancemap.glancemapcompanionapp.hike

import kotlin.math.abs
import kotlin.math.floor

/** One jog tick every half second while the finger rests at an end of the start strip. */
internal const val START_JOG_TICK_MILLIS = 500L

/** Ticks of each speed before the next: 15 minutes a tick, then 30, then a full hour. */
private const val START_JOG_TICKS_PER_SPEED = 4
private val START_JOG_STEPS_SECONDS = listOf(15.0 * 60.0, 30.0 * 60.0, 60.0 * 60.0)
private const val SECONDS_PER_HOUR = 3_600.0

/** How far tick number [tick] (0 first) of one hold moves the start: 15 min at first, up to an hour. */
internal fun phoneHikeStartJogStepSeconds(tick: Int): Double {
    val speed = (tick / START_JOG_TICKS_PER_SPEED).coerceIn(0, START_JOG_STEPS_SECONDS.lastIndex)
    return START_JOG_STEPS_SECONDS[speed]
}

/**
 * The start slider's jog dial: one drag of the pill is clamped to half the strip, and holding the finger at an end
 * keeps the start moving that way, faster the longer it is held. Sliding back off the end stops it, and the drag goes
 * on 1:1 from there. [offsetSeconds] is the jog's part of the shift; with the drag's part it stays inside
 * [limitSeconds] either way.
 */
internal class PhoneHikeStartJog(
    private val limitSeconds: Double,
) {
    var offsetSeconds = 0.0
        private set
    private var direction = 0
    private var ticks = 0

    val running: Boolean get() = direction != 0

    /** The finger reached an end (-1 earlier, 1 later); a new hold starts slow again. */
    fun hold(towards: Int) {
        if (towards == direction) return
        direction = towards
        ticks = 0
    }

    /** The finger left the end. */
    fun release() {
        direction = 0
        ticks = 0
    }

    /**
     * One tick with the drag's own [dragSeconds]; returns true when the total shift crossed a whole hour, for a haptic
     * tick.
     */
    fun tick(dragSeconds: Double): Boolean {
        if (direction == 0) return false
        val before = dragSeconds + offsetSeconds
        val wanted = offsetSeconds + direction * phoneHikeStartJogStepSeconds(ticks++)
        offsetSeconds = wanted.coerceIn(-limitSeconds - dragSeconds, limitSeconds - dragSeconds)
        val after = dragSeconds + offsetSeconds
        return abs(after - before) > 0.0 && floor(after / SECONDS_PER_HOUR) != floor(before / SECONDS_PER_HOUR)
    }

    fun reset() {
        release()
        offsetSeconds = 0.0
    }
}
