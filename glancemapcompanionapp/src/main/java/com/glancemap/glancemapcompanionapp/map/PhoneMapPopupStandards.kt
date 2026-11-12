@file:Suppress("FunctionNaming") // Compose components intentionally use PascalCase names.

package com.glancemap.glancemapcompanionapp.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/*
 * The four map popup standards (option B):
 * - Place sheet: something on the map you tapped or found, attached to the bottom edge.
 * - Prompt banner: a tool asks for a point, full width across the top.
 * - Result sheet: live numbers from a tool, a short sheet on the bottom edge.
 * - Notice: a status or error, a dark snackbar above the bottom controls.
 */

/** One labelled value tile on a place or result sheet. */
internal data class PhoneMapPopupStat(
    val label: String,
    val value: String,
)

internal data class PhoneMapPopupAction(
    val label: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
)

@Composable
@Suppress("LongParameterList") // The slots are the standard's whole vocabulary.
internal fun BoxScope.PhoneMapPlaceSheet(
    title: String,
    onDismiss: () -> Unit,
    eyebrow: String? = null,
    subtitle: String? = null,
    stats: List<PhoneMapPopupStat> = emptyList(),
    primaryAction: PhoneMapPopupAction? = null,
    secondaryAction: PhoneMapPopupAction? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    PhoneMapBottomSheetSurface(modifier = Modifier.testTag("map-place-sheet")) {
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                eyebrow?.let { text ->
                    Text(
                        text = text.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                subtitle?.let { text ->
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            PhoneMapPopupCloseButton(onDismiss)
        }
        PhoneMapPopupStatTiles(stats)
        content?.invoke(this)
        PhoneMapPopupStackedActions(primaryAction, secondaryAction)
    }
}

@Composable
internal fun BoxScope.PhoneMapPromptBanner(
    title: String,
    hint: String,
    onCancel: () -> Unit,
    primaryAction: PhoneMapPopupAction? = null,
    icon: ImageVector = Icons.Filled.TouchApp,
) {
    Surface(
        modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().testTag("map-prompt-banner"),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shadowElevation = 4.dp,
    ) {
        Column(
            modifier = Modifier.statusBarsPadding().padding(start = 16.dp, top = 12.dp, end = 12.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(imageVector = icon, contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(text = hint, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Row(modifier = Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onCancel) { Text(stringResource(R.string.common_action_cancel)) }
                primaryAction?.let { action ->
                    Button(onClick = action.onClick, enabled = action.enabled) { Text(action.label) }
                }
            }
        }
    }
}

@Composable
@Suppress("LongParameterList") // The slots are the standard's whole vocabulary.
internal fun BoxScope.PhoneMapResultSheet(
    title: String,
    onClose: () -> Unit,
    stats: List<PhoneMapPopupStat> = emptyList(),
    closeLabel: String = stringResource(R.string.common_action_close),
    primaryAction: PhoneMapPopupAction? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    PhoneMapBottomSheetSurface(modifier = Modifier.testTag("map-result-sheet")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onClose) { Text(closeLabel) }
        }
        PhoneMapPopupStatTiles(stats)
        content?.invoke(this)
        PhoneMapPopupStackedActions(primaryAction, secondary = null)
    }
}

/** A status or error above the bottom controls; [bottomPadding] keeps it clear of the toolbar. */
@Composable
internal fun BoxScope.PhoneMapNotice(
    message: String,
    onDismiss: () -> Unit,
    bottomPadding: Dp,
    action: PhoneMapPopupAction? = null,
) {
    Surface(
        modifier =
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 12.dp, end = 12.dp, bottom = bottomPadding)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag("map-notice"),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            action?.let {
                TextButton(onClick = it.onClick, enabled = it.enabled) {
                    Text(it.label, color = MaterialTheme.colorScheme.inversePrimary)
                }
            }
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_action_dismiss), color = MaterialTheme.colorScheme.inversePrimary)
            }
        }
    }
}

@Composable
private fun BoxScope.PhoneMapBottomSheetSurface(
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.align(Alignment.BottomCenter).widthIn(max = 640.dp).fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier.navigationBarsPadding().padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 32.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.outlineVariant),
            )
            content()
        }
    }
}

@Composable
private fun PhoneMapPopupCloseButton(onDismiss: () -> Unit) {
    FilledTonalIconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
        Icon(imageVector = Icons.Filled.Close, contentDescription = stringResource(R.string.common_action_close))
    }
}

@Composable
private fun PhoneMapPopupStatTiles(stats: List<PhoneMapPopupStat>) {
    if (stats.isEmpty()) return
    Column(modifier = Modifier.padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        stats.chunked(STATS_PER_ROW).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { stat ->
                    Column(
                        modifier =
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .semantics(mergeDescendants = true) {}
                                .padding(12.dp),
                    ) {
                        Text(
                            text = stat.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stat.value,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                repeat(STATS_PER_ROW - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun PhoneMapPopupStackedActions(
    primary: PhoneMapPopupAction?,
    secondary: PhoneMapPopupAction?,
) {
    if (primary == null && secondary == null) return
    Column(modifier = Modifier.padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        primary?.let { action ->
            Button(
                onClick = action.onClick,
                enabled = action.enabled,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text(action.label) }
        }
        secondary?.let { action ->
            OutlinedButton(
                onClick = action.onClick,
                enabled = action.enabled,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text(action.label) }
        }
    }
}

private const val STATS_PER_ROW = 3
