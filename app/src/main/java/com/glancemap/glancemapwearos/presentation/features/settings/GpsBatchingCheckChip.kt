package com.glancemap.glancemapwearos.presentation.features.settings

import android.content.res.Resources
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.Text
import com.glancemap.glancemapwearos.R
import com.glancemap.glancemapwearos.core.service.diagnostics.GpsBatchingCheck
import com.glancemap.glancemapwearos.core.service.diagnostics.GpsBatchingCheckFailure
import com.glancemap.glancemapwearos.core.service.diagnostics.GpsBatchingCheckPhase
import com.glancemap.glancemapwearos.core.service.diagnostics.GpsBatchingCheckState
import com.glancemap.glancemapwearos.core.service.diagnostics.GpsScreenOffBatchingVerdict

/**
 * Starts or stops the screen-off GPS batching check and shows its progress or last stored result.
 * The check runs in its own foreground service, so leaving this screen or the screen turning off
 * does not stop it.
 */
@Composable
@Suppress("FunctionNaming")
internal fun GpsBatchingCheckChip(enabled: Boolean) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val state by GpsBatchingCheck.state.collectAsState()
    val running = state.phase in RUNNING_PHASES

    LaunchedEffect(context) { GpsBatchingCheck.loadSavedResult(context) }
    Chip(
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled || running,
        label = {
            Text(
                text =
                    resources.getString(
                        if (running) {
                            R.string.settings_gps_batching_check_stop
                        } else {
                            R.string.settings_gps_batching_check
                        },
                    ),
                modifier = Modifier.fillMaxWidth().basicMarquee(),
                textAlign = TextAlign.Start,
                overflow = TextOverflow.Visible,
                maxLines = 1,
            )
        },
        secondaryLabel = {
            Text(
                text = gpsBatchingCheckStatusText(state, resources),
                modifier = Modifier.basicMarquee(),
                overflow = TextOverflow.Visible,
                maxLines = 1,
            )
        },
        onClick = {
            if (running) {
                GpsBatchingCheck.cancel()
            } else {
                GpsBatchingCheck.start(context)
            }
        },
    )
}

private val RUNNING_PHASES =
    setOf(GpsBatchingCheckPhase.WARMUP, GpsBatchingCheckPhase.WAITING_SCREEN_OFF, GpsBatchingCheckPhase.SCREEN_OFF)

private fun gpsBatchingCheckStatusText(
    state: GpsBatchingCheckState,
    resources: Resources,
): String {
    val result = state.lastResult
    val text =
        when (state.phase) {
            GpsBatchingCheckPhase.WARMUP -> resources.getString(R.string.settings_gps_chip_test_warmup)
            GpsBatchingCheckPhase.WAITING_SCREEN_OFF ->
                resources.getString(R.string.settings_gps_batching_check_turn_screen_off)
            GpsBatchingCheckPhase.SCREEN_OFF -> resources.getString(R.string.settings_gps_batching_check_screen_off)
            GpsBatchingCheckPhase.FAILED -> resources.getString(state.failure.labelRes())
            GpsBatchingCheckPhase.IDLE, GpsBatchingCheckPhase.DONE ->
                when (result?.verdict) {
                    null -> resources.getString(R.string.settings_gps_batching_check_idle)
                    GpsScreenOffBatchingVerdict.BATCHED ->
                        resources.getString(R.string.settings_gps_batching_check_batched, result.maxBatchSize)
                    GpsScreenOffBatchingVerdict.NOT_BATCHED ->
                        resources.getString(R.string.settings_gps_batching_check_not_batched)
                    GpsScreenOffBatchingVerdict.GPS_PAUSED ->
                        resources.getString(R.string.settings_gps_batching_check_gps_paused)
                    GpsScreenOffBatchingVerdict.UNKNOWN ->
                        resources.getString(R.string.settings_gps_batching_check_unknown)
                }
        }
    return text
}

private fun GpsBatchingCheckFailure?.labelRes(): Int =
    when (this) {
        GpsBatchingCheckFailure.GPS_IN_USE -> R.string.settings_gps_batching_check_failed_gps_in_use
        GpsBatchingCheckFailure.NO_PERMISSION -> R.string.settings_gps_chip_failed_no_permission
        GpsBatchingCheckFailure.GPS_UNAVAILABLE -> R.string.settings_gps_chip_failed_gps_unavailable
        GpsBatchingCheckFailure.UNSUPPORTED_API -> R.string.settings_gps_batching_check_failed_unsupported
        GpsBatchingCheckFailure.POOR_SKY -> R.string.settings_gps_chip_failed_poor_sky
        GpsBatchingCheckFailure.SCREEN_STAYED_ON -> R.string.settings_gps_batching_check_failed_screen_stayed_on
        GpsBatchingCheckFailure.SCREEN_ON_EARLY -> R.string.settings_gps_batching_check_failed_screen_on_early
        GpsBatchingCheckFailure.CANCELLED, null -> R.string.settings_gps_chip_failed_cancelled
    }
