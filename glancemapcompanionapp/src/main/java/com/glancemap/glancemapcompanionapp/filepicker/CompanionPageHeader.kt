package com.glancemap.glancemapcompanionapp.filepicker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.layout.CompanionAdaptiveSpec

/** Back, a centred title and the quick guide button, at the top of a page opened from the menu. */
@Composable
internal fun CompanionPageHeader(
    adaptive: CompanionAdaptiveSpec,
    title: String,
    onBack: () -> Unit,
    onOpenHelp: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = adaptive.helpIconButtonSize),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompanionPageHeaderButton(
            adaptive = adaptive,
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.common_back_to_home_content_description),
            onClick = onBack,
        )
        Text(
            text = title,
            style =
                if (adaptive.isCompactScreen) {
                    MaterialTheme.typography.titleSmall
                } else {
                    MaterialTheme.typography.headlineSmall
                },
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        CompanionPageHeaderButton(
            adaptive = adaptive,
            icon = Icons.AutoMirrored.Filled.MenuBook,
            contentDescription = stringResource(R.string.common_quick_guide_content_description),
            onClick = onOpenHelp,
        )
    }
}

@Composable
private fun CompanionPageHeaderButton(
    adaptive: CompanionAdaptiveSpec,
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    FilledTonalIconButton(
        onClick = onClick,
        modifier = Modifier.size(adaptive.helpIconButtonSize),
        colors = companionTonalIconButtonColors(),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(adaptive.helpIconSize),
        )
    }
}
