package com.glancemap.glancemapcompanionapp.map.recording

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.glancemap.trailcore.recording.RecordingSettings
import kotlin.math.roundToInt

/** Screen-on choices in slider order: 1 s … 120 s, then Off at the far end. */
internal val phoneRecordingScreenOnIntervalOptions: List<Int>
    get() =
        RecordingSettings.recordingGpsFixedIntervalSecondsOptions +
            RecordingSettings.RECORDING_SAMPLE_INTERVAL_DISABLED_SECONDS

/** Screen-off choices in slider order: Same as screen on, 1 s … 120 s, then Off. */
internal val phoneRecordingScreenOffIntervalOptions: List<Int>
    get() = listOf(RecordingSettings.GPS_INTERVAL_SAME_AS_SCREEN_ON_SECONDS) + phoneRecordingScreenOnIntervalOptions

/** Slider position for [seconds]; an unknown value starts at the first option. */
internal fun phoneRecordingIntervalIndex(
    options: List<Int>,
    seconds: Int,
): Int = options.indexOf(seconds).coerceAtLeast(0)

/** What one interval slider shows: its title, the saved value and the allowed values in order. */
internal data class PhoneRecordingIntervalSliderSpec(
    val title: String,
    val seconds: Int,
    val options: List<Int>,
    val testTag: String,
)

/**
 * A labelled slider over the allowed GPS fix intervals. The value follows the thumb while
 * dragging and is saved once, when the drag ends.
 */
@Composable
internal fun PhoneRecordingIntervalSlider(
    spec: PhoneRecordingIntervalSliderSpec,
    enabled: Boolean,
    onChange: (Int) -> Unit,
) {
    val title = spec.title
    val seconds = spec.seconds
    val options = spec.options
    val context = LocalContext.current
    var dragIndex by remember(seconds, options) { mutableIntStateOf(phoneRecordingIntervalIndex(options, seconds)) }
    val shown = intervalLabel(context, options[dragIndex])
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(shown, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = dragIndex.toFloat(),
            onValueChange = { dragIndex = it.roundToInt().coerceIn(options.indices) },
            onValueChangeFinished = {
                val selected = options[dragIndex]
                if (selected != seconds) onChange(selected)
            },
            valueRange = 0f..options.lastIndex.toFloat(),
            steps = (options.size - 2).coerceAtLeast(0),
            enabled = enabled,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .testTag(spec.testTag)
                    .semantics {
                        contentDescription = title
                        stateDescription = shown
                    },
        )
    }
}
