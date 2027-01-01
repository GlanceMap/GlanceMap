package com.glancemap.glancemapcompanionapp.hike

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.library.LIBRARY_ROW_GAP
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryTripPoiFolders
import com.glancemap.glancemapcompanionapp.library.libraryRowBorder
import com.glancemap.glancemapcompanionapp.library.libraryRowColors
import com.glancemap.trailcore.geo.GeoPoint

/** One route's saved checkpoints in route order, as the map numbers its flags, without repeats. */
internal data class PhoneHikeCheckpointFolder(
    val routeId: String,
    val checkpoints: List<PhoneHikeCheckpoint>,
)

/** The saved plans, grouped by route; routes without a checkpoint are left out. */
internal fun phoneHikeCheckpointFolders(plans: List<PhoneHikePlan>): List<PhoneHikeCheckpointFolder> =
    plans
        .groupBy { it.routeId }
        .map { (routeId, entries) ->
            val checkpoints =
                entries
                    .flatMap { it.checkpoints }
                    .distinctBy { it.id }
                    .sortedWith(compareBy({ it.segmentIndex }, { it.fraction }))
            PhoneHikeCheckpointFolder(routeId, checkpoints)
        }.filter { it.checkpoints.isNotEmpty() }

/**
 * The Library's Checkpoints list, drawn like the rest of the POIs tab: each trip's POI folder, then one folder
 * per route that has checkpoints. A route folder opens onto its checkpoints, one row each with a flag badge like
 * the map's; a row opens it in the Activity, and the pin button reuses it on the route open there.
 */
@Composable
internal fun PhoneHikeCheckpointLibrary(
    controller: PhoneHikeViewModel,
    tripFolders: PhoneLibraryTripPoiFolders,
    onOpenHike: () -> Unit,
) {
    val ui by controller.state.collectAsStateWithLifecycle()
    val folders = phoneHikeCheckpointFolders(ui.data.plans)
    var openRouteId by rememberSaveable { mutableStateOf<String?>(null) }
    val open = folders.firstOrNull { it.routeId == openRouteId }
    BackHandler(enabled = open != null) { openRouteId = null }
    Column(
        // The filter chips above keep 8 dp free below them already.
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(LIBRARY_ROW_GAP),
    ) {
        if (open == null) {
            if (tripFolders.isEmpty && folders.isEmpty()) Text(stringResource(R.string.hike_no_checkpoints))
            // Each trip's nights sit in its POI folder, shown and toggled like any other Library folder.
            tripFolders.rows()
            folders.forEach { folder ->
                CheckpointFolderRow(routeTitle(ui, folder.routeId), folder.checkpoints.size) {
                    openRouteId = folder.routeId
                }
            }
        } else {
            CheckpointFolderHeader(routeTitle(ui, open.routeId)) { openRouteId = null }
            open.checkpoints.forEachIndexed { index, checkpoint ->
                CheckpointRow(
                    checkpoint = checkpoint,
                    number = index + 1,
                    onInspect = {
                        controller.inspectCheckpoint(open.routeId, checkpoint)
                        onOpenHike()
                    },
                    onReuse =
                        if (ui.model != null) {
                            {
                                controller.checkpointAt(
                                    GeoPoint(checkpoint.latitude, checkpoint.longitude),
                                    checkpoint.name,
                                    checkpoint.placeId,
                                    requireOnRoute = false,
                                )
                                onOpenHike()
                            }
                        } else {
                            null
                        },
                )
            }
        }
    }
}

@Composable
private fun routeTitle(
    ui: PhoneHikeUiState,
    routeId: String,
): String = ui.routeTitles[routeId]?.takeIf(String::isNotBlank) ?: stringResource(R.string.library_poi_unnamed)

/** A route's checkpoints as a folder row, like the trip folders above it. */
@Composable
private fun CheckpointFolderRow(
    title: String,
    count: Int,
    onOpen: () -> Unit,
) {
    Card(
        onClick = onOpen,
        colors = libraryRowColors(),
        border = libraryRowBorder(),
        modifier = Modifier.fillMaxWidth().testTag("library-checkpoint-folder"),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(24.dp)) {
                Icon(Icons.Filled.Folder, contentDescription = null)
                Icon(
                    Icons.Filled.Flag,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.size(12.dp).align(Alignment.Center),
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    pluralStringResource(R.plurals.hike_checkpoint_count, count, count),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = null)
        }
    }
}

/** Back to the folders, with the open route's name. */
@Composable
private fun CheckpointFolderHeader(
    title: String,
    onBack: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("library-checkpoint-folder-back")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_action_back))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** One checkpoint, drawn like a POI row with the map flag's badge. */
@Composable
private fun CheckpointRow(
    checkpoint: PhoneHikeCheckpoint,
    number: Int,
    onInspect: () -> Unit,
    onReuse: (() -> Unit)?,
) {
    Card(
        onClick = onInspect,
        colors = libraryRowColors(),
        border = libraryRowBorder(),
        modifier = Modifier.fillMaxWidth().testTag("library-checkpoint-${checkpoint.id}"),
    ) {
        Row(Modifier.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Flag,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(
                    checkpoint.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(stringResource(R.string.map_checkpoint_number, number), style = MaterialTheme.typography.bodySmall)
            }
            if (onReuse != null) {
                IconButton(
                    onClick = onReuse,
                    modifier = Modifier.testTag("library-checkpoint-reuse-${checkpoint.id}"),
                ) {
                    Icon(Icons.Filled.AddLocationAlt, stringResource(R.string.hike_reuse_checkpoint))
                }
            }
        }
    }
}
