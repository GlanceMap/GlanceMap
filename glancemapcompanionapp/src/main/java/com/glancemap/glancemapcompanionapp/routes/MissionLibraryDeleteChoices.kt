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

/** The delete popup's Library choices for [adventureIds]; [confirm] records them before the mission goes. */
internal class MissionLibraryDeleteChoices(
    val adventureIds: Set<String>,
    val folders: List<MissionLibraryFolders>,
    private val library: MissionLibraryViewModel,
) {
    var choice by mutableStateOf(MissionLibraryDeletion())

    fun confirm() {
        library.chooseDeletion(adventureIds, choice)
    }
}

@Composable
internal fun rememberMissionLibraryDeleteChoices(adventureIds: Set<String>): MissionLibraryDeleteChoices {
    val library: MissionLibraryViewModel = viewModel(factory = MissionLibraryViewModel.Factory)
    val folders by library.folders.collectAsStateWithLifecycle()
    val linked = adventureIds.mapNotNull(folders::get)
    return remember(adventureIds, linked) { MissionLibraryDeleteChoices(adventureIds, linked, library) }
}

/**
 * Checkboxes to delete the missions' route and POI folders too. Both start unchecked, so the Library keeps them,
 * and a folder the user already deleted is not offered.
 */
@Composable
internal fun MissionLibraryDeleteOptions(choices: MissionLibraryDeleteChoices) {
    val routeFolders = choices.folders.filter { it.routeFolderName != null }
    val poiFolders = choices.folders.mapNotNull(MissionLibraryFolders::poiFolderName)
    val single = choices.adventureIds.size == 1
    val files = routeFolders.sumOf(MissionLibraryFolders::routeFileCount)
    Column(Modifier.padding(top = 8.dp)) {
        if (routeFolders.isNotEmpty()) {
            MissionLibraryDeleteRow(
                label =
                    if (single) {
                        stringResource(
                            R.string.mission_library_delete_route_folder,
                            routeFolders.first().routeFolderName.orEmpty(),
                            files,
                        )
                    } else {
                        stringResource(R.string.mission_library_delete_route_folders, files)
                    },
                checked = choices.choice.routeFolder,
                tag = "mission-delete-route-folder",
            ) { choices.choice = choices.choice.copy(routeFolder = it) }
        }
        if (poiFolders.isNotEmpty()) {
            MissionLibraryDeleteRow(
                label =
                    if (single) {
                        stringResource(R.string.mission_library_delete_poi_folder, poiFolders.first())
                    } else {
                        stringResource(R.string.mission_library_delete_poi_folders)
                    },
                checked = choices.choice.poiFolder,
                tag = "mission-delete-poi-folder",
            ) { choices.choice = choices.choice.copy(poiFolder = it) }
        }
    }
}

@Composable
private fun MissionLibraryDeleteRow(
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
