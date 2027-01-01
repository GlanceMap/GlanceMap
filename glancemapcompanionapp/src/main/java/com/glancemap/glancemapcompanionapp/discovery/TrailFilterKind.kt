package com.glancemap.glancemapcompanionapp.discovery

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import java.text.NumberFormat
import java.text.ParsePosition
import java.util.Locale

/** One of the filters. */
internal enum class TrailFilterKind(
    val label: Int,
) {
    /** Loop or A to B. */
    SHAPE(R.string.trails_filter_shape),
    DISTANCE(R.string.trails_filter_distance),
    TIME(R.string.trails_fact_time),
    CLIMB(R.string.trails_fact_climb),
    DIFFICULTY(R.string.trails_filter_difficulty),

    /** Only offered where several sources have trails. */
    SOURCE(R.string.trails_filter_source),
}

@Composable
internal fun TrailFilters.value(
    kind: TrailFilterKind,
    inputs: TrailRowInputs,
): String? =
    when (kind) {
        TrailFilterKind.SHAPE -> loop?.let { stringResource(trailShapeName(it)) }
        TrailFilterKind.DIFFICULTY -> difficultyText()
        TrailFilterKind.SOURCE ->
            inputs.origins
                .without(sourcesOff)
                .takeIf { it != inputs.origins }
                ?.names()
        else -> rangeText(kind, range(kind), inputs.isMetric)
    }

internal fun trailShapeName(loop: Boolean): Int = if (loop) R.string.trails_type_loop else R.string.trails_type_one_way

@Composable
private fun TrailFilters.difficultyText(): String? {
    val grades = gradePieces().map { stringResource(TrailDifficulty.entries[it].shortResource) }
    return if (grades.size > 1) {
        stringResource(R.string.trails_filter_between, grades.first(), grades.last())
    } else {
        grades.firstOrNull()
    }
}

@Composable
internal fun rangeText(
    kind: TrailFilterKind,
    range: TrailRange,
    isMetric: Boolean,
): String? {
    val unit = kind.presets(isMetric).unit
    val min = range.min?.let { filterNumberText(it / unit) }
    val max = range.max?.let { filterNumberText(it / unit) }
    val text =
        when {
            min != null && max != null -> stringResource(R.string.trails_filter_between, min, max)
            min != null -> stringResource(R.string.trails_filter_from, min)
            max != null -> stringResource(R.string.trails_filter_up_to, max)
            else -> return null
        }
    return stringResource(R.string.trails_filter_with_unit, text, stringResource(kind.unitLabel(isMetric)))
}

/** At most two decimals, without grouping, so what is shown can be typed again. */
internal fun filterNumberText(
    value: Double,
    locale: Locale = Locale.getDefault(),
): String =
    NumberFormat
        .getNumberInstance(locale)
        .apply {
            isGroupingUsed = false
            maximumFractionDigits = 2
        }.format(value)

/** A typed number with a comma or a point; null when it is not one. */
internal fun filterNumber(text: String): Double? {
    val plain = text.trim().replace(',', '.')
    val end = ParsePosition(0)
    val number = NumberFormat.getNumberInstance(Locale.ROOT).parse(plain, end)
    return number?.toDouble()?.takeIf { end.index == plain.length && it >= 0.0 }
}

internal fun TrailFilters.range(kind: TrailFilterKind): TrailRange =
    when (kind) {
        TrailFilterKind.DISTANCE -> distanceMeters
        TrailFilterKind.TIME -> seconds
        TrailFilterKind.CLIMB -> ascentMeters
        TrailFilterKind.SHAPE, TrailFilterKind.DIFFICULTY, TrailFilterKind.SOURCE -> TrailRange()
    }

internal fun TrailFilters.with(
    kind: TrailFilterKind,
    range: TrailRange,
): TrailFilters =
    when (kind) {
        TrailFilterKind.DISTANCE -> copy(distanceMeters = range)
        TrailFilterKind.TIME -> copy(seconds = range)
        TrailFilterKind.CLIMB -> copy(ascentMeters = range)
        TrailFilterKind.SHAPE, TrailFilterKind.DIFFICULTY, TrailFilterKind.SOURCE -> this
    }

/** The selected grades, as places in [TrailDifficulty]. */
internal fun TrailFilters.gradePieces(): IntRange =
    if (easiest == null && hardest == null) {
        IntRange.EMPTY
    } else {
        (easiest?.ordinal ?: 0)..(hardest?.ordinal ?: TrailDifficulty.entries.lastIndex)
    }

/** All grades are the same as no filter, so the two ends of the scale stay open. */
internal fun TrailFilters.withGrades(pieces: IntRange): TrailFilters =
    if (pieces.isEmpty()) {
        copy(easiest = null, hardest = null)
    } else {
        copy(
            easiest = TrailDifficulty.entries[pieces.first].takeIf { pieces.first > 0 },
            hardest = TrailDifficulty.entries[pieces.last].takeIf { pieces.last < TrailDifficulty.entries.lastIndex },
        )
    }
