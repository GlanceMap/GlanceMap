package com.glancemap.glancemapcompanionapp.livetracking

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.Log
import android.widget.Toast
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingSessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Starts and stops live tracking with phone recordings when "Start with REC" is on. */
internal object LiveTrackingWithRecording {
    private const val PREFS_NAME = "live_tracking_with_recording"
    private const val KEY_ENABLED = "enabled"
    private const val TAG = "LiveTrackingWithRec"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableEnabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = mutableEnabled.asStateFlow()

    fun initialize(context: Context) {
        val appContext = context.applicationContext
        val preferences = storedPreferences(appContext)
        mutableEnabled.value = preferences.getBoolean(KEY_ENABLED, false)
        val follower = LiveTrackingRecordingFollower(StoredRecordingMemory(preferences))
        scope.launch {
            LiveTrackingSessionStore.state
                .map { it.isTracking }
                .distinctUntilChanged()
                .collect(follower::onLiveTracking)
        }
        scope.launch {
            PhoneRecordingSessionStore.state.map { it.session }.distinctUntilChanged().collect { session ->
                when (follower.onRecording(session) { canStart(appContext) }) {
                    LiveTrackingRecordingCommand.START -> start(appContext)
                    LiveTrackingRecordingCommand.STOP -> stop(appContext)
                    null -> Unit
                }
            }
        }
    }

    fun setEnabled(
        context: Context,
        enabled: Boolean,
    ) {
        storedPreferences(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
        mutableEnabled.value = enabled
    }

    fun isSetUp(context: Context): Boolean = savedStartSettings(context) != null

    /** From the REC header during a recording: this session also ends with it. */
    fun startNow(context: Context) {
        StoredRecordingMemory(storedPreferences(context)).recordingStartedLiveTracking = true
        start(context.applicationContext)
    }

    private fun canStart(context: Context): Boolean =
        enabled.value &&
            !LiveTrackingSessionStore.state.value.isTracking &&
            LiveTrackingActiveSessionStore.load(context) == null &&
            isSetUp(context)

    private fun start(context: Context) {
        val settings = savedStartSettings(context) ?: return
        val started = runCatching { LiveTrackingService.start(context, settings) }
        started.onFailure { error ->
            // Android refuses a foreground service when the recording was started with the app in the background.
            Log.w(TAG, "Live tracking could not start with the recording", error)
            StoredRecordingMemory(storedPreferences(context)).recordingStartedLiveTracking = false
            Toast.makeText(context, R.string.live_tracking_rec_start_failed, Toast.LENGTH_LONG).show()
        }
        val hasPlan = settings.gpxUri != null || settings.comments.isNotBlank()
        if (started.isSuccess && hasPlan) sendPlan(context, settings)
    }

    /** After the start and never before it: without a network, a waiting upload would hold back the tracking. */
    private fun sendPlan(
        context: Context,
        settings: LiveTrackingSettings,
    ) {
        scope.launch {
            runCatching { ArkluzLiveTrackingClient(context).uploadPlannedRoute(settings) }
                .onFailure { error -> Log.w(TAG, "The planned route was not sent", error) }
        }
    }

    private fun stop(context: Context) {
        runCatching { LiveTrackingService.stop(context) }
            .onFailure { error -> Log.w(TAG, "Live tracking could not stop with the recording", error) }
    }

    private fun savedStartSettings(context: Context): LiveTrackingSettings? =
        liveTrackingSettingsFor(
            LiveTrackingPreferences.load(context),
            LiveTrackingPreferences.loadDraft(context),
            ArkluzTrackingEndpoint.resolveUrl(null, LiveTrackingPreferences.loadEndpoint(context)),
        )

    private fun storedPreferences(context: Context): SharedPreferences {
        val appContext = context.applicationContext
        return appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
}

/** The saved settings as a start request, or null when live tracking was not set up. */
internal fun liveTrackingSettingsFor(
    saved: SavedLiveTrackingSettings,
    draft: SavedLiveTrackingDraft,
    trackingUrl: String,
): LiveTrackingSettings? {
    val required = listOf(saved.group, saved.participantPassword, saved.followerPassword, saved.userName)
    if (required.any(String::isBlank)) return null
    return LiveTrackingSettings(
        trackingUrl = trackingUrl,
        updateIntervalSeconds = saved.updateIntervalSeconds,
        group = saved.group,
        participantPassword = saved.participantPassword,
        followerPassword = saved.followerPassword,
        userName = saved.userName,
        notificationEmails = saved.notificationEmailAddresses.joinToString(","),
        alertEmails = saved.alertRecipients.joinToString(","),
        stuckAlarmMinutes = saved.stuckAlarmMinutes,
        comments = draft.comments,
        gpxUri = draft.gpxUri.takeIf(String::isNotBlank)?.let(Uri::parse),
        gpxName = draft.gpxName,
    )
}

private class StoredRecordingMemory(
    private val preferences: SharedPreferences,
) : LiveTrackingRecordingMemory {
    override var lastRecordingStartedAtMillis: Long
        get() = preferences.getLong(KEY_LAST_RECORDING, 0L)
        set(value) = preferences.edit().putLong(KEY_LAST_RECORDING, value).apply()

    override var recordingStartedLiveTracking: Boolean
        get() = preferences.getBoolean(KEY_STARTED_LIVE, false)
        set(value) = preferences.edit().putBoolean(KEY_STARTED_LIVE, value).apply()

    private companion object {
        const val KEY_LAST_RECORDING = "last_recording_started_at"
        const val KEY_STARTED_LIVE = "recording_started_live_tracking"
    }
}
