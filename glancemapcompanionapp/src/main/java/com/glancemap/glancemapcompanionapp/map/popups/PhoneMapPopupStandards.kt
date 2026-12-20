package com.glancemap.glancemapcompanionapp.map.popups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.overlays.LocalPhoneMapTopOverlays
import com.glancemap.glancemapcompanionapp.map.tools.icon

/*
 * The four map popup standards (option A, floating cards):
 * - Place card: something on the map you tapped or found, above the toolbar.
 * - Prompt card: a tool asks for a point, above the toolbar.
 * - Result card: live numbers from a tool, compact at the top.
 * - Notice card: a status or error, short at the top.
 */

/** One labelled value: a chip on a place card, a column on a result card. */
internal data class PhoneMapPopupStat(
    val label: String,
    val value: String,
)

internal data class PhoneMapPopupAction(
    val label: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    /** Shown before the label on compact place-card buttons. */
    val icon: ImageVector? = null,
    /** Fuller screen-reader label when [label] is shortened to fit. */
    val contentDescription: String? = null,
)

@Composable
@Suppress("LongParameterList") // The slots are the standard's whole vocabulary.
internal fun BoxScope.PhoneMapPlaceCard(
    title: String,
    onDismiss: () -> Unit,
    eyebrow: String? = null,
    subtitle: String? = null,
    stats: List<PhoneMapPopupStat> = emptyList(),
    primaryAction: PhoneMapPopupAction? = null,
    secondaryAction: PhoneMapPopupAction? = null,
    icon: ImageVector = Icons.Filled.Place,
    content: (@Composable ColumnScope.() -> Unit)? = null,
    modifier: Modifier = Modifier,
    actions: List<PhoneMapPopupAction> = emptyList(),
) {
    val placement = Modifier.phoneMapPlaceCardPlacement().then(modifier).testTag("map-place-card")
    // Compact two-row card that fits between the top controls and the zoom buttons.
    PhoneMapFloatingCard(
        alignment = Alignment.TopCenter,
        modifier = placement,
        style = PhoneMapCardStyle(verticalSpacing = 8, contentPadding = 10, cornerRadius = 14),
    ) {
        val details = listOfNotNull(eyebrow, subtitle) + stats.map { "${it.label} ${it.value}" }
        PhoneMapCardHeader(
            icon = icon,
            title = title,
            subtitle = details.joinToString(" · ").takeIf(String::isNotEmpty),
            onDismiss = onDismiss,
            compact = true,
        )
        content?.invoke(this)
        PhoneMapPlaceActionRow(actions + listOfNotNull(secondaryAction), primaryAction)
    }
}

@Suppress("LongParameterList") // Keeps the existing explicit inputs unchanged.
@Composable
internal fun BoxScope.PhoneMapPromptCard(
    title: String,
    hint: String,
    onCancel: () -> Unit,
    primaryAction: PhoneMapPopupAction? = null,
    icon: ImageVector = Icons.Filled.TouchApp,
    position: PhoneMapPromptPosition = PhoneMapPromptPosition.BOTTOM,
) {
    val placement =
        when (position) {
            PhoneMapPromptPosition.BOTTOM -> Modifier.phoneMapBottomCardPlacement()
            PhoneMapPromptPosition.TOP_COMPACT ->
                Modifier.phoneMapTopCardPlacement().padding(top = 60.dp, end = 56.dp)
            PhoneMapPromptPosition.TOP_FULL_WIDTH -> Modifier.phoneMapResultCardPlacement()
        }
    val top = position != PhoneMapPromptPosition.BOTTOM
    // The small top prompt stays tight; the full-width one is a little roomier; the bottom one keeps its size.
    val spacing =
        when (position) {
            PhoneMapPromptPosition.TOP_COMPACT -> 4
            PhoneMapPromptPosition.TOP_FULL_WIDTH -> 8
            PhoneMapPromptPosition.BOTTOM -> 14
        }
    val padding =
        when (position) {
            PhoneMapPromptPosition.TOP_COMPACT -> 8
            PhoneMapPromptPosition.TOP_FULL_WIDTH -> 12
            PhoneMapPromptPosition.BOTTOM -> 16
        }
    PhoneMapFloatingCard(
        alignment = if (top) Alignment.TopCenter else Alignment.BottomCenter,
        modifier = placement.testTag("map-prompt-card"),
        style =
            PhoneMapCardStyle(
                verticalSpacing = spacing,
                contentPadding = padding,
            ),
    ) {
        if (position == PhoneMapPromptPosition.TOP_FULL_WIDTH) {
            PhoneMapCompactPromptContent(title, hint, icon, onCancel, primaryAction)
            return@PhoneMapFloatingCard
        }
        PhoneMapCardHeader(icon = icon, title = title, subtitle = hint, onDismiss = null)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            primaryAction?.let { action ->
                FilledTonalButton(
                    onClick = action.onClick,
                    enabled = action.enabled,
                    modifier = Modifier.weight(1f).height(44.dp),
                ) { Text(action.label) }
            }
            TextButton(onClick = onCancel, modifier = Modifier.weight(1f).height(44.dp)) {
                Text(stringResource(R.string.common_action_cancel))
            }
        }
    }
}

/** Where a map prompt sits: above the toolbar, small under the top controls, or full width below them. */
internal enum class PhoneMapPromptPosition { BOTTOM, TOP_COMPACT, TOP_FULL_WIDTH }

/** The full-width top prompt: icon, title and close in one row, the hint below in full, then one wide action. */
@Composable
private fun PhoneMapCompactPromptContent(
    title: String,
    hint: String,
    icon: ImageVector,
    onCancel: () -> Unit,
    primaryAction: PhoneMapPopupAction?,
) {
    PhoneMapCardHeader(icon = icon, title = title, subtitle = null, onDismiss = onCancel, compact = true)
    Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    primaryAction?.let { action ->
        Button(
            onClick = action.onClick,
            enabled = action.enabled,
            modifier = Modifier.fillMaxWidth().height(COMPACT_PROMPT_BUTTON_HEIGHT),
        ) { Text(action.label) }
    }
}

@Composable
@Suppress("LongParameterList") // The slots are the standard's whole vocabulary.
internal fun BoxScope.PhoneMapResultCard(
    title: String,
    onClose: () -> Unit,
    stats: List<PhoneMapPopupStat> = emptyList(),
    closeLabel: String = stringResource(R.string.common_action_close),
    primaryAction: PhoneMapPopupAction? = null,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val style = if (compact) PhoneMapCardStyle(verticalSpacing = 6, contentPadding = 10) else PhoneMapCardStyle()
    PhoneMapFloatingCard(
        alignment = Alignment.TopCenter,
        modifier = modifier.phoneMapResultCardPlacement().testTag("map-result-card"),
        style = style,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (stats.isEmpty()) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
                ) {
                    stats.forEach { stat -> PhoneMapPopupStatColumn(stat, Modifier.weight(1f)) }
                }
            }
            PhoneMapPopupCloseButton(onClose, closeLabel)
        }
        content?.invoke(this)
        PhoneMapPopupActionRow(primaryAction, secondary = null, secondaryOutlined = false)
    }
}

/** A status or error below the top map controls, with an optional action and a dismiss button. */
@Composable
internal fun BoxScope.PhoneMapNotice(
    message: String,
    onDismiss: () -> Unit,
    action: PhoneMapPopupAction? = null,
) {
    PhoneMapFloatingCard(
        alignment = Alignment.TopCenter,
        modifier =
            Modifier
                .phoneMapResultCardPlacement()
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag("map-notice"),
        style = PhoneMapCardStyle(verticalSpacing = 0),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PhoneMapIconTile(
                icon = Icons.Filled.Warning,
                container = MaterialTheme.colorScheme.tertiaryContainer,
                content = MaterialTheme.colorScheme.onTertiaryContainer,
                size = NOTICE_TILE_SIZE,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            )
            action?.let { TextButton(onClick = it.onClick, enabled = it.enabled) { Text(it.label) } }
            PhoneMapPopupCloseButton(onDismiss, stringResource(R.string.common_action_dismiss))
        }
    }
}

private fun Modifier.phoneMapBottomCardPlacement(): Modifier =
    navigationBarsPadding()
        .padding(start = 12.dp, end = 12.dp, bottom = PHONE_MAP_BOTTOM_CARD_CLEARANCE)

/** Edge to edge with a small inset, just below the menu, search and compass row. */
internal fun Modifier.phoneMapPlaceCardPlacement(): Modifier =
    statusBarsPadding()
        .padding(start = 6.dp, end = 6.dp, top = PHONE_MAP_TOP_CONTROLS_CLEARANCE)

private fun Modifier.phoneMapTopCardPlacement(): Modifier =
    statusBarsPadding()
        .padding(start = 12.dp, end = 12.dp, top = 12.dp)

/** Below the menu, search and compass row, so a measurement never hides the top map controls. */
internal fun Modifier.phoneMapResultCardPlacement(): Modifier =
    statusBarsPadding()
        .padding(start = 12.dp, end = 12.dp, top = PHONE_MAP_TOP_CONTROLS_CLEARANCE)

@Composable
internal fun BoxScope.PhoneMapFloatingCard(
    alignment: Alignment,
    modifier: Modifier,
    style: PhoneMapCardStyle = PhoneMapCardStyle(),
    content: @Composable ColumnScope.() -> Unit,
) {
    // Top cards publish their bottom edge so the live metric chips can move below them.
    val overlays = LocalPhoneMapTopOverlays.current
    val overlayKey = remember { Any() }
    val reportsTopEdge = alignment == Alignment.TopCenter
    DisposableEffect(overlays, reportsTopEdge) { onDispose { overlays.clear(overlayKey) } }
    Surface(
        modifier =
            Modifier
                .align(alignment)
                .then(modifier)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .onGloballyPositioned { coordinates ->
                    if (reportsTopEdge) overlays.report(overlayKey, coordinates.boundsInParent().bottom)
                },
        shape = RoundedCornerShape(style.cornerRadius.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier.padding(style.contentPadding.dp),
            verticalArrangement = Arrangement.spacedBy(style.verticalSpacing.dp),
            content = content,
        )
    }
}

/** Spacing and corner size of a floating card, in dp. */
internal data class PhoneMapCardStyle(
    val verticalSpacing: Int = 14,
    val contentPadding: Int = 16,
    val cornerRadius: Int = 20,
)

/** Keeps bottom cards clear of the map toolbar and the mode button above it. */
private val PHONE_MAP_BOTTOM_CARD_CLEARANCE = 120.dp

/** Keeps place and result cards below the top row of map controls (menu, search and compass). */
private val PHONE_MAP_TOP_CONTROLS_CLEARANCE = 72.dp
private const val NOTICE_TILE_SIZE = 36
private val COMPACT_PROMPT_BUTTON_HEIGHT = 40.dp
