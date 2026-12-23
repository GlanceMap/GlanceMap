package com.glancemap.glancemapcompanionapp.map.measure

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/**
 * Every value of a measurement in one low row, spread over the card. The numbers have the size of the other result
 * cards, or one size smaller when long values need the room. With a large text size the row wraps instead of
 * cutting a value.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PhoneMapMeasureCardRow(
    texts: PhoneMapMeasureTexts,
    modifier: Modifier = Modifier,
) {
    val content =
        MeasureRowContent(
            texts = texts,
            distanceLabel = stringResource(R.string.map_popup_stat_distance),
            differenceLabel = stringResource(R.string.map_measure_height_difference),
        )
    val typography = MaterialTheme.typography
    val label = typography.labelSmall
    val normal = MeasureRowStyles(typography.titleMedium, typography.bodyLarge, label)
    val small = MeasureRowStyles(typography.titleSmall, typography.bodyMedium, label)
    val measurer = rememberTextMeasurer()
    val gaps = with(LocalDensity.current) { (MIN_COLUMN_GAP * 3 + LETTER_GAP).roundToPx() }
    // The smaller size keeps the height of the normal one, so the card stays still while a point is dragged.
    val rowHeight = with(LocalDensity.current) { (normal.height.lineHeight * 2).toDp() }
    BoxWithConstraints(modifier) {
        val fitting = listOf(normal, small).firstOrNull { content.width(measurer, it) + gaps <= constraints.maxWidth }
        if (fitting != null) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = rowHeight),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) { MeasureColumns(content, fitting) }
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) { MeasureColumns(content, small) }
        }
    }
}

private class MeasureRowStyles(
    value: TextStyle,
    val height: TextStyle,
    val label: TextStyle,
) {
    val value = value.copy(fontWeight = FontWeight.Bold)
}

private data class MeasureRowContent(
    val texts: PhoneMapMeasureTexts,
    val distanceLabel: String,
    val differenceLabel: String,
) {
    /** The four columns without the gaps between them. */
    fun width(
        measurer: TextMeasurer,
        styles: MeasureRowStyles,
    ): Int {
        fun widest(vararg parts: Pair<String, TextStyle>): Int {
            val widths = parts.map { (text, style) -> measurer.measure(text, style, maxLines = 1).size.width }
            return widths.max()
        }
        return widest("A" to styles.value, "B" to styles.value) +
            widest(texts.first to styles.height, texts.second to styles.height) +
            widest(distanceLabel to styles.label, texts.distance to styles.value) +
            widest(differenceLabel to styles.label, texts.difference to styles.value) +
            widest(texts.percent to styles.value, texts.degrees to styles.value)
    }
}

@Composable
private fun MeasureColumns(
    content: MeasureRowContent,
    styles: MeasureRowStyles,
) {
    val texts = content.texts
    Column {
        EndpointHeight("A", texts.first, stringResource(R.string.map_popup_stat_elevation_a), styles)
        EndpointHeight("B", texts.second, stringResource(R.string.map_popup_stat_elevation_b), styles)
    }
    LabelledValue(content.distanceLabel, texts.distance, styles)
    LabelledValue(content.differenceLabel, texts.difference, styles)
    val slope = stringResource(R.string.map_measure_average_slope, texts.percent, texts.degrees)
    Column(Modifier.semantics(mergeDescendants = true) { contentDescription = slope }) {
        Text(text = texts.percent, style = styles.value, maxLines = 1)
        Text(text = texts.degrees, style = styles.value, maxLines = 1)
    }
}

@Composable
private fun EndpointHeight(
    letter: String,
    height: String,
    label: String,
    styles: MeasureRowStyles,
) {
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "$label $height" },
        horizontalArrangement = Arrangement.spacedBy(LETTER_GAP),
    ) {
        Text(text = letter, style = styles.value, color = MaterialTheme.colorScheme.primary)
        Text(text = height, style = styles.height, maxLines = 1)
    }
}

@Composable
private fun LabelledValue(
    label: String,
    value: String,
    styles: MeasureRowStyles,
) {
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text(text = label, style = styles.label, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(text = value, style = styles.value, maxLines = 1)
    }
}

private val MIN_COLUMN_GAP = 7.dp
private val LETTER_GAP = 5.dp
