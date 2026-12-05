package com.applicationtv.iptv.desktop.remote

import com.applicationtv.iptv.data.LoginMode
import com.applicationtv.iptv.remote.RemoteLoginServer
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

/** Adresse du PC sur le réseau local (celle que le téléphone doit ouvrir). */
object DesktopNetwork {

    /** Cartes réseau virtuelles (machines virtuelles, VPN…) : le téléphone ne peut pas les joindre. */
    private val VIRTUAL = Regex(
        "virtual|vmware|virtualbox|hyper-v|vethernet|wsl|docker|vpn|tap-|tap |tunnel|bluetooth|loopback|pseudo|teredo|zerotier|tailscale|hamachi",
        RegexOption.IGNORE_CASE,
    )

    /** Adresse IPv4 locale (ex. « 192.168.1.20 »), ou null si le PC n'est pas connecté à un réseau local. */
    fun address(): String? = fromRoute() ?: fromInterfaces()

    /** Carte utilisée pour aller sur Internet (aucune donnée n'est envoyée). */
    private fun fromRoute(): String? = try {
        DatagramSocket().use { socket ->
            socket.connect(InetAddress.getByName("192.0.2.1"), 9)
            val local = socket.localAddress
            val card = NetworkInterface.getByInetAddress(local)
            local.takeIf { it is Inet4Address && it.isSiteLocalAddress && (card == null || !isVirtual(card)) }?.hostAddress
        }
    } catch (e: Exception) {
        null
    }

    private fun fromInterfaces(): String? = try {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback && !it.isVirtual && !isVirtual(it) }
            // Wi-Fi et Ethernet d'abord.
            .sortedBy { card ->
                val label = "${card.name} ${card.displayName}".lowercase()
                when {
                    "wi-fi" in label || "wireless" in label || "wlan" in label || "802.11" in label -> 0
                    "ethernet" in label || label.startsWith("eth") -> 1
                    else -> 2
                }
            }
            .flatMap { card -> card.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
            .let { list -> list.firstOrNull { it.isSiteLocalAddress } ?: list.firstOrNull() }
            ?.hostAddress
    } catch (e: Exception) {
        null
    }

    private fun isVirtual(card: NetworkInterface): Boolean =
        VIRTUAL.containsMatchIn(card.displayName.orEmpty()) || VIRTUAL.containsMatchIn(card.name.orEmpty())
}

/** Page de saisie affichée sur le téléphone (la même que sur Android, adaptée au PC). */
object PhoneEntryPage {

    private val template: String by lazy {
        javaClass.classLoader.getResourceAsStream("saisie_telephone.html")
            ?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?.replace("La TV", "Le PC")
            ?.replace("la TV", "le PC")
            .orEmpty()
    }

    val available: Boolean get() = template.isNotEmpty()

    fun render(server: String, mode: LoginMode): String = template
        .replace("__SERVEUR__", RemoteLoginServer.htmlEscape(server))
        .replace("__MODE__", if (mode == LoginMode.M3U) "m3u" else "xtream")
}
