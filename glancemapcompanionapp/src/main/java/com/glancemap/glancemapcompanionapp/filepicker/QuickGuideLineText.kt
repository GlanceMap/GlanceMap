package com.glancemap.glancemapcompanionapp.filepicker

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.SendToMobile
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.SpatialTracking
import androidx.compose.material.icons.filled.ViewComfyAlt
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.glancemap.glancemapcompanionapp.R

@Composable
internal fun welcomeWatchDownloadIntroText() {
    val (text, inlineContent) =
        quickGuideInlineTextContent(
            textResId = R.string.quick_guide_welcome_download_intro,
            inlineIcons =
                listOf(
                    QuickGuideInlineIcon(
                        id = GUIDE_DOWNLOAD_ICON_ID,
                        imageVector = Icons.Filled.Download,
                        contentDescriptionResId = R.string.quick_guide_download_icon_content_description,
                    ),
                ),
        )
    Text(
        text = text,
        modifier = Modifier.fillMaxWidth(),
        inlineContent = inlineContent,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
    )
}

@Composable
internal fun quickGuideLineText(line: QuickGuideLine) {
    when (line) {
        QuickGuideLine.StayOpen -> stayOpenGuideLineText()
        QuickGuideLine.WelcomeSendToWatch -> welcomeSendToWatchLineText()
        QuickGuideLine.WelcomeLiveTracking -> welcomeLiveTrackingLineText()
        QuickGuideLine.WelcomeOffline -> welcomeOfflineLineText()
        QuickGuideLine.BookIcon -> quickGuideBookIconLineText()
        is QuickGuideLine.Text -> quickGuidePlainLineText(line.textResId)
    }
}

@Composable
private fun welcomeSendToWatchLineText() {
    val (text, inlineContent) =
        quickGuideInlineTextContent(
            textResId = R.string.quick_guide_welcome_send_to_watch,
            inlineIcons =
                listOf(
                    QuickGuideInlineIcon(
                        id = GUIDE_SEND_TO_WATCH_ICON_ID,
                        imageVector = Icons.AutoMirrored.Filled.SendToMobile,
                        contentDescriptionResId =
                            R.string.quick_guide_send_to_watch_icon_content_description,
                    ),
                ),
        )
    Text(
        text = text,
        inlineContent = inlineContent,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun welcomeLiveTrackingLineText() {
    val (text, inlineContent) =
        quickGuideInlineTextContent(
            textResId = R.string.quick_guide_welcome_live_tracking,
            inlineIcons =
                listOf(
                    QuickGuideInlineIcon(
                        id = GUIDE_LIVE_TRACKING_ICON_ID,
                        imageVector = Icons.Filled.SpatialTracking,
                        contentDescriptionResId =
                            R.string.quick_guide_live_tracking_icon_content_description,
                    ),
                ),
        )
    Text(
        text = text,
        inlineContent = inlineContent,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun welcomeOfflineLineText() {
    Text(
        text = stringResource(R.string.transfer_quick_guide_offline_hint),
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun quickGuidePlainLineText(
    @StringRes textResId: Int,
) {
    Text(
        text = stringResource(R.string.quick_guide_bullet_line, stringResource(textResId)),
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun quickGuideBookIconLineText() {
    val (text, inlineContent) =
        quickGuideInlineTextContent(
            textResId = R.string.quick_guide_welcome_book_icon,
            inlineIcons =
                listOf(
                    QuickGuideInlineIcon(
                        id = GUIDE_BOOK_ICON_ID,
                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                        contentDescriptionResId = R.string.quick_guide_book_icon_content_description,
                    ),
                ),
        )
    Text(
        text = text,
        inlineContent = inlineContent,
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
private fun stayOpenGuideLineText() {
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
private const val GUIDE_BOOK_ICON_ID = "guide_book_icon"
private const val GUIDE_DOWNLOAD_ICON_ID = "guide_download_icon"
private const val GUIDE_SEND_TO_WATCH_ICON_ID = "guide_send_to_watch_icon"
private const val GUIDE_LIVE_TRACKING_ICON_ID = "guide_live_tracking_icon"
