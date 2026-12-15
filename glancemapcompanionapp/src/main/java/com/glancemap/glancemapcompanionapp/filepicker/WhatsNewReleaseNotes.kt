package com.glancemap.glancemapcompanionapp.filepicker

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.shared.transfer.TransferDataLayerContract

internal data class WhatsNewReleaseNotes(
    val versionName: String,
    @ArrayRes val phoneChangesResId: Int,
    @ArrayRes val watchChangesResId: Int,
)

// Add each release here with its Phone and Watch string arrays.
internal val whatsNewReleaseHistory =
    listOf(
        WhatsNewReleaseNotes("2.0.0", R.array.whats_new_2_0_0_phone, R.array.whats_new_2_0_0_watch),
        WhatsNewReleaseNotes("1.3.0", R.array.whats_new_1_3_0_phone, R.array.whats_new_1_3_0_watch),
        WhatsNewReleaseNotes("1.2.3", R.array.whats_new_1_2_3_phone, R.array.whats_new_1_2_3_watch),
        WhatsNewReleaseNotes("1.2.2", R.array.whats_new_1_2_2_phone, R.array.whats_new_1_2_2_watch),
        WhatsNewReleaseNotes("1.2.1", R.array.whats_new_1_2_1_phone, R.array.whats_new_1_2_1_watch),
        WhatsNewReleaseNotes("1.2.0", R.array.whats_new_1_2_0_phone, R.array.whats_new_1_2_0_watch),
        WhatsNewReleaseNotes("1.1.3", R.array.whats_new_1_1_3_phone, R.array.whats_new_1_1_3_watch),
        WhatsNewReleaseNotes("1.1.2", R.array.whats_new_1_1_2_phone, R.array.whats_new_1_1_2_watch),
        WhatsNewReleaseNotes("1.1.0", R.array.whats_new_1_1_0_phone, R.array.whats_new_1_1_0_watch),
        WhatsNewReleaseNotes("1.0.5", R.array.whats_new_1_0_5_phone, R.array.whats_new_1_0_5_watch),
        WhatsNewReleaseNotes("1.0.4", R.array.whats_new_1_0_4_phone, R.array.whats_new_1_0_4_watch),
    )

@Composable
internal fun WhatsNewReleaseSection(
    @StringRes titleResId: Int,
    icon: ImageVector,
    changes: List<String>,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.padding(start = 2.dp),
            )
            Text(
                text = stringResource(titleResId),
                style = MaterialTheme.typography.titleSmall,
            )
        }
        changes.forEach { change ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text(text = "•")
                Text(
                    text = change,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

internal fun companionPlayStoreWebUrl(packageName: String): String = "$PLAY_STORE_WEB_DETAILS_URL$packageName"

internal fun openPhoneAppPlayStore(context: Context) {
    openAppPlayStore(context, context.packageName)
}

internal fun openFeatureRequestEmail(context: Context) {
    val emailIntent =
        Intent(
            Intent.ACTION_SENDTO,
            Uri.parse("mailto:${TransferDataLayerContract.DIAGNOSTICS_SUPPORT_EMAIL}"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.whats_new_feature_request_subject))
            putExtra(Intent.EXTRA_TEXT, context.getString(R.string.whats_new_feature_request_body))
        }

    try {
        context.applicationContext.startActivity(emailIntent)
    } catch (_: ActivityNotFoundException) {
        // No email app is available.
    }
}

private fun openAppPlayStore(
    context: Context,
    appPackageName: String,
) {
    val appContext = context.applicationContext
    val marketIntent =
        Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$appPackageName")).apply {
            setPackage(PLAY_STORE_PACKAGE_NAME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    val browserIntent =
        Intent(Intent.ACTION_VIEW, Uri.parse(companionPlayStoreWebUrl(appPackageName))).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    try {
        appContext.startActivity(marketIntent)
    } catch (_: ActivityNotFoundException) {
        try {
            appContext.startActivity(browserIntent)
        } catch (_: ActivityNotFoundException) {
            // Neither the Play Store nor a browser is available.
        }
    }
}

private const val PLAY_STORE_PACKAGE_NAME = "com.android.vending"
private const val PLAY_STORE_WEB_DETAILS_URL = "https://play.google.com/store/apps/details?id="
