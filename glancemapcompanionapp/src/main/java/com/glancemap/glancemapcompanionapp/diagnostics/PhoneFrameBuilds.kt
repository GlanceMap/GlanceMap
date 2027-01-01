package com.glancemap.glancemapcompanionapp.diagnostics

/** Something the map screen did that a slow frame may be explained by. */
internal enum class PhoneFrameBuild {
    /** The whole map screen was composed again, with its panels, buttons and cards. */
    SCREEN,

    /** The online map's own part was composed again. */
    MAP,

    /** Two fingers turned the map, which changes the state the map screen composes with. */
    TURN,
}

/** Older entries are dropped: without frames to take them, nothing would ever empty the list. */
private const val MAX_PENDING_BUILDS = 256

internal val phoneFrameBuilds = PhoneFrameBuilds()

/** The map screen composed [build], or turned. Does nothing without a running capture. */
internal fun notePhoneFrameBuild(build: PhoneFrameBuild) {
    if (PhonePerformanceTelemetry.isCollecting()) phoneFrameBuilds.note(build, System.nanoTime())
}

/**
 * Notes what was composed, with its time, until the frame it belongs to is reported. Android reports a frame only
 * after it was drawn, and on another thread, so by then the next frame's notes may already be there.
 */
internal class PhoneFrameBuilds {
    private val pending = ArrayDeque<Pair<Long, PhoneFrameBuild>>()
    private var turnedLastFrame = false

    @Synchronized
    fun note(
        build: PhoneFrameBuild,
        atNanos: Long,
    ) {
        if (pending.size >= MAX_PENDING_BUILDS) pending.removeFirst()
        pending.addLast(atNanos to build)
    }

    /**
     * What the frame whose main-thread work ended at [untilNanos] built: `turn` for a whole screen built while the
     * map was turned, `screen` for one built for another reason, `map` for the map's part alone, or `none`. A turn
     * counts for the next frame too, because Compose may build what a touch changed one frame later.
     */
    @Synchronized
    fun take(untilNanos: Long): String {
        val builds = mutableSetOf<PhoneFrameBuild>()
        while (pending.isNotEmpty() && pending.first().first <= untilNanos) builds += pending.removeFirst().second
        val turned = PhoneFrameBuild.TURN in builds
        val turning = turned || turnedLastFrame
        turnedLastFrame = turned
        return when {
            PhoneFrameBuild.SCREEN in builds -> if (turning) "turn" else "screen"
            PhoneFrameBuild.MAP in builds -> "map"
            else -> "none"
        }
    }

    @Synchronized
    fun clear() {
        pending.clear()
        turnedLastFrame = false
    }
}
