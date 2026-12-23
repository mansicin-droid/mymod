package com.example.data.tailscale

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import com.example.data.security.SecretCipher
import java.net.Inet4Address
import java.net.NetworkInterface
import libtailscale.AppContext
import org.json.JSONArray
import org.json.JSONObject

class TailscaleAppContext(
  context: Context,
) : AppContext {
  private val appContext = context.applicationContext
  private val prefs = appContext.getSharedPreferences("tailscale_state_store", Context.MODE_PRIVATE)
  private val connectivityManager =
    appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

  override fun bindSocketToNetwork(fd: Int): Boolean {
    return runCatching {
      @Suppress("DEPRECATION")
      val physicalNetwork = connectivityManager.allNetworks.firstOrNull { net ->
        val caps = connectivityManager.getNetworkCapabilities(net) ?: return@firstOrNull false
        !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
          caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
      } ?: return false

      val pfd = ParcelFileDescriptor.adoptFd(fd)
      try {
        physicalNetwork.bindSocket(pfd.fileDescriptor)
        true
      } finally {
        // Detach so Go keeps ownership of the socket descriptor
        pfd.detachFd()
      }
    }.getOrElse {
      Log.w(TAG, "bindSocketToNetwork failed for fd=$fd: ${it.message}")
      false
    }
  }

  override fun encryptToPref(key: String, value: String) {
    val encrypted = SecretCipher.encrypt(value)
    prefs.edit().putString(key, encrypted).apply()
  }

  override fun decryptFromPref(key: String): String {
    val stored = prefs.getString(key, "").orEmpty()
    if (stored.isEmpty()) return ""
    return SecretCipher.decrypt(stored)
  }

  override fun getStateStoreKeysJSON(): String {
    val arr = JSONArray()
    prefs.all.keys.forEach { arr.put(it) }
    return arr.toString()
  }

  override fun getDeviceName(): String {
    val manufacturer = Build.MANUFACTURER.orEmpty().trim()
    val model = Build.MODEL.orEmpty().trim()
    return listOf(manufacturer, model).filter { it.isNotBlank() }.joinToString(" ")
      .ifBlank { "Arama Android" }
  }

  override fun getInstallSource(): String = "sideload"

  override fun getInterfacesAsJson(): String {
    val out = JSONArray()
    runCatching {
      val list = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
      while (list.hasMoreElements()) {
        val ni = list.nextElement()
        runCatching {
          val isUp = runCatching { ni.isUp }.getOrDefault(false)
          val isLoopback = runCatching { ni.isLoopback }.getOrDefault(false)
          val isPointToPoint = runCatching { ni.isPointToPoint }.getOrDefault(false)
          val isMulticast = runCatching { ni.supportsMulticast() }.getOrDefault(false)
          val mtu = runCatching { ni.mtu }.getOrDefault(0).coerceAtLeast(0)
          val index = runCatching { ni.index }.getOrDefault(0)

          val addrs = JSONArray()
          var hasBroadcast = false

          val ifaceAddrs = runCatching { ni.interfaceAddresses }.getOrNull()
          if (!ifaceAddrs.isNullOrEmpty()) {
            for (ia in ifaceAddrs) {
              val addr = ia.address ?: continue
              if (ia.broadcast != null) hasBroadcast = true
              val ip = addr.hostAddress?.substringBefore('%').orEmpty()
              if (ip.isBlank()) continue
              val rawPrefix = ia.networkPrefixLength.toInt()
              val prefixLen = if (addr is Inet4Address) {
                if (rawPrefix in 0..32) rawPrefix else if (isLoopback) 8 else 24
              } else {
                if (rawPrefix in 0..128) rawPrefix else if (isLoopback) 128 else 64
              }
              addrs.put(
                JSONObject()
                  .put("ip", ip)
                  .put("prefixLen", prefixLen),
              )
            }
          } else {
            val en = runCatching { ni.inetAddresses }.getOrNull()
            while (en != null && en.hasMoreElements()) {
              val addr = en.nextElement()
              val ip = addr.hostAddress?.substringBefore('%').orEmpty()
              if (ip.isBlank()) continue
              val prefixLen = if (addr is Inet4Address) {
                if (isLoopback) 8 else 24
              } else {
                if (isLoopback) 128 else 64
              }
              addrs.put(
                JSONObject()
                  .put("ip", ip)
                  .put("prefixLen", prefixLen),
              )
            }
          }

          val obj = JSONObject()
            .put("name", ni.name.orEmpty())
            .put("index", index)
            .put("mtu", mtu)
            .put("up", isUp)
            .put("broadcast", hasBroadcast)
            .put("loopback", isLoopback)
            .put("pointToPoint", isPointToPoint)
            .put("multicast", isMulticast)
            .put("addrs", addrs)
          out.put(obj)
        }.onFailure { err ->
          Log.w(TAG, "Skipping interface ${ni.name}: ${err.message}")
        }
      }
    }.onFailure { err ->
      Log.w(TAG, "getInterfacesAsJson failed: ${err.message}")
    }
    return out.toString()
  }

  override fun getOSVersion(): String = Build.VERSION.RELEASE.orEmpty()

  override fun getSDKInt(): Long = Build.VERSION.SDK_INT.toLong()

  override fun getSyspolicyBooleanValue(key: String): Boolean {
    throw Exception(SYSPOLICY_NO_SUCH_KEY)
  }

  override fun getSyspolicyStringArrayJSONValue(key: String): String {
    throw Exception(SYSPOLICY_NO_SUCH_KEY)
  }

  override fun getSyspolicyStringValue(key: String): String {
    throw Exception(SYSPOLICY_NO_SUCH_KEY)
  }

  override fun getUserCACertsPEM(): ByteArray = ByteArray(0)

  override fun hardwareAttestationKeyCreate(): String {
    throw UnsupportedOperationException("Hardware attestation disabled")
  }

  override fun hardwareAttestationKeyLoad(keyId: String) {
    throw UnsupportedOperationException("Hardware attestation disabled")
  }

  override fun hardwareAttestationKeyPublic(keyId: String): ByteArray {
    throw UnsupportedOperationException("Hardware attestation disabled")
  }

  override fun hardwareAttestationKeyRelease(keyId: String) = Unit

  override fun hardwareAttestationKeySign(keyId: String, data: ByteArray): ByteArray {
    throw UnsupportedOperationException("Hardware attestation disabled")
  }

  override fun hardwareAttestationKeySupported(): Boolean = false

  override fun isChromeOS(): Boolean {
    return appContext.packageManager.hasSystemFeature("org.chromium.arc.device_management")
  }

  override fun isClientLoggingEnabled(): Boolean = false

  override fun log(tag: String, msg: String) {
    // Avoid logging any sensitive tokens/keys
    val lower = msg.lowercase()
    if (lower.contains("tskey-") || lower.contains("password") || lower.contains("bearer ")) {
      return
    }
    Log.d("libtailscale/$tag", msg)
  }

  override fun shouldUseGoogleDNSFallback(): Boolean = true

  companion object {
    private const val TAG = "TailscaleAppContext"
    // Must match tailscale.com/util/syspolicy.ErrNoSuchKey.Error() so translateHandlerError
    // marks every policy key as unconfigured rather than locked by policy.
    private const val SYSPOLICY_NO_SUCH_KEY = "no such key"
  }
}
