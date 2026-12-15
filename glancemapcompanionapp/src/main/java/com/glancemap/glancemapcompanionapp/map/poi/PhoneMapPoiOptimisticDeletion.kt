package com.glancemap.glancemapcompanionapp.map.poi

import kotlinx.coroutines.CancellationException

/**
 * Deletes a POI the way the Library shows it: [hide] takes it off the list and map at once, then [delete]
 * rewrites the file. If [delete] fails, [restore] puts the real state back and this returns `false`, so the
 * caller can tell the user. Cancellation is passed on without restoring; the caller owns the scope.
 */
internal suspend fun deletePoiOptimistically(
    hide: () -> Unit,
    delete: suspend () -> Unit,
    restore: suspend () -> Unit,
): Boolean {
    hide()
    return try {
        delete()
        true
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        restore()
        false
    }
}

/** The loaded POIs without those the user has just deleted, so they vanish before the file is rewritten. */
internal fun List<PhoneMapPoi>.withoutRemoved(removedIds: Set<String>): List<PhoneMapPoi> {
    if (removedIds.isEmpty()) return this
    return filterNot { it.id in removedIds }
}

/**
 * Removed ids still worth hiding after a reload: once a reload no longer lists one, its delete is on disk and
 * the id is dropped, so a POI created later under the same id is not hidden by mistake.
 */
internal fun Set<String>.stillListedIn(points: List<PhoneMapPoi>): Set<String> {
    if (isEmpty()) return this
    val listed = points.mapTo(HashSet(), PhoneMapPoi::id)
    return filterTo(LinkedHashSet()) { it in listed }
}
