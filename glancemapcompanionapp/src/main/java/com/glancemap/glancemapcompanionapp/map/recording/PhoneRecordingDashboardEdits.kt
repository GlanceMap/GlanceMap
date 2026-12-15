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

/**
 * Sets [row] to [count] metrics, as its layout picker does: fewer keeps the row's first metrics; more adds metrics
 * not yet on the dashboard, then others not in the row.
 */
internal fun resizePhoneDashboardRow(
    pages: List<List<String>>,
    row: Int,
    count: Int,
    options: List<PhoneDashboardMetric>,
): List<List<String>> =
    pages.mapIndexed { index, metrics ->
        if (index == row) phoneDashboardRowOf(count, metrics, pages, options) else metrics
    }

/** A row of [count] metrics (1 to 4) that starts with [start], filled as [resizePhoneDashboardRow] fills it. */
internal fun phoneDashboardRowOf(
    count: Int,
    start: List<String>,
    pages: List<List<String>>,
    options: List<PhoneDashboardMetric>,
): List<String> {
    val size = count.coerceIn(1, MAX_PHONE_DASHBOARD_ROW_METRICS)
    if (start.size >= size) return start.take(size)
    val shown = pages.flatten().toSet()
    val names = options.map { it.name }
    val fill = (names.filterNot(shown::contains) + names.filter(shown::contains)).filterNot(start::contains)
    return start + fill.take(size - start.size)
}
