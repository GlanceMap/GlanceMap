package com.glancemap.glancemapcompanionapp.map.source

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassSensorSource
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocationRequestProfile
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocationSource
import com.glancemap.glancemapcompanionapp.map.location.hasPhoneMapLocationPermission

@Composable
internal fun PhoneMapCompassLifecycle(
    source: PhoneCompassSensorSource,
    enabled: Boolean,
    mapCovered: Boolean,
) {
    SideEffect { source.mapListenersPaused = mapCovered }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(source, lifecycleOwner, enabled) {
        if (!enabled) return@DisposableEffect onDispose {}
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> source.start()
                    Lifecycle.Event.ON_PAUSE -> source.stop()
                    else -> Unit
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            source.start()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            source.stop()
        }
    }
}

@Composable
internal fun PhoneMapLocationLifecycle(
    source: PhoneMapLocationSource,
    profile: PhoneMapLocationRequestProfile?,
    hasLocationPermission: Boolean,
    onPermissionChanged: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnPermissionChanged by rememberUpdatedState(onPermissionChanged)
    DisposableEffect(source, lifecycleOwner, profile, hasLocationPermission) {
        fun updateRegistration() {
            val permissionGranted = context.hasPhoneMapLocationPermission()
            if (permissionGranted != hasLocationPermission) {
                currentOnPermissionChanged(permissionGranted)
            }
            if (
                profile != null &&
                permissionGranted &&
                lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            ) {
                source.start(requireNotNull(profile))
            } else {
                source.stop()
            }
        }

        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME,
                    Lifecycle.Event.ON_PAUSE,
                    -> updateRegistration()
                    else -> Unit
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        updateRegistration()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            source.stop()
        }
    }
}
