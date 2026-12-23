package com.glancemap.glancemapcompanionapp.livetracking

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.layout.companionAdaptiveSpec

/**
 * The live tracking destination: the main page (session, planned route, recorded tracks) and the setup
 * page (join a group, then its settings), with the dialogs of starting a session.
 */
@Composable
fun LiveTrackingScreen(
    onBack: () -> Unit,
    onOpenQuickGuide: () -> Unit,
    lastTransferGpxUri: Uri? = null,
    lastTransferGpxName: String = "",
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    LaunchedEffect(Unit) { LiveTrackingActiveSessionStore.showInterrupted(context) }
    val sessionState by LiveTrackingSessionStore.state.collectAsStateWithLifecycle()
    val state = rememberLiveTrackingScreenState()
    val activeSessionTrackingUrl = LiveTrackingActiveSessionStore.load(context)?.settings?.trackingUrl
    val effectiveTrackingUrl = ArkluzTrackingEndpoint.resolveUrl(activeSessionTrackingUrl, state.trackingEndpoint)
    val settings = rememberLiveTrackingSettings(state, effectiveTrackingUrl)
    val scope =
        LiveTrackingScreenScope(
            state = state,
            context = context,
            textResources = LocalResources.current,
            coroutineScope = coroutineScope,
            inputs = LiveTrackingScreenInputs(sessionState, effectiveTrackingUrl, activeSessionTrackingUrl, settings),
        )
    LiveTrackingPlanResetEffect(scope)
    val launchers = rememberLiveTrackingLaunchers(scope)
    LiveTrackingScreenContent(
        scope = scope,
        args = LiveTrackingScreenArgs(onBack, onOpenQuickGuide, lastTransferGpxUri, lastTransferGpxName),
        launchers = launchers,
    )
}

@Composable
private fun LiveTrackingScreenContent(
    scope: LiveTrackingScreenScope,
    args: LiveTrackingScreenArgs,
    launchers: LiveTrackingLaunchers,
) {
    val state = scope.state
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        val adaptive =
            remember(maxWidth, maxHeight, fontScale) {
                companionAdaptiveSpec(
                    windowWidth = maxWidth,
                    windowHeight = maxHeight,
                    fontScale = fontScale,
                )
            }
        val compactLayout = adaptive.useCompactPageLayout
        val layout =
            LiveTrackingPageLayout(
                mainScrollState = rememberScrollState(),
                setupScrollState = rememberScrollState(),
                contentSpacing = if (compactLayout) 6.dp else 10.dp,
                isCompactLayout = compactLayout,
                adaptive = adaptive,
            )

        LiveTrackingSmsWarningEffect(scope)
        LiveTrackingStartEffects(scope)
        BackHandler(enabled = state.page == LiveTrackingPage.SETUP) { scope.leaveSetupPage() }

        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(if (compactLayout) 6.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(layout.contentSpacing),
        ) {
            when {
                state.page == LiveTrackingPage.MAIN -> LiveTrackingMainPage(scope, args, launchers, layout)
                !state.isConnected -> LiveTrackingLoginPage(scope, layout)
                else -> LiveTrackingSettingsPage(scope, launchers.contacts, layout)
            }
        }
        UseLastTransferGpxDialog(scope, args, launchers.gpxPicker)
        LiveTrackingStartDialogs(scope, launchers.start)
        ChangeGroupDialog(scope)
        UnsavedSettingsDialog(scope)
        UnsupportedSmsRecipientsDialog(state)
    }
}
