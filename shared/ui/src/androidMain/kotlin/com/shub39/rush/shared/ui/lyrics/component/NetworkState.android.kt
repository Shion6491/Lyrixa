/*
 * Copyright (C) 2026  Shubham Gorai
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.shub39.rush.shared.ui.lyrics.component

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

private fun NetworkCapabilities?.isWifiLike(): Boolean =
    this != null &&
        (hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))

@Composable
actual fun rememberIsWifiConnected(): Boolean {
    val context = LocalContext.current
    val connectivityManager =
        remember(context) {
            context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE)
                as? ConnectivityManager
        }

    var isWifi by
        remember(connectivityManager) {
            mutableStateOf(
                connectivityManager
                    ?.let { it.getNetworkCapabilities(it.activeNetwork) }
                    .isWifiLike()
            )
        }

    DisposableEffect(connectivityManager) {
        val manager = connectivityManager ?: return@DisposableEffect onDispose {}
        val callback =
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    isWifi = manager.getNetworkCapabilities(network).isWifiLike()
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    capabilities: NetworkCapabilities,
                ) {
                    isWifi = capabilities.isWifiLike()
                }

                override fun onLost(network: Network) {
                    isWifi =
                        manager.getNetworkCapabilities(manager.activeNetwork).isWifiLike()
                }
            }
        runCatching { manager.registerDefaultNetworkCallback(callback) }
        onDispose { runCatching { manager.unregisterNetworkCallback(callback) } }
    }

    return isWifi
}
