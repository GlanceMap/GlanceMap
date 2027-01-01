package com.glancemap.glancemapcompanionapp.weather

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext

/** Whether the phone has a connection that reaches the internet now; true when the system cannot say. */
internal fun Context.hasValidatedInternet(): Boolean {
    val manager = getSystemService(ConnectivityManager::class.java) ?: return true
    return manager.getNetworkCapabilities(manager.activeNetwork)?.reachesInternet() == true
}

/** [hasValidatedInternet], kept up to date while the caller is on screen. */
@Composable
internal fun rememberValidatedInternet(): Boolean {
    val context = LocalContext.current.applicationContext
    val online by produceState(context.hasValidatedInternet(), context) {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return@produceState
        val callback =
            object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(
                    network: Network,
                    capabilities: NetworkCapabilities,
                ) {
                    value = capabilities.reachesInternet()
                }

                override fun onLost(network: Network) {
                    value = false
                }
            }
        val registered =
            runCatching {
                manager.registerDefaultNetworkCallback(callback, Handler(Looper.getMainLooper()))
            }.isSuccess
        awaitDispose { if (registered) manager.unregisterNetworkCallback(callback) }
    }
    return online
}

private fun NetworkCapabilities.reachesInternet(): Boolean =
    hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
