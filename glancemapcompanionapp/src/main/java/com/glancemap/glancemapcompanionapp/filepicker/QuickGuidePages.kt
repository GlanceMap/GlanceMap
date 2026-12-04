package com.glancemap.glancemapcompanionapp.filepicker

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.glancemap.glancemapcompanionapp.R

internal enum class QuickGuideMode {
    GENERAL,
    TRANSFER,
    LIVE_TRACKING,
    MAP_LEGEND,
}

@Composable
internal fun quickGuidePageIndicator(
    pageCount: Int,
    selectedPage: Int,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
    ) {
        repeat(pageCount) { index ->
            Text(
                text = "•",
                style = MaterialTheme.typography.titleMedium,
                color =
                    if (index == selectedPage) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                    },
            )
        }
    }
}

internal data class QuickGuidePage(
    @StringRes val titleResId: Int,
    val intro: QuickGuideIntro? = null,
    val lines: List<QuickGuideLine>,
)

internal sealed interface QuickGuideIntro {
    data class Text(
        @StringRes val textResId: Int,
    ) : QuickGuideIntro

    data object WelcomeDownload : QuickGuideIntro
}

internal sealed interface QuickGuideLine {
    data class Text(
        @StringRes val textResId: Int,
    ) : QuickGuideLine

    data object StayOpen : QuickGuideLine

    data object WelcomeSendToWatch : QuickGuideLine

    data object WelcomeLiveTracking : QuickGuideLine

    data object WelcomeOffline : QuickGuideLine

    data object BookIcon : QuickGuideLine
}

@StringRes
internal fun quickGuideDialogTitleResId(mode: QuickGuideMode): Int =
    when (mode) {
        QuickGuideMode.GENERAL -> R.string.quick_guide_dialog_title_general
        QuickGuideMode.TRANSFER -> R.string.quick_guide_dialog_title_transfer
        QuickGuideMode.LIVE_TRACKING -> R.string.quick_guide_dialog_title_live_tracking
        QuickGuideMode.MAP_LEGEND -> R.string.quick_guide_dialog_title_map_legend
    }
