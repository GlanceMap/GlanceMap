package com.glancemap.glancemapcompanionapp.livetracking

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
import com.glancemap.glancemapcompanionapp.livetracking.LiveTrackingService.Companion.ACTION_PAUSE
import com.glancemap.glancemapcompanionapp.livetracking.LiveTrackingService.Companion.ACTION_RESUME
import com.glancemap.glancemapcompanionapp.livetracking.LiveTrackingService.Companion.ACTION_STOP

/**
 * Builds the live tracking notification and its channel for [LiveTrackingService]. Its actions still target the
 * service with the same request codes; the service keeps the notification id and posts it.
 */
internal class LiveTrackingNotifications(
    context: Context,
    private val paused: () -> Boolean,
    private val stopping: () -> Boolean,
) : ContextWrapper(context) {
    private val isPaused get() = paused()
    private val isStopping get() = stopping()

    fun buildNotification(text: String): NotificationCompat.Builder = buildNotification(text, isPaused, isStopping)

    /** For a session Android stopped: it can be swiped away, and offers Resume and Stop. */
    fun buildInterruptedNotification(text: String): NotificationCompat.Builder =
        buildNotification(text, isPaused = true, isStopping = false)
            .setContentTitle(getString(R.string.live_tracking_title))
            .setStyle(NotificationCompat.BigTextStyle().bigText(localizedLiveTrackingMessage(text, ::getString)))
            .setOngoing(false)

    private fun buildNotification(
        text: String,
        isPaused: Boolean,
        isStopping: Boolean,
    ): NotificationCompat.Builder {
        val openIntent =
            PendingIntent.getActivity(
                this,
                REQ_OPEN_APP,
                Intent(this, MainActivityMobile::class.java)
                    .setAction(LiveTrackingOpenIntentContract.ACTION_OPEN_LIVE_TRACKING)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val stopIntent =
            PendingIntent.getService(
                this,
                REQ_STOP,
                Intent(this, LiveTrackingService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val pauseResumeIntent =
            PendingIntent.getService(
                this,
                if (isPaused) REQ_RESUME else REQ_PAUSE,
                Intent(this, LiveTrackingService::class.java)
                    .setAction(if (isPaused) ACTION_RESUME else ACTION_PAUSE),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val pauseResumeLabel = getString(if (isPaused) R.string.common_action_resume else R.string.common_action_pause)
        val titleResource =
            if (isStopping) {
                R.string.tracking_notification_live_tracking_stopped
            } else {
                R.string.tracking_notification_live_tracking_running
            }
        val builder =
            NotificationCompat
                .Builder(this, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher_companionapp_foreground)
                .setContentTitle(getString(titleResource))
                .setContentText(localizedLiveTrackingMessage(text, ::getString))
                .setOngoing(true)
                .setAutoCancel(false)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOnlyAlertOnce(true)
                .setContentIntent(openIntent)
        if (!isStopping) {
            builder
                .addAction(0, pauseResumeLabel, pauseResumeIntent)
                .addAction(0, getString(R.string.tracking_notification_stop_live_tracking), stopIntent)
        }
        return builder
    }

    fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.live_tracking_title),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
    }

    private companion object {
        private const val CHANNEL_ID = "live_tracking_channel"
        private const val REQ_OPEN_APP = 4201
        private const val REQ_STOP = 4202
        private const val REQ_PAUSE = 4203
        private const val REQ_RESUME = 4204
    }
}
