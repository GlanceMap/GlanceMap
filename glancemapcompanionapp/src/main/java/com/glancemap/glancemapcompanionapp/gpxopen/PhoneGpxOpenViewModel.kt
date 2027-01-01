package com.glancemap.glancemapcompanionapp.gpxopen

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSourceVisibilityPreferences
import com.glancemap.glancemapcompanionapp.map.poi.phonePoiImportFileName
import com.glancemap.glancemapcompanionapp.refuges.GpxWaypointPoiImporter
import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRepository
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryUpdates
import com.glancemap.glancemapcompanionapp.transfer.suggestPoiCategoryNameForGpx
import com.glancemap.glancemapcompanionapp.transfer.suggestPoiFileNameForGpxWaypoints
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class PhoneGpxOpenUiState(
    val sheet: PhoneGpxOpenSheet? = null,
    val choices: PhoneGpxOpenChoices = PhoneGpxOpenChoices(),
    val isSaving: Boolean = false,
    /** Files shown on the map by Just look; nothing of them is stored. */
    val preview: List<PhoneGpxOpenFile> = emptyList(),
    val focus: PhoneGpxMapFocus? = null,
    val result: PhoneGpxOpenResult? = null,
    /** Whether the map's preview card can offer Send. */
    val canSendPreview: Boolean = false,
)

/** Opened GPX files, from the sheet to the map preview. Lives with the activity, so rotation keeps it. */
@Suppress("TooManyFunctions") // One state holder for the sheet, the preview and their shared files.
internal class PhoneGpxOpenViewModel(
    private val deps: PhoneGpxOpenDependencies,
) : ViewModel() {
    private val preferences = deps.preferences
    private val state = MutableStateFlow(PhoneGpxOpenUiState())
    val uiState = state.asStateFlow()
    private var openJob: Job? = null

    fun open(uris: List<Uri>) {
        if (uris.isEmpty() || state.value.isSaving) return
        openJob?.cancel()
        state.update { it.copy(sheet = PhoneGpxOpenSheet.Loading, preview = emptyList()) }
        openJob =
            viewModelScope.launch {
                val files = uris.distinct().mapNotNull { deps.read(it) }
                showSheet(files, unreadableCount = uris.distinct().size - files.size)
            }
    }

    private fun showSheet(
        files: List<PhoneGpxOpenFile>,
        unreadableCount: Int = 0,
    ) {
        val saved = preferences.load()
        state.update {
            it.copy(
                sheet =
                    if (files.isEmpty()) {
                        PhoneGpxOpenSheet.Unreadable
                    } else {
                        PhoneGpxOpenSheet.Ready(files, unreadableCount)
                    },
                // Opening a route that is already saved means the user wants to see it.
                choices = if (files.allInLibrary) saved.copy(showOnMap = true) else saved,
            )
        }
    }

    fun choose(choices: PhoneGpxOpenChoices) {
        if (!state.value.isSaving) state.update { it.copy(choices = choices) }
    }

    fun dismissSheet() {
        if (state.value.isSaving) return
        openJob?.cancel()
        state.update { it.copy(sheet = null) }
    }

    fun look() {
        val ready = state.value.sheet as? PhoneGpxOpenSheet.Ready ?: return
        state.update { it.copy(sheet = null, preview = ready.files) }
        focusOn(ready.files, showPois = ready.files.none(PhoneGpxOpenFile::hasTrack))
    }

    fun closePreview() {
        state.update { it.copy(preview = emptyList()) }
    }

    /** Reopens the sheet for the files being looked at, with the Library ticked. */
    fun savePreview() {
        val files = state.value.preview
        if (files.isEmpty()) return
        showSheet(files)
        state.update { it.copy(choices = it.choices.copy(save = true, send = false)) }
    }

    /** Sends the files being looked at without storing them in the Library. */
    fun sendPreview() {
        val files = state.value.preview
        if (files.isEmpty()) return
        val choices = preferences.load().copy(save = false, send = true)
        val plan = phoneGpxOpenPlan(allInLibrary = false, choices, watchReady = true)
        state.update {
            it.copy(preview = emptyList(), result = PhoneGpxOpenResult(files, choices, plan))
        }
    }

    fun confirm(plan: PhoneGpxOpenPlan) {
        val current = state.value
        val ready = current.sheet as? PhoneGpxOpenSheet.Ready ?: return
        if (current.isSaving || !plan.enabled) return
        if (!ready.files.allInLibrary) preferences.save(current.choices)
        state.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val result =
                if (plan.saves) {
                    store(ready.files, current.choices, plan)
                } else {
                    PhoneGpxOpenResult(ready.files, current.choices, plan)
                }
            val keepSheet = plan.saves && result.failedCount > 0 && !result.savedAnything
            state.update {
                it.copy(
                    isSaving = false,
                    sheet = it.sheet.takeIf { keepSheet },
                    preview = if (keepSheet) it.preview else emptyList(),
                    result = result,
                )
            }
            if (result.addedRoutes.isNotEmpty()) RouteLibraryUpdates.notifyChanged()
        }
    }

    fun setWatchReady(ready: Boolean) {
        state.update { it.copy(canSendPreview = ready) }
    }

    fun consumeResult() {
        state.update { it.copy(result = null) }
    }

    fun focusOn(
        files: List<PhoneGpxOpenFile>,
        showTracks: Boolean = false,
        showPois: Boolean = false,
    ) {
        val focus =
            PhoneGpxMapFocus(deps.elapsedRealtimeNanos(), files.mapBounds(), showTracks, showPois)
        state.update { it.copy(focus = focus) }
    }

    fun consumeFocus(token: Long) {
        state.update { if (it.focus?.token == token) it.copy(focus = null) else it }
    }

    private suspend fun store(
        files: List<PhoneGpxOpenFile>,
        choices: PhoneGpxOpenChoices,
        plan: PhoneGpxOpenPlan,
    ): PhoneGpxOpenResult {
        val routes = mutableListOf<RouteLibraryRoute>()
        val poiFileNames = mutableListOf<String>()
        var failed = 0
        val imports = files.toImport(choices.saveCopy)
        imports.forEach { file ->
            val route =
                attempt { deps.importRoute(file.uri, file.displayName, choices.showOnMap) }
            if (route == null) failed += 1 else routes += route
        }
        val poiSources = if (choices.savePois) imports else emptyList()
        (poiSources + files.filterNot(PhoneGpxOpenFile::hasTrack)).filter { it.poiCount > 0 }.forEach { file ->
            val name = attempt { deps.importPois(file) }
            if (name == null) failed += 1 else poiFileNames += name
        }
        return PhoneGpxOpenResult(files, choices, plan, routes, poiFileNames, failed)
    }

    @Suppress("TooGenericExceptionCaught") // One failed file must not lose the others.
    private suspend fun <T> attempt(block: suspend () -> T): T? =
        withContext(deps.io) {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }

    companion object {
        val Factory =
            viewModelFactory {
                initializer { PhoneGpxOpenViewModel(phoneGpxOpenDependencies(checkNotNull(this[APPLICATION_KEY]))) }
            }
    }
}

/** What [PhoneGpxOpenViewModel] reads or changes outside itself. */
internal class PhoneGpxOpenDependencies(
    val read: suspend (Uri) -> PhoneGpxOpenFile?,
    /** Copies an opened route into the Library, selecting it on the map when asked. */
    val importRoute: suspend (uri: Uri, displayName: String, select: Boolean) -> RouteLibraryRoute,
    /** The POI file name the opened file's waypoints were saved to, or null when nothing was saved. */
    val importPois: suspend (PhoneGpxOpenFile) -> String?,
    val preferences: PhoneGpxOpenPreferences,
    val elapsedRealtimeNanos: () -> Long,
    val io: CoroutineDispatcher = Dispatchers.IO,
)

internal fun phoneGpxOpenDependencies(application: Application): PhoneGpxOpenDependencies {
    val repository = RouteLibraryRepository(application)
    val reader = PhoneGpxOpenReader(application, repository)
    return PhoneGpxOpenDependencies(
        read = reader::read,
        importRoute = { uri, displayName, select -> repository.importOpenedRoute(uri, displayName, select = select) },
        importPois = { file -> importPhoneGpxOpenPois(application, file) },
        preferences = PhoneGpxOpenPreferences(application),
        elapsedRealtimeNanos = SystemClock::elapsedRealtimeNanos,
    )
}

/** A track's waypoints stay linked to it; a GPX of places becomes a POI file of its own. */
private suspend fun importPhoneGpxOpenPois(
    context: Context,
    file: PhoneGpxOpenFile,
): String? {
    val bytes =
        context.contentResolver.openInputStream(file.uri)?.use(CompanionGpxRouteParser::readBoundedGpx)
            ?: return null
    val importer = GpxWaypointPoiImporter(context)
    val text = bytes.decodeToString()
    val imported =
        if (file.hasTrack) {
            importer
                .importWaypointsFromGpxText(
                    gpxText = text,
                    fileNameInput = suggestPoiFileNameForGpxWaypoints(file.fileName),
                    categoryNameInput = suggestPoiCategoryNameForGpx(file.fileName),
                    linkedGpxFileName = file.fileName,
                ).poiResult
        } else {
            importer.importGpxAsPoiFile(text, phonePoiImportFileName(file.fileName))
        }
    // A replaced POI file starts again from "shown", as imports from the POIs tab do.
    imported?.let { PhoneMapPoiSourceVisibilityPreferences(context).remove(it.fileName) }
    return imported?.fileName
}
