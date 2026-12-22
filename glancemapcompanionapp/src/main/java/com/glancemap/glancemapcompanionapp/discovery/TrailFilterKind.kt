package com.glancemap.glancemapcompanionapp.discovery

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.guidance.formatGuidanceDuration
import com.glancemap.glancemapcompanionapp.map.measure.formatPhoneMapElevation

/** One of the filter menus. */
internal enum class TrailFilterKind(
    val label: Int,
) {
    DISTANCE(R.string.trails_filter_distance),
    TIME(R.string.trails_fact_time),
    CLIMB(R.string.trails_fact_climb),
    DIFFICULTY(R.string.trails_filter_difficulty),
}

@Composable
internal fun TrailFilters.value(
    kind: TrailFilterKind,
    isMetric: Boolean,
): String? = if (kind == TrailFilterKind.DIFFICULTY) difficultyText(hardest) else rangeText(kind, range(kind), isMetric)

/** The easiest grade needs no "up to". */
@Composable
internal fun difficultyText(hardest: TrailDifficulty?): String? {
    val name = hardest?.let { stringResource(it.nameResource) } ?: return null
    return if (hardest == TrailDifficulty.HIKING) name else stringResource(R.string.trails_filter_up_to, name)
}

@Composable
internal fun rangeText(
    kind: TrailFilterKind,
    range: TrailRange,
    isMetric: Boolean,
): String? {
    val min = range.min?.let { filterText(kind, it, isMetric) }
    val max = range.max?.let { filterText(kind, it, isMetric) }
    return when {
        min != null && max != null -> stringResource(R.string.trails_filter_between, min, max)
        min != null -> stringResource(R.string.trails_filter_from, min)
        max != null -> stringResource(R.string.trails_filter_up_to, max)
        else -> null
    }
}

@Composable
private fun filterText(
    kind: TrailFilterKind,
    value: Double,
    isMetric: Boolean,
): String =
    when (kind) {
        TrailFilterKind.DISTANCE ->
            stringResource(
                if (isMetric) R.string.trails_filter_km else R.string.trails_filter_mi,
                kind.scale(isMetric).step(value),
            )
        TrailFilterKind.TIME -> formatGuidanceDuration(LocalContext.current, value.toLong())
        else -> formatPhoneMapElevation(value, isMetric)
    }

internal fun TrailFilters.range(kind: TrailFilterKind): TrailRange =
    when (kind) {
        TrailFilterKind.DISTANCE -> distanceMeters
        TrailFilterKind.TIME -> seconds
        TrailFilterKind.CLIMB -> ascentMeters
        TrailFilterKind.DIFFICULTY -> TrailRange()
    }

internal fun TrailFilters.with(
    kind: TrailFilterKind,
    range: TrailRange,
): TrailFilters =
    when (kind) {
        TrailFilterKind.DISTANCE -> copy(distanceMeters = range)
        TrailFilterKind.TIME -> copy(seconds = range)
        TrailFilterKind.CLIMB -> copy(ascentMeters = range)
        TrailFilterKind.DIFFICULTY -> this
    }

internal fun TrailFilterKind.scale(isMetric: Boolean): TrailFilterScale =
    when (this) {
        TrailFilterKind.TIME -> TrailFilterScale(unit = 1_800.0, steps = 20)
        TrailFilterKind.CLIMB ->
            if (isMetric) TrailFilterScale(unit = 100.0, steps = 20) else TrailFilterScale(unit = 152.4, steps = 14)
        else ->
            if (isMetric) {
                TrailFilterScale(unit = 1_000.0, steps = 30)
            } else {
                TrailFilterScale(unit = 1_609.344, steps = 20)
            }
    }
