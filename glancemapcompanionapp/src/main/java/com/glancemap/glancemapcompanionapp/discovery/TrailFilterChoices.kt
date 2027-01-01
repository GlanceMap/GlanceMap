package com.glancemap.glancemapcompanionapp.discovery

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** One joined row of ready-made choices, and a pencil for the hiker's own numbers. */
@Composable
internal fun TrailFilterChoices(
    kind: TrailFilterKind,
    inputs: TrailRowInputs,
) {
    val shape = RoundedCornerShape(CELL_HEIGHT / 2)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .height(CELL_HEIGHT)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .testTag("trail-filter-choices"),
    ) {
        when (kind) {
            TrailFilterKind.SHAPE -> ShapeCells(inputs)
            TrailFilterKind.DIFFICULTY -> GradeCells(inputs)
            TrailFilterKind.SOURCE -> SourceCells(inputs)
            else -> RangeCells(kind, inputs)
        }
    }
}

/** Loop or A to B; tapping the chosen one again shows both. */
@Composable
private fun RowScope.ShapeCells(inputs: TrailRowInputs) {
    val chosen = inputs.filters.loop
    listOf(true, false).forEach { loop ->
        val name = stringResource(trailShapeName(loop))
        ChoiceCell(name, name, selected = chosen == loop, modifier = Modifier.weight(1f)) {
            inputs.onFilters(inputs.filters.copy(loop = loop.takeIf { it != chosen }))
        }
        if (loop) VerticalDivider()
    }
}

/** The sources in use; the others are not asked. */
@Composable
private fun RowScope.SourceCells(inputs: TrailRowInputs) {
    val used = inputs.origins.without(inputs.filters.sourcesOff)
    inputs.origins.forEachIndexed { index, origin ->
        if (index > 0) VerticalDivider()
        ChoiceCell(origin.label, origin.label, selected = origin in used, modifier = Modifier.weight(1f)) {
            inputs.onFilters(inputs.filters.toggled(origin, inputs.origins))
        }
    }
}

@Composable
private fun RowScope.GradeCells(inputs: TrailRowInputs) {
    val selected = inputs.filters.gradePieces()
    TrailDifficulty.entries.forEachIndexed { index, grade ->
        if (index > 0) VerticalDivider()
        ChoiceCell(
            text = stringResource(grade.shortResource),
            description = stringResource(grade.nameResource),
            selected = index in selected,
            modifier = Modifier.weight(1f),
        ) { inputs.onFilters(inputs.filters.withGrades(selected.toggled(index))) }
    }
}

@Composable
private fun RowScope.RangeCells(
    kind: TrailFilterKind,
    inputs: TrailRowInputs,
) {
    val presets = kind.presets(inputs.isMetric)
    val range = inputs.filters.range(kind)
    val selected = presets.pieces(range)
    var writing by rememberSaveable(kind) { mutableStateOf(false) }
    val change: (TrailRange) -> Unit = { inputs.onFilters(inputs.filters.with(kind, it)) }
    for (index in 0..presets.limits.size) {
        ChoiceCell(
            text = presetText(presets, index, stringResource(kind.unitLabel(inputs.isMetric))),
            description = rangeText(kind, presets.range(index..index), inputs.isMetric).orEmpty(),
            selected = selected != null && index in selected,
            modifier = Modifier.weight(1f),
        ) { change(presets.range((selected ?: IntRange.EMPTY).toggled(index))) }
        VerticalDivider()
    }
    val colors = MaterialTheme.colorScheme
    val own = selected == null
    Box(
        Modifier
            .width(CELL_HEIGHT)
            .height(CELL_HEIGHT)
            .background(if (own) colors.primary else colors.surface)
            .toggleable(own, role = Role.Button) { writing = true }
            .testTag("trail-filter-own"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.Edit,
            stringResource(R.string.trails_filter_own),
            Modifier.size(18.dp),
            tint = if (own) colors.onPrimary else colors.onSurfaceVariant,
        )
    }
    if (writing) {
        OwnRangeDialog(kind, range, inputs.isMetric, onDismiss = { writing = false }) {
            writing = false
            change(it)
        }
    }
}

/** Short enough for its cell; only the last one names the unit. */
@Composable
private fun presetText(
    presets: TrailFilterPresets,
    index: Int,
    unit: String,
): String {
    val low = presets.limits.getOrNull(index - 1) ?: 0
    val high = presets.limits.getOrNull(index)
    return if (high == null) {
        val open = stringResource(R.string.trails_filter_from, low.toString())
        stringResource(R.string.trails_filter_with_unit, open, unit)
    } else {
        stringResource(R.string.trails_filter_between, low.toString(), high.toString())
    }
}

@Composable
private fun ChoiceCell(
    text: String,
    description: String,
    selected: Boolean,
    modifier: Modifier,
    onToggle: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier
            .height(CELL_HEIGHT)
            .background(if (selected) colors.primary else colors.surface)
            .toggleable(selected, role = Role.Checkbox) { onToggle() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 2.dp).semantics { contentDescription = description },
            color = if (selected) colors.onPrimary else colors.onSurface,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The hiker's own limits, in a window as the keyboard would cover the half-screen panel. An empty end stays open. */
@Composable
private fun OwnRangeDialog(
    kind: TrailFilterKind,
    range: TrailRange,
    isMetric: Boolean,
    onDismiss: () -> Unit,
    onDone: (TrailRange) -> Unit,
) {
    val unit = kind.presets(isMetric).unit
    var from by rememberSaveable { mutableStateOf(range.min?.let { filterNumberText(it / unit) }.orEmpty()) }
    var to by rememberSaveable { mutableStateOf(range.max?.let { filterNumberText(it / unit) }.orEmpty()) }
    var wrong by rememberSaveable { mutableStateOf(false) }
    val done = {
        val written = ownTrailRange(from, to, unit)
        if (written == null) wrong = true else onDone(written)
    }
    val unitText = stringResource(kind.unitLabel(isMetric))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(kind.label)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OwnNumberField(R.string.trails_filter_own_from, OwnNumber(from, unitText, wrong), onDone = null) {
                        from = it
                        wrong = false
                    }
                    OwnNumberField(R.string.trails_filter_own_to, OwnNumber(to, unitText, wrong), done) {
                        to = it
                        wrong = false
                    }
                }
                if (wrong) {
                    Text(stringResource(R.string.trails_filter_own_wrong), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { TextButton(onClick = done) { Text(stringResource(R.string.common_action_ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
}

/** Null when an end is not a number or the range is upside down. */
internal fun ownTrailRange(
    from: String,
    to: String,
    unit: Double,
): TrailRange? {
    val min = if (from.isBlank()) 0.0 else filterNumber(from)
    val max = if (to.isBlank()) Double.POSITIVE_INFINITY else filterNumber(to)
    if (min == null || max == null || max <= min) return null
    return TrailRange(min = (min * unit).takeIf { it > 0.0 }, max = (max * unit).takeIf(Double::isFinite))
}

private class OwnNumber(
    val text: String,
    val unit: String,
    val wrong: Boolean,
)

@Composable
private fun RowScope.OwnNumberField(
    label: Int,
    number: OwnNumber,
    onDone: (() -> Unit)?,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = number.text,
        onValueChange = onChange,
        modifier = Modifier.weight(1f),
        label = { Text(stringResource(label)) },
        suffix = { Text(number.unit) },
        isError = number.wrong,
        singleLine = true,
        keyboardOptions =
            KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = if (onDone == null) ImeAction.Next else ImeAction.Done,
            ),
        keyboardActions = KeyboardActions(onDone = onDone?.let { finish -> { finish() } }),
    )
}

private val CELL_HEIGHT = 44.dp
