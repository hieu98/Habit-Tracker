package com.hdt.habittracker.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf

fun interface NetworkStatus {
    fun isOnline(): Boolean

    /** Starts with the value of now. A fake that never changes does not have to override it. */
    fun online(): Flow<Boolean> = flowOf(isOnline())
}

class DeviceNetworkStatus(private val context: Context) : NetworkStatus {

    private val manager get() = context.getSystemService(ConnectivityManager::class.java)

    /** Not VALIDATED: that fails in networks that block the servers of Google. */
    override fun isOnline() =
        manager.getNetworkCapabilities(manager.activeNetwork)?.hasInternet() == true

    override fun online(): Flow<Boolean> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                trySend(capabilities.hasInternet())
            }

            override fun onLost(network: Network) {
                trySend(false)
            }
        }
        trySend(isOnline())
        manager.registerDefaultNetworkCallback(callback)
        awaitClose { manager.unregisterNetworkCallback(callback) }
    }.distinctUntilChanged()

    private fun NetworkCapabilities.hasInternet() =
        hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}
