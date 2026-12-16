package com.glancemap.glancemapwearos.presentation.features.recording.external

import android.content.Context
import java.util.UUID

class ExternalHeartRateClient(
    private val context: Context,
    private val address: String,
    private val onHeartRate: (bpm: Int, timeMillis: Long) -> Unit,
    private val onUnavailable: () -> Unit = {},
    private val autoReconnect: Boolean = false,
) {
    private var telemetrySampleCount = 0
    private val reconnectController =
        ExternalSensorReconnectController(
            logTag = "ExternalHeartRate",
            autoReconnect = autoReconnect,
            connect = { client.connect() },
        )
    private val client: ExternalBleGattClient by lazy(LazyThreadSafetyMode.NONE) {
        ExternalBleGattClient(
            context = context,
            address = address,
            logTag = "ExternalHeartRate",
            serviceUuid = HEART_RATE_SERVICE_UUID,
            measurementUuid = HEART_RATE_MEASUREMENT_UUID,
            readCharacteristics =
                listOf(
                    BleCharacteristicRef(BATTERY_SERVICE_UUID, BATTERY_LEVEL_UUID),
                ),
            onConnecting = {
                ExternalSensorConnectionStatus.markConnecting(address)
            },
            onConnectionChanged = { connected ->
                ExternalSensorConnectionStatus.update(address, connected)
                if (connected) {
                    reconnectController.markReady()
                }
            },
            onDisconnected = { event ->
                onUnavailable()
                reconnectController.onDisconnected(event)
            },
            onCharacteristicRead = ::handleRead,
            onMeasurement = ::handleMeasurement,
        )
    }

    fun connect() {
        reconnectController.start()
        client.connect()
    }

    fun disconnect() {
        reconnectController.stop()
        client.disconnect()
    }

    private fun handleMeasurement(
        characteristicUuid: UUID,
        value: ByteArray,
    ) {
        if (characteristicUuid != HEART_RATE_MEASUREMENT_UUID) return
        val bpm = decodeHeartRateMeasurement(value) ?: return
        onHeartRate(bpm, System.currentTimeMillis())
        if (ExternalSensorLogger.isEnabled()) {
            telemetrySampleCount += 1
            if (shouldLogExternalSensorSample(telemetrySampleCount)) {
                ExternalSensorLogger.log("ExternalHeartRate", externalHeartRateSampleLine(telemetrySampleCount))
            }
        }
    }

    private fun handleRead(
        characteristicUuid: UUID,
        value: ByteArray,
    ) {
        if (characteristicUuid != BATTERY_LEVEL_UUID) return
        val batteryLevelPercent = decodeBatteryLevel(value) ?: return
        ExternalSensorConnectionStatus.updateBattery(address, batteryLevelPercent)
        ExternalSensorLogger.log("ExternalHeartRate", "event=battery levelPercent=$batteryLevelPercent")
    }

    companion object {
        val HEART_RATE_SERVICE_UUID: UUID =
            BluetoothUuid.service16(0x180D)
        private val HEART_RATE_MEASUREMENT_UUID: UUID =
            BluetoothUuid.characteristic16(0x2A37)
        private val BATTERY_SERVICE_UUID: UUID =
            BluetoothUuid.service16(0x180F)
        private val BATTERY_LEVEL_UUID: UUID =
            BluetoothUuid.characteristic16(0x2A19)

        fun decodeHeartRateMeasurement(value: ByteArray): Int? {
            if (value.size < 2) return null
            val flags = value[0].toInt() and 0xFF
            return if ((flags and 0x01) == 0) {
                value[1].toInt() and 0xFF
            } else {
                if (value.size < 3) return null
                (value[1].toInt() and 0xFF) or ((value[2].toInt() and 0xFF) shl 8)
            }.takeIf { it in 20..240 }
        }

        internal fun decodeBatteryLevel(value: ByteArray): Int? =
            value
                .firstOrNull()
                ?.toInt()
                ?.and(0xFF)
                ?.takeIf { it in 0..100 }
    }
}

/** Diagnostics are meant to be shared, so a sample line counts readings and never carries the heart rate. */
internal fun externalHeartRateSampleLine(sampleCount: Int): String = "event=sample count=$sampleCount"
