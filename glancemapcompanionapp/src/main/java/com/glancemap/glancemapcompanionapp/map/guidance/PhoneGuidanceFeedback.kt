package com.glancemap.glancemapcompanionapp.map.guidance

import android.os.SystemClock
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.trailcore.guidance.TrailGuidanceMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What [PhoneGuidanceFeedback] uses from the recording service: its own scope and location lock, never copies. */
internal data class PhoneGuidanceFeedbackHost(
    val scope: CoroutineScope,
    val lock: Mutex,
    val preferences: () -> PhoneGuidanceFeedbackPreferences,
    val cues: PhoneGuidanceFeedbackOutput,
    val lastFixElapsedRealtimeMillis: () -> Long?,
    val deliveryIntervalMillis: () -> Long,
    val publishLocationUnavailable: (PhoneGuidanceMessage) -> Unit,
    val log: (String) -> Unit,
)

/**
 * Decides when phone guidance gives off-route, back-on-route and arrival feedback, repeats the off-route alert while
 * the fix stays fresh, holds it while the next fix is late, and logs each delivery. The voice and vibration
 * themselves come from [PhoneGuidanceFeedbackOutput].
 */
internal class PhoneGuidanceFeedback(
    private val host: PhoneGuidanceFeedbackHost,
) {
    private var guidanceOffRouteFeedbackJob: Job? = null
    private val serviceScope get() = host.scope
    private val locationLock get() = host.lock
    private val guidanceFeedbackPreferences get() = host.preferences()
    private val guidanceCues get() = host.cues
    private val guidanceLastFixElapsedRealtimeMillis get() = host.lastFixElapsedRealtimeMillis()
    private val locationDeliveryIntervalMillis get() = host.deliveryIntervalMillis()
    private val vibrator get() = guidanceCues.vibrator
    private val guidanceSpeechReady get() = guidanceCues.guidanceSpeechReady

    /** Stops the repeating off-route alert. */
    fun cancelRepeat() {
        guidanceOffRouteFeedbackJob?.cancel()
        guidanceOffRouteFeedbackJob = null
    }

    fun handleGuidanceFeedback(event: PhoneGuidanceFeedbackEvent?) {
        when (event) {
            PhoneGuidanceFeedbackEvent.OFF_ROUTE -> {
                logGuidanceFeedbackTransition("off_route")
                startOffRouteFeedback()
            }
            PhoneGuidanceFeedbackEvent.BACK_ON_ROUTE -> {
                guidanceOffRouteFeedbackJob?.cancel()
                guidanceOffRouteFeedbackJob = null
                val settings = guidanceFeedbackPreferences.load()
                logGuidanceFeedbackTransition("back_on_route", settings)
                if (settings.offRouteAlertsEnabled && settings.hapticsEnabled) guidanceCues.vibrateForGuidanceRecovery()
                if (settings.offRouteAlertsEnabled && settings.voiceEnabled) {
                    guidanceCues.speakGuidanceFeedback(R.string.phone_guidance_speech_back_on_route)
                }
            }
            PhoneGuidanceFeedbackEvent.ARRIVAL -> {
                guidanceOffRouteFeedbackJob?.cancel()
                guidanceOffRouteFeedbackJob = null
                val settings = guidanceFeedbackPreferences.load()
                logGuidanceFeedbackTransition("arrival", settings)
                if (settings.hapticsEnabled) guidanceCues.vibrateForGuidanceArrival()
                if (settings.voiceEnabled) guidanceCues.speakGuidanceFeedback(R.string.phone_guidance_speech_arrived)
            }
            null -> Unit
        }
    }

    fun startOffRouteFeedback() {
        if (guidanceOffRouteFeedbackJob?.isActive == true) return
        guidanceOffRouteFeedbackJob =
            serviceScope.launch {
                while (true) {
                    var freshness = PhoneGuidanceLocationFreshness.LOST
                    locationLock.withLock {
                        val current = PhoneGuidanceSessionStore.state.value
                        if (current.session == null || current.paused) return@launch
                        if (current.guidance?.mode != TrailGuidanceMode.FOLLOW_ROUTE ||
                            current.guidance.offRoute != true
                        ) {
                            return@launch
                        }
                        freshness =
                            phoneGuidanceLocationFreshness(
                                guidanceLastFixElapsedRealtimeMillis,
                                SystemClock.elapsedRealtime(),
                                locationDeliveryIntervalMillis,
                            )
                        if (freshness == PhoneGuidanceLocationFreshness.LATE) return@withLock
                        if (freshness == PhoneGuidanceLocationFreshness.LOST) {
                            publishGuidanceLocationUnavailable(PhoneGuidanceMessage.GPS_UNAVAILABLE)
                            return@launch
                        }
                        val settings = guidanceFeedbackPreferences.load()
                        if (!settings.offRouteAlertsEnabled) return@launch
                        if (settings.hapticsEnabled) guidanceCues.vibrateForGuidanceOffRoute()
                        if (settings.voiceEnabled) {
                            guidanceCues.speakGuidanceFeedback(R.string.phone_guidance_speech_off_route)
                        }
                        logGuidanceFeedbackDelivery("off_route_repeat", settings)
                    }
                    // A due alert waits for the next fresh fix instead of repeating from an old position.
                    val waitsForFix = freshness == PhoneGuidanceLocationFreshness.LATE
                    delay(if (waitsForFix) LATE_FIX_CHECK_MILLIS else offRouteRepeatMillis())
                }
            }
    }

    private fun offRouteRepeatMillis(): Long = guidanceFeedbackPreferences.load().offRouteRepeatSeconds * 1_000L

    private fun logGuidanceFeedbackTransition(
        transition: String,
        settings: PhoneGuidanceFeedbackSettings = guidanceFeedbackPreferences.load(),
    ) {
        val channels = guidanceFeedbackChannels(settings)
        val outcome = if (channels.isEmpty()) "suppressed" else "delivered"
        val reason = if (channels.isEmpty()) guidanceFeedbackSuppressionReason(settings) else "transition"
        logEvent(
            "event=guidance_feedback transition=$transition outcome=$outcome reason=$reason " +
                "channels=${channels.ifEmpty { listOf("none") }.joinToString(",")}",
        )
    }

    private fun logGuidanceFeedbackDelivery(
        source: String,
        settings: PhoneGuidanceFeedbackSettings,
    ) {
        val channels = guidanceFeedbackChannels(settings)
        val outcome = if (channels.isEmpty()) "suppressed" else "delivered"
        val reason = if (channels.isEmpty()) guidanceFeedbackSuppressionReason(settings) else source
        logEvent(
            "event=guidance_alert outcome=$outcome reason=$reason " +
                "channels=${channels.ifEmpty { listOf("none") }.joinToString(",")}",
        )
    }

    private fun guidanceFeedbackChannels(settings: PhoneGuidanceFeedbackSettings): List<String> =
        buildList {
            if (settings.hapticsEnabled && vibrator?.hasVibrator() == true) add("haptics")
            if (settings.voiceEnabled && guidanceSpeechReady) add("voice")
        }

    private fun guidanceFeedbackSuppressionReason(settings: PhoneGuidanceFeedbackSettings): String =
        when {
            !settings.hapticsEnabled && !settings.voiceEnabled -> "feedback_disabled"
            settings.hapticsEnabled && vibrator?.hasVibrator() != true -> "haptics_unavailable"
            settings.voiceEnabled && !guidanceSpeechReady -> "voice_unavailable"
            else -> "feedback_unavailable"
        }

    private fun publishGuidanceLocationUnavailable(message: PhoneGuidanceMessage) {
        host.publishLocationUnavailable(message)
    }

    private fun logEvent(message: String) = host.log(message)

    private companion object {
        const val LATE_FIX_CHECK_MILLIS = 1_000L
    }
}
