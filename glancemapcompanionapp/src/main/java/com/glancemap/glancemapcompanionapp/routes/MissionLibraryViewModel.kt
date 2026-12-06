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

/** The missions as the Library sync needs them: every mission and every day, once they have loaded. */
internal data class MissionLibraryInput(
    val adventures: List<MissionAdventure>,
    val days: List<MissionPlanDay>,
)

/** The Library files and folders that follow the missions; [MissionLibrarySync] keeps them on disk. */
internal interface MissionLibraryUpdater {
    /** Creates or updates each mission's folders and day files; returns what the map should show or hide. */
    suspend fun sync(
        adventures: List<MissionAdventure>,
        days: List<MissionPlanDay>,
    ): MissionLibraryMapChanges

    /** Drops deleted missions' links, deleting what [choices] ask for; returns what the map should change. */
    suspend fun release(
        adventureIds: Set<String>,
        choices: Map<String, MissionLibraryDeletion>,
    ): MissionLibraryMapChanges

    /** Each linked mission's folders. */
    fun folders(): Map<String, MissionLibraryFolders>
}

/**
 * Owns the one-way link from missions to the Library. It follows the mission plan, keeps each mission's
 * folders and day files current, and on a mission delete applies the popup's choices.
 */
internal class MissionLibraryViewModel(
    private val sync: MissionLibraryUpdater,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val input = MutableStateFlow<MissionLibraryInput?>(null)
    private val pendingDeletions = ConcurrentHashMap<String, MissionLibraryDeletion>()
    private val mapChangeQueue = Channel<MissionLibraryMapChanges>(Channel.UNLIMITED)
    private val folderState = MutableStateFlow<Map<String, MissionLibraryFolders>>(emptyMap())
    private var knownAdventureIds: Set<String>? = null

    /** GPX to show or hide and POI files to reread, kept until the map host collects them. */
    val mapChanges = mapChangeQueue.receiveAsFlow()

    /** Each linked mission's folders, for its delete popup. */
    val folders: StateFlow<Map<String, MissionLibraryFolders>> = folderState.asStateFlow()

    init {
        // A state flow keeps only the newest plan, so a burst of edits leads to one sync after the running one.
        viewModelScope.launch { input.filterNotNull().collect(::apply) }
    }

    fun onMissionState(state: MissionPlanUiState) {
        if (!state.isLoading) input.value = MissionLibraryInput(state.adventures, state.libraryDays)
    }

    /** Records the delete popup's choices; they apply once the mission plan no longer lists these missions. */
    fun chooseDeletion(
        adventureIds: Set<String>,
        choice: MissionLibraryDeletion,
    ) {
        adventureIds.forEach { pendingDeletions[it] = choice }
    }

    private suspend fun apply(missions: MissionLibraryInput) {
        val ids = missions.adventures.mapTo(HashSet(), MissionAdventure::id)
        val deleted = knownAdventureIds.orEmpty() - ids
        knownAdventureIds = ids
        try {
            val changes =
                withContext(io) {
                    val choices = deleted.associateWith { pendingDeletions.remove(it) ?: MissionLibraryDeletion() }
                    val released = if (deleted.isEmpty()) MissionLibraryMapChanges() else sync.release(deleted, choices)
                    released + sync.sync(missions.adventures, missions.days)
                }
            if (changes != MissionLibraryMapChanges()) mapChangeQueue.send(changes)
            folderState.value = withContext(io) { sync.folders() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: IllegalStateException) {
            Log.w(TAG, "Could not update the mission Library files", failure)
        } catch (failure: IllegalArgumentException) {
            Log.w(TAG, "Could not update the mission Library files", failure)
        } catch (failure: java.io.IOException) {
            Log.w(TAG, "Could not update the mission Library files", failure)
        }
    }

    companion object {
        private const val TAG = "MissionLibrary"

        val Factory =
            viewModelFactory {
                initializer { MissionLibraryViewModel(MissionLibrarySync(checkNotNull(this[APPLICATION_KEY]))) }
            }
    }
}

/**
 * Runs the mission Library link for the whole app: it feeds the mission plan to [MissionLibraryViewModel] and
 * applies its map changes, so the day files show on the map and the full GPX they come from is hidden.
 */
@Composable
internal fun MissionLibraryHost(
    missions: MissionPlanViewModel,
    pois: PhoneMapPoiViewModel,
) {
    val library: MissionLibraryViewModel = viewModel(factory = MissionLibraryViewModel.Factory)
    val gpx: PhoneMapGpxViewModel = viewModel(factory = PhoneMapGpxViewModel.Factory)
    LaunchedEffect(missions, library) { missions.uiState.collect(library::onMissionState) }
    LaunchedEffect(library, gpx, pois) {
        library.mapChanges.collect { change ->
            if (change.hide.isNotEmpty()) gpx.setVisible(change.hide, visible = false)
            if (change.show.isNotEmpty()) gpx.setVisible(change.show, visible = true)
            if (change.poiChanged) pois.refresh()
        }
    }
}
