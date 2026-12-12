package com.glancemap.glancemapwearos.presentation.features.navigate

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.glancemap.glancemapwearos.R
import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
import com.glancemap.glancemapwearos.presentation.ui.cappedFontScale
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

// Stateless Compose renderer: its direct UI inputs preserve the visible clock, status, and gestures.
@Suppress("CyclomaticComplexMethod", "FunctionNaming", "LongMethod", "LongParameterList")
@Composable
internal fun CenteredNavigateTimeChip(
    visible: Boolean,
    showTime: Boolean,
    isScreenInteractive: Boolean,
    timeFormat: String,
    recordingActive: Boolean,
    recordingPaused: Boolean,
    recordingSaving: Boolean,
    guidanceActive: Boolean,
    guidanceSessionActive: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onWidthChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    DisposableEffect(Unit) {
        onDispose { onWidthChanged(0) }
    }
    val context = LocalContext.current
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val clockUpdatesActive =
        shouldRunNavigateTimeChipClock(
            visible = visible,
            isScreenInteractive = isScreenInteractive,
            showTime = showTime,
        )
    LaunchedEffect(clockUpdatesActive) {
        if (!clockUpdatesActive) return@LaunchedEffect
        nowMillis = System.currentTimeMillis()
        while (isActive) {
            delay(1_000L)
            nowMillis = System.currentTimeMillis()
        }
    }
    val label =
        when {
            showTime -> formatNavigateClockTime(nowMillis, timeFormat)
            recordingSaving -> "SAVE"
            recordingPaused -> "PAUSE"
            recordingActive -> stringResource(R.string.common_rec)
            else -> ""
        }
    val accentColor =
        when {
            recordingSaving || recordingPaused -> Color(0xFFFFB74D)
            recordingActive -> Color(0xFFFF1744)
            guidanceActive -> MaterialTheme.colorScheme.primary
            else -> Color.White.copy(alpha = 0.82f)
        }
    val baseModifier =
        modifier
            .padding(top = 4.dp)
            .width(128.dp)
            .height(48.dp)
    val tapEnabled =
        shouldEnableNavigateTimeChipTap(
            recordingActive = recordingActive,
            guidanceSessionActive = guidanceSessionActive,
        )
    Box(
        modifier =
            if (tapEnabled) {
                baseModifier.pointerInput(onTap, onLongPress, recordingActive) {
                    detectTapGestures(
                        onPress = {
                            DebugTelemetry.log(
                                "TraceRecording",
                                "event=time_chip_touch_down x=${it.x.toInt()} y=${it.y.toInt()}",
                            )
                            tryAwaitRelease()
                        },
                        onTap = {
                            DebugTelemetry.log("TraceRecording", "event=time_chip_touch_up action=tap")
                            onTap()
                        },
                        onLongPress =
                            if (recordingActive) {
                                {
                                    DebugTelemetry.log(
                                        "TraceRecording",
                                        "event=time_chip_touch_up action=long_press",
                                    )
                                    onLongPress()
                                }
                            } else {
                                null
                            },
                    )
                }
            } else {
                baseModifier
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        if (label.isBlank()) {
            Box(
                modifier =
                    Modifier
                        .padding(top = 12.dp)
                        .onSizeChanged { onWidthChanged(it.width) }
                        .size(4.dp)
                        .background(accentColor, CircleShape),
            )
        } else {
            Box(
                modifier =
                    Modifier
                        .height(20.dp)
                        .onSizeChanged { onWidthChanged(it.width) }
                        .background(Color.Black.copy(alpha = 0.74f), RoundedCornerShape(percent = 50))
                        .border(1.dp, accentColor.copy(alpha = 0.96f), RoundedCornerShape(percent = 50))
                        .padding(start = if (recordingActive) 7.dp else 9.dp, end = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                cappedFontScale(maxFontScale = 1f) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (recordingActive) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(4.dp)
                                        .background(accentColor, CircleShape),
                            )
                        }
                        Text(
                            text = label,
                            modifier = Modifier.padding(start = if (recordingActive) 5.dp else 0.dp),
                            style =
                                MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 15.sp,
                                ),
                            color = Color.White,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

internal fun shouldRunNavigateTimeChipClock(
    visible: Boolean,
    isScreenInteractive: Boolean,
    showTime: Boolean,
): Boolean = visible && isScreenInteractive && showTime

internal fun shouldEnableNavigateTimeChipTap(
    recordingActive: Boolean,
    guidanceSessionActive: Boolean,
): Boolean = recordingActive || guidanceSessionActive
