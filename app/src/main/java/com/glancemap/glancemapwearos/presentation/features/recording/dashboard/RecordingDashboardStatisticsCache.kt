package com.glancemap.glancemapwearos.presentation.features.recording.dashboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.glancemap.glancemapwearos.presentation.features.recording.RecordedTracePoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** What the statistics of a recording depend on. Every new position publishes a new [points] list. */
internal class RecordingDashboardStatisticsInputs(
    val points: List<RecordedTracePoint>,
    val userWeightKg: Float,
    val backpackWeightKg: Float,
    val bikeWeightKg: Float,
    val activityProfile: String,
) {
    /** Compares the list itself; comparing a day of points would cost more than it saves. */
    override fun equals(other: Any?): Boolean =
        other is RecordingDashboardStatisticsInputs &&
            points === other.points &&
            weights == other.weights &&
            activityProfile == other.activityProfile

    override fun hashCode(): Int = 31 * System.identityHashCode(points) + weights.hashCode()

    private val weights get() = Triple(userWeightKg, backpackWeightKg, bikeWeightKg)

    fun build(): RecordingDashboardStatistics =
        buildRecordingDashboardStatistics(
            points = points,
            userWeightKg = userWeightKg,
            backpackWeightKg = backpackWeightKg,
            bikeWeightKg = bikeWeightKg,
            activityProfile = activityProfile,
        )
}

/** Keeps the last statistics for callers that are already off the main thread. */
internal class RecordingDashboardStatisticsCache {
    private var cachedInputs: RecordingDashboardStatisticsInputs? = null
    private var cachedStatistics: RecordingDashboardStatistics? = null

    fun getOrBuild(
        points: List<RecordedTracePoint>,
        userWeightKg: Float,
        backpackWeightKg: Float,
        bikeWeightKg: Float,
        activityProfile: String,
    ): RecordingDashboardStatistics {
        val inputs =
            RecordingDashboardStatisticsInputs(points, userWeightKg, backpackWeightKg, bikeWeightKg, activityProfile)
        if (inputs == cachedInputs) return checkNotNull(cachedStatistics)
        return inputs.build().also {
            cachedInputs = inputs
            cachedStatistics = it
        }
    }
}

/**
 * The statistics for a page that shows [inputs], or null until the first are ready. They read the whole
 * recording, so they are built off the main thread and the last ones stay until newer ones are ready.
 */
@Composable
internal fun rememberRecordingDashboardStatistics(
    inputs: RecordingDashboardStatisticsInputs?,
): RecordingDashboardStatistics? {
    val currentInputs by rememberUpdatedState(inputs)
    var statistics by remember { mutableStateOf<RecordingDashboardStatistics?>(null) }
    val isShown = inputs != null
    LaunchedEffect(isShown) {
        if (!isShown) return@LaunchedEffect
        snapshotFlow { currentInputs }
            .filterNotNull()
            .recordingDashboardStatistics()
            .collect { statistics = it }
    }
    return statistics
}

/**
 * Builds statistics for the newest inputs, skipping those that arrive meanwhile. It then rests for
 * [REST_PER_BUILD_TIME] times as long as the build took, so a day-long recording cannot keep the watch busy.
 */
internal fun Flow<RecordingDashboardStatisticsInputs>.recordingDashboardStatistics(
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    build: (RecordingDashboardStatisticsInputs) -> RecordingDashboardStatistics = { it.build() },
    timeSource: TimeSource = TimeSource.Monotonic,
): Flow<RecordingDashboardStatistics> {
    val newestInputs = conflate()
    return flow {
        newestInputs.collect { inputs ->
            val started = timeSource.markNow()
            emit(build(inputs))
            delay((started.elapsedNow() * REST_PER_BUILD_TIME).coerceAtMost(LONGEST_REST))
        }
    }.flowOn(dispatcher)
}

private const val REST_PER_BUILD_TIME = 9
private val LONGEST_REST = 10.seconds
