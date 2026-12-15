package com.glancemap.glancemapcompanionapp.map.gpx

/**
 * The last load of each map GPX source, so a reload re-reads only the sources that changed.
 *
 * A load is reused only for the same source (its id, name and Library facts) at the same revision: the
 * Library route's save time, or a folder file's modification time and size. A source without a known
 * revision is always read again. Unreadable sources ([PhoneGpxSkipReason.UNAVAILABLE],
 * [PhoneGpxSkipReason.READ_ERROR]) are not kept, so a file that comes back is retried; a file that is
 * readable but has no track is kept as skipped until it changes.
 */
internal class PhoneMapGpxSourceLoads {
    private data class Key(
        val source: Any,
        val revision: String,
    )

    private val loads = mutableMapOf<Key, PhoneGpxFolderTrackLoad>()

    /** One load of the whole source list; [finish] forgets every source the list no longer has. */
    inner class Pass {
        private val revisions = mutableMapOf<Any, String?>()
        var reusedSources = 0
            private set

        suspend fun load(
            source: Any,
            revision: String?,
            read: suspend () -> PhoneGpxFolderTrackLoad,
        ): PhoneGpxFolderTrackLoad {
            revisions[source] = revision
            cached(source, revision)?.let { load ->
                reusedSources += 1
                return load
            }
            return read().also { load -> remember(source, revision, load) }
        }

        fun finish() = retainOnly(revisions)
    }

    @Synchronized
    private fun cached(
        source: Any,
        revision: String?,
    ): PhoneGpxFolderTrackLoad? = revision?.let { loads[Key(source, it)] }

    @Synchronized
    private fun remember(
        source: Any,
        revision: String?,
        load: PhoneGpxFolderTrackLoad,
    ) {
        if (revision == null || !load.isReusable()) return
        loads[Key(source, revision)] = load
    }

    /** Drops every load that is not of [sources] at [revisions], such as a removed or rewritten file. */
    @Synchronized
    private fun retainOnly(revisions: Map<Any, String?>) {
        loads.keys.retainAll { key -> revisions[key.source] == key.revision }
    }

    private fun PhoneGpxFolderTrackLoad.isReusable(): Boolean {
        val reason = skipReason ?: return item != null
        return !reason.startsWith(PhoneGpxSkipReason.UNAVAILABLE.value) &&
            !reason.startsWith(PhoneGpxSkipReason.READ_ERROR.value)
    }
}
