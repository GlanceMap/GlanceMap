package com.glancemap.glancemapcompanionapp.discovery

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** How many trails there are, and a small menu per filter; one opens its slider or choices below the menus. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrailFilterBar(
    shown: FilteredTrails,
    inputs: TrailRowInputs,
) {
    var open by rememberSaveable { mutableStateOf<TrailFilterKind?>(null) }
    Column(Modifier.fillMaxWidth()) {
        TrailCount(shown, inputs)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TrailFilterKind.entries.forEach { kind ->
                TrailFilterMenu(
                    label = stringResource(kind.label),
                    value = inputs.filters.value(kind, inputs.isMetric),
                    open = open == kind,
                    modifier = Modifier.testTag("trail-filter-${kind.name}"),
                ) { open = kind.takeIf { it != open } }
            }
        }
        when (val kind = open) {
            null -> Unit
            TrailFilterKind.DIFFICULTY -> TrailDifficultyChoices(inputs.filters, inputs.onFilters)
            else -> TrailRangeEditor(kind, inputs)
        }
    }
}

@Composable
private fun TrailCount(
    shown: FilteredTrails,
    inputs: TrailRowInputs,
) {
    val filtered = inputs.filters.isActive
    Row(Modifier.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                if (filtered) {
                    stringResource(R.string.trails_count_filtered, shown.matching.size, shown.total)
                } else {
                    pluralStringResource(R.plurals.trails_count, shown.total, shown.total)
                },
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            if (shown.pending > 0) {
                Text(
                    stringResource(R.string.trails_filter_checking, shown.total - shown.pending, shown.total),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (filtered) {
            TextButton(onClick = { inputs.onFilters(TrailFilters()) }, Modifier.testTag("trail-filters-clear")) {
                Text(stringResource(R.string.common_action_clear))
            }
        }
    }
}

/** Plain text with an arrow, so it is not taken for one of the Activity's tabs above it. */
@Composable
private fun TrailFilterMenu(
    label: String,
    value: String?,
    open: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val color = if (value != null || open) colors.primary else colors.onSurfaceVariant
    val description = listOfNotNull(label, value).joinToString(": ")
    Row(
        modifier
            .clickable(role = Role.DropdownList, onClick = onClick)
            .semantics { contentDescription = description }
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            value ?: label,
            color = color,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (value != null) FontWeight.Bold else null,
        )
        val arrow = if (open) Icons.Filled.ArrowDropUp else Icons.Filled.ArrowDropDown
        Icon(arrow, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun TrailRangeEditor(
    kind: TrailFilterKind,
    inputs: TrailRowInputs,
) {
    val scale = kind.scale(inputs.isMetric)
    val range = inputs.filters.range(kind)
    // The list follows once the finger lifts; until then only the text does.
    var thumbs by remember(kind, range, scale) { mutableStateOf(scale.thumbs(range)) }
    val label = stringResource(kind.label)
    Column(Modifier.padding(horizontal = 8.dp).testTag("trail-filter-editor")) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            Text(
                rangeText(kind, scale.range(thumbs), inputs.isMetric) ?: stringResource(R.string.trails_filter_any),
                style = MaterialTheme.typography.titleSmall,
            )
        }
        RangeSlider(
            value = thumbs,
            onValueChange = { thumbs = it },
            valueRange = 0f..scale.steps.toFloat(),
            steps = scale.steps - 1,
            onValueChangeFinished = {
                inputs.onFilters(inputs.filters.with(kind, scale.range(thumbs)))
            },
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrailDifficultyChoices(
    filters: TrailFilters,
    onFilters: (TrailFilters) -> Unit,
) {
    // The hardest grade allows every trail, which is what Any says.
    val choices = listOf(null) + TrailDifficulty.entries.dropLast(1)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        choices.forEach { choice ->
            FilterChip(
                selected = filters.hardest == choice,
                onClick = { onFilters(filters.copy(hardest = choice)) },
                label = { Text(difficultyText(choice) ?: stringResource(R.string.trails_filter_any)) },
            )
        }
    }
}
