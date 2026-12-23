package com.example.data.tailscale

import android.content.Context
import android.content.Intent
import android.util.Log
import java.io.ByteArrayInputStream
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import libtailscale.Application as TsApplication
import libtailscale.InputStream as TsInputStream
import libtailscale.Libtailscale
import libtailscale.NotificationCallback
import libtailscale.NotificationManager as TsNotificationManager
import org.json.JSONArray
import org.json.JSONObject

data class EmbeddedExitNode(
  val id: String,
  val stableId: String,
  val hostName: String,
  val dnsName: String,
  val ips: List<String>,
  val os: String,
  val online: Boolean,
  val isSelected: Boolean,
) {
  val ipv4: String
    get() = ips.firstOrNull { it.contains('.') && !it.contains(':') } ?: ips.firstOrNull().orEmpty()
  val displayName: String
    get() = hostName.ifBlank { dnsName.substringBefore('.') }.ifBlank { id }
}

data class EmbeddedTailscaleState(
  val engineStarted: Boolean = false,
  val vpnTunnelUp: Boolean = false,
  val backendState: String = "Stopped",
  val selfName: String = "",
  val selfIp: String = "",
  val loginName: String = "",
  val exitNodes: List<EmbeddedExitNode> = emptyList(),
  val activeExitNodeId: String = "",
  val activeExitNodeName: String = "",
  val pendingExitNodeId: String = "",
  val isWorking: Boolean = false,
  val lastError: String = "",
) {
  val isRunning: Boolean get() = backendState == "Running"
  val needsLogin: Boolean get() = backendState == "NeedsLogin" || backendState == "NoState"
}

class EmbeddedTailscaleManager private constructor(context: Context) {
  private val appContext = context.applicationContext
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val _state = MutableStateFlow(EmbeddedTailscaleState())
  val state: StateFlow<EmbeddedTailscaleState> = _state.asStateFlow()

  @Volatile
  private var tsApp: TsApplication? = null
  private var notificationManager: TsNotificationManager? = null
  private var selectJob: Job? = null

  @Synchronized
  fun ensureStarted(): Boolean {
    if (tsApp != null) return true
    return try {
      val dataDir = File(appContext.filesDir, "tailscale").apply { mkdirs() }.absolutePath
      val directFileRoot = File(appContext.filesDir, "taildrop").apply { mkdirs() }.absolutePath
      val hostContext = TailscaleAppContext(appContext)
      val started = Libtailscale.start(dataDir, directFileRoot, false, hostContext)
      tsApp = started
      _state.update { it.copy(engineStarted = true, lastError = "") }
      startWatchingNotifications(started)
      scope.launch { refreshStatus() }
      true
    } catch (e: Throwable) {
      Log.e(TAG, "Libtailscale.start failed", e)
      _state.update {
        it.copy(
          engineStarted = false,
          lastError = "Tailscale çekirdeği başlatılamadı: ${e.message ?: e.javaClass.simpleName}",
        )
      }
      false
    }
  }

  fun reportError(message: String) {
    _state.update { it.copy(isWorking = false, lastError = message) }
  }

  fun onVpnServiceStatus(up: Boolean) {
    _state.update { it.copy(vpnTunnelUp = up) }
    if (up) {
      scope.launch { refreshStatus() }
    }
  }

  fun hasSelectedExitNode(): Boolean = _state.value.activeExitNodeId.isNotBlank()

  fun startVpnService(): Boolean {
    if (!hasSelectedExitNode()) {
      Log.w(TAG, "Refusing to start TailscaleVpnService without a selected Exit Node")
      _state.update {
        it.copy(lastError = "Önce listeden bir çevrimiçi Exit Node seçin — tünel başlatılmadı.")
      }
      return false
    }
    val intent = Intent(appContext, TailscaleVpnService::class.java).apply {
      action = TailscaleVpnService.ACTION_START
    }
    appContext.startForegroundService(intent)
    return true
  }

  fun stopVpnService() {
    scope.launch {
      setWantRunning(false)
      val intent = Intent(appContext, TailscaleVpnService::class.java).apply {
        action = TailscaleVpnService.ACTION_STOP
      }
      runCatching { appContext.startService(intent) }
      _state.update { it.copy(vpnTunnelUp = false) }
    }
  }

  suspend fun loginWithAuthKeyNow(
    authKey: String,
    startTunnel: Boolean = false,
  ): Result<Unit> = withContext(Dispatchers.IO) {
    val cleanKey = authKey.trim()
    if (cleanKey.isEmpty()) {
      return@withContext Result.failure(IllegalArgumentException("Auth Key boş."))
    }
    _state.update { it.copy(isWorking = true, lastError = "") }
    if (!ensureStarted()) {
      _state.update { it.copy(isWorking = false) }
      return@withContext Result.failure(IllegalStateException(_state.value.lastError.ifBlank { "Tailscale başlatılamadı." }))
    }

    val startBody = JSONObject()
      .put("AuthKey", cleanKey)
      .toString()

    val startedResult = sendJsonLocalApi("POST", "/localapi/v0/start", startBody)
    if (startedResult.isFailure) {
      val detail = startedResult.exceptionOrNull()?.message.orEmpty()
      val msg = if (detail.isNotBlank()) {
        "Tailscale API anahtarı ile oturum başlatılamadı: $detail"
      } else {
        "Tailscale API anahtarı ile oturum başlatılamadı."
      }
      _state.update { it.copy(isWorking = false, lastError = msg) }
      return@withContext Result.failure(IllegalStateException(msg))
    }

    val effectiveStartTunnel = startTunnel && hasSelectedExitNode()
    val wantRunningBody = JSONObject()
      .put("WantRunning", effectiveStartTunnel)
      .put("WantRunningSet", true)
      .toString()
    sendJsonLocalApi("PATCH", "/localapi/v0/prefs", wantRunningBody)
    refreshStatus()
    _state.update { it.copy(isWorking = false, lastError = "") }
    Result.success(Unit)
  }

  fun setWantRunning(wantRunning: Boolean) {
    if (wantRunning && !hasSelectedExitNode()) {
      Log.w(TAG, "Refusing setWantRunning(true) without a selected Exit Node")
      _state.update {
        it.copy(lastError = "Önce listeden bir çevrimiçi Exit Node seçin — tünel başlatılmadı.")
      }
      return
    }
    scope.launch {
      if (!ensureStarted()) return@launch
      val body = JSONObject()
        .put("WantRunning", wantRunning)
        .put("WantRunningSet", true)
        .toString()
      sendJsonLocalApi("PATCH", "/localapi/v0/prefs", body)
      refreshStatus()
    }
  }

  fun selectExitNodeByHostOrName(
    host: String,
    displayName: String,
    stableNodeId: String = "",
    onResult: ((Boolean, String) -> Unit)? = null,
  ) {
    val cleanHost = host.trim().trimEnd('.')
    val matched = _state.value.exitNodes.firstOrNull { node ->
      (stableNodeId.isNotBlank() && node.stableId == stableNodeId) ||
        (cleanHost.isNotBlank() && (
          node.ipv4 == cleanHost ||
            node.dnsName.trimEnd('.').equals(cleanHost, ignoreCase = true) ||
            node.hostName.equals(cleanHost, ignoreCase = true)
          )) ||
        (displayName.isNotBlank() && node.displayName.equals(displayName, ignoreCase = true))
    }
    val target = matched ?: EmbeddedExitNode(
      id = stableNodeId.ifBlank { cleanHost },
      stableId = stableNodeId,
      hostName = displayName,
      dnsName = cleanHost,
      ips = if (cleanHost.any { it.isDigit() } && cleanHost.contains('.')) listOf(cleanHost) else emptyList(),
      os = "",
      online = true,
      isSelected = false,
    )
    selectExitNode(target, onResult)
  }

  fun selectExitNode(
    node: EmbeddedExitNode?,
    onResult: ((Boolean, String) -> Unit)? = null,
  ) {
    selectJob?.cancel()
    selectJob = scope.launch {
      val targetId = node?.stableId.orEmpty().trim()
      val targetIp = node?.ipv4.orEmpty().trim()
      val pendingKey = targetId.ifBlank { targetIp }

      _state.update {
        it.copy(
          isWorking = true,
          pendingExitNodeId = pendingKey,
          lastError = "",
        )
      }
      if (!ensureStarted()) {
        val err = _state.value.lastError.ifBlank { "Tailscale çekirdeği başlatılamadı." }
        _state.update { it.copy(isWorking = false, pendingExitNodeId = "") }
        onResult?.invoke(false, err)
        return@launch
      }

      refreshStatus()
      val currentState = _state.value.backendState
      if (node != null && (currentState == "NeedsLogin" || currentState == "NoState")) {
        val err = "Tailscale oturumu henüz hazır değil ($currentState). Lütfen biraz bekleyin veya Yenile'ye basın."
        _state.update { it.copy(isWorking = false, pendingExitNodeId = "", lastError = err) }
        onResult?.invoke(false, err)
        return@launch
      }

      val patchResult = if (node == null) {
        val clearBody = JSONObject()
          .put("ExitNodeID", "")
          .put("ExitNodeIDSet", true)
          .toString()
        sendJsonLocalApi("PATCH", "/localapi/v0/prefs", clearBody)
      } else {
        var attempt: Result<String> = if (targetId.isNotBlank()) {
          val idBody = JSONObject()
            .put("ExitNodeID", targetId)
            .put("ExitNodeIDSet", true)
            .toString()
          sendJsonLocalApi("PATCH", "/localapi/v0/prefs", idBody)
        } else {
          Result.failure(IllegalStateException("Node ID bulunamadı"))
        }

        if (attempt.isFailure && targetIp.isNotBlank()) {
          val ipBody = JSONObject()
            .put("ExitNodeIP", targetIp)
            .put("ExitNodeIPSet", true)
            .toString()
          attempt = sendJsonLocalApi("PATCH", "/localapi/v0/prefs", ipBody)
        }
        attempt
      }

      if (patchResult.isFailure) {
        val detail = patchResult.exceptionOrNull()?.message.orEmpty()
        val msg = if (detail.isNotBlank()) {
          "Exit Node ayarı uygulanamadı: $detail"
        } else {
          "Exit Node ayarı uygulanamadı."
        }
        _state.update {
          it.copy(
            isWorking = false,
            pendingExitNodeId = "",
            lastError = msg,
          )
        }
        refreshStatus()
        onResult?.invoke(false, msg)
        return@launch
      }

      // Confirm via /localapi/v0/prefs (works even before VPN tunnel starts) or /localapi/v0/status
      var confirmed = false
      repeat(6) {
        refreshStatus()
        val snap = _state.value
        val (prefId, prefIp) = readConfiguredExitNode()
        confirmed = when {
          node == null -> prefId.isBlank() && prefIp.isBlank() && snap.activeExitNodeId.isBlank()
          targetId.isNotBlank() && (prefId == targetId || snap.activeExitNodeId == targetId) -> true
          targetIp.isNotBlank() && (prefIp == targetIp || snap.exitNodes.any { it.isSelected && it.ipv4 == targetIp }) -> true
          else -> false
        }
        if (confirmed) return@repeat
        kotlinx.coroutines.delay(250L)
      }

      val confirmedKey = targetId.ifBlank { targetIp }
      val finalErr = if (confirmed || node == null) {
        ""
      } else {
        "Exit Node ayarı kaydedildi ancak henüz aktifleşmedi."
      }
      _state.update {
        it.copy(
          isWorking = false,
          pendingExitNodeId = "",
          activeExitNodeId = if (confirmed && node != null) confirmedKey.ifBlank { it.activeExitNodeId } else if (node == null && confirmed) "" else it.activeExitNodeId,
          activeExitNodeName = if (confirmed && node != null) node.displayName else if (node == null && confirmed) "" else it.activeExitNodeName,
          lastError = finalErr,
        )
      }
      if (node == null && confirmed) {
        stopVpnService()
      }
      onResult?.invoke(confirmed, finalErr)
    }
  }

  private fun readConfiguredExitNode(): Pair<String, String> {
    val app = tsApp ?: return "" to ""
    return runCatching {
      val resp = app.callLocalAPI(4000L, "GET", "/localapi/v0/prefs", null)
      if (resp.statusCode() !in 200L..299L) return "" to ""
      val json = JSONObject(String(resp.bodyBytes(), Charsets.UTF_8))
      val id = json.optString("ExitNodeID").trim()
      val ip = json.optString("ExitNodeIP").trim()
      id to ip
    }.getOrDefault("" to "")
  }

  fun logout() {
    scope.launch {
      _state.update { it.copy(isWorking = true, lastError = "") }
      stopVpnService()
      val app = tsApp
      if (app != null) {
        runCatching {
          app.callLocalAPI(8000L, "POST", "/localapi/v0/logout", null)
        }.onFailure { err ->
          _state.update { it.copy(lastError = "Çıkış yapılamadı: ${err.message}") }
        }
      }
      _state.update {
        it.copy(
          isWorking = false,
          vpnTunnelUp = false,
          selfIp = "",
          loginName = "",
          exitNodes = emptyList(),
          activeExitNodeId = "",
          activeExitNodeName = "",
          backendState = "NeedsLogin",
        )
      }
      refreshStatus()
    }
  }

  fun refreshStatus() {
    val app = tsApp ?: return
    runCatching {
      val resp = app.callLocalAPI(6000L, "GET", "/localapi/v0/status", null)
      val code = resp.statusCode()
      if (code !in 200L..299L) {
        Log.w(TAG, "localapi status HTTP $code")
        return
      }
      val json = JSONObject(String(resp.bodyBytes(), Charsets.UTF_8))
      val backendState = json.optString("BackendState", "Stopped")
      val self = json.optJSONObject("Self")
      val selfName = self?.optString("HostName").orEmpty()
      val selfIps = jsonArrayToStrings(self?.optJSONArray("TailscaleIPs"))
      val selfIp = selfIps.firstOrNull { it.contains('.') } ?: selfIps.firstOrNull().orEmpty()

      var loginName = ""
      val userId = self?.optLong("UserID", 0L) ?: 0L
      val usersObj = json.optJSONObject("User")
      if (userId != 0L && usersObj != null) {
        val userObj = usersObj.optJSONObject(userId.toString())
        loginName = userObj?.optString("LoginName").orEmpty()
      }

      val exitStatus = json.optJSONObject("ExitNodeStatus")
      val activeExitStableId = exitStatus?.optString("ID").orEmpty()

      val nodes = mutableListOf<EmbeddedExitNode>()
      val peersObj = json.optJSONObject("Peer")
      if (peersObj != null) {
        val keys = peersObj.keys()
        while (keys.hasNext()) {
          val key = keys.next()
          val peer = peersObj.optJSONObject(key) ?: continue
          val isExitOption = peer.optBoolean("ExitNodeOption", false)
          val isExitActive = peer.optBoolean("ExitNode", false) ||
            (activeExitStableId.isNotBlank() && peer.optString("ID") == activeExitStableId)
          if (!isExitOption && !isExitActive) continue
          val stableId = peer.optString("ID")
          nodes.add(
            EmbeddedExitNode(
              id = key,
              stableId = stableId,
              hostName = peer.optString("HostName"),
              dnsName = peer.optString("DNSName"),
              ips = jsonArrayToStrings(peer.optJSONArray("TailscaleIPs")),
              os = peer.optString("OS"),
              online = peer.optBoolean("Online", false),
              isSelected = isExitActive,
            ),
          )
        }
      }

      val sortedNodes = nodes.sortedWith(
        compareByDescending<EmbeddedExitNode> { it.isSelected }
          .thenByDescending { it.online }
          .thenBy { it.displayName.lowercase() },
      )
      val activeNode = sortedNodes.firstOrNull { it.isSelected }
      var resolvedExitId = activeNode?.stableId ?: activeExitStableId
      var resolvedExitName = activeNode?.displayName.orEmpty()

      // Before the tunnel starts, /status may leave ExitNodeStatus empty; keep /prefs selection.
      if (resolvedExitId.isBlank()) {
        val (prefId, prefIp) = readConfiguredExitNode()
        if (prefId.isNotBlank() || prefIp.isNotBlank()) {
          val prefMatch = sortedNodes.firstOrNull { node ->
            (prefId.isNotBlank() && node.stableId == prefId) ||
              (prefIp.isNotBlank() && node.ipv4 == prefIp)
          }
          resolvedExitId = prefMatch?.stableId?.ifBlank { prefId.ifBlank { prefIp } }
            ?: prefId.ifBlank { prefIp }
          resolvedExitName = prefMatch?.displayName.orEmpty()
        }
      }

      _state.update {
        it.copy(
          backendState = backendState,
          selfName = selfName,
          selfIp = selfIp,
          loginName = loginName.ifBlank { it.loginName },
          exitNodes = sortedNodes,
          activeExitNodeId = resolvedExitId,
          activeExitNodeName = resolvedExitName.ifBlank {
            if (resolvedExitId.isNotBlank() && resolvedExitId == it.activeExitNodeId) it.activeExitNodeName else ""
          },
        )
      }
    }.onFailure { err ->
      Log.w(TAG, "refreshStatus error: ${err.message}")
    }
  }

  private fun sendJsonLocalApi(method: String, path: String, jsonBody: String): Result<String> {
    val app = tsApp ?: return Result.failure(IllegalStateException("Tailscale çekirdeği hazır değil."))
    return runCatching {
      val stream = ByteArrayInputStream(jsonBody.toByteArray(Charsets.UTF_8))
      val tsStream = object : TsInputStream {
        override fun read(): ByteArray {
          val buf = ByteArray(4096)
          val n = stream.read(buf)
          return if (n <= 0) ByteArray(0) else buf.copyOf(n)
        }

        override fun close() = stream.close()
      }
      val resp = app.callLocalAPI(8000L, method, path, tsStream)
      val code = resp.statusCode()
      val body = runCatching { String(resp.bodyBytes(), Charsets.UTF_8).trim() }.getOrDefault("")
      if (code !in 200L..299L && code != 204L) {
        Log.w(TAG, "$method $path HTTP $code: $body")
        val msg = if (body.isNotBlank()) "HTTP $code — $body" else "HTTP $code"
        throw IllegalStateException(msg)
      }
      body
    }.onFailure {
      Log.w(TAG, "$method $path exception: ${it.message}")
    }
  }

  private fun startWatchingNotifications(app: TsApplication) {
    // Watch NotifyInitialState (1) | NotifyInitialPrefs (2) | NotifyRateLimitNetMap (4) = 7
    runCatching {
      notificationManager = app.watchNotifications(
        7L,
        object : NotificationCallback {
          override fun onNotify(data: ByteArray) {
            val text = String(data, Charsets.UTF_8)
            val json = runCatching { JSONObject(text) }.getOrNull() ?: return
            // Intentionally ignore BrowseToURL — authentication is strictly API-key based.
            if (json.has("State") || json.has("NetMap") || json.has("Prefs")) {
              scope.launch { refreshStatus() }
            }
          }
        },
      )
    }.onFailure { err ->
      Log.w(TAG, "watchNotifications failed: ${err.message}")
    }
  }

  private fun jsonArrayToStrings(arr: JSONArray?): List<String> {
    if (arr == null) return emptyList()
    return buildList {
      for (i in 0 until arr.length()) {
        val s = arr.optString(i)
        if (s.isNotBlank()) add(s)
      }
    }
  }

  companion object {
    private const val TAG = "EmbeddedTailscale"

    @Volatile
    private var instance: EmbeddedTailscaleManager? = null

    fun get(context: Context): EmbeddedTailscaleManager {
      return instance ?: synchronized(this) {
        instance ?: EmbeddedTailscaleManager(context.applicationContext).also { instance = it }
      }
    }
  }
}
