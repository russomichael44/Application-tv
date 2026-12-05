package com.applicationtv.iptv.remote

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

/** Adresse de l'appareil sur le réseau local (Wi-Fi ou Ethernet). */
object LocalNetwork {

    /** Adresse IPv4 locale (ex. « 192.168.1.20 »), ou null si l'appareil n'est pas connecté. */
    fun address(context: Context): String? =
        fromActiveNetwork(context) ?: fromInterfaces()

    private fun fromActiveNetwork(context: Context): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return null
        return try {
            val manager = context.getSystemService(ConnectivityManager::class.java) ?: return null
            val properties = manager.getLinkProperties(manager.activeNetwork) ?: return null
            pick(properties.linkAddresses.map { it.address })
        } catch (e: Exception) {
            null
        }
    }

    private fun fromInterfaces(): String? = try {
        val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback && !it.isVirtual }
            // Wi-Fi et Ethernet d'abord, données mobiles et VPN ensuite.
            .sortedBy {
                when {
                    it.name.startsWith("wlan") || it.name.startsWith("eth") -> 0
                    it.name.startsWith("rmnet") || it.name.startsWith("tun") -> 2
                    else -> 1
                }
            }
        pick(interfaces.flatMap { it.inetAddresses.toList() })
    } catch (e: Exception) {
        null
    }

    private fun pick(addresses: List<InetAddress>): String? {
        val ipv4 = addresses.filterIsInstance<Inet4Address>().filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
        return (ipv4.firstOrNull { it.isSiteLocalAddress } ?: ipv4.firstOrNull())?.hostAddress
    }
}
