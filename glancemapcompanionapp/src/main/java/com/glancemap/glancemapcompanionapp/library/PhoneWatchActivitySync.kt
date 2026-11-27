package com.glancemap.glancemapcompanionapp.library

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.glancemap.glancemapcompanionapp.transfer.WatchActivitySyncClient
import com.glancemap.glancemapcompanionapp.transfer.WatchActivityWatch
import com.glancemap.shared.transfer.WatchActivityEntry
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal enum class WatchActivityListStatus {
    IDLE,
    LOADING,
    READY,
    NO_WATCH,
    FAILED,
}

internal enum class WatchActivityRowStatus {
    MISSING,
    IMPORTING,
    ADDED,
    FAILED,
}

internal data class WatchActivityRow(
    val entry: WatchActivityEntry,
    val status: WatchActivityRowStatus,
)

internal data class WatchActivitySyncUiState(
    val status: WatchActivityListStatus = WatchActivityListStatus.IDLE,
    /** Every paired watch that answered the last list, nearby ones first. */
    val watches: List<WatchActivityWatch> = emptyList(),
    /** The watch the sheet shows; the first one when unset or no longer listed. */
    val selectedWatchId: String? = null,
    val listedAtMillis: Long? = null,
    /** Checksums of the watch routes already in the phone's route library. */
    val phoneShas: Set<String> = emptySet(),
    val phoneRoutesLoaded: Boolean = false,
    val requested: Set<String> = emptySet(),
    val failed: Set<String> = emptySet(),
    val autoImport: Boolean = WatchActivityImportPreferences.DEFAULT_AUTO_IMPORT,
    val autoSinceMillis: Long = 0L,
    val sheetOpen: Boolean = false,
    val bannerDismissed: Boolean = false,
) {
    val selectedWatch: WatchActivityWatch?
        get() = watches.firstOrNull { it.id == selectedWatchId } ?: watches.firstOrNull()

    /** The sheet's rows, for the selected watch. */
    val rows: List<WatchActivityRow> get() = rowsOf(selectedWatch)

    val showsBanner: Boolean get() = !bannerDismissed && !sheetOpen && missingCount > 0

    /** Recordings the user can still choose to import, across every watch; one recording on two watches counts once. */
    val missingCount: Int
        get() =
            watches
                .flatMap { watch -> rowsOf(watch).filter(WatchActivityRow::importable) }
                .distinctBy { it.sha }
                .size

    /** The same count for one watch, shown on its chip and in the sheet. */
    fun missingCount(watch: WatchActivityWatch?): Int = rowsOf(watch).count(WatchActivityRow::importable)

    private fun rowsOf(watch: WatchActivityWatch?): List<WatchActivityRow> {
        val activities = watch?.activities.orEmpty()
        return watchActivityRows(activities, phoneShas, requested, failed)
    }
}

private val WatchActivityRow.sha: String get() = entry.sha256.lowercase()

internal val WatchActivityRow.importable: Boolean
    get() = status == WatchActivityRowStatus.MISSING || status == WatchActivityRowStatus.FAILED

/**
 * What the sheet lists: recordings not on the phone, plus ones imported in this session so their
 * "Added" state stays visible. Recordings already on the phone before are left out.
 */
internal fun watchActivityRows(
    activities: List<WatchActivityEntry>,
    phoneShas: Set<String>,
    requested: Set<String>,
    failed: Set<String>,
): List<WatchActivityRow> =
    activities
        .sortedByDescending(WatchActivityEntry::recordedAtEpochMillis)
        .mapNotNull { entry ->
            val sha = entry.sha256.lowercase()
            val status =
                when {
                    sha in phoneShas -> WatchActivityRowStatus.ADDED.takeIf { sha in requested }
                    sha in requested -> WatchActivityRowStatus.IMPORTING
                    sha in failed -> WatchActivityRowStatus.FAILED
                    else -> WatchActivityRowStatus.MISSING
                } ?: return@mapNotNull null
            WatchActivityRow(entry, status)
        }

/**
 * Automatic import only takes recordings made after it was turned on; older ones wait in the sheet.
 * Each recording is asked from the first watch that holds it, so two watches never both send it.
 */
internal fun watchActivityAutoImports(state: WatchActivitySyncUiState): Map<String, List<WatchActivityEntry>> {
    if (!state.autoImport || !state.phoneRoutesLoaded || state.status != WatchActivityListStatus.READY) {
        return emptyMap()
    }
    val taken = HashSet<String>()
    return state.watches
        .associate { watch ->
            watch.id to
                watchActivityRows(watch.activities, state.phoneShas, state.requested, state.failed)
                    .filter { it.status == WatchActivityRowStatus.MISSING }
                    .map(WatchActivityRow::entry)
                    .filter { it.recordedAtEpochMillis >= state.autoSinceMillis && taken.add(it.sha256.lowercase()) }
        }.filterValues(List<WatchActivityEntry>::isNotEmpty)
}

/** The automatic import switch, and since when it has been on. */
internal class WatchActivityImportPreferences(
    context: Context,
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    val autoImport: Boolean get() = prefs.getBoolean(KEY_AUTO, DEFAULT_AUTO_IMPORT)

    /** Recordings saved before this time are not imported automatically. */
    val autoSinceMillis: Long
        get() =
            prefs.getLong(KEY_SINCE, 0L).takeIf { it > 0L }
                ?: System.currentTimeMillis().also { prefs.edit().putLong(KEY_SINCE, it).apply() }

    fun setAutoImport(enabled: Boolean) {
        val editor = prefs.edit().putBoolean(KEY_AUTO, enabled)
        if (enabled && !autoImport) editor.putLong(KEY_SINCE, System.currentTimeMillis())
        editor.apply()
    }

    companion object {
        const val DEFAULT_AUTO_IMPORT = true
        private const val PREFS = "watch_activity_import"
        private const val KEY_AUTO = "auto_import"
        private const val KEY_SINCE = "auto_since"
    }
}

/** Lists every paired watch's recordings for the Library and asks each watch to send the chosen ones. */
internal class PhoneWatchActivitySyncViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val client = WatchActivitySyncClient(application)
    private val preferences = WatchActivityImportPreferences(application)
    private val state =
        MutableStateFlow(
            WatchActivitySyncUiState(
                autoImport = preferences.autoImport,
                autoSinceMillis = preferences.autoSinceMillis,
            ),
        )
    val uiState: StateFlow<WatchActivitySyncUiState> = state.asStateFlow()

    fun refresh() {
        if (state.value.status == WatchActivityListStatus.LOADING) return
        state.update { it.copy(status = WatchActivityListStatus.LOADING) }
        viewModelScope.launch {
            val result = client.list(autoImport = state.value.autoImport)
            state.update { current ->
                when (result) {
                    is WatchActivitySyncClient.ListResult.Success ->
                        current.copy(
                            status = WatchActivityListStatus.READY,
                            watches = result.watches,
                            listedAtMillis = System.currentTimeMillis(),
                        )
                    WatchActivitySyncClient.ListResult.NoWatch ->
                        current.copy(status = WatchActivityListStatus.NO_WATCH)
                    WatchActivitySyncClient.ListResult.Failed ->
                        current.copy(status = WatchActivityListStatus.FAILED)
                }
            }
            importAutomatically()
        }
    }

    /** The route library's watch imports; a newly arrived one turns its row to "Added". */
    fun setPhoneRoutes(
        shas: Set<String>,
        loaded: Boolean,
    ) {
        val firstLoad = loaded && !state.value.phoneRoutesLoaded
        state.update { it.copy(phoneShas = shas, phoneRoutesLoaded = loaded) }
        if (firstLoad) importAutomatically()
    }

    /** Asks [watchId], the watch the entries were listed from, to send them. */
    fun import(
        watchId: String,
        entries: List<WatchActivityEntry>,
    ) {
        val shas = entries.map { it.sha256.lowercase() }.toSet()
        if (shas.isEmpty()) return
        state.update { it.copy(requested = it.requested + shas, failed = it.failed - shas) }
        viewModelScope.launch {
            val sent = client.requestSend(watchId, entries.map(WatchActivityEntry::fileName))
            if (!sent) {
                markFailed(shas)
                return@launch
            }
            delay(IMPORT_TIMEOUT_MS)
            markFailed(shas - state.value.phoneShas)
        }
    }

    fun setAutoImport(enabled: Boolean) {
        preferences.setAutoImport(enabled)
        state.update { it.copy(autoImport = enabled, autoSinceMillis = preferences.autoSinceMillis) }
        // The watch learns the setting with each list request.
        refresh()
    }

    fun selectWatch(watchId: String) {
        state.update { it.copy(selectedWatchId = watchId) }
    }

    fun openSheet() {
        state.update { it.copy(sheetOpen = true) }
        refresh()
    }

    fun closeSheet() {
        state.update { it.copy(sheetOpen = false) }
    }

    fun dismissBanner() {
        state.update { it.copy(bannerDismissed = true) }
    }

    private fun importAutomatically() {
        watchActivityAutoImports(state.value).forEach { (watchId, entries) -> import(watchId, entries) }
    }

    private fun markFailed(shas: Set<String>) {
        if (shas.isEmpty()) return
        state.update { it.copy(requested = it.requested - shas, failed = it.failed + shas) }
    }

    private companion object {
        // Long recordings can take a while over Bluetooth before the import shows up.
        const val IMPORT_TIMEOUT_MS = 120_000L
    }
}
