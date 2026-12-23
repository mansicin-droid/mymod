package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.model.AppSettings
import com.example.data.model.OverallVerdict
import com.example.data.model.TailscaleDevice
import com.example.data.model.TailscaleDevicesState
import com.example.data.tailscale.EmbeddedExitNode
import com.example.data.tailscale.EmbeddedTailscaleState
import com.example.ui.DiagnosticsUiState
import com.example.ui.components.CulpritPill
import com.example.ui.components.MonospaceBadge
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.statusColors

@Composable
fun ConnectScreen(
  uiState: DiagnosticsUiState,
  settings: AppSettings,
  embeddedState: EmbeddedTailscaleState,
  tailscaleState: TailscaleDevicesState,
  onStartEmbeddedVpn: () -> Unit,
  onStopEmbeddedVpn: () -> Unit,
  onRefreshAll: () -> Unit,
  onSelectEmbeddedExitNode: (EmbeddedExitNode) -> Unit,
  onSelectRestExitNode: (TailscaleDevice) -> Unit,
  onClearEmbeddedExitNode: () -> Unit,
  onSaveSipQuick: (String, String, String) -> Unit,
  onConnectAndOpenPhone: () -> Unit,
  onOpenDiagnostics: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val statusColors = MaterialTheme.statusColors

  var sipDomain by remember { mutableStateOf(settings.sipDomain) }
  var sipUser by remember { mutableStateOf(settings.sipUsername) }
  var sipPass by remember { mutableStateOf(settings.sipPassword) }
  var showSipPass by remember { mutableStateOf(false) }
  var showSipForm by remember { mutableStateOf(!settings.hasSipCredentials) }

  LaunchedEffect(settings.lastSavedAtMs) {
    sipDomain = settings.sipDomain
    sipUser = settings.sipUsername
    sipPass = settings.sipPassword
  }

  val onlineEmbeddedNodes = remember(embeddedState.exitNodes) {
    embeddedState.exitNodes.filter { it.online }
  }
  val onlineRestExitNodes = remember(tailscaleState) {
    if (tailscaleState is TailscaleDevicesState.Loaded) {
      tailscaleState.devices.filter { it.advertisesExitNode && it.online }
    } else {
      emptyList()
    }
  }

  val vpnOn = embeddedState.vpnTunnelUp || uiState.vpnSnapshot.isVpnActive
  val hasSelectedExitNode = embeddedState.activeExitNodeId.isNotBlank()
  val step1Done = embeddedState.isRunning || tailscaleState is TailscaleDevicesState.Loaded || uiState.vpnSnapshot.isTailscaleLikely
  val step2Done = hasSelectedExitNode
  val step3Done = settings.hasSipCredentials && uiState.sipProbe?.reachable == true

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 680.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Hero Status Header
      item {
        val heroBrush = Brush.linearGradient(
          colors = listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
            MaterialTheme.colorScheme.surface,
          ),
        )
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(heroBrush)
            .border(
              1.dp,
              MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
              MaterialTheme.shapes.extraLarge,
            )
            .padding(18.dp),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Bağlan",
                  style = MaterialTheme.typography.headlineMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = if (BuildConfig.HAS_EMBEDDED_TAILSCALE) {
                    "Gömülü Tailscale VPN hazır"
                  } else {
                    "Tailscale bağlantısı yapılandırılıyor"
                  },
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              MonospaceBadge(
                text = if (vpnOn) "TÜNEL AÇIK" else "TÜNEL KAPALI",
                tint = if (vpnOn) statusColors.pass else statusColors.fail,
                containerColor = if (vpnOn) statusColors.passContainer else statusColors.failContainer,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              ProgressStepPill("1. Tailscale", step1Done, Modifier.weight(1f))
              ProgressStepPill("2. Exit Node", step2Done, Modifier.weight(1f))
              ProgressStepPill("3. Exolve SIP", step3Done, Modifier.weight(1f))
            }
          }
        }
      }

      // STEP 1: Automatic Tailscale Connection (no Google button, no API input box)
      item {
        val accountLabel = embeddedState.loginName.ifBlank {
          (tailscaleState as? TailscaleDevicesState.Loaded)?.accountEmail.orEmpty()
        }
        StepCard(
          stepNumber = "1",
          title = "Tailscale Bağlantısı",
          subtitle = when {
            tailscaleState is TailscaleDevicesState.Loading -> "Tailscale cihazları otomatik alınıyor…"
            embeddedState.isRunning || tailscaleState is TailscaleDevicesState.Loaded -> buildString {
              append("Otomatik bağlı")
              if (accountLabel.isNotBlank()) append(" • $accountLabel")
            }
            tailscaleState is TailscaleDevicesState.Error -> "Bağlantı hatası — yenileyin"
            else -> "Otomatik Tailscale API ile bağlanır"
          },
          completed = step1Done,
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(MaterialTheme.colorScheme.surfaceContainerLow)
              .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Rounded.Shield,
                  contentDescription = null,
                  tint = if (vpnOn || step1Done) statusColors.pass else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = when {
                    embeddedState.vpnTunnelUp -> "Gömülü VPN: Aktif"
                    uiState.vpnSnapshot.isVpnActive -> "VPN: Aktif"
                    else -> "Çekirdek: ${embeddedState.backendState}"
                  },
                  style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
              if (embeddedState.selfIp.isNotBlank()) {
                MonospaceBadge(
                  text = embeddedState.selfIp,
                  tint = statusColors.pass,
                  containerColor = statusColors.passContainer,
                )
              }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            val whatsMyIp = uiState.externalIp?.ip.orEmpty().trim()
            val whatsMyCountry = uiState.externalIp?.countryCode.orEmpty().takeIf { it.isNotBlank() && it != "??" }
            val tailscaleIp = embeddedState.selfIp.trim()
            val hasBothIps = tailscaleIp.isNotBlank() && whatsMyIp.isNotBlank()
            val ipsMatch = hasBothIps && tailscaleIp == whatsMyIp

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "What's My IP:",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              if (whatsMyIp.isNotBlank()) {
                val ipLabel = if (whatsMyCountry != null) "$whatsMyIp ($whatsMyCountry)" else whatsMyIp
                MonospaceBadge(
                  text = ipLabel,
                  tint = when {
                    !hasBothIps -> statusColors.info
                    ipsMatch -> statusColors.pass
                    else -> statusColors.fail
                  },
                  containerColor = when {
                    !hasBothIps -> statusColors.infoContainer
                    ipsMatch -> statusColors.passContainer
                    else -> statusColors.failContainer
                  },
                )
              } else {
                Text(
                  text = "Kontrol ediliyor…",
                  style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }

          val tailscaleIpCheck = embeddedState.selfIp.trim()
          val externalIpCheck = uiState.externalIp?.ip.orEmpty().trim()
          if (tailscaleIpCheck.isNotBlank() && externalIpCheck.isNotBlank() && tailscaleIpCheck != externalIpCheck) {
            val extraNote = if (tailscaleIpCheck.startsWith("100.")) {
              "\nNot: 100.x.x.x Tailscale iç ağ IP'sidir; What's My IP ise dış çıkış IP'sini gösterir."
            } else {
              ""
            }
            StatusNoticeBox(
              text = "Tailscale'de problem var: Tailscale IP ($tailscaleIpCheck) ile What's My IP ($externalIpCheck) eşit değil.$extraNote",
              isError = true,
            )
          }

          if (embeddedState.lastError.isNotBlank()) {
            StatusNoticeBox(text = embeddedState.lastError, isError = true)
          } else if (tailscaleState is TailscaleDevicesState.Error) {
            StatusNoticeBox(text = tailscaleState.message, isError = true)
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (embeddedState.vpnTunnelUp) {
              FilledTonalButton(
                onClick = onStopEmbeddedVpn,
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("stop_embedded_vpn_button"),
                shape = RoundedCornerShape(12.dp),
              ) {
                Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Tüneli Durdur")
              }
            } else {
              Button(
                onClick = onStartEmbeddedVpn,
                enabled = hasSelectedExitNode,
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("start_embedded_vpn_button"),
                shape = RoundedCornerShape(12.dp),
              ) {
                Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Tüneli Başlat")
              }
            }

            FilledTonalButton(
              onClick = onRefreshAll,
              modifier = Modifier
                .height(48.dp)
                .testTag("refresh_tailscale_status_button"),
              shape = RoundedCornerShape(12.dp),
            ) {
              Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Yenile")
            }
          }

          if (!embeddedState.vpnTunnelUp && !hasSelectedExitNode) {
            Text(
              text = "Exit Node seçili değilken tünel başlatılmaz. Aşağıdan bir çevrimiçi Exit Node seçin.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      // STEP 2: ONLINE Exit Nodes ONLY
      item {
        val onlineCount = if (onlineEmbeddedNodes.isNotEmpty()) onlineEmbeddedNodes.size else onlineRestExitNodes.size
        StepCard(
          stepNumber = "2",
          title = "Exit Node Seçimi",
          subtitle = when {
            embeddedState.activeExitNodeName.isNotBlank() ->
              "Aktif: ${embeddedState.activeExitNodeName} • $onlineCount çevrimiçi"
            settings.hasExitNodeConfigured ->
              "Seçili: ${settings.selectedExitNodeName.ifBlank { settings.exitNodeHost }} • $onlineCount çevrimiçi"
            onlineCount > 0 -> "$onlineCount çevrimiçi Exit Node bulundu"
            else -> "Yalnızca çevrimiçi Exit Node'lar gösterilir"
          },
          completed = step2Done,
        ) {
          when {
            tailscaleState is TailscaleDevicesState.Loading && onlineEmbeddedNodes.isEmpty() -> {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Çevrimiçi Exit Node'lar taranıyor…", style = MaterialTheme.typography.bodyMedium)
              }
            }
            onlineEmbeddedNodes.isNotEmpty() -> {
              onlineEmbeddedNodes.forEach { node ->
                val isConfirmedActive = embeddedState.activeExitNodeId.isNotBlank() &&
                  (node.isSelected || embeddedState.activeExitNodeId == node.stableId)
                val isPending = embeddedState.pendingExitNodeId.isNotBlank() &&
                  (embeddedState.pendingExitNodeId == node.stableId || embeddedState.pendingExitNodeId == node.ipv4)
                OnlineExitNodeRow(
                  name = node.displayName,
                  detail = "${node.ipv4.ifBlank { node.dnsName }} • ${node.os.ifBlank { "node" }}",
                  active = isConfirmedActive,
                  pending = isPending,
                  badgeLabel = when {
                    isPending -> "BAĞLANIYOR"
                    isConfirmedActive -> "AKTİF"
                    else -> "ÇEVRİMİÇİ"
                  },
                  tag = "embedded_exit_${node.stableId}",
                  onSelect = { onSelectEmbeddedExitNode(node) },
                )
              }
              if (embeddedState.activeExitNodeId.isNotBlank()) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.End,
                ) {
                  TextButton(
                    onClick = onClearEmbeddedExitNode,
                    modifier = Modifier.testTag("clear_exit_node_button"),
                  ) {
                    Text("Exit Node'u Kapat")
                  }
                }
              }
            }
            onlineRestExitNodes.isNotEmpty() -> {
              onlineRestExitNodes.forEach { device ->
                val isPending = embeddedState.pendingExitNodeId.isNotBlank() &&
                  (embeddedState.pendingExitNodeId == device.nodeId || embeddedState.pendingExitNodeId == device.ipv4)
                val isConfirmedActive = embeddedState.activeExitNodeId.isNotBlank() &&
                  (embeddedState.activeExitNodeId == device.nodeId ||
                    embeddedState.activeExitNodeId == device.ipv4 ||
                    embeddedState.activeExitNodeName.equals(device.displayName, ignoreCase = true))
                OnlineExitNodeRow(
                  name = device.displayName,
                  detail = "${device.ipv4.ifBlank { device.name }} • ${device.os.ifBlank { "node" }}",
                  active = isConfirmedActive,
                  pending = isPending,
                  badgeLabel = when {
                    isPending -> "BAĞLANIYOR"
                    isConfirmedActive -> "AKTİF"
                    else -> "ÇEVRİMİÇİ"
                  },
                  tag = "rest_exit_${device.id}",
                  onSelect = { onSelectRestExitNode(device) },
                )
              }
            }
            else -> {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .background(MaterialTheme.colorScheme.surfaceContainerLow)
                  .padding(12.dp),
              ) {
                Row(
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Public,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                  Text(
                    text = "Şu anda çevrimiçi Exit Node bulunamadı.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      }

      // STEP 3: Exolve SIP Connection & Connect-and-Open-Phone CTA
      item {
        StepCard(
          stepNumber = "3",
          title = "Exolve SIP Bağlantısı",
          subtitle = if (settings.hasSipCredentials) {
            "${settings.sipUsername} @ ${settings.sipDomain}:${settings.sipPort} (${settings.sipTransport.label})"
          } else {
            "Exolve SIP kullanıcı adı ve şifrenizi girin"
          },
          completed = step3Done,
        ) {
          if (settings.hasSipCredentials && !showSipForm) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              MonospaceBadge(
                text = uiState.sipProbe?.statusCode?.let { "SIP $it" } ?: "TEST BEKLİYOR",
                tint = if (uiState.sipProbe?.reachable == true) statusColors.pass else statusColors.info,
                containerColor = if (uiState.sipProbe?.reachable == true) statusColors.passContainer else statusColors.infoContainer,
              )
              TextButton(
                onClick = { showSipForm = true },
                modifier = Modifier.testTag("edit_sip_quick_button"),
              ) {
                Text("Bilgileri Düzenle")
              }
            }
          }

          AnimatedVisibility(visible = showSipForm || !settings.hasSipCredentials) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = sipDomain,
                onValueChange = { sipDomain = it },
                label = { Text("Exolve SIP Sunucusu") },
                singleLine = true,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("connect_sip_domain"),
              )
              OutlinedTextField(
                value = sipUser,
                onValueChange = { sipUser = it },
                label = { Text("SIP Kullanıcı Adı") },
                singleLine = true,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("connect_sip_user"),
              )
              OutlinedTextField(
                value = sipPass,
                onValueChange = { sipPass = it },
                label = { Text("SIP Şifresi (cihazda şifreli saklanır)") },
                singleLine = true,
                visualTransformation = if (showSipPass) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                  IconButton(
                    onClick = { showSipPass = !showSipPass },
                    modifier = Modifier.testTag("connect_toggle_sip_pass"),
                  ) {
                    Icon(
                      imageVector = if (showSipPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                      contentDescription = "Şifreyi göster veya gizle",
                    )
                  }
                },
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("connect_sip_password"),
              )
              FilledTonalButton(
                onClick = {
                  onSaveSipQuick(sipDomain, sipUser, sipPass)
                  showSipForm = false
                },
                enabled = sipUser.isNotBlank() && sipPass.isNotBlank(),
                modifier = Modifier
                  .fillMaxWidth()
                  .height(48.dp)
                  .testTag("connect_save_sip_button"),
                shape = RoundedCornerShape(12.dp),
              ) {
                Text("SIP Bilgilerini Güvenle Kaydet")
              }
            }
          }

          if (uiState.verdict is OverallVerdict.Issue) {
            val v = uiState.verdict
            val tint = if (v.isWarningOnly) statusColors.warn else statusColors.fail
            val bg = if (v.isWarningOnly) statusColors.warnContainer else statusColors.failContainer
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(bg)
                .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                CulpritPill(source = v.source, tint = tint, container = bg)
                TextButton(
                  onClick = onOpenDiagnostics,
                  modifier = Modifier.testTag("connect_open_diagnostics_button"),
                ) {
                  Text("Teşhis Detayı")
                }
              }
              Text(
                text = v.title,
                style = MaterialTheme.typography.titleSmall,
                color = tint,
              )
              Text(
                text = v.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

          Button(
            onClick = onConnectAndOpenPhone,
            enabled = !uiState.isRunning,
            modifier = Modifier
              .fillMaxWidth()
              .height(54.dp)
              .testTag("connect_and_open_phone_button"),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
          ) {
            if (uiState.isRunning) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
              )
              Spacer(Modifier.width(10.dp))
              Text("VPN, IP ve SIP kontrol ediliyor…")
            } else {
              Icon(Icons.Rounded.PhoneInTalk, contentDescription = null, modifier = Modifier.size(20.dp))
              Spacer(Modifier.width(8.dp))
              Text("Bağlan ve Telefonu Aç")
            }
          }
        }
      }

      item { Spacer(Modifier.height(12.dp)) }
    }
  }
}

@Composable
private fun StatusNoticeBox(
  text: String,
  isError: Boolean,
) {
  val colors = MaterialTheme.statusColors
  val tint = if (isError) colors.fail else colors.warn
  val bg = if (isError) colors.failContainer else colors.warnContainer
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(10.dp))
      .background(bg)
      .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
      .padding(10.dp),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.bodySmall,
      color = tint,
    )
  }
}

@Composable
private fun ProgressStepPill(
  label: String,
  done: Boolean,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.statusColors
  val tint = if (done) colors.pass else MaterialTheme.colorScheme.onSurfaceVariant
  val bg = if (done) colors.passContainer else MaterialTheme.colorScheme.surfaceContainerLow

  Row(
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .background(bg)
      .border(1.dp, tint.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
      .padding(horizontal = 8.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Icon(
      imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
      contentDescription = null,
      tint = tint,
      modifier = Modifier.size(14.dp),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(fontFamily = MaterialTheme.typography.labelMedium.fontFamily),
      color = tint,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun StepCard(
  stepNumber: String,
  title: String,
  subtitle: String,
  completed: Boolean,
  content: @Composable () -> Unit,
) {
  val statusColors = MaterialTheme.statusColors
  val badgeBg = if (completed) statusColors.passContainer else MaterialTheme.colorScheme.primaryContainer
  val badgeTint = if (completed) statusColors.pass else MaterialTheme.colorScheme.onPrimaryContainer

  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .clip(MaterialTheme.shapes.large)
      .border(
        width = 1.dp,
        color = if (completed) statusColors.pass.copy(alpha = 0.4f)
        else MaterialTheme.colorScheme.outlineVariant,
        shape = MaterialTheme.shapes.large,
      ),
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(
          modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(badgeBg),
          contentAlignment = Alignment.Center,
        ) {
          if (completed) {
            Icon(
              imageVector = Icons.Rounded.CheckCircle,
              contentDescription = null,
              tint = badgeTint,
              modifier = Modifier.size(20.dp),
            )
          } else {
            Text(
              text = stepNumber,
              style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.Bold,
              ),
              color = badgeTint,
            )
          }
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      content()
    }
  }
}

@Composable
private fun OnlineExitNodeRow(
  name: String,
  detail: String,
  active: Boolean,
  pending: Boolean,
  badgeLabel: String,
  tag: String,
  onSelect: () -> Unit,
) {
  val colors = MaterialTheme.statusColors
  val borderColor = when {
    active -> colors.pass
    pending -> MaterialTheme.colorScheme.primary
    else -> MaterialTheme.colorScheme.outlineVariant
  }
  val bg = when {
    active -> colors.passContainer.copy(alpha = 0.45f)
    pending -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    else -> MaterialTheme.colorScheme.surfaceContainerLow
  }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(bg)
      .border(1.dp, borderColor, RoundedCornerShape(14.dp))
      .clickable(enabled = !pending, onClick = onSelect)
      .padding(horizontal = 12.dp, vertical = 10.dp)
      .testTag(tag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (pending) {
      CircularProgressIndicator(
        modifier = Modifier.size(20.dp),
        strokeWidth = 2.dp,
        color = MaterialTheme.colorScheme.primary,
      )
    } else {
      Icon(
        imageVector = if (active) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
        contentDescription = if (active) "Aktif" else "Seç",
        tint = if (active) colors.pass else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(22.dp),
      )
    }

    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Box(
          modifier = Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(colors.pass),
        )
        Text(
          text = name,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        MonospaceBadge(
          text = badgeLabel,
          tint = when {
            pending -> MaterialTheme.colorScheme.primary
            badgeLabel == "SEÇİLİ" -> colors.info
            else -> colors.pass
          },
          containerColor = when {
            pending -> MaterialTheme.colorScheme.primaryContainer
            badgeLabel == "SEÇİLİ" -> colors.infoContainer
            else -> colors.passContainer
          },
        )
      }
      Text(
        text = detail,
        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
