package com.glancemap.glancemapcompanionapp.health

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsSettingsSection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun HealthConnectSettingsRow() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val available = HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
    var granted by remember { mutableStateOf(emptySet<String>()) }
    val launcher =
        rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { nowGranted ->
            granted = nowGranted
        }
    LaunchedEffect(available, lifecycleState) {
        granted =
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
    }
    val connected = HEALTH_WORKOUT_PERMISSION in granted
    val summary =
        when {
            !available -> R.string.health_connect_unavailable
            granted.containsAll(healthConnectPermissions) -> R.string.health_connect_connected
            connected -> R.string.health_connect_partly_connected
            else -> R.string.health_connect_disconnected
        }
    MapToolsSettingsSection(
        title = stringResource(R.string.health_connect_title),
        summary = stringResource(summary),
        onClick = {
            when {
                !available -> Toast.makeText(context, R.string.health_connect_unavailable, Toast.LENGTH_LONG).show()
                connected -> {
                    try {
                        context.startActivity(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS))
                    } catch (_: android.content.ActivityNotFoundException) {
                        Toast.makeText(context, R.string.health_connect_unavailable, Toast.LENGTH_LONG).show()
                    }
                }
                else -> scope.launch { launcher.launch(healthConnectPermissions) }
            }
        },
    )
}
