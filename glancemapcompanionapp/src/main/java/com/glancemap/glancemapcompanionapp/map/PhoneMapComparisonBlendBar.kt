package com.glancemap.glancemapcompanionapp.map

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glancemap.glancemapcompanionapp.R

/** What the on-map blend control shows for an active comparison. */
internal data class PhoneMapComparisonBlendState(
    val transparencyPercent: Float,
    val baseLabel: PhoneMapComparisonBlendLabel,
    val comparisonLabel: PhoneMapComparisonBlendLabel,
)

internal data class PhoneMapComparisonBlendLabel(
    val name: String,
    val style: String? = null,
)

/** Clearance above the bottom map controls (mode button, guidance and recording chips). */
private val blendBarBottomClearance = 64.dp

/**
 * A↔B blend slider floating over the map while two maps are compared, so the effect of each
 * drag is visible on the map. Left shows only the base (A), right only the comparison (B).
 * Swap is centered above the slider and Close is centered below it, using the same actions
 * as the Layers panel.
 */
@Composable
internal fun BoxScope.phoneMapComparisonBlendBar(
    state: PhoneMapComparisonBlendState,
    toolbarVisible: Boolean,
    actions: PhoneMapComparisonBlendActions,
) {
    val onTransparencyChanged = actions.onTransparencyChanged
    val toolbarHeight = if (toolbarVisible) LocalMapToolbarHeight.current else 0.dp
    val description = stringResource(R.string.map_layer_mix)
    Surface(
        shape = RoundedCornerShape(24.dp),
        tonalElevation = 3.dp,
        shadowElevation = 4.dp,
        modifier =
            Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = toolbarHeight + blendBarBottomClearance)
                .testTag("layer-comparison-mix"),
    ) {
        Column(Modifier.padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            blendBarNameRow(state, actions.onSwap)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = { onTransparencyChanged(100f) },
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.size(40.dp, 28.dp).testTag("layer-show-base"),
                ) {
                    Text(stringResource(R.string.map_layer_compare_a_short))
                }
                Slider(
                    value = 100f - state.transparencyPercent,
                    onValueChange = { onTransparencyChanged(100f - it) },
                    valueRange = 0f..100f,
                    steps = 99,
                    modifier = Modifier.weight(1f).height(28.dp).semantics { contentDescription = description },
                )
                TextButton(
                    onClick = { onTransparencyChanged(0f) },
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.size(40.dp, 28.dp).testTag("layer-show-comparison"),
                ) {
                    Text(stringResource(R.string.map_layer_compare_b_short))
                }
            }
            blendBarIconButton(
                Icons.Filled.Close,
                stringResource(R.string.map_layer_clear),
                "layer-mix-close",
                actions.onClose,
                Modifier.size(48.dp, 24.dp),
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

@Composable
private fun blendBarNameRow(
    state: PhoneMapComparisonBlendState,
    onSwap: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        blendBarLabel(state.baseLabel, TextAlign.Start, Modifier.weight(1f))
        blendBarIconButton(
            Icons.Filled.SwapHoriz,
            stringResource(R.string.map_layer_swap),
            "layer-mix-swap",
            onSwap,
            Modifier.size(48.dp, 28.dp),
        )
        blendBarLabel(state.comparisonLabel, TextAlign.End, Modifier.weight(1f))
    }
}

@Composable
private fun blendBarLabel(
    label: PhoneMapComparisonBlendLabel,
    textAlign: TextAlign,
    modifier: Modifier,
) {
    val style = MaterialTheme.typography.labelSmall.copy(lineHeight = 14.sp)
    Column(modifier) {
        Text(
            label.name,
            modifier = Modifier.fillMaxWidth(),
            style = style,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign,
        )
        label.style?.let { detail ->
            Text(
                detail,
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = style,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = textAlign,
            )
        }
    }
}

@Composable
private fun blendBarIconButton(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    IconButton(onClick = onClick, modifier = modifier.testTag(tag)) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(18.dp))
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

/** Shows the blend bar while a comparison layer is active. */
@Composable
internal fun BoxScope.phoneMapComparisonBlendOverlay(
    input: PhoneMapComparisonBlendInput,
    toolbarVisible: Boolean,
    onComparisonChange: (PhoneMapComparisonState.() -> PhoneMapComparisonState) -> Unit,
) {
    val layer = input.comparison.layer ?: return
    // Two themes of one offline map are told apart by theme, everything else by map name.
    val sameMap = layer is PhoneMapComparisonLayer.Offline && layer == input.base
    phoneMapComparisonBlendBar(
        state =
            PhoneMapComparisonBlendState(
                transparencyPercent = input.comparison.transparencyPercent,
                baseLabel = comparisonBlendLabel(input.base, input.baseTheme.takeIf { sameMap }),
                comparisonLabel = comparisonBlendLabel(layer, input.comparisonTheme.takeIf { sameMap }),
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
    themeConfig: PhoneOfflineThemeConfig?,
): PhoneMapComparisonBlendLabel {
    if (themeConfig == null) return PhoneMapComparisonBlendLabel(comparisonLayerLabel(layer))
    val theme = PhoneOfflineThemeCatalog.themeFor(themeConfig.themeId)
    val resources = LocalResources.current
    return PhoneMapComparisonBlendLabel(theme.label, theme.styleLabel(themeConfig.styleId, resources::getString))
}
