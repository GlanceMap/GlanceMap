package com.glancemap.glancemapcompanionapp.livetracking

/*
 * Edits made on the settings page. Each clears the last save message, since it no longer describes the
 * form.
 */

internal fun LiveTrackingScreenState.changeUserName(value: String) {
    userName = value
    saveSettingsStatusMessage = null
}

internal fun LiveTrackingScreenState.changeNotificationEmailInput(value: String) {
    notificationEmailInput = value
    saveSettingsStatusMessage = null
}

internal fun LiveTrackingScreenState.addNotificationEmail(email: String) {
    notificationEmailAddresses = notificationEmailAddresses + email
    saveSettingsStatusMessage = null
}

internal fun LiveTrackingScreenState.removeNotificationEmail(email: String) {
    notificationEmailAddresses = notificationEmailAddresses - email
    saveSettingsStatusMessage = null
}

internal fun LiveTrackingScreenState.changeAlertRecipientInput(value: String) {
    alertRecipientInput = value
    alertRecipientStatusMessage = null
    saveSettingsStatusMessage = null
}

internal fun LiveTrackingScreenState.removeAlertRecipient(recipient: String) {
    alertRecipients = alertRecipients - recipient
    alertRecipientWarning = null
    saveSettingsStatusMessage = null
}

/** Keeps digits only, except "-1", which turns the no-movement alert off. */
internal fun LiveTrackingScreenState.changeStuckAlarmMinutes(value: String) {
    stuckAlarmMinutes =
        if (value == "-1") {
            value
        } else {
            value.filter(Char::isDigit)
        }
    saveSettingsStatusMessage = null
}

internal fun LiveTrackingScreenState.changeUpdateIntervalSeconds(value: Int) {
    updateIntervalSeconds = value
    saveSettingsStatusMessage = null
}
