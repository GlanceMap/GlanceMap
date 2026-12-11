package com.glancemap.glancemapcompanionapp.filepicker

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.glancemap.glancemapcompanionapp.R

/** A centred card over the map. On a short screen the features scroll and the button stays in view. */
@Composable
internal fun CompanionWelcomeDialog(onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.padding(20.dp).widthIn(max = 440.dp).testTag("companion-welcome"),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    CompanionWelcomeHeader()
                    CompanionWelcomeFeatures()
                }
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().testTag("companion-welcome-start"),
                ) {
                    Text(stringResource(R.string.phone_welcome_start))
                }
            }
        }
    }
}

@Composable
private fun CompanionWelcomeFeatures() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CompanionWelcomeRow(Icons.Filled.FolderOpen, R.string.library_title, R.string.phone_welcome_library)
        CompanionWelcomeRow(Icons.Filled.Layers, R.string.map_navigation_layers, R.string.phone_welcome_layers)
        CompanionWelcomeRow(Icons.Filled.Today, R.string.map_navigation_hike, R.string.phone_welcome_activity)
        CompanionWelcomeRow(Icons.Filled.Add, R.string.map_tool_launcher_label, R.string.phone_welcome_new)
        CompanionWelcomeRow(Icons.Filled.Menu, R.string.phone_welcome_side_menu, R.string.phone_welcome_menu)
    }
}

@Composable
private fun CompanionWelcomeHeader() {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(40.dp).padding(9.dp))
        }
        Column {
            Text(
                text = stringResource(R.string.phone_welcome_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.phone_welcome_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CompanionWelcomeRow(
    icon: ImageVector,
    @StringRes title: Int,
    @StringRes description: Int,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Column {
            Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
            Text(
                text = stringResource(description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
