package com.glancemap.glancemapcompanionapp.livetracking

import android.app.NotificationManager
import android.app.Service
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import androidx.core.app.ServiceCompat

private const val NOTIFICATION_ID = 42

/** Shown, translated, by the notification and the live tracking page while an interrupted session waits. */
internal const val LIVE_TRACKING_INTERRUPTED = "Android stopped live tracking. Tap Resume to continue."

/**
 * What [LiveTrackingService] found when it was asked to carry on with the saved session, and what it answers
 * Android. A refused session is not redelivered: Android would start the service again only to refuse it again,
 * so it stays saved until the user resumes or stops it.
 */
internal enum class LiveTrackingRestore(
    val startResult: Int,
) {
    NO_SESSION(Service.START_REDELIVER_INTENT),
    RUNNING(Service.START_REDELIVER_INTENT),
    REFUSED(Service.START_NOT_STICKY),
    ;

    val isRunning: Boolean get() = this == RUNNING
}

internal val LiveTrackingRecoveryMode.restoringMessage: String
    get() =
        when (this) {
            LiveTrackingRecoveryMode.STOPPING -> "Waiting to confirm stop"
            LiveTrackingRecoveryMode.PAUSED -> "Live tracking paused"
            LiveTrackingRecoveryMode.ACTIVE -> "Restoring live tracking"
        }

/**
 * The foreground state of [LiveTrackingService]. Android 12 refuses a foreground service that is restarted while the
 * app is in the background, and Android 14 one without the location permission.
 */
internal class LiveTrackingForeground(
    private val service: Service,
    private val notifications: LiveTrackingNotifications,
) {
    private val notificationManager get() = service.getSystemService(NotificationManager::class.java)

    /** False when Android refuses; the saved session is then untouched. */
    fun start(text: String): Boolean {
        val type =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            } else {
                0
            }
        return try {
            ServiceCompat.startForeground(
                service,
                NOTIFICATION_ID,
                notifications.buildNotification(text).build(),
                type,
            )
            LiveTrackingActiveSessionStore.setInterrupted(service, false)
            true
        } catch (error: IllegalStateException) {
            // Includes ForegroundServiceStartNotAllowedException, which does not exist before Android 12.
            recordRefusal(error)
        } catch (error: SecurityException) {
            recordRefusal(error)
        }
    }

    private fun recordRefusal(error: RuntimeException): Boolean {
        recordLiveTrackingDelivery(
            LiveTrackingDeliveryDiagnostic("foreground_refused", failure = error.toLiveTrackingFailureCode()),
        )
        return false
    }

    fun update(text: String) {
        notificationManager.notify(NOTIFICATION_ID, notifications.buildNotification(text).build())
    }

    /** Tells the user that the saved session waits for them, and ends the service. */
    fun reportInterrupted() {
        LiveTrackingActiveSessionStore.setInterrupted(service, true)
        LiveTrackingSessionStore.setPaused(status = LIVE_TRACKING_INTERRUPTED)
        val message =
            if (hasLocationPermission(service)) LIVE_TRACKING_INTERRUPTED else "Location permission is required"
        notificationManager.notify(NOTIFICATION_ID, notifications.buildInterruptedNotification(message).build())
        service.stopSelf()
    }

    /** Also removes the notification of a session that ended without being in the foreground. */
    fun stop() {
        ServiceCompat.stopForeground(service, ServiceCompat.STOP_FOREGROUND_REMOVE)
        notificationManager.cancel(NOTIFICATION_ID)
    }
}

internal fun ArkluzLocationUpdate.toAndroidLocation(): Location =
    Location("saved_live_tracking").also {
        it.latitude = latitude
        it.longitude = longitude
        it.time = epochMilliseconds
        it.accuracy = accuracyMeters
        altitudeMeters?.let { value -> it.altitude = value }
        speedMetersPerSecond?.let { value -> it.speed = value }
    }
