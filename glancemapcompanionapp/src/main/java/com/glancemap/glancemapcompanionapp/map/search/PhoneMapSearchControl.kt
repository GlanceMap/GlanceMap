package com.glancemap.glancemapcompanionapp.map.search

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.controls.PHONE_MAP_SCALE_TARGET_RATIO
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapScaleIndicator
import com.glancemap.glancemapcompanionapp.map.controls.calculatePhoneMapScaleIndicator
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapGuardedControl
import com.glancemap.glancemapcompanionapp.map.gestures.phoneMapGuardedBounds
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot

@Composable
internal fun PhoneMapSearchControl(
    presentation: PhoneMapSearchControlState,
    actions: PhoneMapSearchActions,
    modifier: Modifier = Modifier,
) {
    val state = presentation.search
    val expanded = presentation.expanded
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var inputFocused by remember { mutableStateOf(false) }
    LaunchedEffect(expanded) {
        if (expanded) {
            focusRequester.requestFocus()
            keyboard?.show()
        } else if (inputFocused) {
            focusManager.clearFocus()
            keyboard?.hide()
        }
    }
    val search: () -> Unit = {
        if (expanded && state.query.trim().length >= 2) {
            keyboard?.hide()
            focusManager.clearFocus()
            // A search started while typing is already running for this text.
            if (!state.loading) actions.onSearch()
        } else {
            actions.onFocus()
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
    BoxWithConstraints(modifier = modifier) {
        val availableWidth = maxWidth
        if (expanded) {
            PhoneMapSearchInput(
                state = state,
                actions = actions,
                onSearch = search,
                inputModifier =
                    Modifier.focusRequester(focusRequester).onFocusChanged {
                        inputFocused = it.isFocused
                        if (it.isFocused) actions.onFocus()
                    },
                scaleContent = {
                    PhoneMapSearchScale(
                        presentation.camera,
                        presentation.isMetric,
                        availableWidth,
                        MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                },
            )
        } else {
            PhoneMapCollapsedSearch(presentation, actions.onFocus, availableWidth)
        }
    }
}

/** Collapsed, the search is a loupe shaped like the menu button, with the scale beside it. */
@Composable
private fun PhoneMapCollapsedSearch(
    presentation: PhoneMapSearchControlState,
    onOpen: () -> Unit,
    availableWidth: Dp,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalIconButton(
            onClick = onOpen,
            modifier = phoneMapGuardedBounds(PhoneMapGuardedControl.SEARCH).testTag("map-search-open"),
        ) {
            Icon(Icons.Filled.Search, stringResource(R.string.map_search_action))
        }
        PhoneMapSearchScale(presentation.camera, presentation.isMetric, availableWidth, Color.Black, haloed = true)
    }
}

@Composable
private fun PhoneMapSearchInput(
    state: PhoneMapSearchUiState,
    actions: PhoneMapSearchActions,
    onSearch: () -> Unit,
    inputModifier: Modifier,
    scaleContent: @Composable () -> Unit,
) {
    val hint = stringResource(R.string.map_search_hint)
    val contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        // The loupe button keeps a larger touch area around it; with the same room the bar opens in line with it.
        modifier =
            Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .heightIn(min = PHONE_MAP_SEARCH_BAR_HEIGHT),
    ) {
        Row(
            modifier = Modifier.padding(start = 4.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = onSearch, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Filled.Search, stringResource(R.string.map_search_action), Modifier.size(18.dp))
            }
            BasicTextField(
                value = state.query,
                onValueChange = actions.onQueryChanged,
                modifier =
                    inputModifier
                        .weight(1f)
                        .heightIn(min = PHONE_MAP_SEARCH_BAR_HEIGHT)
                        .testTag("map-search-input")
                        .semantics { contentDescription = hint },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(color = contentColor),
                cursorBrush = SolidColor(contentColor),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                decorationBox = { input ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (state.query.isEmpty()) {
                            Text(
                                hint,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        input()
                    }
                },
            )
            scaleContent()
        }
    }
}

@Composable
private fun PhoneMapSearchScale(
    camera: () -> PhoneMapCameraSnapshot,
    isMetric: Boolean,
    availableWidth: Dp,
    color: Color,
    haloed: Boolean = false,
) {
    val scaleBudget = (availableWidth * 0.34f).coerceAtMost(80.dp)
    // Keep the scale tied to physical pixels even while the adjacent input is being edited.
    val scaleViewport = scaleBudget / PHONE_MAP_SCALE_TARGET_RATIO.toFloat()
    val scaleViewportPx = with(LocalDensity.current) { scaleViewport.toPx().toDouble() }
    val metersPerPixel = camera().groundResolutionMetersPerPixel
    val indicator =
        remember(metersPerPixel, scaleViewportPx, isMetric) {
            metersPerPixel?.let {
                calculatePhoneMapScaleIndicator(it, scaleViewportPx, isMetric)
            }
        }
    indicator?.let {
        Box(modifier = Modifier.width(scaleBudget), contentAlignment = Alignment.CenterEnd) {
            PhoneMapSearchScaleBar(it, scaleViewport * it.widthRatio, color, haloed)
        }
    }
}

@Composable
private fun PhoneMapSearchScaleBar(
    indicator: PhoneMapScaleIndicator,
    width: Dp,
    color: Color,
    haloed: Boolean,
) {
    // Without the search background, a light halo keeps the black scale legible over dark terrain.
    val halo = Color.White.takeIf { haloed }
    Column(horizontalAlignment = Alignment.End) {
        Text(
            indicator.label,
            color = color,
            style =
                MaterialTheme.typography.labelSmall.let { style ->
                    if (halo != null) style.copy(shadow = Shadow(color = halo, blurRadius = 4f)) else style
                },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Canvas(modifier = Modifier.width(width).height(8.dp).testTag("map-search-scale-bar")) {
            val stroke = 1.5.dp.toPx()
            halo?.let { drawPhoneMapScaleBar(it, stroke * 3f) }
            drawPhoneMapScaleBar(color, stroke)
        }
    }
}

private fun DrawScope.drawPhoneMapScaleBar(
    color: Color,
    stroke: Float,
) {
    val centerY = size.height / 2f
    val edge = 1.5.dp.toPx() / 2f
    drawLine(color, Offset(0f, centerY), Offset(size.width, centerY), strokeWidth = stroke)
    drawLine(color, Offset(edge, 0f), Offset(edge, size.height), strokeWidth = stroke)
    drawLine(color, Offset(size.width - edge, 0f), Offset(size.width - edge, size.height), strokeWidth = stroke)
}

/** Matches the menu button, so the search sits on the same line as the menu and compass. */
private val PHONE_MAP_SEARCH_BAR_HEIGHT = 40.dp
