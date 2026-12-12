package com.glancemap.glancemapcompanionapp.map.recording

import android.content.Context
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapwearos.presentation.features.recording.external.ExternalHeartRateClient
import com.glancemap.glancemapwearos.presentation.features.recording.external.ExternalSensorConnectionStatus
import com.glancemap.trailcore.recording.RecordingHeartRateSummary
import com.glancemap.trailcore.recording.RecordingSessionLifecycleState
import com.glancemap.trailcore.recording.RecordingSessionPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The heart-rate strap the hiker linked in REC settings > Source. */
internal data class PhoneLinkedHeartRateSensor(
    val address: String,
    val name: String,
)

/** Whether the strap should be connected now: while recording, or while Source settings checks it. */
internal fun phoneHeartRateStrapWanted(
    linked: PhoneLinkedHeartRateSensor?,
    session: RecordingSessionLifecycleState,
    settingsChecks: Int,
): Boolean = linked != null && (session.phase == RecordingSessionPhase.RECORDING || settingsChecks > 0)

/**
 * Owns the phone's Bluetooth heart-rate strap for the whole process. It follows the recording session
 * published by [PhoneRecordingSessionStore]: connected while the recording runs, disconnected on
 * pause, save or Forget, like the watch's strap bridge. Readings go only to the strap's own
 * [PhoneRecordingHeartRateTracker]; GPS, elevation, distance and calories never read them.
 */
internal object PhoneExternalHeartRate {
    private val tracker = PhoneRecordingHeartRateTracker()
    private val mutableLinked = MutableStateFlow<PhoneLinkedHeartRateSensor?>(null)
    val linked: StateFlow<PhoneLinkedHeartRateSensor?> = mutableLinked.asStateFlow()
    private val mutableLive = MutableStateFlow(PhoneRecordingLiveHeartRate())
    val live: StateFlow<PhoneRecordingLiveHeartRate> = mutableLive.asStateFlow()
    private val settingsChecks = MutableStateFlow(0)
    private var preferences: PhoneHeartRateSensorPreferences? = null
    private var appContext: Context? = null
    private var client: ExternalHeartRateClient? = null
    private var clientAddress: String? = null

    /** Called once from the Application on the main thread. */
    fun initialize(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        val store = PhoneHeartRateSensorPreferences(context)
        preferences = store
        mutableLinked.value = store.load()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope.launch {
            combine(
                PhoneRecordingSessionStore.state.map { it.session }.distinctUntilChanged(),
                linked,
                settingsChecks,
            ) { session, sensor, checks -> Triple(session, sensor, checks) }
                .collect { (session, sensor, checks) ->
                    tracker.onSession(session, System.currentTimeMillis())
                    publishLive()
                    val wanted = phoneHeartRateStrapWanted(sensor, session, checks)
                    updateConnection(sensor?.address?.takeIf { wanted })
                }
        }
    }

    fun link(
        address: String,
        name: String,
    ) {
        val sensor = PhoneLinkedHeartRateSensor(address, name)
        preferences?.save(sensor)
        ExternalSensorConnectionStatus.markConnecting(address)
        mutableLinked.value = sensor
        PhoneDebugCapture.log(TAG, "event=strap_linked addressSuffix=${address.takeLast(5)}")
    }

    fun forget() {
        preferences?.save(null)
        mutableLinked.value = null
        PhoneDebugCapture.log(TAG, "event=strap_forgotten")
    }

    /** Keeps the strap connected while Source settings shows it; call the returned function to release. */
    fun holdForSettings(): () -> Unit {
        settingsChecks.value += 1
        var released = false
        return {
            if (!released) {
                released = true
                settingsChecks.value -= 1
            }
        }
    }

    /** The strap reading for a recording point, or null when none is recent enough. */
    fun freshBpm(
        generation: Long,
        atMillis: Long,
    ): Int? = tracker.freshBpm(generation, atMillis)

    fun summary(
        generation: Long,
        nowMillis: Long,
    ): RecordingHeartRateSummary? = tracker.summary(generation, nowMillis)

    private fun updateConnection(address: String?) {
        if (address == clientAddress) return
        client?.disconnect()
        clientAddress = address
        client = appContext?.let { context -> address?.let { connectClient(context, it) } }
    }

    private fun connectClient(
        context: Context,
        address: String,
    ): ExternalHeartRateClient =
        ExternalHeartRateClient(
            context = context,
            address = address,
            onHeartRate = { bpm, timeMillis ->
                tracker.onSample(bpm, timeMillis, System.currentTimeMillis())
                publishLive()
            },
            onUnavailable = {
                tracker.onUnavailable()
                publishLive()
            },
            autoReconnect = true,
        ).also { it.connect() }

    private fun publishLive() {
        mutableLive.value = tracker.live(System.currentTimeMillis())
    }

    private const val TAG = "ExternalHeartRate"
}

private class PhoneHeartRateSensorPreferences(
    context: Context,
) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun load(): PhoneLinkedHeartRateSensor? {
        val address = preferences.getString(KEY_ADDRESS, null)?.takeIf { it.isNotBlank() } ?: return null
        return PhoneLinkedHeartRateSensor(address, preferences.getString(KEY_NAME, null).orEmpty())
    }

    fun save(sensor: PhoneLinkedHeartRateSensor?) {
        preferences
            .edit()
            .putString(KEY_ADDRESS, sensor?.address)
            .putString(KEY_NAME, sensor?.name)
            .apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "phone_external_sensors"
        const val KEY_ADDRESS = "heart_rate_strap_address"
        const val KEY_NAME = "heart_rate_strap_name"
    }
}
