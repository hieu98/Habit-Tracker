package com.hdt.habittracker.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

fun interface NetworkStatus {
    fun isOnline(): Boolean
}

class DeviceNetworkStatus(private val context: Context) : NetworkStatus {

    /** Not VALIDATED: that fails in networks that block the servers of Google. */
    override fun isOnline(): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        return manager.getNetworkCapabilities(manager.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }
}
