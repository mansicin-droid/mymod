package com.example.data.model

enum class CheckStatus {
  IDLE,
  CHECKING,
  PASS,
  WARN,
  FAIL,
}

enum class DiagnosticSource(val labelTr: String) {
  TAILSCALE("Tailscale"),
  SERVER("Sunucu"),
  EXIT_IP("Exit Node IP"),
  EXOLVE("Exolve SIP"),
  CALL("Arama"),
  SYSTEM("Sistem"),
}

enum class SipTransport(val label: String) {
  UDP("UDP"),
  TCP("TCP"),
}

data class AppSettings(
  val tailscaleApiToken: String = "",
  val selectedExitNodeName: String = "",
  val exitNodeHost: String = "",
  val exitNodePort: Int = 443,
  val expectedCountry: String = "RU",
  val sipDomain: String = "sip.exolve.ru",
  val sipPort: Int = 5060,
  val sipTransport: SipTransport = SipTransport.UDP,
  val sipUsername: String = "",
  val sipPassword: String = "",
  val callerId: String = "",
  val lastSavedAtMs: Long = 0L,
) {
  val hasTailscaleToken: Boolean
    get() = tailscaleApiToken.isNotBlank()

  val hasExitNodeConfigured: Boolean
    get() = exitNodeHost.isNotBlank()

  val hasSipCredentials: Boolean
    get() = sipUsername.isNotBlank() && sipPassword.isNotBlank()
}

data class VpnSnapshot(
  val isVpnActive: Boolean = false,
  val isTailscaleLikely: Boolean = false,
  val interfaceName: String = "",
  val addresses: List<String> = emptyList(),
  val dnsServers: List<String> = emptyList(),
  val hasInternet: Boolean = false,
  val transportLabel: String = "Bilinmiyor",
) {
  val primaryAddress: String
    get() = addresses.firstOrNull().orEmpty()
}

data class ExternalIpResult(
  val ip: String,
  val countryCode: String,
  val countryName: String,
  val city: String,
  val isp: String,
  val provider: String,
  val latencyMs: Long,
)

data class SipProbeResult(
  val reachable: Boolean,
  val statusCode: Int?,
  val reasonPhrase: String,
  val serverHeader: String,
  val transport: SipTransport,
  val endpoint: String,
  val latencyMs: Long,
  val rawSnippet: String,
)

data class DiagnosticStepResult(
  val id: String,
  val order: Int,
  val title: String,
  val source: DiagnosticSource,
  val status: CheckStatus = CheckStatus.IDLE,
  val headline: String = "Henüz kontrol edilmedi",
  val detail: String = "",
  val metricChip: String = "",
  val hint: String = "",
  val latencyMs: Long? = null,
  val checkedAtMs: Long? = null,
)

sealed class OverallVerdict {
  data object Idle : OverallVerdict()
  data class Running(val completedSteps: Int, val totalSteps: Int) : OverallVerdict()
  data class Ready(val ip: String, val countryCode: String, val sipCode: String) : OverallVerdict()
  data class Issue(
    val source: DiagnosticSource,
    val title: String,
    val summary: String,
    val actionHint: String,
    val isWarningOnly: Boolean = false,
  ) : OverallVerdict()
}

data class SipErrorInfo(
  val code: Int,
  val title: String,
  val culprit: DiagnosticSource,
  val explanation: String,
  val fixHint: String,
)

val SIP_ERROR_GUIDE: List<SipErrorInfo> = listOf(
  SipErrorInfo(
    code = 200,
    title = "OK — Başarılı",
    culprit = DiagnosticSource.EXOLVE,
    explanation = "SIP sunucusu isteğe normal yanıt verdi. Ağ yolu açık.",
    fixHint = "Arama hâlâ düşüyorsa kullanıcı adı/şifre veya bakiye/izinleri kontrol edin.",
  ),
  SipErrorInfo(
    code = 401,
    title = "Unauthorized — Kimlik Gerekli",
    culprit = DiagnosticSource.EXOLVE,
    explanation = "Exolve SIP sunucusuna ulaşılıyor; ancak hesap doğrulaması isteniyor.",
    fixHint = "Ayarlar bölümünde Exolve SIP kullanıcı adı ve şifrenizi doğrulayın.",
  ),
  SipErrorInfo(
    code = 403,
    title = "Forbidden — Erişim Reddedildi",
    culprit = DiagnosticSource.EXIT_IP,
    explanation = "Coğrafi engel (Türkiye IP'si), yanlış kimlik bilgisi veya çağrı kısıtı nedeniyle reddedildi.",
    fixHint = "Önce Dış IP ülkesinin RU olduğunu doğrulayın; RU ise Exolve SIP yetkilerini kontrol edin.",
  ),
  SipErrorInfo(
    code = 404,
    title = "Not Found — Numara / Hesap Bulunamadı",
    culprit = DiagnosticSource.EXOLVE,
    explanation = "Aranan numara biçimi geçersiz veya SIP domain/hesap adı hatalı.",
    fixHint = "Numarayı ülke koduyla (+7...) ve sip.exolve.ru alan adını kontrol edin.",
  ),
  SipErrorInfo(
    code = 407,
    title = "Proxy Auth Required",
    culprit = DiagnosticSource.EXOLVE,
    explanation = "SIP proxy doğrulaması başarısız oldu.",
    fixHint = "Exolve SIP hesap bilgilerini yeniden kaydedin.",
  ),
  SipErrorInfo(
    code = 408,
    title = "Request Timeout — Zaman Aşımı",
    culprit = DiagnosticSource.SERVER,
    explanation = "SIP paketleri sunucudan yanıt alamadı. Exit node veya UDP portu engelleniyor olabilir.",
    fixHint = "Exit node sunucusunu kontrol edin ve SIP taşımasını TCP olarak deneyin.",
  ),
  SipErrorInfo(
    code = 480,
    title = "Temporarily Unavailable",
    culprit = DiagnosticSource.EXOLVE,
    explanation = "Karşı taraf veya Exolve hattı geçici olarak kullanılamıyor.",
    fixHint = "Birkaç saniye bekleyip tekrar deneyin; sorun sürerse çağrı merkezi yöneticisine bildirin.",
  ),
  SipErrorInfo(
    code = 486,
    title = "Busy Here — Hat Meşgul",
    culprit = DiagnosticSource.CALL,
    explanation = "Aranan abone veya kanal şu anda meşgul.",
    fixHint = "Bu bir ağ/Tailscale arızası değildir; kısa süre sonra tekrar arayın.",
  ),
  SipErrorInfo(
    code = 500,
    title = "Server Internal Error",
    culprit = DiagnosticSource.EXOLVE,
    explanation = "Exolve tarafında geçici sunucu hatası oluştu.",
    fixHint = "Sorun Tailscale'de değil, Exolve servisindedir. Daha sonra yeniden deneyin.",
  ),
  SipErrorInfo(
    code = 503,
    title = "Service Unavailable",
    culprit = DiagnosticSource.EXOLVE,
    explanation = "Exolve SIP kapısı bakımda veya bağlantıyı kabul etmiyor.",
    fixHint = "Sunucu ve dış IP yeşilse Exolve durumunu bekleyin.",
  ),
  SipErrorInfo(
    code = 603,
    title = "Decline — Çağrı Reddedildi",
    culprit = DiagnosticSource.CALL,
    explanation = "Karşı taraf veya santral kuralı çağrıyı reddetti.",
    fixHint = "Dış IP'nin RU olduğundan ve arayan numara (Caller ID) izninden emin olun.",
  ),
)

fun findSipErrorInfo(code: Int): SipErrorInfo? = SIP_ERROR_GUIDE.firstOrNull { it.code == code }
