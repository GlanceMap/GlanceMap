package com.glancemap.glancemapcompanionapp.map.recording

import com.glancemap.trailcore.recording.RecordingHeartRateObservation
import com.glancemap.trailcore.recording.RecordingHeartRateStatistics
import com.glancemap.trailcore.recording.RecordingHeartRateSummary
import com.glancemap.trailcore.recording.RecordingSessionLifecycleState
import com.glancemap.trailcore.recording.RecordingSessionPhase
import com.glancemap.trailcore.recording.RecordingSettings
import kotlin.math.abs

/** Heart-rate figures the dashboard shows for one recording generation. */
internal data class PhoneRecordingLiveHeartRate(
    val generation: Long = Long.MIN_VALUE,
    val currentBpm: Int? = null,
    val averageBpm: Int? = null,
    val maxBpm: Int? = null,
    val coveredMillis: Long = 0L,
)

/**
 * Heart rate from the linked Bluetooth strap for the phone recording, kept apart from every other
 * recording source. Samples count only while the session is RECORDING: a pause or save closes the
 * strap's window at the session's own pause time, and a new recording starts from nothing. Generations
 * restart with each recording service, so a recording is told apart by its start time too. The
 * average is the shared time-weighted model ([RecordingHeartRateStatistics]): each sample holds until
 * the next one or at most 15 seconds, so gaps without readings are left out rather than filled.
 */
internal class PhoneRecordingHeartRateTracker {
    private var generation = Long.MIN_VALUE
    private var startedAtMillis: Long? = null
    private var statistics = RecordingHeartRateStatistics()
    private var collecting = false
    private var everCollected = false
    private var latest: RecordingHeartRateObservation? = null

    @Synchronized
    fun onSession(
        session: RecordingSessionLifecycleState,
        nowMillis: Long,
    ) {
        if (session.generation != generation || session.startedAtMillis != startedAtMillis) {
            generation = session.generation
            startedAtMillis = session.startedAtMillis
            statistics = RecordingHeartRateStatistics()
            collecting = false
            everCollected = false
            latest = null
        }
        val collectingNow = session.phase == RecordingSessionPhase.RECORDING
        if (collectingNow == collecting) return
        if (collectingNow) {
            val startMillis = if (everCollected) nowMillis else session.startedAtMillis ?: nowMillis
            statistics.setActive(true, SOURCE, startMillis)
            everCollected = true
        } else {
            statistics.setActive(false, SOURCE, session.pausedAtMillis ?: nowMillis)
            latest = null
        }
        collecting = collectingNow
    }

    /** A strap reading; ignored outside an unpaused recording. */
    @Synchronized
    fun onSample(
        bpm: Int,
        timeMillis: Long,
        nowMillis: Long,
    ) {
        if (!collecting || bpm <= 0) return
        val observation = RecordingHeartRateObservation(timeMillis, bpm.toDouble(), SOURCE)
        statistics.accept(listOf(observation), nowMillis)
        latest = observation
    }

    /** The strap disconnected: the current reading is no longer known. */
    @Synchronized
    fun onUnavailable() {
        latest = null
    }

    /** The latest reading for a GPS point at [atMillis], when it is at most 15 seconds away from it. */
    @Synchronized
    fun freshBpm(
        generation: Long,
        atMillis: Long,
    ): Int? =
        latest
            ?.takeIf { generation == this.generation && abs(atMillis - it.atMillis) <= MAX_POINT_CARRY_MILLIS }
            ?.bpm
            ?.toInt()

    @Synchronized
    fun summary(
        generation: Long,
        nowMillis: Long,
    ): RecordingHeartRateSummary? =
        if (generation == this.generation && everCollected) {
            statistics.summary(nowMillis).takeIf { it.coveredMillis > 0L }
        } else {
            null
        }

    @Synchronized
    fun live(nowMillis: Long): PhoneRecordingLiveHeartRate {
        val summary = summary(generation, nowMillis)
        return PhoneRecordingLiveHeartRate(
            generation = generation,
            currentBpm = freshBpm(generation, nowMillis),
            averageBpm = summary?.averageBpm,
            maxBpm = summary?.maxBpm,
            coveredMillis = summary?.coveredMillis ?: 0L,
        )
    }

    private companion object {
        const val SOURCE = RecordingSettings.RECORDING_HEART_RATE_SOURCE_STRAP

        // Matches the recording's 15-second freshness window for optional sensor metrics.
        const val MAX_POINT_CARRY_MILLIS = 15_000L
    }
}
