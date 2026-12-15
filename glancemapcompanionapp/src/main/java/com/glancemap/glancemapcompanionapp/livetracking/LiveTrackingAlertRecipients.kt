package com.glancemap.glancemapcompanionapp.livetracking

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.glancemap.glancemapcompanionapp.R
import kotlinx.coroutines.launch

/** Adds an alert recipient; a phone number is added only once the server confirms it can send SMS to it. */
internal fun LiveTrackingScreenScope.addAlertRecipient(recipient: AlertRecipient) {
    if (state.alertRecipients.any { it.equals(recipient.value, ignoreCase = true) }) {
        state.alertRecipientStatusMessage =
            textResources.getString(R.string.live_tracking_recipient_already_added_error)
        return
    }
    if (recipient.type == AlertRecipientType.EMAIL) {
        state.alertRecipients = state.alertRecipients + recipient.value
        state.alertRecipientInput = ""
        state.alertRecipientStatusMessage = null
        return
    }

    state.isValidatingAlertRecipient = true
    state.alertRecipientStatusMessage = null
    coroutineScope.launch {
        runCatching {
            ArkluzLiveTrackingClient(context).checkSmsSupport(
                trackingUrl = effectiveTrackingUrl,
                phoneNumber = recipient.value,
            )
        }.onSuccess { support ->
            if (support == ArkluzSmsSupport.SUPPORTED) {
                state.alertRecipients = state.alertRecipients + recipient.value
                state.alertRecipientInput = ""
                state.alertRecipientStatusMessage = null
            } else {
                state.alertRecipientStatusMessage =
                    textResources.getString(
                        R.string.live_tracking_sms_alerts_are_not_supported_for_value,
                        recipient.value,
                    )
            }
        }.onFailure { error ->
            state.alertRecipientStatusMessage =
                textResources.getString(
                    R.string.live_tracking_could_not_check_sms_support_value,
                    failureMessage(error),
                )
        }
        state.isValidatingAlertRecipient = false
    }
}

internal suspend fun LiveTrackingScreenScope.unsupportedSmsRecipients(recipients: List<String>): List<String> {
    val client = ArkluzLiveTrackingClient(context)
    return smsAlertRecipients(recipients).filter { phoneNumber ->
        client.checkSmsSupport(
            trackingUrl = effectiveTrackingUrl,
            phoneNumber = phoneNumber,
        ) == ArkluzSmsSupport.UNSUPPORTED
    }
}

internal fun LiveTrackingScreenScope.unsupportedSmsRecipientMessage(phoneNumbers: List<String>): String =
    textResources.getString(
        R.string.live_tracking_sms_alerts_are_not_supported_for_value_2,
        phoneNumbers.joinToString(),
    )

/** On the settings page, warns about saved SMS recipients the server can no longer reach. */
@Composable
internal fun LiveTrackingSmsWarningEffect(scope: LiveTrackingScreenScope) {
    val state = scope.state
    LaunchedEffect(state.page, state.isConnected, state.alertRecipients, scope.effectiveTrackingUrl) {
        if (state.page != LiveTrackingPage.SETUP || !state.isConnected) return@LaunchedEffect
        val phoneNumbers = smsAlertRecipients(state.alertRecipients)
        if (phoneNumbers.isEmpty()) {
            state.alertRecipientWarning = null
            return@LaunchedEffect
        }
        runCatching {
            val client = ArkluzLiveTrackingClient(scope.context)
            phoneNumbers.filter { phoneNumber ->
                client.checkSmsSupport(
                    trackingUrl = scope.effectiveTrackingUrl,
                    phoneNumber = phoneNumber,
                ) == ArkluzSmsSupport.UNSUPPORTED
            }
        }.onSuccess { unsupportedRecipients ->
            state.alertRecipientWarning =
                if (unsupportedRecipients.isEmpty()) {
                    null
                } else {
                    scope.unsupportedSmsRecipientMessage(unsupportedRecipients)
                }
        }
    }
}

internal class LiveTrackingContactPickers(
    val email: ManagedActivityResultLauncher<Intent, ActivityResult>,
    val phone: ManagedActivityResultLauncher<Intent, ActivityResult>,
)

@Composable
internal fun rememberLiveTrackingContactPickers(scope: LiveTrackingScreenScope): LiveTrackingContactPickers {
    val email =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartActivityForResult(),
        ) { result -> scope.onContactEmailPicked(result) }
    val phone =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartActivityForResult(),
        ) { result -> scope.onContactPhonePicked(result) }
    return LiveTrackingContactPickers(email, phone)
}

private fun LiveTrackingScreenScope.onContactEmailPicked(result: ActivityResult) {
    val target = state.emailPickerTarget
    state.emailPickerTarget = null
    if (result.resultCode != Activity.RESULT_OK || target == null) return
    val email =
        result.data
            ?.data
            ?.let { uri -> resolveSelectedContactEmail(context, uri) }
    when {
        email.isNullOrBlank() ->
            state.saveSettingsStatusMessage = textResources.getString(R.string.live_tracking_no_email_address_selected)

        target == EmailPickerTarget.ALERT -> addAlertRecipient(AlertRecipient(email, AlertRecipientType.EMAIL))

        state.notificationEmailAddresses.any { it.equals(email, ignoreCase = true) } ->
            state.saveSettingsStatusMessage = textResources.getString(R.string.live_tracking_email_already_added_error)

        else -> {
            state.notificationEmailAddresses = state.notificationEmailAddresses + email
            state.notificationEmailInput = ""
            state.saveSettingsStatusMessage = null
        }
    }
}

private fun LiveTrackingScreenScope.onContactPhonePicked(result: ActivityResult) {
    if (result.resultCode != Activity.RESULT_OK) return
    val phoneNumber =
        result.data
            ?.data
            ?.let { uri -> resolveSelectedContactPhone(context, uri) }
    if (phoneNumber.isNullOrBlank()) {
        state.alertRecipientStatusMessage =
            textResources.getString(R.string.live_tracking_choose_a_phone_number_with_a_country)
        return
    }
    addAlertRecipient(AlertRecipient(phoneNumber, AlertRecipientType.SMS))
}

/** Opens the contacts app to pick an email for notifications or alerts. */
internal fun LiveTrackingScreenScope.pickContactEmail(
    target: EmailPickerTarget,
    pickers: LiveTrackingContactPickers,
) {
    state.emailPickerTarget = target
    runCatching {
        pickers.email.launch(contactEmailPickerIntent())
    }.onFailure {
        state.emailPickerTarget = null
        state.saveSettingsStatusMessage = textResources.getString(R.string.live_tracking_no_contacts_app_found)
    }
}

internal fun LiveTrackingScreenScope.pickContactPhone(pickers: LiveTrackingContactPickers) {
    runCatching {
        pickers.phone.launch(contactPhonePickerIntent())
    }.onFailure {
        state.alertRecipientStatusMessage = textResources.getString(R.string.live_tracking_no_contacts_app_found)
    }
}
