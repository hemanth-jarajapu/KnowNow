package com.passion.knownow.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Tells the app whether the device is on a connection that does not cost the user money.
 *
 * "No connection at all" is not an unmetered connection. Treating it as one made the app
 * believe it was on Wi-Fi while the device was in airplane mode, so downloads were started
 * that could never succeed and the queue never showed why it was stuck.
 */
object ConnectivityMonitor {

    fun isUnmetered(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    /**
     * Emits the current state and then every change. The old check was only re-evaluated
     * when the download queue changed, so the "waiting for Wi-Fi" label could stay wrong for
     * as long as the queue was idle.
     */
    fun unmetered(context: Context): Flow<Boolean> = callbackFlow {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        if (manager == null) {
            trySend(false)
            awaitClose { }
            return@callbackFlow
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(isUnmetered(context))
            }

            override fun onLost(network: Network) {
                trySend(isUnmetered(context))
            }

            override fun onCapabilitiesChanged(
                network: Network,
                caps: NetworkCapabilities,
            ) {
                trySend(isUnmetered(context))
            }
        }
        trySend(isUnmetered(context))
        manager.registerDefaultNetworkCallback(callback)
        awaitClose { manager.unregisterNetworkCallback(callback) }
    }.distinctUntilChanged()
}
