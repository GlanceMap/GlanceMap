package com.glancemap.glancemapcompanionapp.health

import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R

/**
 * The switch on the Health Connect settings page, below the connection row. [hasAccess] is null until it is known.
 * Without access the switch can only be turned off.
 */
@Composable
internal fun HealthConnectAutoSendSetting(
    state: HealthAutoSendState,
    hasAccess: Boolean?,
    onEnabledChange: (Boolean) -> Unit,
) {
    val status = healthAutoSendStatus(state, hasAccess)
    val enabled = state.isEnabled || hasAccess == true
    ListItem(
        headlineContent = { Text(stringResource(R.string.health_connect_auto_title)) },
        supportingContent = {
            Text(listOfNotNull(stringResource(R.string.health_connect_auto_details), status).joinToString("\n\n"))
        },
        trailingContent = { Switch(checked = state.isEnabled, onCheckedChange = null, enabled = enabled) },
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag("settings-health-connect-auto")
                .toggleable(
                    value = state.isEnabled,
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = onEnabledChange,
                ),
    )
}

/** What the user should know about automatic sending now; null when there is nothing to say. */
@Composable
private fun healthAutoSendStatus(
    state: HealthAutoSendState,
    hasAccess: Boolean?,
): String? {
    val notSent = state.notSent.map { stringResource(it.labelRes) }.joinToString()
    return when {
        hasAccess == false && !state.isEnabled -> stringResource(R.string.health_connect_auto_needs_access)
        hasAccess == false -> stringResource(R.string.health_connect_auto_paused)
        state.lastFailed -> stringResource(R.string.health_connect_auto_failed)
        state.pending.isNotEmpty() -> stringResource(R.string.health_connect_auto_pending, state.pending.size)
        notSent.isNotEmpty() -> stringResource(R.string.health_connect_auto_not_sent, notSent)
        else -> null
    }
}

/** Asked once, after the first connection. Anything but the confirm button leaves automatic sending off. */
@Composable
internal fun HealthConnectAutoSendQuestion(
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDecline,
        title = { Text(stringResource(R.string.health_connect_auto_question)) },
        text = { Text(stringResource(R.string.health_connect_auto_details)) },
        dismissButton = {
            TextButton(onClick = onDecline) { Text(stringResource(R.string.health_connect_auto_decline)) }
        },
        confirmButton = {
            TextButton(onClick = onAccept) { Text(stringResource(R.string.health_connect_auto_accept)) }
        },
    )
}

/** Retries pending sends whenever the app opens, and tells the user once when a recording could not be sent. */
@Composable
internal fun HealthConnectAutoSendEffect() {
    val context = LocalContext.current
    val autoSend = remember(context) { HealthConnectAutoSend.get(context) }
    val state by autoSend.state.collectAsStateWithLifecycle()
    LifecycleStartEffect(autoSend) {
        autoSend.retry()
        onStopOrDispose { }
    }
    LaunchedEffect(state.failureToShow) {
        if (state.failureToShow) {
            Toast.makeText(context, R.string.health_connect_auto_failed, Toast.LENGTH_LONG).show()
            autoSend.failureShown()
        }
    }
}
