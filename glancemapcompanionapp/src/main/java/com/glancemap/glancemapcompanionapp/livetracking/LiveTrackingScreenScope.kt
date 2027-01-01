package com.glancemap.glancemapcompanionapp.livetracking

import android.content.Context
import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.coroutines.CoroutineScope

/** What one composition of the live tracking page reads from outside its own state. */
internal data class LiveTrackingScreenInputs(
    val sessionState: LiveTrackingUiState,
    val effectiveTrackingUrl: String,
    val activeSessionTrackingUrl: String?,
    val settings: LiveTrackingSettings,
)

/**
 * Everything the page's actions need, made again on each composition so an action sees the settings and
 * session of the composition it was started from.
 */
internal class LiveTrackingScreenScope(
    val state: LiveTrackingScreenState,
    val context: Context,
    val textResources: Resources,
    val coroutineScope: CoroutineScope,
    val inputs: LiveTrackingScreenInputs,
) {
    val settings: LiveTrackingSettings
        get() = inputs.settings

    val effectiveTrackingUrl: String
        get() = inputs.effectiveTrackingUrl

    fun failureMessage(error: Throwable): String {
        val detail = error.toArkluzFailureDetail()
        return localizedLiveTrackingMessage(detail, textResources::getString)
    }
}

/** The request settings built from the form, remembered until a field they use changes. */
@Composable
internal fun rememberLiveTrackingSettings(
    state: LiveTrackingScreenState,
    effectiveTrackingUrl: String,
): LiveTrackingSettings =
    remember(
        state.group,
        state.participantPassword,
        state.followerPassword,
        state.userName,
        state.notificationEmailAddresses,
        state.notificationEmailInput,
        state.alertRecipients,
        state.alertRecipientInput,
        state.stuckAlarmMinutes,
        state.comments,
        state.selectedGpxUri,
        state.selectedGpxName,
        state.planSent,
        state.trackingEndpoint,
        effectiveTrackingUrl,
        state.updateIntervalSeconds,
    ) {
        LiveTrackingSettings(
            trackingUrl = effectiveTrackingUrl,
            updateIntervalSeconds = state.updateIntervalSeconds,
            group = state.group,
            participantPassword = state.participantPassword,
            followerPassword = state.followerPassword,
            userName = state.userName,
            notificationEmails =
                emailAddressesForRequest(
                    addresses = state.notificationEmailAddresses,
                    pendingInput = state.notificationEmailInput,
                ),
            alertEmails =
                alertRecipientsForRequest(
                    recipients = state.alertRecipients,
                    pendingInput = state.alertRecipientInput,
                ),
            stuckAlarmMinutes = state.stuckAlarmMinutes,
            comments = if (state.planSent) "" else state.comments,
            gpxUri = if (state.planSent) null else state.selectedGpxUri,
            gpxName = state.selectedGpxName,
        )
    }
