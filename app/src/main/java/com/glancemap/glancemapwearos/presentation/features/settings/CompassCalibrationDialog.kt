@file:Suppress("FunctionNaming")

package com.glancemap.glancemapwearos.presentation.features.settings

import android.os.SystemClock
import android.os.VibrationEffect
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.glancemap.glancemapwearos.R
import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
import com.glancemap.glancemapwearos.domain.sensors.MagneticCalibrationState
import com.glancemap.glancemapwearos.presentation.ui.KeepScreenOnEffect
import com.glancemap.glancemapwearos.presentation.ui.WearActionButtonRole
import com.glancemap.glancemapwearos.presentation.ui.WearActionDialog
import com.glancemap.glancemapwearos.presentation.ui.WearActionDialogButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Shows the wrist movement that lets the watch calibrate its magnetic sensor, with a countdown and the result. The app
 * only watches: the watch's own system does the calibration, and the heading is never reset or changed from here.
 *
 * Success turns the whole dialog green until Done is tapped, or for ten seconds. As a hint on the map it also closes by
 * itself without success, and offers to stay away for good.
 */
@Composable
internal fun CompassCalibrationDialog(
    calibration: StateFlow<MagneticCalibrationState>,
    isHint: Boolean,
    onClose: () -> Unit,
    onNeverShowAgain: () -> Unit = {},
) {
    var attempt by remember { mutableIntStateOf(0) }
    var elapsedMs by remember(attempt) { mutableLongStateOf(0L) }
    var phase by remember(attempt) { mutableStateOf(CompassCalibrationPhase.MOVE) }

    LaunchedEffect(attempt) {
        val startedAtMs = SystemClock.elapsedRealtime()
        while (phase != CompassCalibrationPhase.CALIBRATED) {
            elapsedMs = SystemClock.elapsedRealtime() - startedAtMs
            phase = compassCalibrationPhase(calibration.value, elapsedMs, if (isHint) 0L else SETTINGS_MINIMUM_MOVE_MS)
            delay(STATE_POLL_MS)
        }
    }
    CompassCalibrationPhaseEffect(phase, isHint, onClose)
    if (phase != CompassCalibrationPhase.NOT_YET) KeepScreenOnEffect()
    val succeeded = phase == CompassCalibrationPhase.CALIBRATED

    WearActionDialog(
        visible = true,
        title =
            stringResource(
                when (phase) {
                    CompassCalibrationPhase.MOVE -> R.string.compass_calibration_move_title
                    CompassCalibrationPhase.CALIBRATED -> R.string.compass_calibration_success_title
                    CompassCalibrationPhase.NOT_YET -> R.string.compass_calibration_not_yet_title
                },
            ),
        onDismissRequest = onClose,
        buttons =
            compassCalibrationButtons(
                phase = phase,
                isHint = isHint,
                onTryAgain = { attempt += 1 },
                onClose = onClose,
                onNeverShowAgain = onNeverShowAgain,
            ),
        backgroundColor = if (succeeded) SUCCESS_BACKGROUND else Color.Black,
        // Done is in view at once, also on a small watch.
        pinPrimaryButton = succeeded,
    ) {
        when (phase) {
            CompassCalibrationPhase.MOVE -> {
                WristMovementAnimation()
                CalibrationText(stringResource(R.string.compass_calibration_move_message))
                Text(
                    text = stringResource(R.string.gps_short_interval_seconds, calibrationSecondsLeft(elapsedMs)),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            CompassCalibrationPhase.CALIBRATED ->
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(56.dp),
                )
            CompassCalibrationPhase.NOT_YET ->
                CalibrationText(stringResource(R.string.compass_calibration_not_yet_message))
        }
    }
}

@Composable
private fun CalibrationText(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
}

/** Vibrates when the result is known, then closes what the user no longer needs to answer. */
@Composable
private fun CompassCalibrationPhaseEffect(
    phase: CompassCalibrationPhase,
    isHint: Boolean,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val vibrator = remember(context) { vibratorFrom(context) }
    val currentOnClose by rememberUpdatedState(onClose)
    LaunchedEffect(phase) {
        if (DebugTelemetry.isEnabled()) {
            DebugTelemetry.log("CalibrationTelemetry", "google_fused calibration phase=${phase.name} hint=$isHint")
        }
        if (phase == CompassCalibrationPhase.MOVE) return@LaunchedEffect
        val succeeded = phase == CompassCalibrationPhase.CALIBRATED
        vibrator?.vibrate(
            if (succeeded) {
                VibrationEffect.createWaveform(SUCCESS_HAPTIC_TIMINGS_MS, NO_HAPTIC_REPEAT)
            } else {
                VibrationEffect.createOneShot(NOT_YET_HAPTIC_MS, VibrationEffect.DEFAULT_AMPLITUDE)
            },
        )
        if (succeeded || isHint) {
            delay(if (succeeded) SUCCESS_VISIBLE_MS else NOT_YET_HINT_VISIBLE_MS)
            currentOnClose()
        }
    }
}

@Composable
private fun compassCalibrationButtons(
    phase: CompassCalibrationPhase,
    isHint: Boolean,
    onTryAgain: () -> Unit,
    onClose: () -> Unit,
    onNeverShowAgain: () -> Unit,
): List<WearActionDialogButton> {
    if (phase == CompassCalibrationPhase.CALIBRATED) {
        return listOf(WearActionDialogButton(text = stringResource(R.string.common_done), onClick = onClose))
    }
    val tryAgain = WearActionDialogButton(text = stringResource(R.string.settings_try_again), onClick = onTryAgain)
    val close =
        WearActionDialogButton(
            text = stringResource(R.string.common_close),
            onClick = onClose,
            role = WearActionButtonRole.Secondary,
        )
    val neverAgain =
        WearActionDialogButton(
            text = stringResource(R.string.navigation_missing_map_never_again),
            onClick = onNeverShowAgain,
            role = WearActionButtonRole.Secondary,
        )
    return listOfNotNull(
        tryAgain.takeIf { phase == CompassCalibrationPhase.NOT_YET },
        close,
        neverAgain.takeIf { isHint },
    )
}

/** A forearm with a watch that follows a figure of eight and rolls, as the wrist should. */
@Composable
private fun WristMovementAnimation() {
    val transition = rememberInfiniteTransition(label = "compass-calibration")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = FULL_TURN_RAD,
        animationSpec = infiniteRepeatable(tween(MOVEMENT_PERIOD_MS, easing = LinearEasing)),
        label = "wrist-position",
    )
    val trackColor = MaterialTheme.colorScheme.outline
    val armColor = MaterialTheme.colorScheme.onSurfaceVariant
    val watchColor = MaterialTheme.colorScheme.primary
    Canvas(modifier = Modifier.size(width = 136.dp, height = 60.dp)) {
        drawPoints(
            points = List(TRACK_POINTS + 1) { figureEightPoint(FULL_TURN_RAD * it / TRACK_POINTS) },
            pointMode = PointMode.Polygon,
            color = trackColor,
            strokeWidth = 2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
        )
        val wrist = figureEightPoint(angle)
        rotate(degrees = WRIST_ROLL_DEG * cos(angle), pivot = wrist) {
            val halfArm = Offset(30.dp.toPx(), 0f)
            drawLine(armColor, wrist - halfArm, wrist + halfArm, strokeWidth = 13.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(Color.Black, radius = 11.dp.toPx(), center = wrist)
            drawCircle(watchColor, radius = 9.dp.toPx(), center = wrist)
        }
    }
}

private fun DrawScope.figureEightPoint(angle: Float): Offset {
    val fromCenter = Offset(x = 32.dp.toPx() * sin(angle), y = 17.dp.toPx() * sin(2 * angle))
    return center + fromCenter
}

private const val STATE_POLL_MS = 100L
private const val SUCCESS_VISIBLE_MS = 10_000L
private const val NOT_YET_HINT_VISIBLE_MS = 10_000L
private const val NOT_YET_HAPTIC_MS = 45L
private const val NO_HAPTIC_REPEAT = -1
private const val MOVEMENT_PERIOD_MS = 3_500
private const val WRIST_ROLL_DEG = 25f
private const val TRACK_POINTS = 48
private const val FULL_TURN_RAD = (2 * PI).toFloat()

/** Two clear pulses: the wrist is still moving when the result comes. */
private val SUCCESS_HAPTIC_TIMINGS_MS = longArrayOf(0L, 120L, 100L, 120L)
private val SUCCESS_BACKGROUND = Color(0xFF1B6B36)
