package com.glancemap.glancemapcompanionapp.layout

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButtonColors
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.runtime.Composable

/**
 * The chosen side of a row of choices in strong green, like the open Library tab. The colour alone tells what is
 * chosen: a side keeps its own icon, and one without an icon passes an empty one instead of the default tick.
 */
@Composable
internal fun phoneChoiceColors(): SegmentedButtonColors {
    val colors = MaterialTheme.colorScheme
    return SegmentedButtonDefaults.colors(
        activeContainerColor = colors.primary,
        activeContentColor = colors.onPrimary,
        activeBorderColor = colors.primary,
    )
}
