package com.omik.myapplication.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.omik.myapplication.data.settings.PreferencesKintana

/**
 * Réseau validé autorisé pour les fonctions en ligne : Wi-Fi par défaut,
 * réseau mobile uniquement après activation explicite dans les réglages.
 * Les clients utilisent ensuite le Network exact retourné pour éviter un
 * basculement implicite si la connexion change pendant une requête.
 */
class NetworkAccessPolicy(
    context: Context,
    private val preferences: PreferencesKintana = PreferencesKintana(context)
) {
    private val connectivity = context.applicationContext
        .getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    fun activeValidatedNetwork(): Network? {
        val manager = connectivity ?: return null
        val network = manager.activeNetwork ?: return null
        return network.takeIf { isAllowed(manager, it) }
    }

    fun hasAllowedNetwork(): Boolean = activeValidatedNetwork() != null

    fun isAllowed(network: Network): Boolean {
        val manager = connectivity ?: return false
        return isAllowed(manager, network)
    }

    private fun isAllowed(manager: ConnectivityManager, network: Network): Boolean {
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) return false
        if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return true
        return preferences.donneesMobilesAutorisees.value &&
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
    }
}
