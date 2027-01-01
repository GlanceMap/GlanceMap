package com.glancemap.glancemapcompanionapp.map.recording

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapwearos.presentation.features.recording.external.ExternalSensorConnectionStatus

/** What the External sensors section remembers while it is on screen. */
private class PhoneExternalSensorsState(
    val scanner: PhoneExternalSensorScanner,
) {
    var permissionRefresh by mutableIntStateOf(0)
    var unsupported by mutableStateOf<PhoneExternalSensorDevice?>(null)
    var confirmForget by mutableStateOf(false)

    fun link(device: PhoneExternalSensorDevice) {
        if (device.canLinkHeartRate) {
            scanner.stopScan()
            unsupported = null
            PhoneExternalHeartRate.link(device.address, device.name)
        } else {
            unsupported = device
        }
    }
}

@Composable
private fun rememberPhoneExternalSensorsState(): PhoneExternalSensorsState {
    val context = LocalContext.current
    val state = remember(context) { PhoneExternalSensorsState(PhoneExternalSensorScanner(context.applicationContext)) }
    // Connects the linked strap while this page is open, so its state and battery can be checked.
    DisposableEffect(Unit) { onDispose(PhoneExternalHeartRate.holdForSettings()) }
    LifecycleResumeEffect(state) {
        state.permissionRefresh += 1
        onPauseOrDispose { state.scanner.stopScan() }
    }
    return state
}

/**
 * REC settings > Source > External sensors: scan for, link and forget a Bluetooth heart-rate chest
 * strap, in the watch's order (scan, notice, linked strap, nearby devices). Phones have no heart-rate
 * sensor of their own, so the strap is the phone recording's only heart-rate source.
 */
@Composable
internal fun PhoneRecordingExternalSensors() {
    val context = LocalContext.current
    val state = rememberPhoneExternalSensorsState()
    val scanner = state.scanner
    val status by scanner.status.collectAsStateWithLifecycle()
    val linked by PhoneExternalHeartRate.linked.collectAsStateWithLifecycle()
    val hasPermissions =
        remember(context, state.permissionRefresh) { PhoneExternalSensorScanner.hasRequiredPermissions(context) }
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            state.permissionRefresh += 1
            if (PhoneExternalSensorScanner.hasRequiredPermissions(context)) scanner.startScan()
        }

    Text(stringResource(R.string.phone_ext_sensors_heading))
    Text(
        stringResource(R.string.phone_ext_sensors_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    PhoneExternalSensorScanRow(hasPermissions, status) {
        when {
            !hasPermissions ->
                permissionLauncher.launch(PhoneExternalSensorScanner.requiredPermissions().toTypedArray())
            status == PhoneExternalSensorScanStatus.SCANNING -> scanner.stopScan()
            else -> {
                state.unsupported = null
                scanner.startScan()
            }
        }
    }
    state.unsupported?.let { device ->
        PhoneExternalSensorNotice(
            stringResource(R.string.phone_ext_unsupported, device.displayName()),
            stringResource(R.string.phone_ext_unsupported_detail),
        )
    }
    linked?.let { sensor -> PhoneLinkedHeartRateStrapRow(sensor, onForget = { state.confirmForget = true }) }
    PhoneExternalSensorDeviceList(state, linked, status)
    if (state.confirmForget) PhoneForgetStrapDialog(linked, onDone = { state.confirmForget = false })
}

@Composable
private fun PhoneExternalSensorDeviceList(
    state: PhoneExternalSensorsState,
    linked: PhoneLinkedHeartRateSensor?,
    status: PhoneExternalSensorScanStatus,
) {
    val devices by state.scanner.devices.collectAsStateWithLifecycle()
    val linkedAddress = linked?.address?.let(ExternalSensorConnectionStatus::normalizedAddress)
    val nearby = devices.filterNot { ExternalSensorConnectionStatus.normalizedAddress(it.address) == linkedAddress }
    if (nearby.isEmpty() && linked == null) {
        PhoneExternalSensorNotice(
            stringResource(
                if (status == PhoneExternalSensorScanStatus.SCANNING) {
                    R.string.phone_ext_searching
                } else {
                    R.string.phone_ext_no_devices
                },
            ),
        )
    }
    nearby.forEach { device ->
        // Keyed, so a press stays with its own device if a row is added above it.
        key(device.address) { PhoneExternalSensorDeviceRow(device) { state.link(device) } }
    }
}

@Composable
private fun PhoneForgetStrapDialog(
    linked: PhoneLinkedHeartRateSensor?,
    onDone: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(R.string.phone_ext_forget_title)) },
        text = { Text(stringResource(R.string.phone_ext_forget_message, linked?.displayName().orEmpty())) },
        confirmButton = {
            TextButton(onClick = {
                onDone()
                PhoneExternalHeartRate.forget()
            }) { Text(stringResource(R.string.phone_ext_forget)) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.common_action_cancel)) } },
    )
}

@Composable
private fun PhoneExternalSensorScanRow(
    hasPermissions: Boolean,
    status: PhoneExternalSensorScanStatus,
    onClick: () -> Unit,
) {
    val scanning = status == PhoneExternalSensorScanStatus.SCANNING
    ListItem(
        headlineContent = {
            Text(
                stringResource(
                    when {
                        !hasPermissions -> R.string.phone_ext_allow_bluetooth
                        scanning -> R.string.phone_ext_stop_scan
                        else -> R.string.phone_ext_scan
                    },
                ),
            )
        },
        supportingContent = {
            Text(
                stringResource(
                    if (hasPermissions) status.labelRes else R.string.phone_ext_allow_bluetooth_summary,
                ),
            )
        },
        leadingContent = {
            Icon(
                if (scanning) Icons.AutoMirrored.Filled.BluetoothSearching else Icons.Filled.Bluetooth,
                contentDescription = null,
            )
        },
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    )
}

@Composable
private fun PhoneLinkedHeartRateStrapRow(
    sensor: PhoneLinkedHeartRateSensor,
    onForget: () -> Unit,
) {
    val connected by ExternalSensorConnectionStatus.connectedAddresses.collectAsStateWithLifecycle()
    val connecting by ExternalSensorConnectionStatus.connectingAddresses.collectAsStateWithLifecycle()
    val batteries by ExternalSensorConnectionStatus.batteryLevels.collectAsStateWithLifecycle()
    val address = ExternalSensorConnectionStatus.normalizedAddress(sensor.address)
    val state =
        stringResource(
            when (address) {
                in connected -> R.string.phone_ext_connected
                in connecting -> R.string.phone_ext_connecting
                else -> R.string.phone_ext_not_connected
            },
        )
    val battery = batteries[address]?.let { stringResource(R.string.phone_ext_battery, it) }
    ListItem(
        headlineContent = { Text(sensor.displayName()) },
        supportingContent = {
            Text(listOfNotNull(stringResource(R.string.phone_ext_heart_strap), state, battery).joinToString(" · "))
        },
        leadingContent = { Icon(Icons.Filled.Favorite, contentDescription = null) },
        trailingContent = { TextButton(onClick = onForget) { Text(stringResource(R.string.phone_ext_forget)) } },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun PhoneExternalSensorDeviceRow(
    device: PhoneExternalSensorDevice,
    onClick: () -> Unit,
) {
    val kinds =
        device.kinds
            .map { stringResource(it.labelRes) }
            .ifEmpty { listOf(stringResource(R.string.phone_ext_kind_unknown)) }
    val signal = device.rssi?.let { stringResource(R.string.phone_ext_signal, it) }
    ListItem(
        headlineContent = { Text(device.displayName()) },
        supportingContent = { Text((kinds + listOfNotNull(signal)).joinToString(" · ")) },
        leadingContent = {
            Icon(
                if (PhoneExternalSensorKind.HEART_RATE in device.kinds) Icons.Filled.Favorite else Icons.Filled.Sensors,
                contentDescription = null,
            )
        },
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    )
}

@Composable
private fun PhoneExternalSensorNotice(
    text: String,
    detail: String? = null,
) {
    ListItem(
        headlineContent = { Text(text) },
        supportingContent = detail?.let { { Text(it) } },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun PhoneExternalSensorDevice.displayName(): String {
    val fallback = stringResource(R.string.phone_ext_unnamed_device, address.takeLast(5))
    return name.ifBlank { fallback }
}

@Composable
private fun PhoneLinkedHeartRateSensor.displayName(): String {
    val fallback = stringResource(R.string.phone_ext_heart_strap)
    return name.ifBlank { fallback }
}
