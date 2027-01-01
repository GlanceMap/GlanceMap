package com.glancemap.glancemapwearos.presentation.features.navigate.effects

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LongState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

/**
 * A value that depends on the time. It is worked out again when [clock] ticks or when something [resolve] reads
 * changes, but the caller composes only when the value itself does, not for every tick.
 */
@Composable
internal fun <T> rememberTimedValue(
    clock: LongState,
    resolve: (nowElapsedMs: Long) -> T,
): T {
    val latestResolve by rememberUpdatedState(resolve)
    val value by remember(clock) { derivedStateOf { latestResolve(clock.longValue) } }
    return value
}
