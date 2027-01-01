package com.glancemap.glancemapcompanionapp.routes

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxViewModel
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** The trips as the Library sync needs them: every trip and every day, once they have loaded. */
internal data class TripLibraryInput(
    val trips: List<Trip>,
    val days: List<TripPlanDay>,
)

/** The Library files and folders that follow the trips; [TripLibrarySync] keeps them on disk. */
internal interface TripLibraryUpdater {
    /** Creates or updates each trip's folders and day files; returns what the map should show or hide. */
    suspend fun sync(
        trips: List<Trip>,
        days: List<TripPlanDay>,
    ): TripLibraryMapChanges

    /** Drops deleted trips' links, deleting what [choices] ask for; returns what the map should change. */
    suspend fun release(
        tripIds: Set<String>,
        choices: Map<String, TripLibraryDeletion>,
    ): TripLibraryMapChanges

    /** Each linked trip's folders. */
    fun folders(): Map<String, TripLibraryFolders>
}

/**
 * Owns the one-way link from trips to the Library. It follows the trip plan, keeps each trip's
 * folders and day files current, and on a trip delete applies the popup's choices.
 */
internal class TripLibraryViewModel(
    private val sync: TripLibraryUpdater,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val input = MutableStateFlow<TripLibraryInput?>(null)
    private val pendingDeletions = ConcurrentHashMap<String, TripLibraryDeletion>()
    private val mapChangeQueue = Channel<TripLibraryMapChanges>(Channel.UNLIMITED)
    private val folderState = MutableStateFlow<Map<String, TripLibraryFolders>>(emptyMap())
    private var knownTripIds: Set<String>? = null

    /** GPX to show or hide and POI files to reread, kept until the map host collects them. */
    val mapChanges = mapChangeQueue.receiveAsFlow()

    /** Each linked trip's folders, for its delete popup. */
    val folders: StateFlow<Map<String, TripLibraryFolders>> = folderState.asStateFlow()

    init {
        // A state flow keeps only the newest plan, so a burst of edits leads to one sync after the running one.
        viewModelScope.launch { input.filterNotNull().collect(::apply) }
    }

    fun onTripState(state: TripPlanUiState) {
        if (!state.isLoading) input.value = TripLibraryInput(state.trips, state.libraryDays)
    }

    /** Records the delete popup's choices; they apply once the trip plan no longer lists these trips. */
    fun chooseDeletion(
        tripIds: Set<String>,
        choice: TripLibraryDeletion,
    ) {
        tripIds.forEach { pendingDeletions[it] = choice }
    }

    private suspend fun apply(trips: TripLibraryInput) {
        val ids = trips.trips.mapTo(HashSet(), Trip::id)
        val deleted = knownTripIds.orEmpty() - ids
        knownTripIds = ids
        try {
            val changes =
                withContext(io) {
                    val choices = deleted.associateWith { pendingDeletions.remove(it) ?: TripLibraryDeletion() }
                    val released = if (deleted.isEmpty()) TripLibraryMapChanges() else sync.release(deleted, choices)
                    released + sync.sync(trips.trips, trips.days)
                }
            if (changes != TripLibraryMapChanges()) mapChangeQueue.send(changes)
            folderState.value = withContext(io) { sync.folders() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: IllegalStateException) {
            Log.w(TAG, "Could not update the trip Library files", failure)
        } catch (failure: IllegalArgumentException) {
            Log.w(TAG, "Could not update the trip Library files", failure)
        } catch (failure: java.io.IOException) {
            Log.w(TAG, "Could not update the trip Library files", failure)
        }
    }

    companion object {
        private const val TAG = "TripLibrary"

        val Factory =
            viewModelFactory {
                initializer { TripLibraryViewModel(TripLibrarySync(checkNotNull(this[APPLICATION_KEY]))) }
            }
    }
}

/**
 * Runs the trip Library link for the whole app: it feeds the trip plan to [TripLibraryViewModel] and
 * applies its map changes, so the day files show on the map and the full GPX they come from is hidden.
 */
@Composable
internal fun TripLibraryHost(
    trips: TripPlanViewModel,
    pois: PhoneMapPoiViewModel,
) {
    val library: TripLibraryViewModel = viewModel(factory = TripLibraryViewModel.Factory)
    val gpx: PhoneMapGpxViewModel = viewModel(factory = PhoneMapGpxViewModel.Factory)
    LaunchedEffect(trips, library) { trips.uiState.collect(library::onTripState) }
    LaunchedEffect(library, gpx, pois) {
        library.mapChanges.collect { change ->
            if (change.hide.isNotEmpty()) gpx.setVisible(change.hide, visible = false)
            if (change.show.isNotEmpty()) gpx.setVisible(change.show, visible = true)
            pois.refreshFiles(change.poiFileNames)
        }
    }
}
