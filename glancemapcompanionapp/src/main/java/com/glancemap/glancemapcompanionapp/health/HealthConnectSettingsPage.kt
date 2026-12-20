package com.glancemap.glancemapcompanionapp.health

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsSettingsSection
import kotlinx.coroutines.CancellationException

/** General settings' Health Connect row, under Data & offline. It opens [HealthConnectSettingsPage]. */
@Composable
internal fun HealthConnectSettingsRow(onOpen: () -> Unit) {
    MapToolsSettingsSection(
        title = stringResource(R.string.health_connect_title),
        summary = stringResource(R.string.health_connect_settings_summary),
        onClick = onOpen,
    )
}

/**
 * The Health Connect settings page: the connection row, which connects or opens Health Connect's own permissions,
 * the automatic sending switch, and the question after the first connection.
 */
@Composable
internal fun HealthConnectSettingsPage() {
    val context = LocalContext.current
    val autoSend = remember(context) { HealthConnectAutoSend.get(context) }
    val autoSendState by autoSend.state.collectAsStateWithLifecycle()
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val available = HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
    // Null until Health Connect has answered.
    var granted by remember { mutableStateOf<Set<String>?>(null) }
    var asking by rememberSaveable { mutableStateOf(false) }
    val launcher =
        rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { nowGranted ->
            granted = nowGranted
            if (HEALTH_WORKOUT_PERMISSION in nowGranted) {
                asking = autoSend.takeQuestion()
                autoSend.retry()
            }
        }
    LaunchedEffect(available, lifecycleState) { granted = grantedHealthPermissions(context, available) }
    HealthConnectAccessRow(
        available = available,
        granted = granted.orEmpty(),
        onConnect = { launcher.launch(healthConnectPermissions) },
    )
    HealthConnectAutoSendSetting(
        state = autoSendState,
        hasAccess = granted?.let { HEALTH_WORKOUT_PERMISSION in it },
        onEnabledChange = autoSend::setEnabled,
    )
    if (asking) {
        HealthConnectAutoSendQuestion(
            onAccept = {
                asking = false
                autoSend.setEnabled(true)
            },
            onDecline = { asking = false },
        )
    }
}

@Composable
private fun HealthConnectAccessRow(
    available: Boolean,
    granted: Set<String>,
    onConnect: () -> Unit,
) {
    val context = LocalContext.current
    val connected = HEALTH_WORKOUT_PERMISSION in granted
    val summary =
        when {
            !available -> R.string.health_connect_unavailable
            granted.containsAll(healthConnectPermissions) -> R.string.health_connect_connected
            connected -> R.string.health_connect_partly_connected
            else -> R.string.health_connect_disconnected
        }
    MapToolsSettingsSection(
        title = stringResource(R.string.health_connect_access_title),
        summary = stringResource(summary),
        onClick = {
            when {
                !available -> showHealthConnectUnavailable(context)
                connected ->
                    try {
                        context.startActivity(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS))
                    } catch (_: ActivityNotFoundException) {
                        showHealthConnectUnavailable(context)
                    }
                else -> onConnect()
            }
        },
    )
}

private fun showHealthConnectUnavailable(context: Context) {
    Toast.makeText(context, R.string.health_connect_unavailable, Toast.LENGTH_LONG).show()
}

private suspend fun grantedHealthPermissions(
    context: Context,
    available: Boolean,
): Set<String> =
    try {
        if (available) {
            HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions()
        } else {
            emptySet()
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        emptySet()
    }
