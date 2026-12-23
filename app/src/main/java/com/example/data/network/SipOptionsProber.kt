package com.example.data.network

import com.example.data.model.SipProbeResult
import com.example.data.model.SipTransport
import java.io.InputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SipOptionsProber {
  suspend fun probe(
    domain: String,
    port: Int,
    transport: SipTransport,
    timeoutMs: Int = 5000,
  ): SipProbeResult = withContext(Dispatchers.IO) {
    val cleanDomain = domain.trim()
    val validPort = port.coerceIn(1, 65535)
    val endpoint = "$cleanDomain:$validPort (${transport.label})"

    if (cleanDomain.isBlank()) {
      return@withContext SipProbeResult(
        reachable = false,
        statusCode = null,
        reasonPhrase = "SIP sunucu adresi boş",
        serverHeader = "",
        transport = transport,
        endpoint = endpoint,
        latencyMs = 0L,
        rawSnippet = "",
      )
    }

    val start = System.currentTimeMillis()
    try {
      val address = InetAddress.getByName(cleanDomain)
      val responseText = when (transport) {
        SipTransport.UDP -> sendUdpOptions(address, cleanDomain, validPort, timeoutMs)
        SipTransport.TCP -> sendTcpOptions(address, cleanDomain, validPort, timeoutMs)
      }
      val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
      parseSipResponse(
        response = responseText,
        transport = transport,
        endpoint = endpoint,
        latencyMs = elapsed,
      )
    } catch (_: UnknownHostException) {
      SipProbeResult(
        reachable = false,
        statusCode = null,
        reasonPhrase = "SIP alan adı çözümlenemedi ($cleanDomain)",
        serverHeader = "",
        transport = transport,
        endpoint = endpoint,
        latencyMs = System.currentTimeMillis() - start,
        rawSnippet = "",
      )
    } catch (_: SocketTimeoutException) {
      SipProbeResult(
        reachable = false,
        statusCode = 408,
        reasonPhrase = "Zaman aşımı (${timeoutMs} ms) — SIP paketi yanıtsız",
        serverHeader = "",
        transport = transport,
        endpoint = endpoint,
        latencyMs = System.currentTimeMillis() - start,
        rawSnippet = "",
      )
    } catch (e: Exception) {
      SipProbeResult(
        reachable = false,
        statusCode = null,
        reasonPhrase = e.localizedMessage ?: "SIP bağlantı hatası",
        serverHeader = "",
        transport = transport,
        endpoint = endpoint,
        latencyMs = System.currentTimeMillis() - start,
        rawSnippet = "",
      )
    }
  }

  private fun sendUdpOptions(
    address: InetAddress,
    domain: String,
    port: Int,
    timeoutMs: Int,
  ): String {
    DatagramSocket().use { socket ->
      socket.soTimeout = timeoutMs
      val localPort = socket.localPort
      val payload = buildOptionsRequest(domain, port, "UDP", localPort)
      val bytes = payload.toByteArray(Charsets.UTF_8)
      val packet = DatagramPacket(bytes, bytes.size, address, port)
      socket.send(packet)

      val buf = ByteArray(4096)
      val responsePacket = DatagramPacket(buf, buf.size)
      socket.receive(responsePacket)
      return String(responsePacket.data, 0, responsePacket.length, Charsets.UTF_8)
    }
  }

  private fun sendTcpOptions(
    address: InetAddress,
    domain: String,
    port: Int,
    timeoutMs: Int,
  ): String {
    Socket().use { socket ->
      socket.connect(InetSocketAddress(address, port), timeoutMs)
      socket.soTimeout = timeoutMs
      val payload = buildOptionsRequest(domain, port, "TCP", socket.localPort)
      socket.getOutputStream().apply {
        write(payload.toByteArray(Charsets.UTF_8))
        flush()
      }
      return readSipHeaders(socket.getInputStream())
    }
  }

  private fun readSipHeaders(input: InputStream): String {
    val buffer = ByteArray(4096)
    val sb = StringBuilder()
    var readCount = input.read(buffer)
    while (readCount > 0 && sb.length < 4096) {
      sb.append(String(buffer, 0, readCount, Charsets.UTF_8))
      if (sb.contains("\r\n\r\n") || sb.contains("\n\n")) break
      readCount = input.read(buffer)
    }
    return sb.toString()
  }

  private fun buildOptionsRequest(
    domain: String,
    port: Int,
    transport: String,
    localPort: Int,
  ): String {
    val branch = "z9hG4bK-${UUID.randomUUID().toString().replace("-", "").take(16)}"
    val tag = UUID.randomUUID().toString().take(8)
    val callId = "${UUID.randomUUID()}@arama.local"
    return buildString {
      append("OPTIONS sip:$domain:$port SIP/2.0\r\n")
      append("Via: SIP/2.0/$transport 0.0.0.0:$localPort;rport;branch=$branch\r\n")
      append("Max-Forwards: 70\r\n")
      append("To: <sip:$domain>\r\n")
      append("From: <sip:diag@$domain>;tag=$tag\r\n")
      append("Call-ID: $callId\r\n")
      append("CSeq: 1 OPTIONS\r\n")
      append("Contact: <sip:diag@0.0.0.0:$localPort>\r\n")
      append("User-Agent: AramaDiagnostics/1.0\r\n")
      append("Accept: application/sdp\r\n")
      append("Content-Length: 0\r\n")
      append("\r\n")
    }
  }

  private fun parseSipResponse(
    response: String,
    transport: SipTransport,
    endpoint: String,
    latencyMs: Long,
  ): SipProbeResult {
    val lines = response.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
    val statusLine = lines.firstOrNull().orEmpty()
    val regex = Regex("""^SIP/2\.0\s+(\d{3})\s*(.*)$""", RegexOption.IGNORE_CASE)
    val match = regex.find(statusLine)
    val statusCode = match?.groupValues?.getOrNull(1)?.toIntOrNull()
    val reason = match?.groupValues?.getOrNull(2)?.ifBlank { "Yanıt alındı" } ?: statusLine.ifBlank { "Boş yanıt" }
    val serverHeader = lines.firstOrNull {
      it.startsWith("Server:", ignoreCase = true) || it.startsWith("User-Agent:", ignoreCase = true)
    }?.substringAfter(':')?.trim().orEmpty()

    return SipProbeResult(
      reachable = statusCode != null,
      statusCode = statusCode,
      reasonPhrase = reason,
      serverHeader = serverHeader,
      transport = transport,
      endpoint = endpoint,
      latencyMs = latencyMs,
      rawSnippet = lines.take(5).joinToString("\n"),
    )
  }
}
