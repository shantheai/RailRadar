package com.railradar.android.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

class NetworkMonitor(context: Context) {
  private val connectivityManager =
    context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

  val isOnline: Flow<Boolean> = callbackFlow {
    trySend(checkCurrentlyOnline())
    val callback = object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(network: Network) {
        trySend(checkCurrentlyOnline())
      }

      override fun onLost(network: Network) {
        trySend(checkCurrentlyOnline())
      }

      override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
        trySend(hasValidatedInternet(networkCapabilities))
      }
    }
    val registered = runCatching {
      connectivityManager.registerDefaultNetworkCallback(callback)
    }.isSuccess
    awaitClose {
      if (registered) {
        runCatching { connectivityManager.unregisterNetworkCallback(callback) }
      }
    }
  }.distinctUntilChanged()

  fun checkCurrentlyOnline(): Boolean {
    val active = connectivityManager.activeNetwork ?: return false
    val caps = connectivityManager.getNetworkCapabilities(active) ?: return false
    return hasValidatedInternet(caps)
  }

  private fun hasValidatedInternet(caps: NetworkCapabilities): Boolean {
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
  }
}
