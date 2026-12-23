package com.example.data.network

import com.example.data.model.AppSettings
import com.example.data.model.CheckStatus
import com.example.data.model.DiagnosticSource
import com.example.data.model.DiagnosticStepResult
import com.example.data.model.ExternalIpResult
import com.example.data.model.OverallVerdict
import com.example.data.model.SipProbeResult
import com.example.data.model.VpnSnapshot
import com.example.data.model.findSipErrorInfo

data class DiagnosticEvent(
  val source: DiagnosticSource,
  val severity: CheckStatus,
  val code: String,
  val title: String,
  val detail: String,
)

data class DiagnosticRunOutput(
  val steps: List<DiagnosticStepResult>,
  val verdict: OverallVerdict,
  val vpnSnapshot: VpnSnapshot,
  val externalIp: ExternalIpResult?,
  val sipProbe: SipProbeResult?,
  val events: List<DiagnosticEvent>,
)

class DiagnosticRunner(
  private val vpnInspector: VpnInspector,
  private val serverProbe: ServerProbe,
  private val externalIpClient: ExternalIpClient,
  private val sipOptionsProber: SipOptionsProber,
) {
  companion object {
    fun initialSteps(): List<DiagnosticStepResult> = listOf(
      DiagnosticStepResult(
        id = "vpn",
        order = 1,
        title = "Tailscale / VPN Tüneli",
        source = DiagnosticSource.TAILSCALE,
        headline = "Bekliyor",
        detail = "Aktif VPN arayüzü ve 100.64.0.0/10 Tailscale adresi kontrol edilecek.",
      ),
      DiagnosticStepResult(
        id = "server",
        order = 2,
        title = "Exit Node Sunucu Erişimi",
        source = DiagnosticSource.SERVER,
        headline = "Bekliyor",
        detail = "Ayarlardaki çıkış sunucusu IP/portuna TCP bağlantı testi yapılacak.",
      ),
      DiagnosticStepResult(
        id = "ip",
        order = 3,
        title = "Dış IP ve Ülke Kontrolü",
        source = DiagnosticSource.EXIT_IP,
        headline = "Bekliyor",
        detail = "Gerçek dış IP adresi ve çıkış ülkesi (RU beklentisi) sorgulanacak.",
      ),
      DiagnosticStepResult(
        id = "sip",
        order = 4,
        title = "Exolve SIP Sunucusu",
        source = DiagnosticSource.EXOLVE,
        headline = "Bekliyor",
        detail = "Gerçek SIP OPTIONS paketi gönderilerek Exolve yanıt kodu okunacak.",
      ),
      DiagnosticStepResult(
        id = "call",
        order = 5,
        title = "Son Arama / Hata Kodu",
        source = DiagnosticSource.CALL,
        headline = "Bekliyor",
        detail = "Kayıtlı son SIP/arama hata kodu incelenip kök neden özetlenecek.",
      ),
    )
  }

  suspend fun run(
    settings: AppSettings,
    lastCallErrorCode: String?,
    lastCallErrorMessage: String?,
    onStepUpdate: (List<DiagnosticStepResult>, OverallVerdict) -> Unit,
  ): DiagnosticRunOutput {
    val steps = initialSteps().toMutableList()
    val events = mutableListOf<DiagnosticEvent>()
    val total = steps.size

    fun emitProgress(index: Int, checkingTitle: String? = null) {
      if (checkingTitle != null) {
        steps[index] = steps[index].copy(
          status = CheckStatus.CHECKING,
          headline = checkingTitle,
          checkedAtMs = System.currentTimeMillis(),
        )
      }
      val done = steps.count { it.status != CheckStatus.IDLE && it.status != CheckStatus.CHECKING }
      onStepUpdate(steps.toList(), OverallVerdict.Running(done, total))
    }

    // 1. VPN / Tailscale
    emitProgress(0, "VPN arayüzü taranıyor…")
    val vpn = vpnInspector.snapshot()
    val vpnStep = when {
      !vpn.hasInternet -> DiagnosticStepResult(
        id = "vpn",
        order = 1,
        title = "Tailscale / VPN Tüneli",
        source = DiagnosticSource.TAILSCALE,
        status = CheckStatus.FAIL,
        headline = "İnternet bağlantısı yok",
        detail = "Cihazda aktif ağ bağlantısı bulunamadı (${vpn.transportLabel}).",
        metricChip = "ÇEVRİMDIŞI",
        hint = "Wi-Fi veya mobil veriyi açıp tekrar deneyin.",
        checkedAtMs = System.currentTimeMillis(),
      )
      vpn.isVpnActive && vpn.isTailscaleLikely -> DiagnosticStepResult(
        id = "vpn",
        order = 1,
        title = "Tailscale / VPN Tüneli",
        source = DiagnosticSource.TAILSCALE,
        status = CheckStatus.PASS,
        headline = "Tailscale aktif ve tünel açık",
        detail = buildString {
          append("Arayüz: ${vpn.interfaceName.ifBlank { "tun" }}")
          if (vpn.addresses.isNotEmpty()) append("\nIP: ${vpn.addresses.joinToString(", ")}")
          if (vpn.dnsServers.isNotEmpty()) append("\nDNS: ${vpn.dnsServers.joinToString(", ")}")
          append("\nAlt ağ: ${vpn.transportLabel}")
        },
        metricChip = vpn.primaryAddress.ifBlank { "VPN AKTİF" },
        checkedAtMs = System.currentTimeMillis(),
      )
      vpn.isVpnActive -> DiagnosticStepResult(
        id = "vpn",
        order = 1,
        title = "Tailscale / VPN Tüneli",
        source = DiagnosticSource.TAILSCALE,
        status = CheckStatus.WARN,
        headline = "VPN açık (Tailscale imzası görülmedi)",
        detail = "Başka bir VPN aktif olabilir veya Tailscale CGNAT (100.64.x.x) adresi bu arayüzde görünmedi.\nArayüz: ${vpn.interfaceName.ifBlank { "bilinmiyor" }} • ${vpn.transportLabel}",
        metricChip = vpn.interfaceName.ifBlank { "VPN?" },
        hint = "Android VPN ayarlarında Tailscale'in aktif ve bu uygulamanın tünelde olduğundan emin olun.",
        checkedAtMs = System.currentTimeMillis(),
      )
      else -> DiagnosticStepResult(
        id = "vpn",
        order = 1,
        title = "Tailscale / VPN Tüneli",
        source = DiagnosticSource.TAILSCALE,
        status = CheckStatus.FAIL,
        headline = "Tailscale / VPN kapalı",
        detail = "Telefon şu anda tünel olmadan doğrudan bağlantı kullanıyor (${vpn.transportLabel}).",
        metricChip = "VPN KAPALI",
        hint = "Tailscale uygulamasını açıp Rusya exit node'u seçin.",
        checkedAtMs = System.currentTimeMillis(),
      )
    }
    steps[0] = vpnStep
    events.add(
      DiagnosticEvent(
        source = DiagnosticSource.TAILSCALE,
        severity = vpnStep.status,
        code = if (vpn.isVpnActive) "VPN_ON" else "VPN_OFF",
        title = vpnStep.headline,
        detail = vpnStep.detail,
      ),
    )

    // 2. Exit Node Server Reachability
    emitProgress(1, "Exit node sunucusuna TCP bağlanılıyor…")
    val serverStep = if (!settings.hasExitNodeConfigured) {
      DiagnosticStepResult(
        id = "server",
        order = 2,
        title = "Exit Node Sunucu Erişimi",
        source = DiagnosticSource.SERVER,
        status = CheckStatus.WARN,
        headline = "Sunucu adresi ayarlanmadı",
        detail = "Ayarlar sekmesinde Tailscale çıkış sunucunuzun IP adresini (ör. 100.x.x.x) ve portunu girin.",
        metricChip = "AYAR GEREKLİ",
        hint = "Sunucuya özel erişim testi için Ayarlar → Tailscale bölümünü doldurun.",
        checkedAtMs = System.currentTimeMillis(),
      )
    } else {
      val probe = serverProbe.probeTcp(settings.exitNodeHost, settings.exitNodePort)
      if (probe.reachable) {
        DiagnosticStepResult(
          id = "server",
          order = 2,
          title = "Exit Node Sunucu Erişimi",
          source = DiagnosticSource.SERVER,
          status = CheckStatus.PASS,
          headline = "Sunucuya ulaşıldı (${probe.latencyMs} ms)",
          detail = "Hedef: ${settings.exitNodeHost}:${settings.exitNodePort}\nÇözümlenen IP: ${probe.resolvedIp}",
          metricChip = "${probe.latencyMs} ms",
          latencyMs = probe.latencyMs,
          checkedAtMs = System.currentTimeMillis(),
        )
      } else {
        DiagnosticStepResult(
          id = "server",
          order = 2,
          title = "Exit Node Sunucu Erişimi",
          source = DiagnosticSource.SERVER,
          status = CheckStatus.FAIL,
          headline = "Sunucuya ulaşılamıyor",
          detail = "Hedef: ${settings.exitNodeHost}:${settings.exitNodePort}\nHata: ${probe.errorMessage}",
          metricChip = "ERİŞİM YOK",
          hint = "Sunucunun açık olduğunu, tailnet'te göründüğünü ve port ${settings.exitNodePort}'in dinlediğini kontrol edin.",
          latencyMs = probe.latencyMs,
          checkedAtMs = System.currentTimeMillis(),
        )
      }
    }
    steps[1] = serverStep
    events.add(
      DiagnosticEvent(
        source = DiagnosticSource.SERVER,
        severity = serverStep.status,
        code = if (serverStep.status == CheckStatus.PASS) "TCP_OK" else "TCP_ERR",
        title = serverStep.headline,
        detail = serverStep.detail,
      ),
    )

    // 3. External IP & Country Check
    emitProgress(2, "Dış IP ve ülke doğrulanıyor…")
    val expected = settings.expectedCountry.trim().uppercase().ifBlank { "RU" }
    val ipFetch = externalIpClient.fetchExternalIp()
    val ipResult = ipFetch.getOrNull()
    val ipStep = if (ipResult == null) {
      DiagnosticStepResult(
        id = "ip",
        order = 3,
        title = "Dış IP ve Ülke Kontrolü",
        source = DiagnosticSource.EXIT_IP,
        status = CheckStatus.FAIL,
        headline = "Dış IP sorgulanamadı",
        detail = ipFetch.exceptionOrNull()?.message ?: "Ağ yanıtı alınamadı.",
        metricChip = "SORGULANAMADI",
        hint = "Exit node internet çıkışı kesilmiş veya DNS yanıt vermiyor olabilir.",
        checkedAtMs = System.currentTimeMillis(),
      )
    } else {
      val matches = ipResult.countryCode == expected
      val unknownCountry = ipResult.countryCode == "??"
      val status = when {
        matches -> CheckStatus.PASS
        unknownCountry -> CheckStatus.WARN
        else -> CheckStatus.FAIL
      }
      val headline = when {
        matches -> "Dış IP $expected (${ipResult.countryName})"
        unknownCountry -> "IP alındı ancak ülke doğrulanamadı"
        else -> "Yanlış ülke: ${ipResult.countryCode} (beklenen $expected)"
      }
      DiagnosticStepResult(
        id = "ip",
        order = 3,
        title = "Dış IP ve Ülke Kontrolü",
        source = DiagnosticSource.EXIT_IP,
        status = status,
        headline = headline,
        detail = buildString {
          append("IP: ${ipResult.ip}\n")
          if (ipResult.city.isNotBlank() || ipResult.countryName.isNotBlank()) {
            append("Konum: ${listOf(ipResult.city, ipResult.countryName).filter { it.isNotBlank() }.joinToString(", ")}\n")
          }
          if (ipResult.isp.isNotBlank()) append("ISP/ASN: ${ipResult.isp}\n")
          append("Kaynak: ${ipResult.provider} • ${ipResult.latencyMs} ms")
        },
        metricChip = "${ipResult.countryCode} • ${ipResult.latencyMs} ms",
        hint = if (!matches && !unknownCountry) {
          "Tailscale exit node kapalı veya bu uygulama split-tunneling dışında bırakılmış olabilir."
        } else "",
        latencyMs = ipResult.latencyMs,
        checkedAtMs = System.currentTimeMillis(),
      )
    }
    steps[2] = ipStep
    events.add(
      DiagnosticEvent(
        source = DiagnosticSource.EXIT_IP,
        severity = ipStep.status,
        code = ipResult?.countryCode ?: "IP_ERR",
        title = ipStep.headline,
        detail = ipStep.detail,
      ),
    )

    // 4. Exolve SIP OPTIONS Probe
    emitProgress(3, "Exolve SIP OPTIONS gönderiliyor…")
    val sipProbe = sipOptionsProber.probe(
      domain = settings.sipDomain,
      port = settings.sipPort,
      transport = settings.sipTransport,
    )
    val sipCode = sipProbe.statusCode
    val sipGuide = sipCode?.let(::findSipErrorInfo)
    val sipStep = when {
      sipProbe.reachable && sipCode != null && sipCode in 200..499 -> {
        val status = when {
          sipCode == 200 -> CheckStatus.PASS
          sipCode == 401 || sipCode == 404 || sipCode == 405 || sipCode == 407 -> CheckStatus.PASS
          sipCode == 403 -> CheckStatus.WARN
          else -> CheckStatus.WARN
        }
        val headline = if (status == CheckStatus.PASS) {
          "Exolve SIP erişilebilir ($sipCode ${sipProbe.reasonPhrase})"
        } else {
          "SIP yanıt kodu: $sipCode ${sipProbe.reasonPhrase}"
        }
        DiagnosticStepResult(
          id = "sip",
          order = 4,
          title = "Exolve SIP Sunucusu",
          source = DiagnosticSource.EXOLVE,
          status = status,
          headline = headline,
          detail = buildString {
            append("Hedef: ${sipProbe.endpoint}\n")
            if (sipProbe.serverHeader.isNotBlank()) append("Sunucu: ${sipProbe.serverHeader}\n")
            append("Gecikme: ${sipProbe.latencyMs} ms")
            if (sipGuide != null) append("\nYorum: ${sipGuide.explanation}")
            if (sipProbe.rawSnippet.isNotBlank()) append("\n\n${sipProbe.rawSnippet}")
          },
          metricChip = "SIP $sipCode • ${sipProbe.latencyMs} ms",
          hint = if (sipCode == 403) {
            "403 genelde Türkiye IP'si veya hesap yetkisi nedeniyle gelir. Dış IP ülkenizi kontrol edin."
          } else if (!settings.hasSipCredentials) {
            "Tam kayıt doğrulaması için Ayarlar bölümüne Exolve SIP kullanıcı adı ve şifrenizi girin."
          } else "",
          latencyMs = sipProbe.latencyMs,
          checkedAtMs = System.currentTimeMillis(),
        )
      }
      else -> DiagnosticStepResult(
        id = "sip",
        order = 4,
        title = "Exolve SIP Sunucusu",
        source = DiagnosticSource.EXOLVE,
        status = CheckStatus.FAIL,
        headline = if (sipCode == 408) "SIP zaman aşımı (408)" else "Exolve SIP sunucusuna ulaşılamadı",
        detail = "Hedef: ${sipProbe.endpoint}\nDurum: ${sipProbe.reasonPhrase}",
        metricChip = sipCode?.let { "SIP $it" } ?: "YANIT YOK",
        hint = "UDP 5060 çıkışı engelli olabilir. Ayarlar'dan TCP taşımayı veya port 5061'i deneyin.",
        latencyMs = sipProbe.latencyMs,
        checkedAtMs = System.currentTimeMillis(),
      )
    }
    steps[3] = sipStep
    events.add(
      DiagnosticEvent(
        source = DiagnosticSource.EXOLVE,
        severity = sipStep.status,
        code = sipCode?.let { "SIP_$it" } ?: "SIP_ERR",
        title = sipStep.headline,
        detail = sipStep.detail,
      ),
    )

    // 5. Recent Call / Error Code
    emitProgress(4, "Son hata kayıtları özetleniyor…")
    val parsedLastCode = lastCallErrorCode?.filter { it.isDigit() }?.toIntOrNull()
    val lastGuide = parsedLastCode?.let(::findSipErrorInfo)
    val callStep = when {
      parsedLastCode != null && lastGuide != null -> DiagnosticStepResult(
        id = "call",
        order = 5,
        title = "Son Arama / Hata Kodu",
        source = lastGuide.culprit,
        status = if (parsedLastCode == 200) CheckStatus.PASS else CheckStatus.WARN,
        headline = "Son kod: $parsedLastCode — ${lastGuide.title}",
        detail = "${lastCallErrorMessage.orEmpty().ifBlank { lastGuide.explanation }}\nOlası kaynak: ${lastGuide.culprit.labelTr}",
        metricChip = "KOD $parsedLastCode",
        hint = lastGuide.fixHint,
        checkedAtMs = System.currentTimeMillis(),
      )
      !lastCallErrorCode.isNullOrBlank() -> DiagnosticStepResult(
        id = "call",
        order = 5,
        title = "Son Arama / Hata Kodu",
        source = DiagnosticSource.CALL,
        status = CheckStatus.WARN,
        headline = "Son kayıt: $lastCallErrorCode",
        detail = lastCallErrorMessage.orEmpty(),
        metricChip = lastCallErrorCode.take(10),
        checkedAtMs = System.currentTimeMillis(),
      )
      else -> DiagnosticStepResult(
        id = "call",
        order = 5,
        title = "Son Arama / Hata Kodu",
        source = DiagnosticSource.CALL,
        status = if (settings.hasSipCredentials) CheckStatus.PASS else CheckStatus.IDLE,
        headline = if (settings.hasSipCredentials) {
          "Aktif arama hatası kaydedilmedi"
        } else {
          "SIP hesabı henüz girilmedi"
        },
        detail = if (settings.hasSipCredentials) {
          "Kullanıcı: ${settings.sipUsername} @ ${settings.sipDomain}. Canlı arama SDK'sı için GitHub Actions ile Exolve AAR bağlanabilir."
        } else {
          "Ayarlar sekmesinden Exolve SIP kullanıcı adı ve şifrenizi kaydederek hazır profil oluşturabilirsiniz."
        },
        metricChip = if (settings.hasSipCredentials) "HAZIR" else "EKSİK",
        checkedAtMs = System.currentTimeMillis(),
      )
    }
    steps[4] = callStep

    val verdict = computeVerdict(steps, ipResult, sipProbe, expected)
    onStepUpdate(steps.toList(), verdict)

    return DiagnosticRunOutput(
      steps = steps.toList(),
      verdict = verdict,
      vpnSnapshot = vpn,
      externalIp = ipResult,
      sipProbe = sipProbe,
      events = events,
    )
  }

  private fun computeVerdict(
    steps: List<DiagnosticStepResult>,
    ip: ExternalIpResult?,
    sip: SipProbeResult,
    expectedCountry: String,
  ): OverallVerdict {
    val vpnStep = steps[0]
    val serverStep = steps[1]
    val ipStep = steps[2]
    val sipStep = steps[3]

    if (vpnStep.status == CheckStatus.FAIL) {
      return OverallVerdict.Issue(
        source = DiagnosticSource.TAILSCALE,
        title = "Sorun: Tailscale / VPN",
        summary = vpnStep.headline,
        actionHint = vpnStep.hint.ifBlank { "Tailscale bağlantısını açıp tekrar teşhis başlatın." },
      )
    }
    if (serverStep.status == CheckStatus.FAIL) {
      return OverallVerdict.Issue(
        source = DiagnosticSource.SERVER,
        title = "Sorun: Exit Node Sunucusu",
        summary = serverStep.headline,
        actionHint = serverStep.hint.ifBlank { "Sunucu erişilebilirliğini kontrol edin." },
      )
    }
    if (ipStep.status == CheckStatus.FAIL) {
      val msg = if (ip != null && ip.countryCode != expectedCountry && ip.countryCode != "??") {
        "Trafik ${ip.countryCode} üzerinden çıkıyor; $expectedCountry bekleniyordu."
      } else {
        ipStep.headline
      }
      return OverallVerdict.Issue(
        source = DiagnosticSource.EXIT_IP,
        title = "Sorun: Çıkış IP (${ip?.countryCode ?: "?"})",
        summary = msg,
        actionHint = ipStep.hint.ifBlank { "Tailscale exit node seçimini kontrol edin." },
      )
    }
    if (sipStep.status == CheckStatus.FAIL) {
      return OverallVerdict.Issue(
        source = DiagnosticSource.EXOLVE,
        title = "Sorun: Exolve SIP Hattı",
        summary = sipStep.headline,
        actionHint = sipStep.hint.ifBlank { "SIP port/taşıma ayarlarını kontrol edin." },
      )
    }
    if (vpnStep.status == CheckStatus.WARN || sipStep.status == CheckStatus.WARN || ipStep.status == CheckStatus.WARN) {
      val warnStep = listOf(ipStep, sipStep, vpnStep).first { it.status == CheckStatus.WARN }
      return OverallVerdict.Issue(
        source = warnStep.source,
        title = "Uyarı: ${warnStep.source.labelTr}",
        summary = warnStep.headline,
        actionHint = warnStep.hint.ifBlank { "Detayları inceleyip tekrar doğrulayın." },
        isWarningOnly = true,
      )
    }
    return OverallVerdict.Ready(
      ip = ip?.ip.orEmpty(),
      countryCode = ip?.countryCode ?: expectedCountry,
      sipCode = sip.statusCode?.toString() ?: "OK",
    )
  }
}
