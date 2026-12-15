package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glancemap.glancemapcompanionapp.R

/** The delete popup's Library choices for [tripIds]; [confirm] records them before the trip goes. */
internal class TripLibraryDeleteChoices(
    val tripIds: Set<String>,
    val folders: List<TripLibraryFolders>,
    private val library: TripLibraryViewModel,
) {
    var choice by mutableStateOf(TripLibraryDeletion())

    fun confirm() {
        library.chooseDeletion(tripIds, choice)
    }
}

@Composable
internal fun rememberTripLibraryDeleteChoices(tripIds: Set<String>): TripLibraryDeleteChoices {
    val library: TripLibraryViewModel = viewModel(factory = TripLibraryViewModel.Factory)
    val folders by library.folders.collectAsStateWithLifecycle()
    val linked = tripIds.mapNotNull(folders::get)
    return remember(tripIds, linked) { TripLibraryDeleteChoices(tripIds, linked, library) }
}

/**
 * Checkboxes to delete the trips' route and POI folders too. Both start unchecked, so the Library keeps them,
 * and a folder the user already deleted is not offered.
 */
@Composable
internal fun TripLibraryDeleteOptions(choices: TripLibraryDeleteChoices) {
    val routeFolders = choices.folders.filter { it.routeFolderName != null }
    val poiFolders = choices.folders.mapNotNull(TripLibraryFolders::poiFolderName)
    val single = choices.tripIds.size == 1
    val files = routeFolders.sumOf(TripLibraryFolders::routeFileCount)
    Column(Modifier.padding(top = 8.dp)) {
        if (routeFolders.isNotEmpty()) {
            TripLibraryDeleteRow(
                label =
                    if (single) {
                        stringResource(
                            R.string.trip_library_delete_route_folder,
                            routeFolders.first().routeFolderName.orEmpty(),
                            files,
                        )
                    } else {
                        stringResource(R.string.trip_library_delete_route_folders, files)
                    },
                checked = choices.choice.routeFolder,
                tag = "trip-delete-route-folder",
            ) { choices.choice = choices.choice.copy(routeFolder = it) }
        }
        if (poiFolders.isNotEmpty()) {
            TripLibraryDeleteRow(
                label =
                    if (single) {
                        stringResource(R.string.trip_library_delete_poi_folder, poiFolders.first())
                    } else {
                        stringResource(R.string.trip_library_delete_poi_folders)
                    },
                checked = choices.choice.poiFolder,
                tag = "trip-delete-poi-folder",
            ) { choices.choice = choices.choice.copy(poiFolder = it) }
        }
    }
}

@Composable
private fun TripLibraryDeleteRow(
    label: String,
    checked: Boolean,
    tag: String,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .testTag(tag)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(label, Modifier.padding(start = 8.dp))
    }
}
