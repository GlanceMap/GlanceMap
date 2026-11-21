package com.glancemap.glancemapcompanionapp.map

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** What the on-map blend control shows for an active comparison. */
internal data class PhoneMapComparisonBlendState(
    val transparencyPercent: Float,
    val baseLabel: String,
    val comparisonLabel: String,
)

/** Clearance above the bottom map controls (mode button, guidance and recording chips). */
private val blendBarBottomClearance = 64.dp

/**
 * A↔B blend slider floating over the map while two maps are compared, so the effect of each
 * drag is visible on the map. Left shows only the base (A), right only the comparison (B).
 * Swapping A and B stays in the Layers panel.
 */
@Composable
internal fun BoxScope.phoneMapComparisonBlendBar(
    state: PhoneMapComparisonBlendState,
    toolbarVisible: Boolean,
    onTransparencyChanged: (Float) -> Unit,
) {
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
        Column(Modifier.padding(horizontal = 4.dp)) {
            Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp)) {
                Text(
                    state.baseLabel,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    state.comparisonLabel,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = { onTransparencyChanged(100f) },
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.size(40.dp).testTag("layer-show-base"),
                ) {
                    Text(stringResource(R.string.map_layer_compare_a_short))
                }
                Slider(
                    value = 100f - state.transparencyPercent,
                    onValueChange = { onTransparencyChanged(100f - it) },
                    valueRange = 0f..100f,
                    steps = 99,
                    modifier = Modifier.weight(1f).semantics { contentDescription = description },
                )
                TextButton(
                    onClick = { onTransparencyChanged(0f) },
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.size(40.dp).testTag("layer-show-comparison"),
                ) {
                    Text(stringResource(R.string.map_layer_compare_b_short))
                }
            }
        }
    }
}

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
    onTransparencyChanged: (Float) -> Unit,
) {
    val layer = input.comparison.layer ?: return
    val text = LocalResources.current
    // Two themes of one offline map are told apart by theme, everything else by map name.
    val sameMap = layer is PhoneMapComparisonLayer.Offline && layer == input.base
    phoneMapComparisonBlendBar(
        state =
            PhoneMapComparisonBlendState(
                transparencyPercent = input.comparison.transparencyPercent,
                baseLabel = if (sameMap) input.baseTheme.summary(text::getString) else comparisonLayerLabel(input.base),
                comparisonLabel =
                    if (sameMap) input.comparisonTheme.summary(text::getString) else comparisonLayerLabel(layer),
            ),
        toolbarVisible = toolbarVisible,
        onTransparencyChanged = onTransparencyChanged,
    )
}
