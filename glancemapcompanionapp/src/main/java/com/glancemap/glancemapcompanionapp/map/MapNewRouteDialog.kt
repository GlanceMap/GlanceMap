package com.glancemap.glancemapcompanionapp.map

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.layout.PhoneActionRow

/** What the app around the map does for New > Route; drawing a route is the map's own part. */
internal class PhoneMapNewRouteHost(
    /** Imports a GPX and opens it in its own Activity tab. */
    val onImport: (Uri) -> Unit,
    /** Shows the Library's GPX picker; a picked GPX opens in its own Activity tab, and then `onPicked` runs. */
    val onOpenLibrary: (onPicked: () -> Unit) -> Unit,
    /** An import is running, so another one has to wait. */
    val importing: Boolean = false,
)

/** What New > Route offers. */
internal class MapNewRouteActions(
    val onCreate: () -> Unit,
    val onImport: (Uri) -> Unit,
    val onOpenLibrary: () -> Unit,
    val importing: Boolean = false,
)

/**
 * New > Route: draw a route, import a GPX file or open one from the Library. Kept in the composition while closed
 * ([shown] false), because the file picker answers after the pop-up has closed.
 */
@Composable
internal fun MapNewRouteDialog(
    shown: Boolean,
    actions: MapNewRouteActions,
    onDismiss: () -> Unit,
) {
    val filePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) actions.onImport(uri)
        }
    if (!shown) return
    val choose = { action: () -> Unit ->
        onDismiss()
        action()
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().testTag("map-new-route"),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier =
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(start = 12.dp, top = 4.dp, end = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.map_tool_shortcut_route),
                        modifier = Modifier.weight(1f).padding(start = 4.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.common_action_close))
                    }
                }
                PhoneActionRow(R.string.hike_empty_create_route, Icons.Filled.Route) { choose(actions.onCreate) }
                PhoneActionRow(
                    R.string.library_import_from_storage,
                    Icons.Filled.UploadFile,
                    enabled = !actions.importing,
                ) {
                    choose { filePicker.launch(arrayOf("*/*")) }
                }
                PhoneActionRow(R.string.hike_empty_open_route, Icons.Filled.FolderOpen) {
                    choose(actions.onOpenLibrary)
                }
            }
        }
    }
}
