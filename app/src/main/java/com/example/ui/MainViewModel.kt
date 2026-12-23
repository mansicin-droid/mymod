package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.local.AramaDatabase
import com.example.data.local.CallRecordEntity
import com.example.data.local.DiagnosticLogEntity
import com.example.data.local.SettingsRepository
import com.example.data.model.AppSettings
import com.example.data.model.CheckStatus
import com.example.data.model.DiagnosticSource
import com.example.data.model.DiagnosticStepResult
import com.example.data.model.ExternalIpResult
import com.example.data.model.OverallVerdict
import com.example.data.model.SipProbeResult
import com.example.data.model.TailscaleDevice
import com.example.data.model.TailscaleDevicesState
import com.example.data.model.VpnSnapshot
import com.example.data.network.DiagnosticRunner
import com.example.data.network.ExternalIpClient
import com.example.data.network.ServerProbe
import com.example.data.network.SipOptionsProber
import com.example.data.network.TailscaleApiClient
import com.example.data.network.TailscaleHttpException
import com.example.data.network.VpnInspector
import com.example.data.tailscale.EmbeddedExitNode
import com.example.data.tailscale.EmbeddedTailscaleManager
import com.example.data.tailscale.EmbeddedTailscaleState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DiagnosticsUiState(
  val isRunning: Boolean = false,
  val steps: List<DiagnosticStepResult> = DiagnosticRunner.initialSteps(),
  val verdict: OverallVerdict = OverallVerdict.Idle,
  val vpnSnapshot: VpnSnapshot = VpnSnapshot(),
  val externalIp: ExternalIpResult? = null,
  val sipProbe: SipProbeResult? = null,
  val lastRunAtMs: Long? = null,
  val expandedStepId: String? = null,
  val dialerNumber: String = "",
)

enum class LogFilter(val label: String) {
  ALL("Tümü"),
  ERRORS("Hatalar"),
  TAILSCALE("Tailscale"),
  SERVER("Sunucu"),
  EXIT_IP("Dış IP"),
  EXOLVE("Exolve"),
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
  private val database = AramaDatabase.get(application)
  private val logDao = database.diagnosticLogDao()
  private val callDao = database.callRecordDao()
  private val settingsRepository = SettingsRepository(application)
  private val vpnInspector = VpnInspector(application)
  private val externalIpClient = ExternalIpClient()
  private val tailscaleApi = TailscaleApiClient()
  val embeddedTailscale = EmbeddedTailscaleManager.get(application)
  private val runner = DiagnosticRunner(
    vpnInspector = vpnInspector,
    serverProbe = ServerProbe(),
    externalIpClient = externalIpClient,
    sipOptionsProber = SipOptionsProber(),
  )

  private val _uiState = MutableStateFlow(
    DiagnosticsUiState(vpnSnapshot = vpnInspector.snapshot()),
  )
  val uiState: StateFlow<DiagnosticsUiState> = _uiState.asStateFlow()

  val embeddedState: StateFlow<EmbeddedTailscaleState> = embeddedTailscale.state

  private val _tailscaleState = MutableStateFlow<TailscaleDevicesState>(TailscaleDevicesState.Idle)
  val tailscaleState: StateFlow<TailscaleDevicesState> = _tailscaleState.asStateFlow()

  val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

  val logs: StateFlow<List<DiagnosticLogEntity>> = logDao.observeLogs()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val recentCalls: StateFlow<List<CallRecordEntity>> = callDao.observeRecent()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val _logFilter = MutableStateFlow(LogFilter.ALL)
  val logFilter: StateFlow<LogFilter> = _logFilter.asStateFlow()

  private val _toastMessage = MutableSharedFlow<String>()
  val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

  private val _openDialerEvent = MutableSharedFlow<Unit>()
  val openDialerEvent: SharedFlow<Unit> = _openDialerEvent.asSharedFlow()

  private val _requestStartVpnEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
  val requestStartVpnEvent: SharedFlow<Unit> = _requestStartVpnEvent.asSharedFlow()

  private var autoRanOnce = false
  @Volatile
  private var authInProgress = false

  init {
    viewModelScope.launch {
      vpnInspector.observeChanges().collect { snapshot ->
        _uiState.update { it.copy(vpnSnapshot = snapshot) }
      }
    }
    viewModelScope.launch {
      if (!autoRanOnce) {
        autoRanOnce = true
        val saved = settingsRepository.settingsFlow.first()
        val injectedKey = BuildConfig.TAILSCALE_API_KEY.trim()
        val isPlaceholder = injectedKey.isEmpty() || injectedKey.equals("MY_TAILSCALE_API_KEY", ignoreCase = true)
        val effectiveToken = saved.tailscaleApiToken.ifBlank {
          if (!isPlaceholder) injectedKey else ""
        }
        if (effectiveToken.isNotBlank()) {
          fetchTailscaleDevices(
            token = effectiveToken,
            persistToken = saved.tailscaleApiToken.isBlank() && !isPlaceholder,
            silentToast = true,
          )
        }
        runFullDiagnostics(silentToast = true)
      }
    }
  }

  fun toggleStepExpanded(stepId: String) {
    _uiState.update { state ->
      state.copy(expandedStepId = if (state.expandedStepId == stepId) null else stepId)
    }
  }

  fun setLogFilter(filter: LogFilter) {
    _logFilter.value = filter
  }

  fun updateDialerNumber(value: String) {
    val sanitized = value.filter { it.isDigit() || it in "+*# -()" }.take(24)
    _uiState.update { it.copy(dialerNumber = sanitized) }
  }

  fun appendDialerKey(key: String) {
    _uiState.update { state ->
      if (state.dialerNumber.length >= 24) state
      else state.copy(dialerNumber = state.dialerNumber + key)
    }
  }

  fun backspaceDialer() {
    _uiState.update { state ->
      if (state.dialerNumber.isEmpty()) state
      else state.copy(dialerNumber = state.dialerNumber.dropLast(1))
    }
  }

  fun clearDialer() {
    _uiState.update { it.copy(dialerNumber = "") }
  }

  fun runFullDiagnostics(silentToast: Boolean = false) {
    if (_uiState.value.isRunning) return
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isRunning = true,
          verdict = OverallVerdict.Running(0, 5),
        )
      }

      val currentSettings = settingsRepository.settingsFlow.first()
      val lastCall = callDao.observeRecent().first().firstOrNull()
      val output = runner.run(
        settings = currentSettings,
        lastCallErrorCode = lastCall?.statusCode,
        lastCallErrorMessage = lastCall?.note,
      ) { progressSteps, progressVerdict ->
        _uiState.update {
          it.copy(steps = progressSteps, verdict = progressVerdict)
        }
      }

      val now = System.currentTimeMillis()
      _uiState.update {
        it.copy(
          isRunning = false,
          steps = output.steps,
          verdict = output.verdict,
          vpnSnapshot = output.vpnSnapshot,
          externalIp = output.externalIp,
          sipProbe = output.sipProbe,
          lastRunAtMs = now,
        )
      }

      logDao.insertAll(
        output.events.map { ev ->
          DiagnosticLogEntity(
            timestampMs = now,
            source = ev.source.name,
            severity = ev.severity.name,
            code = ev.code,
            title = ev.title,
            detail = ev.detail,
          )
        },
      )

      if (!silentToast) {
        val msg = when (val v = output.verdict) {
          is OverallVerdict.Ready -> "Teşhis tamamlandı: Bağlantı hazır (${v.countryCode})"
          is OverallVerdict.Issue -> "Teşhis tamamlandı: ${v.title}"
          else -> "Teşhis tamamlandı"
        }
        _toastMessage.emit(msg)
      }
    }
  }

  fun recordCallAttempt(number: String, viaSystemDialer: Boolean) {
    val clean = number.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      val state = _uiState.value
      val currentSettings = settingsRepository.settingsFlow.first()
      val expected = currentSettings.expectedCountry.ifBlank { "RU" }
      val country = state.externalIp?.countryCode ?: "??"
      val vpnActive = state.vpnSnapshot.isVpnActive
      val now = System.currentTimeMillis()

      val (code, note, severity) = when {
        !vpnActive -> Triple(
          "VPN_OFF",
          "Tailscale/VPN kapalıyken arama denendi (${if (viaSystemDialer) "sistem çeviricisi" else "SIP kontrolü"}).",
          CheckStatus.FAIL,
        )
        country != "??" && country != expected -> Triple(
          "403",
          "Dış IP $country olarak görünüyor ($expected bekleniyor). Çağrı merkezi reddedebilir.",
          CheckStatus.WARN,
        )
        viaSystemDialer -> Triple(
          "DIAL",
          "Sistem çeviricisinde açıldı. Dış IP: $country.",
          CheckStatus.PASS,
        )
        !currentSettings.hasSipCredentials -> Triple(
          "NO_SIP",
          "Exolve SIP kullanıcı adı/şifre girilmedi. Ayarlar bölümünden ekleyin.",
          CheckStatus.WARN,
        )
        state.sipProbe?.reachable == true -> Triple(
          state.sipProbe.statusCode?.toString() ?: "OK",
          "Exolve SIP erişilebilir (${state.sipProbe.endpoint}). Doğrudan sesli çağrı için GitHub Actions üzerinden Exolve SDK bağlanmalıdır.",
          CheckStatus.PASS,
        )
        else -> Triple(
          state.sipProbe?.statusCode?.toString() ?: "SIP_ERR",
          "Exolve SIP sunucusuna ulaşılamadı (${state.sipProbe?.reasonPhrase ?: "teşhis yapılmadı"}).",
          CheckStatus.FAIL,
        )
      }

      callDao.insert(
        CallRecordEntity(
          timestampMs = now,
          number = clean,
          egressCountry = country,
          vpnActive = vpnActive,
          statusCode = code,
          note = note,
        ),
      )

      logDao.insert(
        DiagnosticLogEntity(
          timestampMs = now,
          source = DiagnosticSource.CALL.name,
          severity = severity.name,
          code = code,
          title = "Arama denemesi: $clean",
          detail = note,
        ),
      )

      _toastMessage.emit("Arama günlüğe kaydedildi ($code)")
    }
  }

  fun deleteCallRecord(id: Long) {
    viewModelScope.launch {
      callDao.deleteById(id)
    }
  }

  fun clearLogs() {
    viewModelScope.launch {
      logDao.clearAll()
      _toastMessage.emit("Teşhis günlüğü temizlendi")
    }
  }

  fun fetchTailscaleDevices(
    token: String,
    persistToken: Boolean = true,
    silentToast: Boolean = false,
  ) {
    val clean = token.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      _tailscaleState.value = TailscaleDevicesState.Loading
      if (persistToken) {
        settingsRepository.saveTailscaleToken(clean)
      }
      val res = tailscaleApi.fetchDevices(clean)
      res.onSuccess { devices ->
        val accountEmail = devices.firstOrNull { it.user.isNotBlank() }?.user.orEmpty()
        _tailscaleState.value = TailscaleDevicesState.Loaded(
          accountEmail = accountEmail,
          devices = devices,
          fetchedAtMs = System.currentTimeMillis(),
        )
        logDao.insert(
          DiagnosticLogEntity(
            timestampMs = System.currentTimeMillis(),
            source = DiagnosticSource.TAILSCALE.name,
            severity = CheckStatus.PASS.name,
            code = "TS_API_OK",
            title = "Tailnet cihazları alındı (${devices.size})",
            detail = "Exit node reklam eden: ${devices.count { it.advertisesExitNode }} cihaz.",
          ),
        )
        if (!silentToast) {
          _toastMessage.emit("${devices.size} Tailscale cihazı yüklendi")
        }
      }.onFailure { err ->
        val httpCode = (err as? TailscaleHttpException)?.code
        val message = err.message ?: "Tailscale cihazları alınamadı"
        _tailscaleState.value = TailscaleDevicesState.Error(message, httpCode)
        logDao.insert(
          DiagnosticLogEntity(
            timestampMs = System.currentTimeMillis(),
            source = DiagnosticSource.TAILSCALE.name,
            severity = CheckStatus.FAIL.name,
            code = httpCode?.let { "HTTP_$it" } ?: "TS_API_ERR",
            title = "Tailscale API hatası",
            detail = message,
          ),
        )
        if (!silentToast) {
          _toastMessage.emit(message)
        }
      }
    }
  }

  fun selectExitNode(device: TailscaleDevice) {
    val host = device.ipv4.ifBlank { device.name }.trimEnd('.')
    if (host.isBlank()) return
    embeddedTailscale.selectExitNodeByHostOrName(
      host = host,
      displayName = device.displayName,
      stableNodeId = device.nodeId,
    ) { succeeded, errorMessage ->
      viewModelScope.launch {
        if (succeeded) {
          settingsRepository.selectExitNode(host, device.displayName)
          logDao.insert(
            DiagnosticLogEntity(
              timestampMs = System.currentTimeMillis(),
              source = DiagnosticSource.SERVER.name,
              severity = CheckStatus.PASS.name,
              code = "EXIT_ACTIVE",
              title = "Exit Node seçildi: ${device.displayName}",
              detail = "Hedef adres: $host • VPN başlatılıyor.",
            ),
          )
          _toastMessage.emit("Exit Node ayarlandı (${device.displayName}) — VPN açılıyor")
          _requestStartVpnEvent.tryEmit(Unit)
        } else {
          logDao.insert(
            DiagnosticLogEntity(
              timestampMs = System.currentTimeMillis(),
              source = DiagnosticSource.SERVER.name,
              severity = CheckStatus.FAIL.name,
              code = "EXIT_FAIL",
              title = "Exit Node ayarlanamadı: ${device.displayName}",
              detail = errorMessage.ifBlank { "Exit Node uygulanamadı." },
            ),
          )
          _toastMessage.emit(errorMessage.ifBlank { "Exit Node ayarlanamadı" })
        }
      }
    }
  }

  fun saveSipQuick(domain: String, username: String, password: String) {
    viewModelScope.launch {
      settingsRepository.saveSipQuick(domain, username, password)
      logDao.insert(
        DiagnosticLogEntity(
          timestampMs = System.currentTimeMillis(),
          source = DiagnosticSource.EXOLVE.name,
          severity = CheckStatus.PASS.name,
          code = "SIP_SAVE",
          title = "SIP hesabı kaydedildi",
          detail = "Kullanıcı: ${username.trim()} @ ${domain.trim().ifBlank { "sip.exolve.ru" }}",
        ),
      )
      _toastMessage.emit("SIP bilgileri şifrelenerek kaydedildi")
    }
  }

  fun connectAndOpenPhone() {
    if (_uiState.value.isRunning) return
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isRunning = true,
          verdict = OverallVerdict.Running(0, 5),
        )
      }

      val currentSettings = settingsRepository.settingsFlow.first()
      val lastCall = callDao.observeRecent().first().firstOrNull()
      val output = runner.run(
        settings = currentSettings,
        lastCallErrorCode = lastCall?.statusCode,
        lastCallErrorMessage = lastCall?.note,
      ) { progressSteps, progressVerdict ->
        _uiState.update {
          it.copy(steps = progressSteps, verdict = progressVerdict)
        }
      }

      val now = System.currentTimeMillis()
      _uiState.update {
        it.copy(
          isRunning = false,
          steps = output.steps,
          verdict = output.verdict,
          vpnSnapshot = output.vpnSnapshot,
          externalIp = output.externalIp,
          sipProbe = output.sipProbe,
          lastRunAtMs = now,
        )
      }

      logDao.insertAll(
        output.events.map { ev ->
          DiagnosticLogEntity(
            timestampMs = now,
            source = ev.source.name,
            severity = ev.severity.name,
            code = ev.code,
            title = ev.title,
            detail = ev.detail,
          )
        },
      )

      when (val v = output.verdict) {
        is OverallVerdict.Ready -> {
          _toastMessage.emit("Bağlantı hazır (${v.countryCode}) — Telefon açılıyor")
          _openDialerEvent.emit(Unit)
        }
        is OverallVerdict.Issue -> {
          _toastMessage.emit("${v.title} — ${v.summary}")
        }
        else -> Unit
      }
    }
  }

  private suspend fun resolveTailscaleToken(): String {
    val saved = settingsRepository.settingsFlow.first()
    val injectedKey = BuildConfig.TAILSCALE_API_KEY.trim()
    val isPlaceholder = injectedKey.isEmpty() || injectedKey.equals("MY_TAILSCALE_API_KEY", ignoreCase = true)
    return saved.tailscaleApiToken.ifBlank {
      if (!isPlaceholder) injectedKey else ""
    }
  }

  fun prepareTailscaleWithoutVpn() {
    connectEmbeddedWithApiKey(silentToast = true, startTunnel = false)
  }

  fun startVpnIfExitNodeSelected() {
    if (!embeddedTailscale.hasSelectedExitNode()) {
      viewModelScope.launch {
        _toastMessage.emit("Önce listeden bir çevrimiçi Exit Node seçin.")
      }
      return
    }
    _requestStartVpnEvent.tryEmit(Unit)
  }

  fun startEmbeddedTailscaleAfterPermission() {
    if (!embeddedTailscale.hasSelectedExitNode()) {
      viewModelScope.launch {
        _toastMessage.emit("Önce listeden bir çevrimiçi Exit Node seçin — tünel başlatılmadı.")
      }
      return
    }
    if (!embeddedTailscale.startVpnService()) return
    embeddedTailscale.setWantRunning(true)
    viewModelScope.launch {
      logDao.insert(
        DiagnosticLogEntity(
          timestampMs = System.currentTimeMillis(),
          source = DiagnosticSource.TAILSCALE.name,
          severity = CheckStatus.PASS.name,
          code = "TS_START",
          title = "Gömülü Tailscale VPN başlatıldı",
          detail = "Seçili Exit Node üzerinden tünel açıldı (tarayıcı girişi devre dışı).",
        ),
      )
      kotlinx.coroutines.delay(1500L)
      refreshExternalIp()
    }
  }

  fun connectEmbeddedWithApiKey(
    silentToast: Boolean = false,
    startTunnel: Boolean = false,
  ) {
    if (authInProgress) return
    viewModelScope.launch {
      authInProgress = true
      try {
        embeddedTailscale.ensureStarted()
        var current = embeddedTailscale.state.value
        repeat(6) {
          embeddedTailscale.refreshStatus()
          current = embeddedTailscale.state.value
          if (current.backendState != "NoState" && current.backendState != "Stopped") return@repeat
          kotlinx.coroutines.delay(250L)
        }
        val shouldStartTunnel = startTunnel && embeddedTailscale.hasSelectedExitNode()
        if (current.isRunning || (!current.needsLogin && current.selfIp.isNotBlank())) {
          if (shouldStartTunnel) {
            embeddedTailscale.setWantRunning(true)
          }
          return@launch
        }

        val token = resolveTailscaleToken()
        if (token.isBlank()) {
          val msg = "TAILSCALE_API_KEY tanımlı değil. AI Studio Secrets paneline Tailscale API anahtarınızı ekleyin."
          embeddedTailscale.reportError(msg)
          if (!silentToast) _toastMessage.emit(msg)
          return@launch
        }

        val keyResult = tailscaleApi.createAuthKey(token)
        keyResult.onSuccess { authKey ->
          val loginRes = embeddedTailscale.loginWithAuthKeyNow(authKey, startTunnel = shouldStartTunnel)
          loginRes.onSuccess {
            logDao.insert(
              DiagnosticLogEntity(
                timestampMs = System.currentTimeMillis(),
                source = DiagnosticSource.TAILSCALE.name,
                severity = CheckStatus.PASS.name,
                code = "TS_API_AUTH",
                title = "Tailscale API anahtarı ile oturum açıldı",
                detail = "Exit Node seçimi bekleniyor; tarayıcı açmadan doğrulandı.",
              ),
            )
            if (!silentToast) _toastMessage.emit("Tailscale API ile oturum açıldı — Exit Node seçin")
          }.onFailure { err ->
            val msg = err.message ?: "Tailscale API oturumu başlatılamadı."
            embeddedTailscale.reportError(msg)
            logDao.insert(
              DiagnosticLogEntity(
                timestampMs = System.currentTimeMillis(),
                source = DiagnosticSource.TAILSCALE.name,
                severity = CheckStatus.FAIL.name,
                code = "TS_AUTH_ERR",
                title = "API oturumu başarısız",
                detail = msg,
              ),
            )
            if (!silentToast) _toastMessage.emit(msg)
          }
        }.onFailure { err ->
          val msg = err.message ?: "Tailscale Auth Key oluşturulamadı."
          embeddedTailscale.reportError(msg)
          logDao.insert(
            DiagnosticLogEntity(
              timestampMs = System.currentTimeMillis(),
              source = DiagnosticSource.TAILSCALE.name,
              severity = CheckStatus.FAIL.name,
              code = "TS_KEY_ERR",
              title = "Auth Key oluşturma hatası",
              detail = msg,
            ),
          )
          if (!silentToast) _toastMessage.emit(msg)
        }
      } finally {
        authInProgress = false
      }
    }
  }

  fun stopEmbeddedTailscale() {
    embeddedTailscale.stopVpnService()
    viewModelScope.launch {
      _toastMessage.emit("Gömülü Tailscale VPN durduruldu")
    }
  }

  fun refreshExternalIp() {
    viewModelScope.launch {
      externalIpClient.fetchExternalIp().onSuccess { result ->
        _uiState.update { it.copy(externalIp = result) }
      }
    }
  }

  fun refreshEmbeddedTailscale() {
    val canKeepTunnel = embeddedTailscale.state.value.vpnTunnelUp && embeddedTailscale.hasSelectedExitNode()
    connectEmbeddedWithApiKey(silentToast = false, startTunnel = canKeepTunnel)
    refreshExternalIp()
  }

  fun selectEmbeddedExitNode(node: EmbeddedExitNode) {
    val host = node.ipv4.ifBlank { node.dnsName.trimEnd('.') }
    embeddedTailscale.selectExitNode(node) { succeeded, errorMessage ->
      viewModelScope.launch {
        if (succeeded) {
          if (host.isNotBlank()) {
            settingsRepository.selectExitNode(host, node.displayName)
          }
          logDao.insert(
            DiagnosticLogEntity(
              timestampMs = System.currentTimeMillis(),
              source = DiagnosticSource.SERVER.name,
              severity = CheckStatus.PASS.name,
              code = "EXIT_ACTIVE",
              title = "Exit Node aktif: ${node.displayName}",
              detail = "IP: $host • ID: ${node.stableId} • VPN açılıyor.",
            ),
          )
          _toastMessage.emit("Exit Node ayarlandı (${node.displayName}) — VPN açılıyor")
          _requestStartVpnEvent.tryEmit(Unit)
        } else {
          logDao.insert(
            DiagnosticLogEntity(
              timestampMs = System.currentTimeMillis(),
              source = DiagnosticSource.SERVER.name,
              severity = CheckStatus.FAIL.name,
              code = "EXIT_FAIL",
              title = "Exit Node bağlanamadı: ${node.displayName}",
              detail = errorMessage.ifBlank { "Tailscale bu Exit Node'u aktif olarak onaylamadı." },
            ),
          )
          _toastMessage.emit(errorMessage.ifBlank { "Exit Node aktifleşemedi: ${node.displayName}" })
        }
      }
    }
  }

  fun clearEmbeddedExitNode() {
    embeddedTailscale.selectExitNode(null) { succeeded, _ ->
      viewModelScope.launch {
        if (succeeded) {
          _toastMessage.emit("Exit Node kapatıldı — tünel durduruldu")
        }
      }
    }
  }

  fun logoutEmbeddedTailscale() {
    embeddedTailscale.logout()
    viewModelScope.launch {
      _toastMessage.emit("Tailscale oturumundan çıkış yapıldı")
    }
  }

  fun saveSettings(updated: AppSettings) {
    viewModelScope.launch {
      settingsRepository.saveSettings(updated)
      logDao.insert(
        DiagnosticLogEntity(
          timestampMs = System.currentTimeMillis(),
          source = DiagnosticSource.SYSTEM.name,
          severity = CheckStatus.PASS.name,
          code = "CFG_SAVE",
          title = "Ayarlar kaydedildi",
          detail = "Sunucu: ${updated.exitNodeHost.ifBlank { "-" }}:${updated.exitNodePort} • Beklenen ülke: ${updated.expectedCountry} • SIP: ${updated.sipDomain}:${updated.sipPort} (${updated.sipTransport.label})",
        ),
      )
      _toastMessage.emit("Ayarlar şifrelenerek kaydedildi")
    }
  }

  fun buildShareReport(): String {
    val state = _uiState.value
    val fmt = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.forLanguageTag("tr-TR"))
    val timeStr = state.lastRunAtMs?.let { fmt.format(Date(it)) } ?: "Henüz çalıştırılmadı"
    val curSettings = settings.value
    return buildString {
      appendLine("=== Arama Bağlantı Teşhis Raporu ===")
      appendLine("Tarih: $timeStr")
      appendLine("Beklenen ülke: ${curSettings.expectedCountry}")
      appendLine("Exit node hedef: ${curSettings.exitNodeHost.ifBlank { "Ayarlanmadı" }}:${curSettings.exitNodePort}")
      appendLine("SIP sunucu: ${curSettings.sipDomain}:${curSettings.sipPort} (${curSettings.sipTransport.label})")
      appendLine()
      when (val v = state.verdict) {
        is OverallVerdict.Ready -> appendLine("SONUÇ: HAZIR (${v.countryCode} / ${v.ip} / SIP ${v.sipCode})")
        is OverallVerdict.Issue -> appendLine("SONUÇ: ${v.title} — ${v.summary}")
        is OverallVerdict.Running -> appendLine("SONUÇ: Çalışıyor…")
        OverallVerdict.Idle -> appendLine("SONUÇ: Bekliyor")
      }
      appendLine()
      state.steps.forEach { step ->
        appendLine("[${step.order}] ${step.title} => ${step.status.name}: ${step.headline}")
        if (step.metricChip.isNotBlank()) appendLine("    Metrik: ${step.metricChip}")
        if (step.hint.isNotBlank()) appendLine("    Öneri: ${step.hint}")
      }
    }
  }

  fun buildLogsText(items: List<DiagnosticLogEntity>): String {
    val fmt = SimpleDateFormat("dd.MM HH:mm:ss", Locale.forLanguageTag("tr-TR"))
    return items.joinToString("\n\n") { log ->
      "[${fmt.format(Date(log.timestampMs))}] [${log.source}/${log.severity}] (${log.code}) ${log.title}\n${log.detail}"
    }
  }

  fun buildGithubWorkflowYaml(): String = """
name: APK derle
on:
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: 17
      - name: Gradle izinleri
        run: chmod +x ./gradlew
      - name: Debug APK derle
        env:
          EXOLVE_TOKEN: ${'$'}{{ secrets.EXOLVE_TOKEN }}
        run: ./gradlew :app:assembleDebug
      - uses: actions/upload-artifact@v4
        with:
          name: arama-debug-apk
          path: app/build/outputs/apk/debug/*.apk
""".trimIndent()
}
