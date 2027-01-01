package com.glancemap.glancemapcompanionapp.map.recording

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapwearos.presentation.features.recording.external.ExternalSensorScanList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/** Bluetooth sensor types the watch knows, named by their standard GATT service. */
internal enum class PhoneExternalSensorKind(
    val serviceUuid: UUID,
    @StringRes val labelRes: Int,
) {
    HEART_RATE(UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb"), R.string.phone_ext_kind_heart_rate),
    RUNNING_SPEED_CADENCE(UUID.fromString("00001814-0000-1000-8000-00805f9b34fb"), R.string.phone_ext_kind_run_pod),
    CYCLING_SPEED_CADENCE(
        UUID.fromString("00001816-0000-1000-8000-00805f9b34fb"),
        R.string.phone_ext_kind_cycling_speed_cadence,
    ),
    CYCLING_POWER(UUID.fromString("00001818-0000-1000-8000-00805f9b34fb"), R.string.phone_ext_kind_cycling_power),
}

internal data class PhoneExternalSensorDevice(
    /** The advertised name; blank when the device sends none. */
    val name: String,
    val address: String,
    val rssi: Int?,
    val kinds: Set<PhoneExternalSensorKind>,
) {
    /** As on the watch, a device that advertises no known service may still be a heart-rate strap. */
    val canLinkHeartRate: Boolean get() = kinds.isEmpty() || PhoneExternalSensorKind.HEART_RATE in kinds

    /** Keeps the name and services already seen, because a single advertisement may leave them out. */
    fun after(previous: PhoneExternalSensorDevice?): PhoneExternalSensorDevice =
        if (previous == null) {
            this
        } else {
            copy(name = name.ifBlank { previous.name }, kinds = previous.kinds + kinds)
        }
}

internal enum class PhoneExternalSensorScanStatus(
    @StringRes val labelRes: Int,
) {
    IDLE(R.string.phone_ext_status_idle),
    SCANNING(R.string.phone_ext_status_scanning),
    BLUETOOTH_UNAVAILABLE(R.string.phone_ext_status_unavailable),
    BLUETOOTH_OFF(R.string.phone_ext_status_off),
    PERMISSION_MISSING(R.string.phone_ext_status_permission),
    SCAN_FAILED(R.string.phone_ext_status_failed),
}

/** A ten-second Bluetooth LE scan for the External sensors section, owned by the Source page. */
internal class PhoneExternalSensorScanner(
    private val context: Context,
) {
    private val found = ExternalSensorScanList<PhoneExternalSensorDevice> { it.kinds.isNotEmpty() }
    private val mutableDevices = MutableStateFlow<List<PhoneExternalSensorDevice>>(emptyList())
    private val mutableStatus = MutableStateFlow(PhoneExternalSensorScanStatus.IDLE)
    private val handler = Handler(Looper.getMainLooper())
    private val timeout = Runnable { stopScan() }
    private var scanActive = false

    val devices: StateFlow<List<PhoneExternalSensorDevice>> = mutableDevices.asStateFlow()
    val status: StateFlow<PhoneExternalSensorScanStatus> = mutableStatus.asStateFlow()

    private val callback =
        object : ScanCallback() {
            override fun onScanResult(
                callbackType: Int,
                result: ScanResult,
            ) {
                handler.post { merge(result) }
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                val copy = results.toList()
                handler.post { copy.forEach(::merge) }
            }

            override fun onScanFailed(errorCode: Int) {
                handler.post {
                    scanActive = false
                    handler.removeCallbacks(timeout)
                    mutableStatus.value = PhoneExternalSensorScanStatus.SCAN_FAILED
                    PhoneDebugCapture.log(TAG, "event=scan_failed code=$errorCode")
                }
            }
        }

    @SuppressLint("MissingPermission")
    fun startScan() {
        if (scanActive) return
        val scanner = availableScanner() ?: return
        runCatching {
            scanner.startScan(
                null,
                ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),
                callback,
            )
        }.onSuccess {
            scanActive = true
            mutableStatus.value = PhoneExternalSensorScanStatus.SCANNING
            handler.removeCallbacks(timeout)
            handler.postDelayed(timeout, SCAN_TIMEOUT_MS)
            PhoneDebugCapture.log(TAG, "event=scan_started")
        }.onFailure { error ->
            mutableStatus.value = PhoneExternalSensorScanStatus.SCAN_FAILED
            PhoneDebugCapture.log(TAG, "event=scan_start_failed error=${error.javaClass.simpleName}")
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        if (!scanActive) return
        scanActive = false
        handler.removeCallbacks(timeout)
        runCatching { bluetoothManager()?.adapter?.bluetoothLeScanner?.stopScan(callback) }
        if (mutableStatus.value == PhoneExternalSensorScanStatus.SCANNING) {
            mutableStatus.value = PhoneExternalSensorScanStatus.IDLE
        }
        PhoneDebugCapture.log(TAG, "event=scan_stopped devices=${found.devices.size}")
    }

    private fun availableScanner(): android.bluetooth.le.BluetoothLeScanner? {
        val adapter = bluetoothManager()?.adapter
        val failure =
            when {
                !hasRequiredPermissions(context) -> PhoneExternalSensorScanStatus.PERMISSION_MISSING
                adapter == null -> PhoneExternalSensorScanStatus.BLUETOOTH_UNAVAILABLE
                !adapter.isEnabled -> PhoneExternalSensorScanStatus.BLUETOOTH_OFF
                adapter.bluetoothLeScanner == null -> PhoneExternalSensorScanStatus.BLUETOOTH_UNAVAILABLE
                else -> null
            }
        if (failure != null) {
            mutableStatus.value = failure
            PhoneDebugCapture.log(TAG, "event=scan_unavailable reason=${failure.name.lowercase()}")
            return null
        }
        return adapter?.bluetoothLeScanner
    }

    private fun merge(result: ScanResult) {
        val address = runCatching { result.device.address }.getOrNull() ?: return
        val services =
            result.scanRecord
                ?.serviceUuids
                .orEmpty()
                .map { it.uuid }
                .toSet()
        val seen =
            PhoneExternalSensorDevice(
                name = advertisedName(result),
                address = address,
                rssi = result.rssi,
                kinds = PhoneExternalSensorKind.entries.filter { it.serviceUuid in services }.toSet(),
            )
        found.update(address) { previous -> seen.after(previous) }
        mutableDevices.value = found.devices
    }

    @SuppressLint("MissingPermission")
    private fun advertisedName(result: ScanResult): String {
        val systemName = if (hasConnectPermission(context)) runCatching { result.device.name }.getOrNull() else null
        return result.scanRecord?.deviceName ?: systemName.orEmpty()
    }

    private fun bluetoothManager(): BluetoothManager? {
        val service = context.getSystemService(Context.BLUETOOTH_SERVICE)
        return service as? BluetoothManager
    }

    companion object {
        private const val TAG = "ExternalSensors"
        private const val SCAN_TIMEOUT_MS = 10_000L

        /** Android 12+ asks for Nearby devices; older versions scan with location permission. */
        fun requiredPermissions(): List<String> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                listOf(Manifest.permission.ACCESS_FINE_LOCATION)
            }

        fun hasRequiredPermissions(context: Context): Boolean =
            requiredPermissions().all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }

        private fun hasConnectPermission(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
    }
}
