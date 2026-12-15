package com.glancemap.glancemapcompanionapp.filepicker

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ViewComfyAlt
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R

@Composable
internal fun QuickGuideLineText(line: QuickGuideLine) {
    when (line) {
        QuickGuideLine.StayOpen -> StayOpenGuideLineText()
        is QuickGuideLine.Text -> QuickGuidePlainLineText(line.textResId)
    }
}

@Composable
private fun QuickGuidePlainLineText(
    @StringRes textResId: Int,
) {
    Text(
        text = stringResource(R.string.quick_guide_bullet_line, stringResource(textResId)),
        style = MaterialTheme.typography.bodyMedium,
    )
}

internal fun openQuickGuideUrl(
    context: Context,
    url: String,
) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}

@Composable
private fun StayOpenGuideLineText() {
    val (text, inlineContent) =
        quickGuideInlineTextContent(
            textResId = R.string.quick_guide_stay_open,
            inlineIcons =
                listOf(
                    QuickGuideInlineIcon(
                        id = GUIDE_TOOLS_ICON_ID,
                        imageVector = Icons.Filled.ViewComfyAlt,
                        contentDescriptionResId = R.string.quick_guide_tools_icon_content_description,
                    ),
                    QuickGuideInlineIcon(
                        id = GUIDE_STAY_ICON_ID,
                        imageVector = Icons.Filled.Visibility,
                        contentDescriptionResId = R.string.quick_guide_stay_icon_content_description,
                    ),
                ),
        )
    Text(
        text = text,
        inlineContent = inlineContent,
        style = MaterialTheme.typography.bodyMedium,
    )
}

private const val GUIDE_TOOLS_ICON_ID = "guide_tools_icon"
private const val GUIDE_STAY_ICON_ID = "guide_stay_icon"
