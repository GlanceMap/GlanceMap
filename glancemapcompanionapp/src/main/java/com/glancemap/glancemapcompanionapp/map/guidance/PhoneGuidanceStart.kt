package com.glancemap.glancemapcompanionapp.map.guidance

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.recording.PhoneMapLocationContext
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Starts phone guidance on a route. [launch] returns false while another start is in progress or guidance is
 * already running; [startingKey] names the route being started meanwhile.
 */
internal class PhoneGuidanceStart(
    val startingKey: String?,
    val launch: (key: String, loadRoute: suspend () -> PhoneGuidanceRouteDraft, onStarted: () -> Unit) -> Boolean,
)

/** Start on a Library GPX and Start in the Hike header share this, so only one start runs at a time. */
@Suppress("TooGenericExceptionCaught") // Keeps the existing failure handling unchanged.
@Composable
internal fun rememberPhoneGuidanceStart(phoneGuidanceState: PhoneGuidanceUiState): PhoneGuidanceStart {
    val context = LocalContext.current
    val resources = LocalResources.current
    val coroutineScope = rememberCoroutineScope()
    var guidanceStartingKey by remember { mutableStateOf<String?>(null) }
    val guidanceStartGate = remember { PhoneGuidanceStartGate() }
    DisposableEffect(guidanceStartGate) {
        onDispose { guidanceStartGate.invalidate() }
    }
    LaunchedEffect(phoneGuidanceState.session, phoneGuidanceState.message) {
        if (phoneGuidanceState.endsGuidanceStart()) {
            guidanceStartGate.completeCurrent()
            guidanceStartingKey = null
        }
    }
    return PhoneGuidanceStart(guidanceStartingKey) launch@{ key, loadRoute, onStarted ->
        val alreadyActive = phoneGuidanceState.isGuidanceActiveOrLoading()
        if (guidanceStartingKey != null || alreadyActive) return@launch false
        val generation = guidanceStartGate.begin(alreadyActive = alreadyActive) ?: return@launch false
        guidanceStartingKey = key
        coroutineScope.launch {
            var serviceStarted = false
            try {
                check(PhoneMapLocationContext.hasPermission(context)) {
                    resources.getString(R.string.phone_guidance_location_permission_required)
                }
                val routeDraft = withContext(Dispatchers.IO) { loadRoute() }
                if (!guidanceStartGate.isCurrent(generation)) return@launch
                withContext(Dispatchers.IO) { PhoneGuidanceDraftStore(context).saveRoute(routeDraft) }
                if (!guidanceStartGate.isCurrent(generation)) return@launch
                PhoneGuidanceSessionStore.publish(PhoneGuidanceUiState(message = PhoneGuidanceMessage.LOADING))
                PhoneRecordingService.request(context, PhoneRecordingService.ACTION_GUIDANCE_START)
                serviceStarted = true
                onStarted()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (guidanceStartGate.isCurrent(generation)) {
                    PhoneGuidanceSessionStore.publish(PhoneGuidanceUiState(message = PhoneGuidanceMessage.FAILED))
                    Toast
                        .makeText(
                            context,
                            error.message ?: resources.getString(R.string.phone_guidance_start_failed),
                            Toast.LENGTH_LONG,
                        ).show()
                }
            } finally {
                if (!serviceStarted && guidanceStartGate.complete(generation)) guidanceStartingKey = null
            }
        }
        true
    }
}

/** A running session or a failed start ends the start in progress. */
private fun PhoneGuidanceUiState.endsGuidanceStart(): Boolean =
    session != null ||
        message == PhoneGuidanceMessage.FAILED

private fun PhoneGuidanceUiState.isGuidanceActiveOrLoading(): Boolean =
    session != null ||
        message == PhoneGuidanceMessage.LOADING
