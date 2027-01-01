package com.glancemap.glancemapcompanionapp.map.weather

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.camera.LocalPhoneMapVisibleArea
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapGuardedControl
import com.glancemap.glancemapcompanionapp.map.gestures.phoneMapGuardedBounds
import com.glancemap.glancemapcompanionapp.map.tools.LocalMapToolPanelEndInset
import com.glancemap.glancemapcompanionapp.map.tools.LocalMapToolbarHeight
import com.glancemap.glancemapcompanionapp.map.tools.mapToolBarClearance
import java.time.ZoneId
import kotlin.math.roundToInt

/** What the time bar shows for the weather on the map. */
internal data class WeatherMapBarState(
    /** The moment drawn on the map. */
    val epochSeconds: Long,
    /** The weather then, where the hiker plans to be or in the middle of the map. */
    val condition: WeatherMapCondition?,
    val forecast: WeatherMapForecast?,
    val loading: Boolean,
    val failure: WeatherMapFailure?,
    /** The map was moved off the loaded forecast. */
    val outsideArea: Boolean,
    val nowEpochSeconds: Long,
    val zone: ZoneId,
)

internal data class WeatherMapBarActions(
    val onTimePicked: (Long) -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onClose: () -> Unit = {},
)

/** Clearance above the bottom map controls, as for the map comparison slider. */
private val barBottomClearance = 64.dp
private val barGap = 8.dp
private val barInset = 16.dp
private val barTonalElevation = 3.dp
private val barShadowElevation = 4.dp
private val barButtonSize = 40.dp
private val barSliderHeight = 28.dp
private val barTextPadding = 4.dp
private val barLineHeight = 14.sp

/** Just under the button's circle, inside its 48 dp touch target's column. */
private val barUpdatedTop = 45.dp

/**
 * The weather in words over a time slider, at the bottom of the map. It stays when the coloured areas fade out up
 * close, so the weather is never only a colour. It looks like the map comparison slider, which it sits above when both
 * are on: a small card with a line above and a line below the slider, between two round buttons. The card keeps one
 * height, whatever the weather and also without a forecast.
 */
@Composable
internal fun BoxScope.WeatherMapTimeBar(
    layer: WeatherMapLayer,
    toolbarVisible: Boolean,
) {
    val state = layer.bar ?: return
    val visibleArea = LocalPhoneMapVisibleArea.current
    val barClearance = mapToolBarClearance(if (toolbarVisible) LocalMapToolbarHeight.current else 0.dp)
    // Beside a half-screen panel or bar, centred on the map they leave.
    val endInset = LocalMapToolPanelEndInset.current + barClearance.end
    val blendBar = with(LocalDensity.current) { visibleArea.blendBarHeightPx.toDp() }
    val aboveBlendBar = if (visibleArea.blendBarHeightPx > 0) blendBar + barGap else 0.dp
    DisposableEffect(visibleArea) { onDispose { visibleArea.weatherBarHeightPx = 0 } }
    // The round buttons reserve a 48 dp touch target around their 40 dp circle, as on the comparison slider.
    Row(
        modifier =
            Modifier
                .align(Alignment.BottomCenter)
                .padding(end = endInset)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .then(if (toolbarVisible) Modifier else Modifier.navigationBarsPadding())
                .padding(start = 8.dp, end = 8.dp, bottom = barClearance.bottom + barBottomClearance + aboveBlendBar)
                .then(phoneMapGuardedBounds(PhoneMapGuardedControl.WEATHER))
                .onSizeChanged { visibleArea.weatherBarHeightPx = it.height }
                .testTag("weather-map-bar"),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            BarRoundButton(
                icon = Icons.Filled.Refresh,
                label = stringResource(R.string.weather_map_refresh),
                tag = "weather-map-refresh",
                busy = state.loading,
                onClick = layer.actions.onRefresh,
            )
            state.forecast?.let { BarUpdated(it, state) }
        }
        BarCard(state, layer, Modifier.weight(1f))
        BarRoundButton(
            icon = Icons.Filled.Close,
            label = stringResource(R.string.weather_map_close),
            tag = "weather-map-close",
            onClick = layer.actions.onClose,
        )
    }
}

@Composable
private fun BarCard(
    state: WeatherMapBarState,
    layer: WeatherMapLayer,
    modifier: Modifier,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        tonalElevation = barTonalElevation,
        shadowElevation = barShadowElevation,
        modifier = modifier,
    ) {
        // Without a forecast only a sentence is left, in a card as high as with one.
        val twoLines = with(LocalDensity.current) { barLineHeight.toDp() } * 2
        Column(
            Modifier
                .heightIn(min = twoLines + barSliderHeight + barTextPadding * 2)
                .padding(horizontal = barInset, vertical = barTextPadding),
            verticalArrangement = Arrangement.Center,
        ) {
            BarTitle(state)
            state.forecast?.let { forecast ->
                BarSlider(state, forecast, layer.actions.onTimePicked)
                BarLegend()
            }
        }
    }
}

@Composable
private fun barTextStyle(): TextStyle = MaterialTheme.typography.labelSmall.copy(lineHeight = barLineHeight)

/** The picked time with its weather and how much falls, which is never cut; or why there is no weather. */
@Composable
private fun BarTitle(state: WeatherMapBarState) {
    Row {
        Text(
            weatherMapBarTitle(state),
            modifier = Modifier.weight(1f, fill = false).testTag("weather-map-title"),
            style = barTextStyle(),
            maxLines = if (state.forecast == null) 3 else 1,
            overflow = TextOverflow.Ellipsis,
        )
        val amount = state.condition?.amountText().takeIf { !state.outsideArea }
        if (amount != null) {
            Text(" · $amount", Modifier.testTag("weather-map-amount"), style = barTextStyle(), maxLines = 1)
        }
    }
}

@Composable
private fun BarSlider(
    state: WeatherMapBarState,
    forecast: WeatherMapForecast,
    onTimePicked: (Long) -> Unit,
) {
    val description = stringResource(R.string.weather_map_time)
    val picked = weatherMapPickedText(state, separator = ", ")
    val spoken = listOfNotNull(picked, state.condition?.amountText()).joinToString()
    Slider(
        value = (forecast.frameAt(state.epochSeconds) ?: 0).toFloat(),
        onValueChange = { onTimePicked(forecast.startEpochSeconds + it.roundToInt() * forecast.stepSeconds) },
        valueRange = 0f..(forecast.frameCount - 1).coerceAtLeast(1).toFloat(),
        modifier =
            Modifier
                .fillMaxWidth()
                .height(barSliderHeight)
                .testTag("weather-map-slider")
                .semantics {
                    contentDescription = description
                    stateDescription = spoken
                },
    )
}

/** Names every colour the map can show, also while it is dry, so the bar keeps its height. */
@Composable
private fun BarLegend() {
    Row(Modifier.testTag("weather-map-legend"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WeatherMapKind.entries.forEach { BarKind(it) }
    }
}

/** When the forecast was made, just under the refresh button; in the error colour once it is old. */
@Composable
private fun BoxScope.BarUpdated(
    forecast: WeatherMapForecast,
    state: WeatherMapBarState,
) {
    val time = weatherMapUpdatedText(forecast, state)
    val description = stringResource(R.string.weather_map_updated, time)
    Surface(
        shape = CircleShape,
        tonalElevation = barTonalElevation,
        modifier =
            Modifier
                .align(Alignment.TopCenter)
                .offset(y = barUpdatedTop)
                // A weekday before the time may be wider than the button.
                .wrapContentWidth(unbounded = true)
                .testTag("weather-map-updated")
                .clearAndSetSemantics { contentDescription = description },
    ) {
        Text(
            time,
            modifier = Modifier.padding(horizontal = 4.dp),
            color = if (state.isOld) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            style = barTextStyle(),
            maxLines = 1,
        )
    }
}

@Composable
private fun BarKind(kind: WeatherMapKind) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(Color(kind.areaColor), CircleShape))
        Text(stringResource(kind.nameRes()), style = barTextStyle(), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Opaque like the card, so it stays readable over any map. While [busy] it shows progress and takes no taps. */
@Composable
private fun BarRoundButton(
    icon: ImageVector,
    label: String,
    tag: String,
    busy: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = !busy,
        shape = CircleShape,
        tonalElevation = barTonalElevation,
        shadowElevation = barShadowElevation,
        modifier =
            Modifier
                .testTag(tag)
                .semantics { role = Role.Button }
                .minimumInteractiveComponentSize()
                .size(barButtonSize),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (busy) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Icon(icon, contentDescription = label, modifier = Modifier.size(22.dp))
            }
        }
    }
}
