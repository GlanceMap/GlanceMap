package com.glancemap.glancemapcompanionapp.discovery

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterAltOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** One row with a chip per filter; a tapped chip opens its ready-made ranges below the row. */
@Composable
internal fun TrailFilterBar(
    shown: FilteredTrails,
    inputs: TrailRowInputs,
    menu: TrailFilterMenuState,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (inputs.filters.isActive) {
                IconButton(menu.onClear, Modifier.testTag("trail-filters-clear")) {
                    Icon(Icons.Filled.FilterAltOff, stringResource(R.string.trails_filter_clear))
                }
            }
            TrailFilterKind.entries.forEach { kind ->
                TrailFilterChip(
                    label = stringResource(kind.label),
                    value = inputs.filters.value(kind, inputs.isMetric),
                    open = menu.open == kind,
                    modifier = Modifier.testTag("trail-filter-${kind.name}"),
                ) { menu.onOpen(kind.takeIf { it != menu.open }) }
            }
        }
        menu.open?.let { TrailFilterChoices(it, inputs) }
        if (shown.pending > 0) {
            Text(
                stringResource(R.string.trails_filter_checking, shown.total - shown.pending, shown.total),
                modifier = Modifier.padding(bottom = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TrailFilterChip(
    label: String,
    value: String?,
    open: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val description = listOfNotNull(label, value).joinToString(": ")
    FilterChip(
        selected = value != null,
        onClick = onClick,
        label = { Text(value ?: label, Modifier.semantics { contentDescription = description }, maxLines = 1) },
        modifier = modifier,
        border =
            if (open) {
                BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
            } else {
                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            },
    )
}
