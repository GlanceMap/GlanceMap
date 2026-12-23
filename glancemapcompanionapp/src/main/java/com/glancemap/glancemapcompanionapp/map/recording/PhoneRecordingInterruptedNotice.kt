package com.glancemap.glancemapcompanionapp.map.recording

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import com.glancemap.glancemapcompanionapp.R

/**
 * Says that Android refused to restart the service in the background, so the recording stopped. Its draft is kept and
 * resumes when the map opens; without this notice nothing would say so until then.
 */
internal class PhoneRecordingInterruptedNotice(
    private val context: Context,
    private val channelId: String,
    private val openApp: () -> PendingIntent,
) {
    private val manager get() = context.getSystemService(NotificationManager::class.java)

    fun show() {
        val text = context.getString(R.string.phone_rec_notification_interrupted)
        val notification =
            NotificationCompat
                .Builder(context, channelId)
                .setSmallIcon(R.mipmap.ic_launcher_companionapp_foreground)
                .setContentTitle(context.getString(R.string.phone_rec_notification_title))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setCategory(NotificationCompat.CATEGORY_ERROR)
                .setAutoCancel(true)
                .setContentIntent(openApp())
                .build()
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (_: RuntimeException) {
            // Notifications refused by the platform; the map still resumes the draft when it opens.
        }
    }

    fun cancel() = manager.cancel(NOTIFICATION_ID)

    private companion object {
        /** Next to the running notifications, 4203 and 4204. */
        const val NOTIFICATION_ID = 4205
    }
}
