package com.glancemap.glancemapcompanionapp.map.weather

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
    /** The outlook is for the activity's route; otherwise for the middle of the map. */
    val onRoute: Boolean,
    val outlook: WeatherMapOutlook?,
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

/**
 * The weather in words over a time slider, at the bottom of the map. It stays when the coloured areas fade out up
 * close, so the weather is never only a colour.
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
    Surface(
        shape = RoundedCornerShape(24.dp),
        tonalElevation = 3.dp,
        shadowElevation = 4.dp,
        modifier =
            Modifier
                .align(Alignment.BottomCenter)
                .padding(end = endInset)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .then(if (toolbarVisible) Modifier else Modifier.navigationBarsPadding())
                .padding(start = 12.dp, end = 12.dp, bottom = barClearance.bottom + barBottomClearance + aboveBlendBar)
                .then(phoneMapGuardedBounds(PhoneMapGuardedControl.WEATHER))
                .onSizeChanged { visibleArea.weatherBarHeightPx = it.height }
                .testTag("weather-map-bar"),
    ) {
        Column(Modifier.padding(bottom = 6.dp)) {
            BarTitleRow(state, layer.actions)
            state.forecast?.let { BarSlider(state, it, layer.actions.onTimePicked) }
            // Under a panel only a strip of map is left, so the bar keeps to what changes.
            if (!visibleArea.panelBelow) BarFooter(state, layer.shapes)
        }
    }
}

@Composable
private fun BarTitleRow(
    state: WeatherMapBarState,
    actions: WeatherMapBarActions,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = barInset, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            weatherMapBarTitle(state),
            modifier = Modifier.weight(1f).testTag("weather-map-outlook"),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (state.loading) {
            Box(Modifier.size(BAR_BUTTON), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        } else {
            IconButton(actions.onRefresh, Modifier.size(BAR_BUTTON).testTag("weather-map-refresh")) {
                Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.weather_map_refresh))
            }
        }
        IconButton(actions.onClose, Modifier.size(BAR_BUTTON).testTag("weather-map-close")) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.weather_map_close))
        }
    }
}

private val BAR_BUTTON = 48.dp

@Composable
private fun BarSlider(
    state: WeatherMapBarState,
    forecast: WeatherMapForecast,
    onTimePicked: (Long) -> Unit,
) {
    val description = stringResource(R.string.weather_map_time)
    val time = weatherMapTimeText(state.epochSeconds, state.nowEpochSeconds, state.zone)
    val condition = state.condition?.let { stringResource(it.nameRes()) }
    val spoken = listOfNotNull(time, condition).joinToString(", ")
    Row(Modifier.padding(horizontal = barInset), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(time, style = MaterialTheme.typography.labelLarge)
        if (condition != null) {
            Text(
                condition,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Slider(
        value = (forecast.frameAt(state.epochSeconds) ?: 0).toFloat(),
        onValueChange = { onTimePicked(forecast.startEpochSeconds + it.roundToInt() * forecast.stepSeconds) },
        valueRange = 0f..(forecast.frameCount - 1).coerceAtLeast(1).toFloat(),
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = barInset)
                .height(32.dp)
                .testTag("weather-map-slider")
                .semantics {
                    contentDescription = description
                    stateDescription = spoken
                },
    )
}

@Composable
private fun BarFooter(
    state: WeatherMapBarState,
    shapes: WeatherMapShapes?,
) {
    val uriHandler = LocalUriHandler.current
    val kinds =
        shapes
            ?.shapes
            .orEmpty()
            .map(WeatherMapShape::kind)
            .distinct()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = barInset),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            weatherMapSourceText(state),
            modifier =
                Modifier
                    .weight(1f)
                    .clickable { runCatching { uriHandler.openUri("https://open-meteo.com/") } },
            style = MaterialTheme.typography.labelSmall,
            color = if (state.isOld) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        // Blue alone reads as rain; the other colours need a name.
        if (kinds.any { it != WeatherMapKind.RAIN }) kinds.forEach { BarKind(it) }
    }
}

@Composable
private fun BarKind(kind: WeatherMapKind) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(Color(kind.areaColor), CircleShape))
        Text(stringResource(kind.nameRes()), style = MaterialTheme.typography.labelSmall)
    }
}
