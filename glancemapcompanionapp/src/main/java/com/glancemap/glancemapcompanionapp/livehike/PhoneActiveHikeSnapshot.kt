package com.glancemap.glancemapcompanionapp.livehike

import com.glancemap.shared.transfer.ActiveHikePhase
import com.glancemap.shared.transfer.ActiveHikeSnapshot
import com.glancemap.shared.transfer.ActiveHikeSnapshotCodec

data class PhoneActiveHikeSnapshot(
    val sourceNodeId: String,
    val snapshot: ActiveHikeSnapshot,
    /**
     * When the phone received it, on the phone's clock. Turn-by-turn values keep the time the watch
     * calculated them, so this, not the snapshot's time, says whether the watch is still answering.
     */
    val receivedAtEpochMillis: Long = snapshot.recordedAtEpochMillis,
    /** Recording metrics with a reading earlier in this recording: see [keepingRecordingMetricsOf]. */
    val recordingMetricIds: Set<String> = emptySet(),
)

/** The last update of a recording the watch stopped, kept on Live Watch until it is cleared. */
data class PhoneEndedRecording(
    val last: PhoneActiveHikeSnapshot,
    val endedAtEpochMillis: Long,
)

internal fun ActiveHikeSnapshot.hasRecording(): Boolean =
    phase == ActiveHikePhase.RECORDING ||
        phase == ActiveHikePhase.RECORDING_PAUSED ||
        dashboard?.recording != null

/**
 * The ended recording to keep once [incoming] is accepted. A recording ends when the same watch
 * reports idle, or a dashboard without a recording; an older watch app's navigation update has no
 * dashboard, so it cannot say. A new recording replaces one that ended.
 */
internal fun endedRecordingAfter(
    current: PhoneActiveHikeSnapshot?,
    incoming: PhoneActiveHikeSnapshot,
    ended: PhoneEndedRecording?,
): PhoneEndedRecording? {
    val next = incoming.snapshot
    val stopped =
        next.phase == ActiveHikePhase.IDLE ||
            next.phase == ActiveHikePhase.FINISHED ||
            next.dashboard != null
    return when {
        next.hasRecording() -> null
        current != null &&
            current.snapshot.hasRecording() &&
            current.sourceNodeId == incoming.sourceNodeId &&
            stopped -> PhoneEndedRecording(current, incoming.receivedAtEpochMillis)
        else -> ended
    }
}

/**
 * Keeps the tile of every recording metric that had a reading earlier in the same recording, so the
 * Live Watch pages do not lose a tile, and shift the others, when one update has no reading for it
 * (a sensor reading that lapsed for a moment). The tile then shows no value, as on the watch.
 */
internal fun PhoneActiveHikeSnapshot.keepingRecordingMetricsOf(
    current: PhoneActiveHikeSnapshot?,
): PhoneActiveHikeSnapshot {
    val dashboard =
        snapshot.dashboard?.takeIf { snapshot.hasRecording() } ?: return copy(recordingMetricIds = emptySet())
    val received = dashboard.recordingValues.filterValues { it.value != null }.keys
    val sameRecording =
        current != null &&
            current.sourceNodeId == sourceNodeId &&
            current.snapshot.hasRecording() &&
            current.snapshot.dashboard?.activityProfile == dashboard.activityProfile
    val earlier = if (sameRecording) current.recordingMetricIds else emptySet()
    return copy(recordingMetricIds = earlier + received)
}

/**
 * Every reachable watch answers a request, so an idle second watch must not hide a session that
 * another one is still reporting.
 */
internal fun PhoneActiveHikeSnapshot.replaces(current: PhoneActiveHikeSnapshot?): Boolean =
    when {
        current == null -> true
        snapshot.recordedAtEpochMillis < current.snapshot.recordedAtEpochMillis -> false
        sourceNodeId == current.sourceNodeId || snapshot.phase != ActiveHikePhase.IDLE -> true
        else ->
            current.snapshot.watchRecStatus(snapshot.recordedAtEpochMillis) in
                setOf(WatchRecStatus.NONE, WatchRecStatus.STALE)
    }

internal fun decodePhoneActiveHikeSnapshot(
    sourceNodeId: String,
    payload: ByteArray,
    receivedAtEpochMillis: Long = System.currentTimeMillis(),
): PhoneActiveHikeSnapshot? {
    val snapshot = ActiveHikeSnapshotCodec.decode(payload) ?: return null
    return PhoneActiveHikeSnapshot(
        sourceNodeId = sourceNodeId,
        snapshot = snapshot,
        receivedAtEpochMillis = receivedAtEpochMillis,
    )
}
