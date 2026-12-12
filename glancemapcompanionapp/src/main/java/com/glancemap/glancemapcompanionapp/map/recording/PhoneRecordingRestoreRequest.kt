package com.glancemap.glancemapcompanionapp.map.recording

import android.content.Context
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceDraftStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Asks [PhoneRecordingService] to restore a REC or phone-guidance session when the map or the recording
 * settings open, but only when one may be waiting: a running session, a saved recording draft, or a saved
 * guidance route still marked active. Otherwise the service would be created only to find nothing and stop.
 * The service's own restore (START_STICKY after the process is killed) is unchanged.
 */
internal suspend fun requestPhoneRecordingRestoreIfPending(context: Context) {
    val pending =
        PhoneRecordingSessionStore.state.value.session.isActive ||
            withContext(Dispatchers.IO) {
                phoneRecordingRestorePending(
                    hasRecordingDraft = { phoneRecordingDraftStore(context).hasSavedDraft() },
                    hasActiveGuidance = {
                        PhoneGuidanceDraftStore(context).loadRoute()?.let { route ->
                            route.sessionActive && route.points.size >= 2
                        } == true
                    },
                )
            }
    if (pending) {
        PhoneRecordingService.request(context, PhoneRecordingService.ACTION_RESTORE)
    } else {
        PhoneDebugCapture.log("PhoneRecording", "event=restore_skipped reason=nothing_saved")
    }
}

/** A saved recording draft, even an unreadable one, is restored by the service, which reports a failure. */
internal fun phoneRecordingRestorePending(
    hasRecordingDraft: () -> Boolean,
    hasActiveGuidance: () -> Boolean,
): Boolean = runCatching(hasRecordingDraft).getOrDefault(true) || hasActiveGuidance()

/** The same store the service restores from. */
internal fun phoneRecordingDraftStore(context: Context): PhoneRecordingDraftStore {
    val directory = File(context.applicationContext.filesDir, "recording")
    return PhoneRecordingDraftStore(directory)
}
