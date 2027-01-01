package com.glancemap.glancemapcompanionapp.discovery

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glancemap.glancemapcompanionapp.R

/** How many trails the list shows, for the Find trails tab: short on screen, in full for a screen reader. */
internal data class TrailTabCount(
    val text: String,
    val description: String,
)

/** Null while there is no list to count. */
@Composable
internal fun trailTabCount(
    viewModel: FindTrailsViewModel = viewModel(factory = FindTrailsViewModel.Factory),
): TrailTabCount? {
    val shown by viewModel.filtering.shown.collectAsStateWithLifecycle()
    val filters by viewModel.filtering.filters.collectAsStateWithLifecycle()
    return when {
        shown.total == 0 -> null
        filters.isActive ->
            TrailTabCount(
                stringResource(R.string.trails_tab_filtered, shown.matching.size, shown.total),
                stringResource(R.string.trails_count_filtered, shown.matching.size, shown.total),
            )
        else ->
            TrailTabCount(
                shown.total.toString(),
                pluralStringResource(R.plurals.trails_count, shown.total, shown.total),
            )
    }
}
