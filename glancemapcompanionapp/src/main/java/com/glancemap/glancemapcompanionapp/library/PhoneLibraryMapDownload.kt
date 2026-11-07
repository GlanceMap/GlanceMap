package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.filepicker.ExternalDownloadSource
import com.glancemap.glancemapcompanionapp.map.MapLibraryAction

/**
 * Download map offers the in-app region download first, then the same map websites as Send to watch.
 * Website maps arrive as files, which the user then adds with Import map.
 */
@Composable
internal fun libraryDownloadMapButton(
    actions: PhoneLibraryActions,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().testTag("library-download-map"),
        ) {
            Icon(Icons.Filled.Download, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.library_download_map))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = {
                    libraryDownloadMenuText(
                        stringResource(R.string.library_download_region),
                        stringResource(R.string.library_download_region_hint),
                    )
                },
                onClick = {
                    expanded = false
                    actions.onMapAction(MapLibraryAction.DOWNLOAD_BUNDLE)
                },
                modifier = Modifier.testTag("library-download-region"),
            )
            libraryMapWebsiteItems(actions.mapDownloadSources) { expanded = false }
        }
    }
}

@Composable
private fun libraryMapWebsiteItems(
    sources: List<ExternalDownloadSource>,
    onClose: () -> Unit,
) {
    if (sources.isEmpty()) return
    val uriHandler = LocalUriHandler.current
    HorizontalDivider()
    libraryDownloadMenuHeader(stringResource(R.string.transfer_map_sources_title))
    sources.groupBy { it.category }.forEach { (category, categorySources) ->
        libraryDownloadMenuHeader(category)
        categorySources.forEach { source ->
            DropdownMenuItem(
                text = { libraryDownloadMenuText(source.label, source.guidance, link = true) },
                onClick = {
                    onClose()
                    runCatching { uriHandler.openUri(source.url) }
                },
            )
        }
    }
}

@Composable
private fun libraryDownloadMenuHeader(text: String) {
    DropdownMenuItem(
        text = { Text(text, style = MaterialTheme.typography.labelMedium) },
        onClick = {},
        enabled = false,
    )
}

@Composable
private fun libraryDownloadMenuText(
    title: String,
    hint: String?,
    link: Boolean = false,
) {
    Column(Modifier.widthIn(max = 280.dp)) {
        Text(
            title,
            color = if (link) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            textDecoration = if (link) TextDecoration.Underline else null,
        )
        hint?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
