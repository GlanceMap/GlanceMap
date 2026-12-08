package com.glancemap.glancemapcompanionapp.map.recording

// Pure edits of the dashboard rows that the Dashboard settings page saves.

/** Moves a row or a metric within its list; an index outside the list leaves it unchanged. */
internal fun <T> List<T>.movedItem(
    from: Int,
    to: Int,
): List<T> {
    if (from !in indices || to !in indices || from == to) return this
    val moved = toMutableList()
    moved.add(to, moved.removeAt(from))
    return moved
}

internal fun movePhoneDashboardMetric(
    pages: List<List<String>>,
    row: Int,
    from: Int,
    to: Int,
): List<List<String>> =
    pages.mapIndexed { index, metrics ->
        if (index == row) metrics.movedItem(from, to) else metrics
    }

internal fun changePhoneDashboardMetric(
    pages: List<List<String>>,
    row: Int,
    slot: Int,
    metric: String,
): List<List<String>> =
    pages.mapIndexed { index, metrics ->
        if (index == row) metrics.mapIndexed { i, name -> if (i == slot) metric else name } else metrics
    }

/** A row keeps at least one metric. */
internal fun removePhoneDashboardMetric(
    pages: List<List<String>>,
    row: Int,
    slot: Int,
): List<List<String>> =
    pages.mapIndexed { index, metrics ->
        if (index == row && metrics.size > 1) metrics.filterIndexed { i, _ -> i != slot } else metrics
    }

/** Adds the first metric not yet on the dashboard, or Distance once every metric is shown. */
internal fun addPhoneDashboardMetric(
    pages: List<List<String>>,
    row: Int,
    options: List<PhoneDashboardMetric>,
): List<List<String>> {
    val shown = pages.flatten().toSet()
    val next = options.firstOrNull { it.name !in shown }?.name ?: PhoneDashboardMetric.DISTANCE.name
    return pages.mapIndexed { index, metrics ->
        if (index == row && metrics.size < MAX_PHONE_DASHBOARD_ROW_METRICS) metrics + next else metrics
    }
}
