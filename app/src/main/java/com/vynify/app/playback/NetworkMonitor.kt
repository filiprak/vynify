package com.vynify.app.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Whether the device has a working internet connection, kept up to date while registered. */
class NetworkMonitor(context: Context) {
    private val manager = context.getSystemService(ConnectivityManager::class.java)
    private val _online = MutableStateFlow(manager.isOnline())
    val online: StateFlow<Boolean> = _online.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            _online.value = caps.isOnline()
        }

        override fun onLost(network: Network) {
            _online.value = false
        }
    }

    init {
        manager.registerDefaultNetworkCallback(callback)
    }

    fun close() = manager.unregisterNetworkCallback(callback)

    private companion object {
        fun ConnectivityManager.isOnline() = getNetworkCapabilities(activeNetwork)?.isOnline() == true

        fun NetworkCapabilities.isOnline() =
            hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}
