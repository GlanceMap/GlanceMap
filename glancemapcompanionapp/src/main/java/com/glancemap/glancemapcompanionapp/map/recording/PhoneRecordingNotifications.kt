package com.glancemap.glancemapcompanionapp.map.recording

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.glancemap.glancemapcompanionapp.MainActivityMobile
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceMessage
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceSessionStore
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceUiState
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingService.Companion.ACTION_GUIDANCE_PAUSE
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingService.Companion.ACTION_GUIDANCE_RESUME
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingService.Companion.ACTION_GUIDANCE_STOP
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingService.Companion.ACTION_PAUSE
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingService.Companion.ACTION_RESUME
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingService.Companion.ACTION_SAVE
import com.glancemap.trailcore.guidance.TrailGuidanceCommand
import com.glancemap.trailcore.guidance.TrailGuidanceMode
import com.glancemap.trailcore.recording.RecordingSessionPhase

/**
 * Builds the recording and guidance notifications and their channels for [PhoneRecordingService]. Its actions still
 * target the service with the same request codes. The service's foreground notification shows guidance while it
 * runs, otherwise recording; while both run, recording also has its own notification, so its pause and save
 * actions stay reachable beside guidance's pause and stop (Android shows at most three actions per notification).
 */
internal class PhoneRecordingNotifications(
    context: Context,
) : ContextWrapper(context) {
    val interruptedNotice = PhoneRecordingInterruptedNotice(this, CHANNEL_ID, ::openAppIntent)

    /** What the notifications last showed; null when they must be posted again whatever they show. */
    @Volatile
    private var shown: PhoneRecordingNotificationContent? = null

    fun buildNotification(): NotificationCompat.Builder {
        val open = openAppIntent()
        val guidanceUi = PhoneGuidanceSessionStore.state.value
        if (guidanceUi.holdsForegroundNotification()) {
            val guidancePaused = guidanceUi.paused
            val command = guidanceUi.guidance?.nextInstruction?.command
            val guidanceText =
                when {
                    guidanceUi.message == PhoneGuidanceMessage.LOADING -> getString(R.string.phone_guidance_loading)
                    guidanceUi.message == PhoneGuidanceMessage.GPS_UNAVAILABLE ->
                        getString(R.string.phone_guidance_notification_gps_unavailable)
                    guidanceUi.message == PhoneGuidanceMessage.PERMISSION_REQUIRED ->
                        getString(R.string.phone_guidance_notification_permission_required)
                    guidancePaused -> getString(R.string.phone_guidance_notification_paused)
                    guidanceUi.guidance?.mode == TrailGuidanceMode.FINISHED ->
                        getString(R.string.phone_guidance_notification_finished)
                    command != null -> getString(guidanceCommandResource(command))
                    else ->
                        getString(
                            R.string.phone_guidance_notification_active,
                            guidanceUi.session?.trackTitle.orEmpty(),
                        )
                }
            val builder =
                NotificationCompat
                    .Builder(this, GUIDANCE_CHANNEL_ID)
                    .setSmallIcon(R.mipmap.ic_launcher_companionapp_foreground)
                    .setContentTitle(getString(R.string.phone_guidance_notification_title))
                    .setContentText(guidanceText)
                    .setCategory(NotificationCompat.CATEGORY_SERVICE)
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setContentIntent(open)
            if (guidanceUi.session != null) {
                builder
                    .addAction(
                        0,
                        getString(
                            if (guidancePaused) {
                                R.string.phone_guidance_notification_resume
                            } else {
                                R.string.phone_guidance_notification_pause
                            },
                        ),
                        servicePendingIntent(
                            if (guidancePaused) ACTION_GUIDANCE_RESUME else ACTION_GUIDANCE_PAUSE,
                            if (guidancePaused) REQUEST_GUIDANCE_RESUME else REQUEST_GUIDANCE_PAUSE,
                        ),
                    ).addAction(
                        0,
                        getString(R.string.phone_guidance_notification_stop),
                        servicePendingIntent(ACTION_GUIDANCE_STOP, REQUEST_GUIDANCE_STOP),
                    )
            }
            return builder
        }
        return buildRecordingNotification(open)
    }

    /**
     * Posts the foreground notification under [id] and posts or removes recording's own notification beside it,
     * unless they already show the current state: every GPS position asks for an update.
     * Returns false when Android refused the foreground notification.
     */
    fun post(id: Int): Boolean {
        val content = currentContent()
        if (content == shown) return true
        val posted =
            try {
                getSystemService(NotificationManager::class.java).notify(id, buildNotification().build())
                true
            } catch (_: RuntimeException) {
                false
            }
        updateSeparateRecordingNotification()
        shown = content.takeIf { posted }
        return posted
    }

    private fun currentContent(): PhoneRecordingNotificationContent =
        phoneRecordingNotificationContent(
            PhoneGuidanceSessionStore.state.value,
            PhoneRecordingSessionStore.state.value.session.phase,
            getSystemService(NotificationManager::class.java).areNotificationsEnabled(),
        )

    /**
     * Shows recording's own notification while guidance holds the foreground one, and removes it otherwise. Once the
     * service has [foregroundStarted], an old [interruptedNotice] goes too.
     */
    fun updateSeparateRecordingNotification(foregroundStarted: Boolean = false) {
        val manager = getSystemService(NotificationManager::class.java)
        shown = null
        if (foregroundStarted) interruptedNotice.cancel()
        try {
            val recordingActive = PhoneRecordingSessionStore.state.value.session.isActive
            if (showsSeparateRecordingNotification(PhoneGuidanceSessionStore.state.value, recordingActive)) {
                manager.notify(SEPARATE_RECORDING_NOTIFICATION_ID, buildRecordingNotification(openAppIntent()).build())
            } else {
                manager.cancel(SEPARATE_RECORDING_NOTIFICATION_ID)
            }
        } catch (_: RuntimeException) {
            // Notifications refused by the platform; the foreground notification and in-app controls remain.
        }
    }

    /**
     * Removes the notifications of a running service, including [foregroundId], which Android keeps when it was posted
     * without the foreground start being accepted. The [interruptedNotice] stays.
     */
    fun cancelRunning(foregroundId: Int) {
        shown = null
        val manager = getSystemService(NotificationManager::class.java)
        manager.cancel(foregroundId)
        manager.cancel(SEPARATE_RECORDING_NOTIFICATION_ID)
    }

    private fun openAppIntent(): PendingIntent =
        PendingIntent.getActivity(
            this,
            REQUEST_OPEN,
            Intent(this, MainActivityMobile::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun buildRecordingNotification(open: PendingIntent): NotificationCompat.Builder {
        val isPaused = PhoneRecordingSessionStore.state.value.session.phase == RecordingSessionPhase.PAUSED
        val pauseResume =
            servicePendingIntent(
                if (isPaused) ACTION_RESUME else ACTION_PAUSE,
                if (isPaused) REQUEST_RESUME else REQUEST_PAUSE,
            )
        val save = servicePendingIntent(ACTION_SAVE, REQUEST_SAVE)
        return NotificationCompat
            .Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_companionapp_foreground)
            .setContentTitle(getString(R.string.phone_rec_notification_title))
            .setContentText(
                getString(
                    if (isPaused) R.string.phone_rec_notification_paused else R.string.phone_rec_notification_recording,
                ),
            ).setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(
                0,
                getString(if (isPaused) R.string.common_action_resume else R.string.common_action_pause),
                pauseResume,
            ).addAction(0, getString(R.string.phone_rec_save), save)
    }

    private fun servicePendingIntent(
        action: String,
        requestCode: Int,
    ): PendingIntent =
        PendingIntent.getService(
            this,
            requestCode,
            // Only a pause reads the source; it tells the diagnostics the notification paused the recording.
            Intent(this, PhoneRecordingService::class.java)
                .setAction(action)
                .putExtra(EXTRA_PHONE_RECORDING_PAUSE_SOURCE, PhoneRecordingPauseSource.NOTIFICATION.value),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        getSystemService(NotificationManager::class.java).apply {
            createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.phone_rec_notification_channel),
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
            createNotificationChannel(
                NotificationChannel(
                    GUIDANCE_CHANNEL_ID,
                    getString(R.string.phone_guidance_notification_channel),
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
        }
    }

    private fun guidanceCommandResource(command: TrailGuidanceCommand): Int =
        when (command) {
            TrailGuidanceCommand.SLIGHT_LEFT -> R.string.phone_guidance_slight_left
            TrailGuidanceCommand.LEFT -> R.string.phone_guidance_left
            TrailGuidanceCommand.SHARP_LEFT -> R.string.phone_guidance_sharp_left
            TrailGuidanceCommand.SLIGHT_RIGHT -> R.string.phone_guidance_slight_right
            TrailGuidanceCommand.RIGHT -> R.string.phone_guidance_right
            TrailGuidanceCommand.SHARP_RIGHT -> R.string.phone_guidance_sharp_right
            TrailGuidanceCommand.FINISH -> R.string.phone_guidance_arrived
            TrailGuidanceCommand.CONTINUE -> R.string.phone_guidance_continue
        }

    private companion object {
        private const val CHANNEL_ID = "phone_recording"
        private const val GUIDANCE_CHANNEL_ID = "phone_guidance"
        private const val REQUEST_OPEN = 4210
        private const val REQUEST_PAUSE = 4211
        private const val REQUEST_RESUME = 4212
        private const val REQUEST_SAVE = 4213
        private const val REQUEST_GUIDANCE_PAUSE = 4220
        private const val REQUEST_GUIDANCE_RESUME = 4221
        private const val REQUEST_GUIDANCE_STOP = 4222

        /** Next to the service's own notification id, 4203. */
        private const val SEPARATE_RECORDING_NOTIFICATION_ID = 4204
    }
}

/** Guidance, once started or while its route loads, takes the service's foreground notification over recording. */
internal fun PhoneGuidanceUiState.holdsForegroundNotification(): Boolean {
    val loadingRoute = message == PhoneGuidanceMessage.LOADING
    return session != null || loadingRoute
}

/** Recording gets its own notification only while guidance holds the foreground one. */
internal fun showsSeparateRecordingNotification(
    guidance: PhoneGuidanceUiState,
    recordingActive: Boolean,
): Boolean = recordingActive && guidance.holdsForegroundNotification()

/** Everything the two notifications show; equal contents need no new post. */
internal data class PhoneRecordingNotificationContent(
    val guidanceShown: Boolean,
    val guidanceSessionTitle: String?,
    val guidanceMessage: PhoneGuidanceMessage,
    val guidancePaused: Boolean,
    val guidanceFinished: Boolean,
    val guidanceCommand: TrailGuidanceCommand?,
    val recordingPhase: RecordingSessionPhase,
    val notificationsEnabled: Boolean,
)

internal fun phoneRecordingNotificationContent(
    guidance: PhoneGuidanceUiState,
    recordingPhase: RecordingSessionPhase,
    notificationsEnabled: Boolean,
): PhoneRecordingNotificationContent =
    PhoneRecordingNotificationContent(
        guidanceShown = guidance.holdsForegroundNotification(),
        guidanceSessionTitle = guidance.session?.trackTitle,
        guidanceMessage = guidance.message,
        guidancePaused = guidance.paused,
        guidanceFinished = guidance.guidance?.mode == TrailGuidanceMode.FINISHED,
        guidanceCommand = guidance.guidance?.nextInstruction?.command,
        recordingPhase = recordingPhase,
        notificationsEnabled = notificationsEnabled,
    )
