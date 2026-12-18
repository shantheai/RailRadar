package com.railradar.android.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

sealed interface AppResult<out T> {
  data class Success<T>(val data: T) : AppResult<T>
  data class Error(val message: String, val cause: Throwable? = null) : AppResult<Nothing>
  data object Loading : AppResult<Nothing>
}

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
        trySend(networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
      }
    }
    connectivityManager.registerDefaultNetworkCallback(callback)
    awaitClose { connectivityManager.unregisterNetworkCallback(callback) }
  }.distinctUntilChanged()

  fun checkCurrentlyOnline(): Boolean {
    val active = connectivityManager.activeNetwork ?: return false
    val caps = connectivityManager.getNetworkCapabilities(active) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
  }
}
