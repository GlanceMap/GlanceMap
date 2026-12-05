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
 * target the service with the same request codes; the service keeps the notification id and posts them.
 */
internal class PhoneRecordingNotifications(
    context: Context,
) : ContextWrapper(context) {
    @Suppress("CyclomaticComplexMethod", "LongMethod") // Keeps the existing branch order unchanged.
    fun buildNotification(): NotificationCompat.Builder {
        val state = PhoneRecordingSessionStore.state.value
        val isPaused = state.session.phase == RecordingSessionPhase.PAUSED
        val open =
            PendingIntent.getActivity(
                this,
                REQUEST_OPEN,
                Intent(this, MainActivityMobile::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val pauseResume =
            servicePendingIntent(
                if (isPaused) ACTION_RESUME else ACTION_PAUSE,
                if (isPaused) REQUEST_RESUME else REQUEST_PAUSE,
            )
        val save = servicePendingIntent(ACTION_SAVE, REQUEST_SAVE)
        val guidanceUi = PhoneGuidanceSessionStore.state.value
        if (guidanceUi.session != null || guidanceUi.message == PhoneGuidanceMessage.LOADING) {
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
            if (state.session.isActive) builder.addAction(0, getString(R.string.phone_rec_save), save)
            return builder
        }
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
            Intent(this, PhoneRecordingService::class.java).setAction(action),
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
    }
}
