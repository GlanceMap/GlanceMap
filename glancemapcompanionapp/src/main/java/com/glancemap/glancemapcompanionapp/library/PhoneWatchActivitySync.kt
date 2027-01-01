package com.glancemap.glancemapcompanionapp.library

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.glancemap.glancemapcompanionapp.transfer.WatchActivitySyncClient
import com.glancemap.glancemapcompanionapp.transfer.WatchActivityWatch
import com.glancemap.glancemapcompanionapp.transfer.WatchGpxExportFailures
import com.glancemap.glancemapcompanionapp.transfer.WatchHeldGpx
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

    /** Not received within the import timeout, or the watch could not be asked. */
    FAILED,

    /** Received, but the phone could not save it. */
    SAVE_FAILED,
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
    /** The failed recordings that reached the phone but could not be saved there. */
    val saveFailed: Set<String> = emptySet(),
    val autoImport: Boolean = WatchActivityImportPreferences.DEFAULT_AUTO_IMPORT,
    val autoSinceMillis: Long = 0L,
    val sheetOpen: Boolean = false,
    val bannerDismissed: Boolean = false,
    /** What the watches held when last heard from, from [WatchHeldGpx]. */
    val heldShas: Set<String> = emptySet(),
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

    /** Every GPX file the watches are known to hold, recordings and planned routes alike, by checksum. */
    val watchShas: Set<String> get() = watches.flatMapTo(HashSet(heldShas), WatchActivityWatch::heldShas)

    /** The same count for one watch, shown on its chip and in the sheet. */
    fun missingCount(watch: WatchActivityWatch?): Int = rowsOf(watch).count(WatchActivityRow::importable)

    private fun rowsOf(watch: WatchActivityWatch?): List<WatchActivityRow> {
        val activities = watch?.activities.orEmpty()
        return watchActivityRows(activities, phoneShas, requested, failed, saveFailed)
    }
}

/** Ends the wait for a recording the phone received but could not save; other recordings keep going. */
internal fun WatchActivitySyncUiState.afterSaveFailure(sha256: String): WatchActivitySyncUiState {
    val sha = sha256.lowercase()
    if (sha !in requested || sha in phoneShas) return this
    return copy(requested = requested - sha, failed = failed + sha, saveFailed = saveFailed + sha)
}

/** Recordings still awaited after the import timeout did not arrive; ones already added or failed stay as they are. */
internal fun WatchActivitySyncUiState.afterImportTimeout(shas: Set<String>): WatchActivitySyncUiState {
    val missing = shas.filter { it in requested && it !in phoneShas }.toSet()
    if (missing.isEmpty()) return this
    return copy(requested = requested - missing, failed = failed + missing)
}

private val WatchActivityRow.sha: String get() = entry.sha256.lowercase()

private val WatchActivityWatch.heldShas: Set<String>
    get() = activities.flatMapTo(HashSet(routeSha256s), WatchActivityEntry::knownShas)

/** Every checksum the phone may know this recording by: renaming it on the watch gives it another one. */
private fun WatchActivityEntry.knownShas(): List<String> = (listOf(sha256) + earlierSha256s).map(String::lowercase)

internal val WatchActivityRow.importable: Boolean
    get() = status == WatchActivityRowStatus.MISSING || isFailed

/** The row asks to be imported again, whether the recording never arrived or could not be saved. */
internal val WatchActivityRow.isFailed: Boolean
    get() = status == WatchActivityRowStatus.FAILED || status == WatchActivityRowStatus.SAVE_FAILED

/**
 * What the sheet lists: recordings not on the phone, plus ones imported in this session so their
 * "Added" state stays visible. Recordings already on the phone before are left out. A watch can hold the same
 * recording under two names, as when one renamed on the phone was sent back; only the older file is listed.
 */
internal fun watchActivityRows(
    activities: List<WatchActivityEntry>,
    phoneShas: Set<String>,
    requested: Set<String>,
    failed: Set<String>,
    saveFailed: Set<String> = emptySet(),
): List<WatchActivityRow> =
    activities
        .sortedBy(WatchActivityEntry::recordedAtEpochMillis)
        .distinctBy { it.sha256.lowercase() }
        .asReversed()
        .mapNotNull { entry ->
            val sha = entry.sha256.lowercase()
            val status =
                when {
                    entry.knownShas().any(phoneShas::contains) ->
                        WatchActivityRowStatus.ADDED.takeIf { sha in requested }
                    sha in requested -> WatchActivityRowStatus.IMPORTING
                    sha in saveFailed -> WatchActivityRowStatus.SAVE_FAILED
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
    private val prefs: SharedPreferences,
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE),
    )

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
    private val deps: PhoneWatchActivitySyncDependencies,
) : ViewModel() {
    private val preferences = deps.preferences
    private val state =
        MutableStateFlow(
            WatchActivitySyncUiState(
                autoImport = preferences.autoImport,
                autoSinceMillis = preferences.autoSinceMillis,
                heldShas = deps.held.load(),
            ),
        )
    val uiState: StateFlow<WatchActivitySyncUiState> = state.asStateFlow()

    /** The latest request for each checksum, so an older request's timeout cannot fail a retry. */
    private val pendingRequest = HashMap<String, Long>()
    private var nextRequest = 0L

    /**
     * When the last list found no reachable watch, or no reachable watch answered, and how long opening the
     * Library waits after it before asking again.
     */
    private var autoListPause: Pair<Long, Long>? = null

    init {
        viewModelScope.launch {
            WatchGpxExportFailures.failures.collect { sha -> state.update { it.afterSaveFailure(sha) } }
        }
        viewModelScope.launch {
            deps.held.changes.collect { shas ->
                // A watch was heard from, so the next visit may ask it again at once.
                if (shas != state.value.heldShas) autoListPause = null
                state.update { it.copy(heldShas = shas) }
            }
        }
    }

    /**
     * Lists when the Library opens, which also runs automatic import. After a list found no watch, opening
     * the Library again lists only once [NO_WATCH_RETRY_MS] has passed; after a reachable watch did not answer,
     * only once [NO_REPLY_RETRY_MS] has passed. Refresh and opening the sheet still list at once.
     */
    fun refreshOnOpen() {
        val (pausedAt, pauseMs) = autoListPause ?: (0L to 0L)
        if (deps.currentTimeMillis() - pausedAt in 0 until pauseMs) return
        refresh()
    }

    fun refresh() {
        if (state.value.status == WatchActivityListStatus.LOADING) return
        state.update { it.copy(status = WatchActivityListStatus.LOADING) }
        viewModelScope.launch {
            val result = deps.list(state.value.autoImport)
            if (result is WatchActivitySyncClient.ListResult.Success) {
                result.watches.forEach { deps.held.listed(it.id, it.heldShas) }
            }
            autoListPause =
                when (result) {
                    WatchActivitySyncClient.ListResult.NoWatch -> deps.currentTimeMillis() to NO_WATCH_RETRY_MS
                    WatchActivitySyncClient.ListResult.Failed -> deps.currentTimeMillis() to NO_REPLY_RETRY_MS
                    is WatchActivitySyncClient.ListResult.Success -> null
                }
            state.update { current ->
                when (result) {
                    is WatchActivitySyncClient.ListResult.Success ->
                        current.copy(
                            status = WatchActivityListStatus.READY,
                            watches = result.watches,
                            listedAtMillis = deps.currentTimeMillis(),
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
        val request = ++nextRequest
        shas.forEach { pendingRequest[it] = request }
        state.update {
            it.copy(requested = it.requested + shas, failed = it.failed - shas, saveFailed = it.saveFailed - shas)
        }
        viewModelScope.launch {
            val sent = deps.requestSend(watchId, entries.map(WatchActivityEntry::fileName))
            if (sent) delay(IMPORT_TIMEOUT_MS)
            val current = shas.filter { pendingRequest[it] == request }.toSet()
            current.forEach(pendingRequest::remove)
            state.update { it.afterImportTimeout(current) }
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

    companion object {
        // Long recordings can take a while over Bluetooth before the import shows up.
        private const val IMPORT_TIMEOUT_MS = 120_000L

        /** How long opening the Library does not ask again after no watch was reachable. */
        const val NO_WATCH_RETRY_MS = 120_000L

        /**
         * How long opening the Library does not ask again after every reachable watch failed to answer. Each
         * unanswered list holds the Library's watch state in loading for the 20 s wait and costs the watch a
         * catalog read, so a watch that does not answer is not asked on every visit.
         */
        const val NO_REPLY_RETRY_MS = 600_000L

        val Factory =
            viewModelFactory {
                initializer {
                    val application = checkNotNull(this[APPLICATION_KEY])
                    PhoneWatchActivitySyncViewModel(phoneWatchActivitySyncDependencies(application))
                }
            }
    }
}

/** What [PhoneWatchActivitySyncViewModel] reads or changes outside itself; tests pass stand-ins. */
internal class PhoneWatchActivitySyncDependencies(
    /** Lists every reachable watch's recordings, telling each watch whether automatic import is on. */
    val list: suspend (autoImport: Boolean) -> WatchActivitySyncClient.ListResult,
    /** Asks a watch to send these recordings; false when it could not be asked. */
    val requestSend: suspend (watchId: String, fileNames: List<String>) -> Boolean,
    val preferences: WatchActivityImportPreferences,
    val held: WatchHeldGpx,
    val currentTimeMillis: () -> Long = System::currentTimeMillis,
)

internal fun phoneWatchActivitySyncDependencies(application: Application): PhoneWatchActivitySyncDependencies {
    val client = WatchActivitySyncClient(application)
    return PhoneWatchActivitySyncDependencies(
        list = { autoImport -> client.list(autoImport = autoImport) },
        requestSend = client::requestSend,
        preferences = WatchActivityImportPreferences(application),
        held = WatchHeldGpx(application),
    )
}
