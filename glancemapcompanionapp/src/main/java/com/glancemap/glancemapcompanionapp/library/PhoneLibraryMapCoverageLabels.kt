package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineDemSource
import com.glancemap.glancemapcompanionapp.map.offline.bundle.shortLabelResource

@Composable
internal fun libraryMapCoverageText(
    label: String,
    required: Int?,
    available: Int,
    unavailable: Int = 0,
): String {
    val text =
        when (phoneLibraryMapDataStatus(required, available, unavailable)) {
            PhoneLibraryMapDataStatus.UNKNOWN -> stringResource(R.string.library_map_coverage_unknown)
            PhoneLibraryMapDataStatus.NOT_REQUIRED -> stringResource(R.string.library_map_coverage_not_required)
            PhoneLibraryMapDataStatus.MISSING -> stringResource(R.string.map_source_capability_missing)
            PhoneLibraryMapDataStatus.UNAVAILABLE -> stringResource(R.string.library_map_coverage_unavailable)
            PhoneLibraryMapDataStatus.PARTIAL ->
                stringResource(R.string.library_map_coverage_partial, available, required ?: 0)
            PhoneLibraryMapDataStatus.READY ->
                if (unavailable > 0) {
                    stringResource(
                        R.string.library_map_coverage_available_unoffered,
                        available,
                        required ?: 0,
                        unavailable,
                    )
                } else {
                    stringResource(R.string.library_map_coverage_available, available, required ?: 0)
                }
        }
    return stringResource(R.string.library_offline_component, label, text)
}

/** Elevation as the selected source's download sees it, then routing. */
@Composable
internal fun LibraryMapCoverageLabels(
    coverage: PhoneLibraryMapCoverage?,
    source: PhoneOfflineDemSource,
) {
    val elevation = coverage?.elevationSources?.get(source) ?: PhoneLibraryElevationSourceCoverage()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LibraryMapCoverageLabel(
            "${stringResource(R.string.library_offline_elevation)} · ${stringResource(source.shortLabelResource())}",
            Icons.Filled.Landscape,
            PhoneLibraryCoverageCount(
                coverage?.requiredElevationTiles,
                elevation.inSourceFolder,
                elevation.unavailable,
            ),
        )
        if (elevation.elsewhereOnly > 0) {
            Text(
                pluralStringResource(
                    R.plurals.library_map_data_other_elevation,
                    elevation.elsewhereOnly,
                    elevation.elsewhereOnly,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LibraryMapCoverageLabel(
            stringResource(R.string.library_offline_routing),
            Icons.AutoMirrored.Filled.AltRoute,
            PhoneLibraryCoverageCount(
                coverage?.requiredRoutingFiles,
                coverage?.availableRoutingFiles ?: 0,
                coverage?.unavailableRoutingFiles ?: 0,
            ),
        )
    }
}

private data class PhoneLibraryCoverageCount(
    val required: Int?,
    val available: Int,
    val unavailable: Int,
)

@Composable
private fun LibraryMapCoverageLabel(
    label: String,
    icon: ImageVector,
    count: PhoneLibraryCoverageCount,
) {
    val status = phoneLibraryMapDataStatus(count.required, count.available, count.unavailable)
    val color =
        when {
            status == PhoneLibraryMapDataStatus.READY -> MaterialTheme.colorScheme.primary
            count.available > 0 -> MaterialTheme.colorScheme.tertiary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = color)
        Text(
            libraryMapCoverageText(label, count.required, count.available, count.unavailable),
            style = MaterialTheme.typography.bodySmall,
            color = color,
        )
    }
}
