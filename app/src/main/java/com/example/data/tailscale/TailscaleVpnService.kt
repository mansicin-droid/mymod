package com.example.data.tailscale

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.system.OsConstants
import android.util.Log
import com.example.MainActivity
import com.example.R
import java.util.UUID
import libtailscale.IPNService
import libtailscale.Libtailscale
import libtailscale.ParcelFileDescriptor as TsParcelFileDescriptor
import libtailscale.VPNServiceBuilder

class TailscaleVpnService : VpnService(), IPNService {
  private val serviceId: String = UUID.randomUUID().toString()
  @Volatile
  private var active = false

  override fun onCreate() {
    super.onCreate()
    createNotificationChannel()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP -> {
        disconnectVPN()
        stopSelf()
        return START_NOT_STICKY
      }
      else -> {
        val manager = EmbeddedTailscaleManager.get(applicationContext)
        if (!manager.hasSelectedExitNode()) {
          Log.w(TAG, "Blocking VPN tunnel start: no Exit Node selected")
          manager.reportError("Önce listeden bir çevrimiçi Exit Node seçin — tünel başlatılmadı.")
          stopForeground(STOP_FOREGROUND_REMOVE)
          stopSelf()
          return START_NOT_STICKY
        }
        startForegroundCompat(buildNotification("Tailscale bağlantısı başlatılıyor…"))
        val started = manager.ensureStarted()
        if (!started) {
          stopForeground(STOP_FOREGROUND_REMOVE)
          stopSelf()
          return START_NOT_STICKY
        }
        active = true
        Libtailscale.requestVPN(this)
        manager.onVpnServiceStatus(true)
        return START_NOT_STICKY
      }
    }
  }

  override fun onRevoke() {
    Log.i(TAG, "VPN revoked by system")
    disconnectVPN()
    super.onRevoke()
  }

  override fun onDestroy() {
    if (active) {
      active = false
      runCatching { Libtailscale.serviceDisconnect(this) }
      EmbeddedTailscaleManager.get(applicationContext).onVpnServiceStatus(false)
    }
    super.onDestroy()
  }

  // libtailscale.IPNService implementation
  override fun id(): String = serviceId

  override fun protect(fd: Int): Boolean = super.protect(fd)

  override fun close() {
    disconnectVPN()
    stopSelf()
  }

  override fun disconnectVPN() {
    if (active) {
      active = false
      runCatching { Libtailscale.serviceDisconnect(this) }
    }
    EmbeddedTailscaleManager.get(applicationContext).onVpnServiceStatus(false)
    stopForeground(STOP_FOREGROUND_REMOVE)
  }

  override fun updateVpnStatus(up: Boolean) {
    val text = if (up) {
      "Arama tüneli aktif (yalnızca bu uygulama)"
    } else {
      "Tailscale beklemede"
    }
    val nm = getSystemService(NotificationManager::class.java)
    nm.notify(NOTIFICATION_ID, buildNotification(text))
    EmbeddedTailscaleManager.get(applicationContext).onVpnServiceStatus(up)
  }

  override fun newBuilder(): VPNServiceBuilder {
    val configIntent = PendingIntent.getActivity(
      this,
      0,
      Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val androidBuilder = Builder()
      .setSession("Arama Tailscale")
      .setConfigureIntent(configIntent)
      .allowFamily(OsConstants.AF_INET)
      .allowFamily(OsConstants.AF_INET6)
      .setBlocking(false)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      androidBuilder.setMetered(false)
    }

    // Per-app VPN: route ONLY Arama through Tailscale Exit Node
    runCatching {
      androidBuilder.addAllowedApplication(packageName)
    }.onFailure {
      Log.w(TAG, "addAllowedApplication failed for $packageName: ${it.message}")
    }

    return object : VPNServiceBuilder {
      override fun addAddress(ip: String, prefix: Int) {
        androidBuilder.addAddress(ip, prefix)
      }

      override fun addDNSServer(server: String) {
        androidBuilder.addDnsServer(server)
      }

      override fun addRoute(ip: String, prefix: Int) {
        androidBuilder.addRoute(ip, prefix)
      }

      override fun excludeRoute(ip: String, prefix: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          runCatching {
            val prefixObj = android.net.IpPrefix(java.net.InetAddress.getByName(ip), prefix)
            androidBuilder.excludeRoute(prefixObj)
          }
        }
      }

      override fun addSearchDomain(domain: String) {
        androidBuilder.addSearchDomain(domain)
      }

      override fun setMTU(mtu: Int) {
        androidBuilder.setMtu(mtu)
      }

      override fun establish(): TsParcelFileDescriptor? {
        val pfd = androidBuilder.establish() ?: return null
        return object : TsParcelFileDescriptor {
          override fun detach(): Int = pfd.detachFd()
        }
      }
    }
  }

  private fun startForegroundCompat(notification: Notification) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      startForeground(
        NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
      )
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }
  }

  private fun createNotificationChannel() {
    val nm = getSystemService(NotificationManager::class.java)
    val channel = NotificationChannel(
      CHANNEL_ID,
      "Arama VPN Tüneli",
      NotificationManager.IMPORTANCE_LOW,
    ).apply {
      description = "Yalnızca Arama uygulaması için gömülü Tailscale VPN bağlantısı"
    }
    nm.createNotificationChannel(channel)
  }

  private fun buildNotification(text: String): Notification {
    val openIntent = PendingIntent.getActivity(
      this,
      0,
      Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    return Notification.Builder(this, CHANNEL_ID)
      .setContentTitle("Arama • Tailscale VPN")
      .setContentText(text)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentIntent(openIntent)
      .setOngoing(true)
      .build()
  }

  companion object {
    const val ACTION_START = "com.example.tailscale.ACTION_START"
    const val ACTION_STOP = "com.example.tailscale.ACTION_STOP"
    private const val CHANNEL_ID = "arama_tailscale_vpn"
    private const val NOTIFICATION_ID = 4102
    private const val TAG = "TailscaleVpnService"
  }
}
