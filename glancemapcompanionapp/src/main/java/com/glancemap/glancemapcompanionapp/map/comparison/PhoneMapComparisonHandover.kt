package com.glancemap.glancemapcompanionapp.map.comparison

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

/** Long enough for the new owner's marker and overlays to be drawn under or over the old ones. */
internal const val PHONE_MAP_HANDOVER_OVERLAP_MS = 300L

/** A map that is not shown stops rendering only after the slider has rested at an end. */
internal const val PHONE_MAP_HANDOVER_HIDE_DELAY_MS = 1_000L

/** What each of the two compared maps shows while the blend slider hands over between them. */
internal data class PhoneMapComparisonHandover(
    val baseVisible: Boolean,
    val baseOverlays: Boolean,
    val comparisonVisible: Boolean,
    val comparisonOverlays: Boolean,
)

/**
 * At 100 % A the base map works alone and at 100 % B the comparison does. Camera, gestures and
 * taps change owner at once. Marker and overlays overlap, so they never disappear in between.
 * [comparisonCoversBase] is true when nothing of the base can be seen or is needed.
 */
@Composable
internal fun rememberPhoneMapComparisonHandover(
    comparisonOwns: Boolean,
    comparisonCoversBase: Boolean,
): PhoneMapComparisonHandover =
    PhoneMapComparisonHandover(
        baseVisible = rememberHeldTrue(!(comparisonOwns && comparisonCoversBase), PHONE_MAP_HANDOVER_HIDE_DELAY_MS),
        baseOverlays = rememberHeldTrue(!comparisonOwns, PHONE_MAP_HANDOVER_OVERLAP_MS),
        comparisonVisible = rememberHeldTrue(comparisonOwns, PHONE_MAP_HANDOVER_HIDE_DELAY_MS),
        comparisonOverlays = rememberHeldTrue(comparisonOwns, PHONE_MAP_HANDOVER_OVERLAP_MS),
    )

/** Turns true at once and false only after [value] has stayed false for [holdMs]. */
@Composable
private fun rememberHeldTrue(
    value: Boolean,
    holdMs: Long,
): Boolean {
    var held by remember { mutableStateOf(value) }
    LaunchedEffect(value, holdMs) {
        if (!value) delay(holdMs)
        held = value
    }
    return value || held
}
