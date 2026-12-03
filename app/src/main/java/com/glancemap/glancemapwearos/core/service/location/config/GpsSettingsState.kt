package com.glancemap.glancemapwearos.core.service.location.config

import com.glancemap.glancemapwearos.data.repository.SettingsRepository

internal data class GpsSettingsState(
    val watchOnly: Boolean,
    val intervalMs: Long,
    val ambientIntervalMs: Long,
    val recordingIntervalMs: Long,
    val recordingScreenOffIntervalMs: Long,
    val turnByTurnIntervalMs: Long,
    val turnByTurnScreenOffIntervalMs: Long,
    val turnByTurnScreenOffIntervalAdaptive: Boolean,
    val turnByTurnScreenOffBatchingEnabled: Boolean,
    val ambientGps: Boolean,
    val debugTelemetry: Boolean,
    val diagnosticsCaptureMode: String,
    val passiveLocationExperiment: Boolean,
    val recordingNoFixBackoffEnabled: Boolean = SettingsRepository.DEFAULT_RECORDING_NO_FIX_BACKOFF_ENABLED,
)
