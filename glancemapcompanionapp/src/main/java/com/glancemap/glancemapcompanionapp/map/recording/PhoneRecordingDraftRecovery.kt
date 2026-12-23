package com.glancemap.glancemapcompanionapp.map.recording

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What the draft store holds when the service starts or is restored. */
internal sealed interface PhoneRecordingSavedDraft {
    data object None : PhoneRecordingSavedDraft

    /** A draft is there but cannot be read, and it was not set aside. */
    data object Unreadable : PhoneRecordingSavedDraft

    data class Found(
        val draft: PhoneRecordingDraft,
    ) : PhoneRecordingSavedDraft
}

/** Reads the saved draft for [PhoneRecordingService], so that one it cannot read never blocks a new recording. */
internal class PhoneRecordingDraftRecovery(
    private val store: () -> PhoneRecordingDraftStore,
    private val lock: Mutex,
    private val log: (String) -> Unit,
) {
    /**
     * With [setAsideUnreadable], used when the user starts a recording, an unreadable draft is kept under another
     * name and counts as none. A restore leaves it in place and reports it.
     */
    suspend fun load(setAsideUnreadable: Boolean): PhoneRecordingSavedDraft =
        lock.withLock {
            withContext(Dispatchers.IO) {
                try {
                    savedDraft(store().load())
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    val setAside = setAsideUnreadable && store().setAsideUnreadable()
                    log("draft_load_failed category=draft_io set_aside=$setAside")
                    if (setAside) PhoneRecordingSavedDraft.None else PhoneRecordingSavedDraft.Unreadable
                }
            }
        }

    private fun savedDraft(draft: PhoneRecordingDraft?): PhoneRecordingSavedDraft =
        when {
            draft == null -> PhoneRecordingSavedDraft.None
            draft.points.isEmpty() -> {
                store().clear()
                PhoneRecordingSavedDraft.None
            }
            else -> PhoneRecordingSavedDraft.Found(draft)
        }
}
