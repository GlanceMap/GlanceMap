package com.glancemap.glancemapwearos.presentation.features.settings

import android.content.res.Resources
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.Text
import com.glancemap.glancemapwearos.R
import com.glancemap.glancemapwearos.core.service.diagnostics.GpsChipBatchingVerdict
import com.glancemap.glancemapwearos.core.service.diagnostics.GpsChipSleepTest
import com.glancemap.glancemapwearos.core.service.diagnostics.GpsChipTestFailure
import com.glancemap.glancemapwearos.core.service.diagnostics.GpsChipTestPhase
import com.glancemap.glancemapwearos.core.service.diagnostics.GpsChipTestSavedResult
import com.glancemap.glancemapwearos.core.service.diagnostics.GpsChipTestState
import com.glancemap.glancemapwearos.presentation.ui.KeepScreenOnEffect

/**
 * Screen-level guard for the GPS chip test: the screen stays on while it runs, and leaving the
 * screen or the screen turning off stops it, so background location limits never skew it.
 * Kept outside the list item because a scrolled-away item leaves composition.
 */
@Composable
@Suppress("FunctionNaming")
internal fun GpsChipTestScreenEffects() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by GpsChipSleepTest.state.collectAsState()

    LaunchedEffect(context) { GpsChipSleepTest.loadSavedResult(context) }
    if (state.phase in RUNNING_PHASES) KeepScreenOnEffect()
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP) GpsChipSleepTest.cancel()
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            GpsChipSleepTest.cancel()
        }
    }
}

/** Starts or stops the GPS chip test and shows its progress or last stored result. */
@Composable
@Suppress("FunctionNaming")
internal fun GpsChipTestChip(enabled: Boolean) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val state by GpsChipSleepTest.state.collectAsState()
    val running = state.phase in RUNNING_PHASES

    Chip(
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled || running,
        label = {
            Text(
                text =
                    resources.getString(
                        if (running) R.string.settings_gps_chip_test_stop else R.string.settings_gps_chip_test,
                    ),
                modifier = Modifier.fillMaxWidth().basicMarquee(),
                textAlign = TextAlign.Start,
                overflow = TextOverflow.Visible,
                maxLines = 1,
            )
        },
        secondaryLabel = {
            Text(
                text = gpsChipTestStatusText(state, resources),
                modifier = Modifier.basicMarquee(),
                overflow = TextOverflow.Visible,
                maxLines = 1,
            )
        },
        onClick = {
            if (running) {
                GpsChipSleepTest.cancel()
            } else {
                GpsChipSleepTest.start(context)
            }
        },
    )
}

private val RUNNING_PHASES = setOf(GpsChipTestPhase.WARMUP, GpsChipTestPhase.PROBE, GpsChipTestPhase.BATCHING)

private fun gpsChipTestStatusText(
    state: GpsChipTestState,
    resources: Resources,
): String =
    when (state.phase) {
        GpsChipTestPhase.WARMUP -> resources.getString(R.string.settings_gps_chip_test_warmup)
        GpsChipTestPhase.PROBE ->
            resources.getString(
                R.string.settings_gps_chip_test_probe,
                ((state.probeIntervalMs ?: 0L) / MS_PER_SECOND).toInt(),
            )
        GpsChipTestPhase.BATCHING -> resources.getString(R.string.settings_gps_chip_test_batching)
        GpsChipTestPhase.FAILED -> resources.getString(state.failure.labelRes())
        GpsChipTestPhase.IDLE, GpsChipTestPhase.DONE ->
            state.lastResult?.let { gpsChipTestResultText(it, resources) }
                ?: resources.getString(R.string.settings_gps_chip_test_idle)
    }

private fun gpsChipTestResultText(
    result: GpsChipTestSavedResult,
    resources: Resources,
): String {
    val awake =
        result.sleepRange.awakeUpToMs?.let {
            resources.getString(R.string.settings_gps_chip_awake_up_to, (it / MS_PER_SECOND).toInt())
        } ?: resources.getString(R.string.settings_gps_chip_awake_none)
    val sleepsFrom = result.sleepRange.sleepsFromMs
    val spacing = result.sleepRange.sleepFixSpacingMs
    val sleeps =
        when {
            sleepsFrom == null -> resources.getString(R.string.settings_gps_chip_never_sleeps)
            result.sleepRange.weakSignal ->
                resources.getString(R.string.settings_gps_chip_sleeps_from_weak, (sleepsFrom / MS_PER_SECOND).toInt())
            spacing == null ->
                resources.getString(R.string.settings_gps_chip_sleeps_from, (sleepsFrom / MS_PER_SECOND).toInt())
            else ->
                resources.getString(
                    R.string.settings_gps_chip_sleeps_from_spacing,
                    (sleepsFrom / MS_PER_SECOND).toInt(),
                    ((spacing + MS_PER_SECOND / 2) / MS_PER_SECOND).toInt(),
                )
        }
    val batching =
        resources.getString(
            when (result.batching) {
                GpsChipBatchingVerdict.BATCHED -> R.string.settings_gps_chip_batching_yes
                GpsChipBatchingVerdict.NOT_BATCHED -> R.string.settings_gps_chip_batching_no
                GpsChipBatchingVerdict.UNKNOWN,
                GpsChipBatchingVerdict.UNSUPPORTED_API,
                -> R.string.settings_gps_chip_batching_unknown
            },
        )
    return resources.getString(R.string.settings_gps_chip_test_result, awake, sleeps, batching)
}

private fun GpsChipTestFailure?.labelRes(): Int =
    when (this) {
        GpsChipTestFailure.GPS_IN_USE -> R.string.settings_gps_chip_failed_gps_in_use
        GpsChipTestFailure.NO_PERMISSION -> R.string.settings_gps_chip_failed_no_permission
        GpsChipTestFailure.GPS_UNAVAILABLE -> R.string.settings_gps_chip_failed_gps_unavailable
        GpsChipTestFailure.POOR_SKY -> R.string.settings_gps_chip_failed_poor_sky
        GpsChipTestFailure.INCONCLUSIVE -> R.string.settings_gps_chip_failed_inconclusive
        GpsChipTestFailure.CANCELLED, null -> R.string.settings_gps_chip_failed_cancelled
    }

private const val MS_PER_SECOND = 1_000L
