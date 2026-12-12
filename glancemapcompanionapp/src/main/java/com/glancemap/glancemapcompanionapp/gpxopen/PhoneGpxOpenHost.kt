package com.glancemap.glancemapcompanionapp.gpxopen

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryFilter
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryViewModel
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxViewModel
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiViewModel
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import kotlinx.coroutines.launch
import java.util.UUID

/** Shows the sheet for opened GPX files and applies what the user confirmed. */
@Composable
internal fun PhoneGpxOpenHost(
    poiModel: PhoneMapPoiViewModel,
    watch: PhoneGpxOpenWatch,
    actions: PhoneGpxOpenHostActions,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val model: PhoneGpxOpenViewModel = viewModel(factory = PhoneGpxOpenViewModel.Factory)
    val libraryModel: PhoneLibraryViewModel = viewModel(factory = PhoneLibraryViewModel.Factory)
    val gpxModel: PhoneMapGpxViewModel = viewModel(factory = PhoneMapGpxViewModel.Factory)
    val state by model.uiState.collectAsStateWithLifecycle()
    val library by libraryModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val currentWatch by rememberUpdatedState(watch)
    val currentActions by rememberUpdatedState(actions)

    LaunchedEffect(watch.isReady) { model.setWatchReady(watch.isReady) }
    LaunchedEffect(state.result) {
        val result = state.result ?: return@LaunchedEffect
        model.consumeResult()
        applyStored(result, libraryModel, gpxModel, poiModel)
        val message =
            finish(context, result, currentWatch, model, currentActions) ?: return@LaunchedEffect
        scope.launch {
            if (snackbar.confirm(context, message)) currentActions.onOpenLibrary(result.libraryFilter())
        }
    }

    state.sheet?.let { sheet ->
        val display =
            remember(sheet, context) {
                PhoneGpxOpenDisplay(
                    isMetric = PhoneGeneralSettingsPreferences(context).load().isMetric,
                    trackColorArgb = PhoneMapGpxSettingsPreferences(context).load().trackColorArgb,
                )
            }
        PhoneGpxOpenBottomSheet(
            sheet = sheet,
            state = PhoneGpxOpenSheetState(state.choices, watch, library.organization, display, state.isSaving),
            actions =
                PhoneGpxOpenSheetActions(
                    onChoose = model::choose,
                    onCreateFolder = { name ->
                        val id = UUID.randomUUID().toString()
                        libraryModel.updateOrganization { it.createFolder(id, name, parentId = null) }
                        model.choose(state.choices.copy(folderId = id))
                    },
                    onSelectWatch = actions.onSelectWatch,
                    onLook = {
                        model.look()
                        actions.onShowMap()
                    },
                    onConfirm = model::confirm,
                    onDismiss = model::dismissSheet,
                ),
        )
    }
    Box(Modifier.fillMaxSize()) {
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = SNACKBAR_CLEARANCE))
    }
}

/** True when the user tapped Open. */
private suspend fun SnackbarHostState.confirm(
    context: Context,
    message: Int,
): Boolean =
    showSnackbar(
        message = context.getString(message),
        actionLabel = context.getString(R.string.gpx_open_snackbar_open),
        duration = SnackbarDuration.Long,
    ) == SnackbarResult.ActionPerformed

private fun PhoneGpxOpenResult.libraryFilter(): PhoneLibraryFilter {
    val placesOnly = files.none(PhoneGpxOpenFile::hasTrack)
    return if (placesOnly) PhoneLibraryFilter.POIS else PhoneLibraryFilter.GPX
}

private fun applyStored(
    result: PhoneGpxOpenResult,
    libraryModel: PhoneLibraryViewModel,
    gpxModel: PhoneMapGpxViewModel,
    poiModel: PhoneMapPoiViewModel,
) {
    val choices = result.choices
    if (result.addedRoutes.isNotEmpty() && (choices.folderId != null || choices.activity != null)) {
        libraryModel.updateOrganization { organization ->
            result.addedRoutes.fold(organization) { current, route ->
                val item = PhoneLibraryItem.Gpx(route)
                val folder = current.folder(choices.folderId)
                val moved = if (folder == null) current else current.move(item, folder.id)
                choices.activity?.let { moved.classify(item, it) } ?: moved
            }
        }
    }
    gpxModel.setVisible(result.shownRouteIds(), choices.showOnMap)
    if (result.poiFileNames.isNotEmpty()) {
        result.poiFileNames.forEach { poiModel.setSourceVisible(it, choices.showOnMap) }
        poiModel.refresh()
    }
}

/** New routes follow Show on map; files already in the Library do too unless the sheet only sent them. */
internal fun PhoneGpxOpenResult.shownRouteIds(): Set<String> {
    val existing =
        files
            .mapNotNull { it.existing?.id }
            .takeIf { !choices.saveCopy && (plan.saves || plan.action == PhoneGpxOpenAction.DONE) }
    return (addedRoutes.map { it.id } + existing.orEmpty()).toSet()
}

/** Moves on to the watch or the map; returns the confirmation to show over the map. */
private fun finish(
    context: Context,
    result: PhoneGpxOpenResult,
    watch: PhoneGpxOpenWatch,
    model: PhoneGpxOpenViewModel,
    actions: PhoneGpxOpenHostActions,
): Int? {
    if (result.failedCount > 0) showFailure(context, result)
    // A sheet whose files all failed stays open for another try.
    if (result.plan.saves && result.failedCount > 0 && !result.savedAnything) return null
    val target = watch.target
    val sends = result.plan.sends && target != null
    if (result.plan.sends && target != null) {
        if (result.savedAnything) {
            Toast.makeText(context, savedMessage(result), Toast.LENGTH_SHORT).show()
        }
        // Files saved with their waypoints left out are sent the same way.
        val extractWaypoints = !result.plan.saves || result.choices.savePois
        actions.onSend(result.files, target, extractWaypoints)
    } else {
        showSaved(result, model, actions)
    }
    return savedMessage(result).takeUnless { sends }
}

private fun showSaved(
    result: PhoneGpxOpenResult,
    model: PhoneGpxOpenViewModel,
    actions: PhoneGpxOpenHostActions,
) {
    val showOnMap = result.choices.showOnMap
    // Hidden routes do not move the camera, but the map still comes forward.
    model.focusOn(
        result.files.takeIf { showOnMap }.orEmpty(),
        showTracks = showOnMap && result.files.any(PhoneGpxOpenFile::hasTrack),
        showPois = showOnMap && result.files.none(PhoneGpxOpenFile::hasTrack),
    )
    actions.onShowMap()
}

private fun showFailure(
    context: Context,
    result: PhoneGpxOpenResult,
) {
    val message =
        if (result.savedAnything) {
            context.resources.getQuantityString(
                R.plurals.gpx_open_partly_failed,
                result.failedCount,
                result.failedCount,
            )
        } else {
            context.getString(R.string.gpx_open_save_failed)
        }
    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
}

private fun savedMessage(result: PhoneGpxOpenResult): Int {
    val shown = result.choices.showOnMap
    return when {
        result.savedAnything && shown -> R.string.gpx_open_saved_shown
        result.savedAnything -> R.string.gpx_open_saved_hidden
        shown -> R.string.gpx_open_shown
        else -> R.string.gpx_open_hidden
    }
}

/** Keeps the confirmation above the map toolbar. */
private val SNACKBAR_CLEARANCE = 96.dp
