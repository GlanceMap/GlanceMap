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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/**
 * One row with a chip per filter, after a fixed button that clears them all; a tapped chip opens its ready-made ranges
 * below the row.
 */
@Composable
internal fun TrailFilterBar(
    shown: FilteredTrails,
    inputs: TrailRowInputs,
    menu: TrailFilterMenuState,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (inputs.isFiltered) {
                IconButton(menu.onClear, Modifier.iconAtStart().testTag("trail-filters-clear")) {
                    Icon(Icons.Filled.FilterAltOff, stringResource(R.string.trails_filter_clear))
                }
            }
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                inputs.filterKinds.forEach { kind ->
                    TrailFilterChip(
                        label = stringResource(kind.label),
                        value = inputs.filters.value(kind, inputs),
                        open = menu.open == kind,
                        modifier = Modifier.testTag("trail-filter-${kind.name}"),
                    ) { menu.onOpen(kind.takeIf { it != menu.open }) }
                }
            }
        }
        menu.open?.takeIf { it in inputs.filterKinds }?.let { TrailFilterChoices(it, inputs) }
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

/**
 * Lines the icon up with the list's left edge. The button keeps its whole touch area: the empty part left of the icon
 * reaches into the panel's margin, which is why the button is outside the scrolling chips, as those are clipped.
 */
private fun Modifier.iconAtStart(): Modifier =
    layout { measurable, constraints ->
        val button = measurable.measure(constraints)
        val inset = ICON_INSET.roundToPx()
        layout(button.width - inset, button.height) { button.placeRelative(-inset, 0) }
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

/** The empty part of a 48 dp button on each side of its 24 dp icon. */
private val ICON_INSET = 12.dp
