package com.glancemap.glancemapcompanionapp.map.offline.bundle

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.filepicker.ExternalDownloadSource
import com.glancemap.glancemapcompanionapp.filepicker.OPEN_ANDRO_MAPS_DOWNLOADS_URL
import com.glancemap.glancemapcompanionapp.filepicker.rememberMapDownloadSources

/** Names the catalog the region download installs from, linking to its website. */
@Composable
internal fun PhoneOfflineBundleSourceLine() {
    val uriHandler = LocalUriHandler.current
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { runCatching { uriHandler.openUri(OPEN_ANDRO_MAPS_DOWNLOADS_URL) } }
                .padding(vertical = 4.dp)
                .testTag("bundle-map-source"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.map_bundle_source, OPEN_ANDRO_MAPS_NAME),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

/**
 * The other recommended map websites, collapsed by default. Their maps arrive as files, which
 * the user then adds with Import map.
 */
@Composable
internal fun PhoneOfflineBundleOtherWebsites(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
) {
    val sources = rememberMapDownloadSources().filterNot { source -> source.url == OPEN_ANDRO_MAPS_DOWNLOADS_URL }
    if (sources.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { onExpandedChange(!expanded) }
                    .padding(vertical = 8.dp)
                    .testTag("bundle-other-websites"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.map_bundle_other_websites),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
            )
        }
        if (expanded) {
            Text(
                text = stringResource(R.string.map_bundle_other_websites_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            sources.forEach { source -> PhoneOfflineBundleWebsiteLink(source) }
        }
    }
}

@Composable
private fun PhoneOfflineBundleWebsiteLink(source: ExternalDownloadSource) {
    val uriHandler = LocalUriHandler.current
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { runCatching { uriHandler.openUri(source.url) } }
            .padding(vertical = 6.dp),
    ) {
        Text(
            text = source.label,
            color = MaterialTheme.colorScheme.primary,
            textDecoration = TextDecoration.Underline,
        )
        source.guidance?.let { guidance ->
            Text(
                text = guidance,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

internal const val OPEN_ANDRO_MAPS_NAME = "OpenAndroMaps"
