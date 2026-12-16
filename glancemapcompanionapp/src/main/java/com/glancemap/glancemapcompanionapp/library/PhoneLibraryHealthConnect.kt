package com.glancemap.glancemapcompanionapp.library

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.health.HealthDataType
import com.glancemap.glancemapcompanionapp.health.HealthShareResult
import com.glancemap.glancemapcompanionapp.health.shareActivityWithHealthConnect
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun LibraryHealthConnectButton(item: PhoneLibraryItem) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sending by remember(item.key) { mutableStateOf(false) }
    var confirming by remember(item.key) { mutableStateOf(false) }
    var notSent by remember(item.key) { mutableStateOf(emptyList<HealthDataType>()) }
    OutlinedButton(
        onClick = { confirming = true },
        enabled = !sending,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(if (sending) R.string.health_connect_sending else R.string.health_connect_send))
    }
    if (notSent.isNotEmpty()) HealthConnectNotSentDialog(notSent, onDismiss = { notSent = emptyList() })
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.health_connect_send)) },
            text = { Text(stringResource(R.string.health_connect_share_details)) },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.common_action_cancel)) }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    scope.launch {
                        sending = true
                        try {
                            val result = shareLibraryActivityWithHealthConnect(context, item)
                            notSent = (result as? HealthShareResult.Sent)?.notSent.orEmpty()
                            if (notSent.isEmpty()) {
                                val failure = result as? HealthShareResult.Failure
                                val message = failure?.messageRes ?: R.string.health_connect_sent
                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            Toast.makeText(context, R.string.health_connect_failed, Toast.LENGTH_LONG).show()
                        } finally {
                            sending = false
                        }
                    }
                }) { Text(stringResource(R.string.health_connect_send)) }
            },
        )
    }
}

private suspend fun shareLibraryActivityWithHealthConnect(
    context: Context,
    item: PhoneLibraryItem,
): HealthShareResult {
    val uri =
        when (item) {
            is PhoneLibraryItem.Gpx -> RouteLibraryRepository(context).contentUriFor(item.route.id)
            is PhoneLibraryItem.FolderGpx ->
                item.item.id
                    .takeIf { it.startsWith("folder:") }
                    ?.removePrefix("folder:")
                    ?.let(Uri::parse)
            is PhoneLibraryItem.ReceivedGpx -> Uri.fromFile(item.file)
            else -> null
        } ?: return HealthShareResult.Failure.INVALID_ACTIVITY
    return shareActivityWithHealthConnect(context, uri, item.title)
}

/** The activity was sent, but without data that Health Connect does not let GlanceMap write. */
@Composable
private fun HealthConnectNotSentDialog(
    notSent: List<HealthDataType>,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val names = notSent.joinToString { context.getString(it.labelRes) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.health_connect_sent)) },
        text = { Text(stringResource(R.string.health_connect_not_sent, names)) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_close)) } },
    )
}
