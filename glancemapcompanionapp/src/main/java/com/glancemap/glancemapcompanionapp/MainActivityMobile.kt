package com.glancemap.glancemapcompanionapp

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneBatteryTelemetry
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneMemoryPressureDiagnostics
import com.glancemap.glancemapcompanionapp.diagnostics.PhonePerformanceTelemetry
import com.glancemap.glancemapcompanionapp.filepicker.FilePickerScreen
import com.glancemap.glancemapcompanionapp.gpxopen.PhoneGpxOpenViewModel
import com.glancemap.glancemapcompanionapp.health.HealthConnectAutoSendEffect
import com.glancemap.glancemapcompanionapp.layout.CompanionLayoutProvider
import com.glancemap.glancemapcompanionapp.layout.keepPortraitLockApplied
import com.glancemap.glancemapcompanionapp.livetracking.LiveTrackingOpenIntentContract
import com.glancemap.glancemapcompanionapp.livetracking.LiveTrackingStopReconciliationWork
import com.glancemap.glancemapcompanionapp.localization.PhoneAppLanguageSettings
import com.glancemap.glancemapcompanionapp.map.location.LocalPhoneLocationExpected
import com.glancemap.glancemapcompanionapp.map.location.hasPhoneMapLocationPermission
import com.glancemap.glancemapcompanionapp.map.location.phoneMapLocationPermissions
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundlePopupRequests
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiViewModel
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryViewModel
import com.glancemap.glancemapcompanionapp.routes.TripLibraryHost
import com.glancemap.glancemapcompanionapp.routes.TripPlanViewModel
import com.glancemap.glancemapcompanionapp.transfer.FileTransferViewModel
import com.glancemap.glancemapcompanionapp.transfer.GeneratedPhoneFile
import com.glancemap.glancemapcompanionapp.transfer.WatchGpxSaveIntentContract
import com.glancemap.glancemapcompanionapp.transfer.isGpxUri
import com.glancemap.glancemapcompanionapp.ui.theme.GlanceMapTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.mapsforge.map.android.graphics.AndroidGraphicFactory

class MainActivityMobile : ComponentActivity() {
    private var incomingUris by mutableStateOf<List<Uri>>(emptyList())
    private var incomingIntentToken by mutableStateOf(0L)
    private var openSendToWatchToken by mutableStateOf(0L)

    // Rotation and Recents deliver the same intent again; its files were already offered once.
    private var incomingIsRepeated = false
    private var pendingWatchGpxSaveFiles by mutableStateOf<List<GeneratedPhoneFile>>(emptyList())
    private var pendingWatchGpxSaveToken by mutableStateOf(0L)
    private var openLiveTrackingToken by mutableStateOf(0L)

    override fun onCreate(savedInstanceState: Bundle?) {
        PhoneAppLanguageSettings.applyLegacy(this)
        super.onCreate(savedInstanceState)
        AndroidGraphicFactory.createInstance(application)
        PhoneDebugCapture.initialize(applicationContext)
        PhoneMemoryPressureDiagnostics.install(applicationContext)
        PhoneBatteryTelemetry.install(applicationContext)
        PhonePerformanceTelemetry.attach(this)
        keepPhoneClockFormatCurrent()
        keepPortraitLockApplied()
        runCatching { LiveTrackingStopReconciliationWork.enqueuePending(applicationContext) }

        handleLaunchIntent(intent, isRecreated = savedInstanceState != null)

        setContent {
            val locationExpected = requestPhoneMapLocationPermission()
            HealthConnectAutoSendEffect()
            GlanceMapTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    val vm: FileTransferViewModel = viewModel()
                    val routeLibraryViewModel: RouteLibraryViewModel =
                        viewModel(factory = RouteLibraryViewModel.Factory)
                    val tripPlanViewModel: TripPlanViewModel = viewModel(factory = TripPlanViewModel.Factory)
                    val phoneMapPoiViewModel: PhoneMapPoiViewModel = viewModel(factory = PhoneMapPoiViewModel.Factory)
                    val gpxOpenViewModel: PhoneGpxOpenViewModel = viewModel(factory = PhoneGpxOpenViewModel.Factory)
                    TripLibraryHost(tripPlanViewModel, phoneMapPoiViewModel)

                    LaunchedEffect(incomingIntentToken) {
                        val uris = incomingUris
                        if (uris.isEmpty()) return@LaunchedEffect

                        persistIncomingPermissions(uris)
                        val repeated = incomingIsRepeated
                        val onlyGpx =
                            withContext(Dispatchers.IO) { uris.all { isGpxUri(this@MainActivityMobile, it) } }
                        if (!onlyGpx) {
                            vm.loadFilesFromUris(this@MainActivityMobile, uris)
                            if (!repeated) openSendToWatchToken = incomingIntentToken
                        } else if (!repeated) {
                            gpxOpenViewModel.open(uris)
                        }
                    }

                    CompanionLayoutProvider(activity = this@MainActivityMobile) {
                        CompositionLocalProvider(LocalPhoneLocationExpected provides locationExpected) {
                            FilePickerScreen(
                                viewModel = vm,
                                routeLibraryViewModel = routeLibraryViewModel,
                                tripPlanViewModel = tripPlanViewModel,
                                phoneMapPoiViewModel = phoneMapPoiViewModel,
                                openSendToWatchToken = openSendToWatchToken,
                                openLiveTrackingToken = openLiveTrackingToken,
                                watchGpxSaveToken = pendingWatchGpxSaveToken,
                                watchGpxSaveFiles = pendingWatchGpxSaveFiles,
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // A backgrounded app can be ended without warning, so write the running summaries while it still can.
        PhoneDebugCapture.checkpoint()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(PhoneAppLanguageSettings.applyLegacy(this, newConfig))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent, isRecreated = false)
    }

    private fun handleLaunchIntent(
        intent: Intent?,
        isRecreated: Boolean,
    ) {
        val flags = intent?.flags ?: 0
        incomingIsRepeated = isRecreated || flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        when (intent?.action) {
            WatchGpxSaveIntentContract.ACTION_SAVE_WATCH_GPX -> updateWatchGpxSaveRequest(intent)
            LiveTrackingOpenIntentContract.ACTION_OPEN_LIVE_TRACKING -> openLiveTracking()
            // After rotation the popup keeps its own open state, so the request is not repeated.
            PhoneOfflineBundlePopupRequests.ACTION_OPEN ->
                if (!incomingIsRepeated) PhoneOfflineBundlePopupRequests.request()
            else -> updateIncomingSelection(intent)
        }
    }

    private fun openLiveTracking() {
        openLiveTrackingToken = SystemClock.elapsedRealtimeNanos()
    }

    private fun updateWatchGpxSaveRequest(intent: Intent) {
        val uri = intent.data ?: return
        val fileName =
            intent
                .getStringExtra(WatchGpxSaveIntentContract.EXTRA_FILE_NAME)
                ?.takeIf { it.isNotBlank() }
                ?: uri.lastPathSegment
                ?: "watch-track.gpx"
        pendingWatchGpxSaveFiles = listOf(GeneratedPhoneFile(uri = uri, fileName = fileName))
        pendingWatchGpxSaveToken = SystemClock.elapsedRealtimeNanos()
    }

    private fun updateIncomingSelection(intent: Intent?) {
        logIncomingIntent(intent)
        val uris = extractIncomingUris(intent)
        if (uris.isEmpty()) return
        incomingUris = uris
        incomingIntentToken = SystemClock.elapsedRealtimeNanos()
    }

    private fun extractIncomingUris(intent: Intent?): List<Uri> {
        if (intent == null) return emptyList()

        val uris = LinkedHashSet<Uri>()
        intent.data?.let(uris::add)

        val stream: Uri? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
        when (stream) {
            null -> Unit
            else -> uris += stream
        }

        val extraStreams =
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                }
            }.getOrNull().orEmpty()
        uris += extraStreams

        val clipData = intent.clipData
        if (clipData != null) {
            for (index in 0 until clipData.itemCount) {
                clipData.getItemAt(index)?.uri?.let(uris::add)
            }
        }

        return uris.toList()
    }

    private fun logIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val data = intent.data
        Log.d(
            "GpxOpenIntent",
            "action=${intent.action} type=${intent.type ?: "none"} " +
                "scheme=${data?.scheme ?: "none"} host=${data?.host ?: "none"} flags=${intent.flags}",
        )
    }
}

private fun ComponentActivity.persistIncomingPermissions(uris: List<Uri>) {
    if (intent.flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION == 0) return
    uris.forEach { uri ->
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {
            // Ignore providers that do not expose persistable permissions.
        }
    }
}

/** Asks for location when the app starts without it. Returns false once the user has refused. */
@Composable
private fun requestPhoneMapLocationPermission(): Boolean {
    val context = LocalContext.current
    var refused by remember { mutableStateOf(false) }
    val locationPermissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions(),
            onResult = { answers -> refused = answers.values.none { granted -> granted } },
        )
    LaunchedEffect(Unit) {
        if (!context.hasPhoneMapLocationPermission()) {
            locationPermissionLauncher.launch(phoneMapLocationPermissions)
        }
    }
    return !refused
}

/**
 * Resolves the profile's 12/24-hour choice before the first screen formats a time, and again on
 * every resume, because "System" follows the phone's setting, which may change while the app is away.
 */
private fun ComponentActivity.keepPhoneClockFormatCurrent() {
    val preferences = PhoneGeneralSettingsPreferences(applicationContext)
    preferences.load()
    lifecycle.addObserver(
        LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) preferences.load()
        },
    )
}
