package com.glancemap.glancemapcompanionapp.livetracking

import android.content.Context
import android.content.Intent
import android.net.Uri

/** The intents [LiveTrackingService] is started with, their extras, and reading the settings back. */
internal object LiveTrackingServiceIntents {
    const val ACTION_UPDATE_ALERT_SETTINGS =
        "com.glancemap.glancemapcompanionapp.livetracking.UPDATE_ALERT_SETTINGS"
    const val DEFAULT_UPDATE_INTERVAL_SECONDS = 60
    private const val MIN_UPDATE_INTERVAL_SECONDS = 15
    private const val MAX_UPDATE_INTERVAL_SECONDS = 600

    const val EXTRA_GROUP = "group"
    const val EXTRA_TRACKING_URL = "tracking_url"
    const val EXTRA_UPDATE_INTERVAL_SECONDS = "update_interval_seconds"
    const val EXTRA_PARTICIPANT_PASSWORD = "participant_password"
    const val EXTRA_FOLLOWER_PASSWORD = "follower_password"
    const val EXTRA_USER_NAME = "user_name"
    const val EXTRA_NOTIFICATION_EMAILS = "notification_emails"
    const val EXTRA_ALERT_EMAILS = "alert_emails"
    const val EXTRA_STUCK_ALARM_MINUTES = "stuck_alarm_minutes"
    const val EXTRA_COMMENTS = "comments"
    const val EXTRA_GPX_URI = "gpx_uri"
    const val EXTRA_GPX_NAME = "gpx_name"

    fun liveTrackingStartIntent(
        context: Context,
        settings: LiveTrackingSettings,
    ): Intent =
        Intent(context, LiveTrackingService::class.java)
            .putExtra(EXTRA_TRACKING_URL, settings.trackingUrl)
            .putExtra(EXTRA_UPDATE_INTERVAL_SECONDS, settings.updateIntervalSeconds)
            .putExtra(EXTRA_GROUP, settings.group)
            .putExtra(EXTRA_PARTICIPANT_PASSWORD, settings.participantPassword)
            .putExtra(EXTRA_FOLLOWER_PASSWORD, settings.followerPassword)
            .putExtra(EXTRA_USER_NAME, settings.userName)
            .putExtra(EXTRA_NOTIFICATION_EMAILS, settings.notificationEmails)
            .putExtra(EXTRA_ALERT_EMAILS, settings.alertEmails)
            .putExtra(EXTRA_STUCK_ALARM_MINUTES, settings.stuckAlarmMinutes)
            .putExtra(EXTRA_COMMENTS, settings.comments)
            .putExtra(EXTRA_GPX_URI, settings.gpxUri?.toString())
            .putExtra(EXTRA_GPX_NAME, settings.gpxName)

    fun liveTrackingAlertSettingsIntent(
        context: Context,
        notificationEmails: String,
        alertEmails: String,
        stuckAlarmMinutes: String,
    ): Intent =
        Intent(context, LiveTrackingService::class.java)
            .setAction(ACTION_UPDATE_ALERT_SETTINGS)
            .putExtra(EXTRA_NOTIFICATION_EMAILS, notificationEmails)
            .putExtra(EXTRA_ALERT_EMAILS, alertEmails)
            .putExtra(EXTRA_STUCK_ALARM_MINUTES, stuckAlarmMinutes)

    fun Intent.toLiveTrackingSettings(): LiveTrackingSettings? {
        val group = getStringExtra(EXTRA_GROUP).orEmpty()
        val pass = getStringExtra(EXTRA_PARTICIPANT_PASSWORD).orEmpty()
        val user = getStringExtra(EXTRA_USER_NAME).orEmpty()
        if (group.isBlank() || pass.isBlank() || user.isBlank()) return null
        val gpxUri = getStringExtra(EXTRA_GPX_URI)?.takeIf { it.isNotBlank() }?.let(Uri::parse)
        return LiveTrackingSettings(
            trackingUrl =
                getStringExtra(EXTRA_TRACKING_URL)
                    .orEmpty()
                    .ifBlank { ArkluzTrackingEndpoint.defaultUrl },
            updateIntervalSeconds =
                getIntExtra(
                    EXTRA_UPDATE_INTERVAL_SECONDS,
                    DEFAULT_UPDATE_INTERVAL_SECONDS,
                ).coerceIn(MIN_UPDATE_INTERVAL_SECONDS, MAX_UPDATE_INTERVAL_SECONDS),
            group = group,
            participantPassword = pass,
            followerPassword = getStringExtra(EXTRA_FOLLOWER_PASSWORD).orEmpty(),
            userName = user,
            notificationEmails = getStringExtra(EXTRA_NOTIFICATION_EMAILS).orEmpty(),
            alertEmails = getStringExtra(EXTRA_ALERT_EMAILS).orEmpty(),
            stuckAlarmMinutes = getStringExtra(EXTRA_STUCK_ALARM_MINUTES).orEmpty(),
            comments = getStringExtra(EXTRA_COMMENTS).orEmpty(),
            gpxUri = gpxUri,
            gpxName = getStringExtra(EXTRA_GPX_NAME).orEmpty(),
        )
    }
}
