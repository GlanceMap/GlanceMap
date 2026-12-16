package com.glancemap.glancemapcompanionapp.map.popups

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

// The parts of a one-time gesture hint on the map: a header that closes it, then one row per gesture.

/** The hint's icon tile and title, with its Got it button on the same row. */
@Composable
internal fun PhoneMapHintHeader(
    @StringRes title: Int,
    @StringRes dismissLabel: Int,
    onDismiss: () -> Unit,
    icon: @Composable () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier =
                Modifier
                    .size(HINT_ICON_SIZE.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { icon() }
        Text(
            text = stringResource(title),
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        FilledTonalButton(onClick = onDismiss, modifier = Modifier.height(36.dp)) {
            Text(stringResource(dismissLabel))
        }
    }
}

/** One gesture: its icon, the gesture in bold and what it does. */
@Composable
internal fun PhoneMapHintRow(
    @StringRes gesture: Int,
    @StringRes effect: Int,
    icon: @Composable () -> Unit,
) {
    val gestureText = stringResource(gesture)
    val effectText = stringResource(effect)
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(HINT_ICON_SIZE.dp), contentAlignment = Alignment.Center) { icon() }
        Text(
            text =
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(gestureText) }
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                        append(" · ")
                        append(effectText)
                    }
                },
            modifier = Modifier.padding(start = 10.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

private const val HINT_ICON_SIZE = 36
