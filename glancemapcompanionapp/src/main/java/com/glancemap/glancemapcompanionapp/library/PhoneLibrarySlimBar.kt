package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The Library's bottom actions in one low bar. Without a [height] it grows when a long label needs a second line. */
@Composable
internal fun LibrarySlimBar(
    height: Dp? = null,
    content: @Composable RowScope.() -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.primary,
    ) {
        Row(
            Modifier.fillMaxWidth().then(height?.let(Modifier::height) ?: Modifier.height(IntrinsicSize.Min)),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
internal fun LibrarySlimBarDivider() {
    VerticalDivider(Modifier.fillMaxHeight().padding(vertical = 8.dp))
}

/**
 * The one height of the add buttons, the same in every tab whether two or three stand side by side: the icon above
 * one line of small text, which also has room for the icon beside a larger line.
 */
@Composable
internal fun librarySlimBarHeight(): Dp {
    val smallText = MaterialTheme.typography.labelSmall
    val smallLine = with(LocalDensity.current) { smallText.lineHeight.toDp() }
    return (ICON_SIZE + smallLine + COMPACT_PADDING * 2).coerceAtLeast(40.dp)
}

/** One of two buttons side by side, the icon beside its label. */
@Composable
internal fun LibrarySlimBarAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val color = slimBarColor(enabled)
    Row(
        modifier
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .fillMaxHeight()
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(ICON_SIZE), tint = color)
        SlimBarLine(label, color, MaterialTheme.typography.labelLarge, Modifier.weight(1f, fill = false))
    }
}

/** One of three buttons side by side: the icon above its label, no higher than [LibrarySlimBarAction]. */
@Composable
internal fun LibrarySlimBarCompactAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val color = slimBarColor(enabled)
    Column(
        modifier
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .fillMaxHeight()
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(ICON_SIZE), tint = color)
        SlimBarLine(label, color, MaterialTheme.typography.labelSmall)
    }
}

/** A long label, as in German or French, gets smaller instead of making the bar higher. */
@Composable
private fun SlimBarLine(
    label: String,
    color: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    Text(
        label,
        modifier,
        color = color,
        style = style,
        autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** The icon above a smaller label of up to two lines, for the actions on ticked routes. */
@Composable
internal fun LibrarySlimBarStackedAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val color = slimBarColor(enabled)
    Column(
        modifier
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .fillMaxHeight()
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(ICON_SIZE), tint = color)
        Text(
            label,
            color = color,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun slimBarColor(enabled: Boolean): Color {
    val color = LocalContentColor.current
    return if (enabled) color else color.copy(alpha = DISABLED_ALPHA)
}

private const val DISABLED_ALPHA = 0.38f
private val ICON_SIZE = 18.dp
private val COMPACT_PADDING = 3.dp
