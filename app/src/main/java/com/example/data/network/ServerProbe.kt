package com.example.data.network

import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ServerProbeResult(
  val reachable: Boolean,
  val resolvedIp: String,
  val latencyMs: Long,
  val errorMessage: String = "",
)

class ServerProbe {
  suspend fun probeTcp(host: String, port: Int, timeoutMs: Int = 4500): ServerProbeResult =
    withContext(Dispatchers.IO) {
      val cleanHost = host.trim()
      val validPort = port.coerceIn(1, 65535)
      if (cleanHost.isEmpty()) {
        return@withContext ServerProbeResult(
          reachable = false,
          resolvedIp = "",
          latencyMs = 0L,
          errorMessage = "Sunucu adresi girilmedi",
        )
      }

      val start = System.currentTimeMillis()
      try {
        val resolved = InetAddress.getByName(cleanHost)
        val ip = resolved.hostAddress.orEmpty()
        Socket().use { socket ->
          socket.connect(InetSocketAddress(resolved, validPort), timeoutMs)
        }
        val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
        ServerProbeResult(
          reachable = true,
          resolvedIp = ip,
          latencyMs = elapsed,
        )
      } catch (_: UnknownHostException) {
        ServerProbeResult(
          reachable = false,
          resolvedIp = "",
          latencyMs = System.currentTimeMillis() - start,
          errorMessage = "Alan adı çözümlenemedi (DNS / tailnet bağlantısı)",
        )
      } catch (_: SocketTimeoutException) {
        ServerProbeResult(
          reachable = false,
          resolvedIp = "",
          latencyMs = System.currentTimeMillis() - start,
          errorMessage = "Zaman aşımı (${timeoutMs} ms). Sunucu kapalı veya port $validPort engelli.",
        )
      } catch (e: Exception) {
        val elapsed = System.currentTimeMillis() - start
        ServerProbeResult(
          reachable = false,
          resolvedIp = "",
          latencyMs = elapsed,
          errorMessage = e.localizedMessage ?: "Bağlantı reddedildi",
        )
      }
    }
}
