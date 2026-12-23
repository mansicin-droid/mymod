package com.example.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.example.data.model.VpnSnapshot
import java.net.Inet4Address
import java.net.NetworkInterface
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

class VpnInspector(context: Context) {
  private val appContext = context.applicationContext
  private val connectivityManager =
    appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

  fun snapshot(): VpnSnapshot {
    val activeNetwork = connectivityManager.activeNetwork
    val activeCaps = activeNetwork?.let { connectivityManager.getNetworkCapabilities(it) }
    val hasInternet = activeCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

    @Suppress("DEPRECATION")
    val allNetworks = connectivityManager.allNetworks
    var vpnNetwork: Network? = null
    for (network in allNetworks) {
      val caps = connectivityManager.getNetworkCapabilities(network) ?: continue
      if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
        vpnNetwork = network
        break
      }
    }

    val linkProps: LinkProperties? = vpnNetwork?.let { connectivityManager.getLinkProperties(it) }
    val vpnInterfaceName = linkProps?.interfaceName.orEmpty()
    val linkAddresses = linkProps?.linkAddresses
      ?.mapNotNull { it.address.hostAddress }
      ?.filter { it.isNotBlank() }
      .orEmpty()
    val dnsServers = linkProps?.dnsServers
      ?.mapNotNull { it.hostAddress }
      ?.filter { it.isNotBlank() }
      .orEmpty()

    val tailscaleFallback = findTailscaleInterfaceAddresses()
    val mergedAddresses = (linkAddresses + tailscaleFallback.second).distinct()
    val resolvedInterface = vpnInterfaceName.ifBlank { tailscaleFallback.first }

    val hasTailscaleCgnat = mergedAddresses.any(::isTailscaleCgnatIp)
    val hasTailscaleDns = dnsServers.any { it.startsWith("100.100.100.") }
    val isVpnActive = vpnNetwork != null ||
      activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
    val isTailscaleLikely = hasTailscaleCgnat || hasTailscaleDns ||
      resolvedInterface.contains("tailscale", ignoreCase = true)

    val transportLabel = buildString {
      if (isVpnActive) append("VPN")
      if (activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
        if (isNotEmpty()) append(" • ")
        append("Wi-Fi")
      } else if (activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true) {
        if (isNotEmpty()) append(" • ")
        append("Hücresel")
      } else if (activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true) {
        if (isNotEmpty()) append(" • ")
        append("Ethernet")
      }
      if (isEmpty()) append("Bağlantı yok")
    }

    return VpnSnapshot(
      isVpnActive = isVpnActive,
      isTailscaleLikely = isTailscaleLikely,
      interfaceName = resolvedInterface,
      addresses = mergedAddresses,
      dnsServers = dnsServers,
      hasInternet = hasInternet,
      transportLabel = transportLabel,
    )
  }

  fun observeChanges(): Flow<VpnSnapshot> = callbackFlow {
    trySend(snapshot())

    val callback = object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(network: Network) {
        trySend(snapshot())
      }

      override fun onLost(network: Network) {
        trySend(snapshot())
      }

      override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
        trySend(snapshot())
      }

      override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
        trySend(snapshot())
      }
    }

    val request = NetworkRequest.Builder()
      .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
      .build()

    runCatching { connectivityManager.registerNetworkCallback(request, callback) }
    awaitClose {
      runCatching { connectivityManager.unregisterNetworkCallback(callback) }
    }
  }.distinctUntilChanged()

  private fun findTailscaleInterfaceAddresses(): Pair<String, List<String>> {
    return runCatching {
      val interfaces = NetworkInterface.getNetworkInterfaces() ?: return "" to emptyList()
      var matchedName = ""
      val found = mutableListOf<String>()
      while (interfaces.hasMoreElements()) {
        val iface = interfaces.nextElement()
        if (!iface.isUp || iface.isLoopback) continue
        val addrs = iface.inetAddresses
        while (addrs.hasMoreElements()) {
          val addr = addrs.nextElement()
          val host = addr.hostAddress ?: continue
          if (addr is Inet4Address && isTailscaleCgnatIp(host)) {
            if (matchedName.isBlank()) matchedName = iface.name
            found.add(host)
          }
        }
      }
      matchedName to found
    }.getOrDefault("" to emptyList())
  }

  private fun isTailscaleCgnatIp(ip: String): Boolean {
    val clean = ip.substringBefore('%')
    val parts = clean.split('.')
    if (parts.size != 4) return false
    val first = parts[0].toIntOrNull() ?: return false
    val second = parts[1].toIntOrNull() ?: return false
    // RFC 6598 CGNAT range used by Tailscale: 100.64.0.0/10
    return first == 100 && second in 64..127
  }
}
