package io.github.hofheinz.easywalk.ui

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

enum class Connection { NONE, MOBILE, WIFI }

/** The internet connection of the phone right now. */
@Composable
fun rememberConnection(): State<Connection> {
    val manager = LocalContext.current.getSystemService(ConnectivityManager::class.java)
    val state = remember { mutableStateOf(kindOf(manager.getNetworkCapabilities(manager.activeNetwork))) }
    DisposableEffect(manager) {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                state.value = kindOf(networkCapabilities)
            }

            override fun onLost(network: Network) {
                state.value = Connection.NONE
            }
        }
        manager.registerDefaultNetworkCallback(callback)
        onDispose { manager.unregisterNetworkCallback(callback) }
    }
    return state
}

private fun kindOf(network: NetworkCapabilities?) = when {
    network == null || !network.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) -> Connection.NONE
    network.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) -> Connection.WIFI
    else -> Connection.MOBILE
}
