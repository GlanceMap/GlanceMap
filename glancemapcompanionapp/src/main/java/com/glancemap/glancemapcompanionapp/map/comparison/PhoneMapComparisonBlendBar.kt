package com.glancemap.glancemapcompanionapp.map.comparison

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
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.camera.LocalPhoneMapVisibleArea
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapGuardedControl
import com.glancemap.glancemapcompanionapp.map.gestures.phoneMapGuardedBounds
import com.glancemap.glancemapcompanionapp.map.layers.PhoneLayerRecentMapsEffect
import com.glancemap.glancemapcompanionapp.map.layers.asComparisonLayer
import com.glancemap.glancemapcompanionapp.map.layers.comparisonLayerLabel
import com.glancemap.glancemapcompanionapp.map.layers.styleLabel
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeConfig
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.tools.LocalMapToolPanelEndInset
import com.glancemap.glancemapcompanionapp.map.tools.LocalMapToolbarHeight
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.glancemapcompanionapp.map.tools.icon
import com.glancemap.glancemapcompanionapp.map.tools.mapToolBarClearance

/** What the on-map blend control shows for an active comparison. */
internal data class PhoneMapComparisonBlendState(
    val transparencyPercent: Float,
    val baseLabel: PhoneMapComparisonBlendLabel,
    val comparisonLabel: PhoneMapComparisonBlendLabel,
)

internal data class PhoneMapComparisonBlendLabel(
    val name: String,
    /** The style, theme or map kind shown under the slider. Empty keeps the row's height. */
    val detail: String,
)

/** Clearance above the bottom map controls (mode button, guidance and recording chips). */
private val blendBarBottomClearance = 64.dp

/** Left and right inset of the names, the slider and the details. */
private val blendBarInset = 16.dp
private val blendBarTonalElevation = 3.dp
private val blendBarShadowElevation = 4.dp

/**
 * A↔B blend slider floating over the map while two maps are compared, so the effect of each
 * drag is visible on the map. Left shows only the base (A), right only the comparison (B).
 * The card mirrors left to right and top to bottom: names above the slider, details below it.
 * Swap floats on its left and Close on its right, using the same actions as the Layers panel.
 */
@Composable
internal fun BoxScope.PhoneMapComparisonBlendBar(
    state: PhoneMapComparisonBlendState,
    toolbarVisible: Boolean,
    actions: PhoneMapComparisonBlendActions,
) {
    val barClearance = mapToolBarClearance(if (toolbarVisible) LocalMapToolbarHeight.current else 0.dp)
    // Beside a half-screen panel or bar, centred on the map they leave.
    val endInset = LocalMapToolPanelEndInset.current + barClearance.end
    val visibleArea = LocalPhoneMapVisibleArea.current
    DisposableEffect(visibleArea) { onDispose { visibleArea.blendBarHeightPx = 0 } }
    // The round buttons reserve a 48 dp touch target around their 40 dp circle, so 8 dp of
    // padding and a 4 dp gap look like the 12 dp margin and 8 dp gap used elsewhere on the map.
    Row(
        modifier =
            Modifier
                .align(Alignment.BottomCenter)
                .padding(end = endInset)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                // Full screen's bottom buttons clear the navigation bar, so the slider above them does too.
                .then(if (toolbarVisible) Modifier else Modifier.navigationBarsPadding())
                .padding(start = 8.dp, end = 8.dp, bottom = barClearance.bottom + blendBarBottomClearance)
                .then(phoneMapGuardedBounds(PhoneMapGuardedControl.COMPARISON))
                .onSizeChanged { visibleArea.blendBarHeightPx = it.height },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BlendBarRoundButton(
            Icons.Filled.SwapHoriz,
            stringResource(R.string.map_layer_swap),
            "layer-mix-swap",
            actions.onSwap,
        )
        BlendBarCard(state, actions.onTransparencyChanged, Modifier.weight(1f))
        BlendBarRoundButton(
            Icons.Filled.Close,
            stringResource(R.string.map_layer_clear),
            "layer-mix-close",
            actions.onClose,
        )
    }
}

@Composable
private fun BlendBarCard(
    state: PhoneMapComparisonBlendState,
    onTransparencyChanged: (Float) -> Unit,
    modifier: Modifier,
) {
    val description = stringResource(R.string.map_layer_mix)
    Surface(
        shape = RoundedCornerShape(24.dp),
        tonalElevation = blendBarTonalElevation,
        shadowElevation = blendBarShadowElevation,
        modifier = modifier.testTag("layer-comparison-mix"),
    ) {
        Column(Modifier.padding(vertical = 4.dp)) {
            BlendBarTextRow(state.baseLabel.name, state.comparisonLabel.name, MaterialTheme.colorScheme.onSurface)
            Slider(
                value = 100f - state.transparencyPercent,
                onValueChange = { onTransparencyChanged(100f - it) },
                valueRange = 0f..100f,
                steps = 99,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = blendBarInset)
                        .height(28.dp)
                        .semantics { contentDescription = description },
            )
            BlendBarTextRow(
                state.baseLabel.detail,
                state.comparisonLabel.detail,
                MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** What the blend bar can do: change the mix, swap A and B, or stop comparing. */
internal data class PhoneMapComparisonBlendActions(
    val onTransparencyChanged: (Float) -> Unit,
    val onSwap: () -> Unit,
    val onClose: () -> Unit,
)

/** A's text against the left inset and B's against the right, each with half of the row. */
@Composable
private fun BlendBarTextRow(
    baseText: String,
    comparisonText: String,
    color: Color,
) {
    val style = MaterialTheme.typography.labelSmall.copy(lineHeight = 14.sp)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = blendBarInset),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(baseText to TextAlign.Start, comparisonText to TextAlign.End).forEach { (text, textAlign) ->
            Text(
                text,
                modifier = Modifier.weight(1f),
                color = color,
                style = style,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = textAlign,
            )
        }
    }
}

/** Opaque like the card, so it stays readable over any map. */
@Composable
private fun BlendBarRoundButton(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        tonalElevation = blendBarTonalElevation,
        shadowElevation = blendBarShadowElevation,
        modifier =
            Modifier
                .testTag(tag)
                .semantics { role = Role.Button }
                .minimumInteractiveComponentSize()
                .size(40.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(22.dp))
        }
    }
}

/**
 * Ends the comparison like the Layers panel's clear button: B is removed, a pending offline
 * validation is invalidated, and the last blend value is kept.
 */
internal fun PhoneMapComparisonState.closed(): PhoneMapComparisonState =
    copy(
        layer = null,
        validationRequestGeneration = validationRequestGeneration + 1L,
        selectionGeneration = selectionGeneration + 1L,
    )

/** Map-screen inputs for the blend bar, gathered so the large map screen passes one value. */
internal data class PhoneMapComparisonBlendInput(
    val base: PhoneMapComparisonLayer,
    val comparison: PhoneMapComparisonState,
    val baseTheme: PhoneOfflineThemeConfig,
    val comparisonTheme: PhoneOfflineThemeConfig,
)

internal data class PhoneMap2DComparisonOverlayInputs(
    val selectedOnlineSource: PhoneOnlineMapSource,
    val baseTheme: PhoneOfflineThemeConfig,
    val toolbarVisible: Boolean,
    val routeBuilderVisible: Boolean,
)

@Composable
internal fun BoxScope.PhoneMap2DComparisonOverlay(
    ui: MutableState<PhoneMapUiState>,
    comparisonTheme: State<PhoneOfflineThemeConfig>,
    inputs: PhoneMap2DComparisonOverlayInputs,
) {
    val comparisonBase = ui.value.source.asComparisonLayer(inputs.selectedOnlineSource)
    PhoneLayerRecentMapsEffect(comparisonBase, ui.value.comparison.layer)
    // No map (a null base) never has a comparison layer, so it never has a blend bar.
    if (!inputs.routeBuilderVisible && comparisonBase != null) {
        PhoneMapComparisonBlendOverlay(
            PhoneMapComparisonBlendInput(
                base = comparisonBase,
                comparison = ui.value.comparison,
                baseTheme = inputs.baseTheme,
                comparisonTheme = comparisonTheme.value,
            ),
            toolbarVisible = inputs.toolbarVisible,
            onComparisonChange = { change ->
                ui.value = ui.value.copy(comparison = ui.value.comparison.change())
            },
        )
    }
}

/** Shows the blend bar while a comparison layer is active. */
@Composable
internal fun BoxScope.PhoneMapComparisonBlendOverlay(
    input: PhoneMapComparisonBlendInput,
    toolbarVisible: Boolean,
    onComparisonChange: (PhoneMapComparisonState.() -> PhoneMapComparisonState) -> Unit,
) {
    val layer = input.comparison.layer ?: return
    // Two themes of one offline map are told apart by theme, everything else by map name.
    val sameMap = layer is PhoneMapComparisonLayer.Offline && !layer.map.isMbtiles && layer == input.base
    PhoneMapComparisonBlendBar(
        state =
            PhoneMapComparisonBlendState(
                transparencyPercent = input.comparison.transparencyPercent,
                baseLabel = comparisonBlendLabel(input.base, input.baseTheme, sameMap),
                comparisonLabel = comparisonBlendLabel(layer, input.comparisonTheme, sameMap),
            ),
        toolbarVisible = toolbarVisible,
        actions =
            PhoneMapComparisonBlendActions(
                onTransparencyChanged = { percent -> onComparisonChange { withTransparency(percent) } },
                onSwap = { onComparisonChange { copy(swapRequested = true) } },
                onClose = { onComparisonChange { closed() } },
            ),
    )
}

@Composable
private fun comparisonBlendLabel(
    layer: PhoneMapComparisonLayer,
    themeConfig: PhoneOfflineThemeConfig,
    sameMap: Boolean,
): PhoneMapComparisonBlendLabel {
    val resources = LocalResources.current
    if (layer is PhoneMapComparisonLayer.Online) {
        return PhoneMapComparisonBlendLabel(comparisonLayerLabel(layer), stringResource(R.string.map_layer_online))
    }
    return if (layer is PhoneMapComparisonLayer.Offline && layer.map.isMbtiles) {
        PhoneMapComparisonBlendLabel(comparisonLayerLabel(layer), stringResource(R.string.map_layer_group_offline))
    } else {
        val theme = PhoneOfflineThemeCatalog.themeFor(themeConfig.themeId)
        if (sameMap) {
            PhoneMapComparisonBlendLabel(
                theme.label,
                theme.styleLabel(themeConfig.styleId, resources::getString).orEmpty(),
            )
        } else {
            PhoneMapComparisonBlendLabel(comparisonLayerLabel(layer), theme.label)
        }
    }
}
