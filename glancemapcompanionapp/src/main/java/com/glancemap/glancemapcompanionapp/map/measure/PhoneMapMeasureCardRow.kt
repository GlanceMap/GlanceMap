package com.glancemap.glancemapcompanionapp.map.measure

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
 * cutting a value. A column keeps the widest size it has had while the card is open, so the others do not shift and
 * the text size does not change back and forth during a drag.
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
    val density = LocalDensity.current
    val gaps = with(density) { (MIN_COLUMN_GAP * 3).roundToPx() }
    val letterGap = with(density) { LETTER_GAP.roundToPx() }
    val normalWidths = remember(density, typography) { MeasureWidestWidths() }
    val smallWidths = remember(density, typography) { MeasureWidestWidths() }
    // The smaller size keeps the height of the normal one, so the card stays still while a point is dragged.
    val rowHeight = with(density) { (normal.height.lineHeight * 2).toDp() }
    BoxWithConstraints(modifier) {
        val room = constraints.maxWidth - gaps
        val normalColumns = normalWidths.widen(content.widths(measurer, normal, letterGap))
        val normalFits = normalColumns.sum() <= room
        val styles = if (normalFits) normal else small
        val columns = if (normalFits) normalColumns else smallWidths.widen(content.widths(measurer, small, letterGap))
        if (columns.sum() <= room) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = rowHeight),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) { MeasureColumns(content, styles, columns) }
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) { MeasureColumns(content, styles, columns) }
        }
    }
}

/** The widest each of a set of texts has been, so what is placed around them stays still when a value gets shorter. */
internal class MeasureWidestWidths {
    private var widest = emptyList<Int>()

    /** Takes the current [widths], always in the same order, and returns the widest so far. */
    fun widen(widths: List<Int>): List<Int> {
        widest = widths.mapIndexed { index, width -> maxOf(width, widest.getOrElse(index) { 0 }) }
        return widest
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
    /** The width of each of the four columns, in their order on the card. */
    fun widths(
        measurer: TextMeasurer,
        styles: MeasureRowStyles,
        letterGap: Int,
    ): List<Int> {
        fun widest(vararg parts: Pair<String, TextStyle>): Int {
            val widths = parts.map { (text, style) -> measurer.measure(text, style, maxLines = 1).size.width }
            return widths.max()
        }
        val letter = widest("A" to styles.value, "B" to styles.value) + letterGap
        return listOf(
            letter + widest(texts.first to styles.height, texts.second to styles.height),
            widest(distanceLabel to styles.label, texts.distance to styles.value),
            widest(differenceLabel to styles.label, texts.difference to styles.value),
            widest(texts.percent to styles.value, texts.degrees to styles.value),
        )
    }
}

@Composable
private fun MeasureColumns(
    content: MeasureRowContent,
    styles: MeasureRowStyles,
    widths: List<Int>,
) {
    val texts = content.texts
    val columns = with(LocalDensity.current) { widths.map { Modifier.widthIn(min = it.toDp()) } }
    Column(columns[0]) {
        EndpointHeight("A", texts.first, stringResource(R.string.map_popup_stat_elevation_a), styles)
        EndpointHeight("B", texts.second, stringResource(R.string.map_popup_stat_elevation_b), styles)
    }
    LabelledValue(content.distanceLabel, texts.distance, styles, columns[1])
    LabelledValue(content.differenceLabel, texts.difference, styles, columns[2])
    val slope = stringResource(R.string.map_measure_average_slope, texts.percent, texts.degrees)
    Column(columns[3].semantics(mergeDescendants = true) { contentDescription = slope }) {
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
    modifier: Modifier,
) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(text = label, style = styles.label, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(text = value, style = styles.value, maxLines = 1)
    }
}

private val MIN_COLUMN_GAP = 7.dp
private val LETTER_GAP = 4.dp
