package com.glancemap.glancemapcompanionapp.activehike

import com.glancemap.shared.transfer.ActiveHikePhase
import com.glancemap.shared.transfer.ActiveHikeSnapshot
import com.glancemap.shared.transfer.ActiveHikeSnapshotCodec

data class PhoneActiveHikeSnapshot(
    val sourceNodeId: String,
    val snapshot: ActiveHikeSnapshot,
)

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
): PhoneActiveHikeSnapshot? {
    val snapshot = ActiveHikeSnapshotCodec.decode(payload) ?: return null
    return PhoneActiveHikeSnapshot(
        sourceNodeId = sourceNodeId,
        snapshot = snapshot,
    )
}
