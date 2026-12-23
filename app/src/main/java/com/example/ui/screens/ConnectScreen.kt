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
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppSettings
import com.example.data.model.OverallVerdict
import com.example.data.model.TailscaleDevice
import com.example.data.model.TailscaleDevicesState
import com.example.ui.DiagnosticsUiState
import com.example.ui.components.CulpritPill
import com.example.ui.components.MonospaceBadge
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.statusColors

@Composable
fun ConnectScreen(
  uiState: DiagnosticsUiState,
  settings: AppSettings,
  tailscaleState: TailscaleDevicesState,
  onOpenTailscaleGoogleLogin: () -> Unit,
  onOpenTailscaleKeysPage: () -> Unit,
  onOpenTailscaleAppOrVpn: () -> Unit,
  onFetchDevices: (String) -> Unit,
  onSelectExitNode: (TailscaleDevice) -> Unit,
  onSaveSipQuick: (String, String, String) -> Unit,
  onConnectAndOpenPhone: () -> Unit,
  onOpenDiagnostics: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val statusColors = MaterialTheme.statusColors
  var tokenInput by remember { mutableStateOf(settings.tailscaleApiToken) }
  var showToken by remember { mutableStateOf(false) }
  var showTokenPanel by remember { mutableStateOf(tailscaleState !is TailscaleDevicesState.Loaded) }

  var sipDomain by remember { mutableStateOf(settings.sipDomain) }
  var sipUser by remember { mutableStateOf(settings.sipUsername) }
  var sipPass by remember { mutableStateOf(settings.sipPassword) }
  var showSipPass by remember { mutableStateOf(false) }
  var showSipForm by remember { mutableStateOf(!settings.hasSipCredentials) }

  LaunchedEffect(settings.lastSavedAtMs) {
    if (settings.tailscaleApiToken.isNotBlank() && tokenInput.isBlank()) {
      tokenInput = settings.tailscaleApiToken
    }
    sipDomain = settings.sipDomain
    sipUser = settings.sipUsername
    sipPass = settings.sipPassword
  }

  LaunchedEffect(tailscaleState) {
    if (tailscaleState is TailscaleDevicesState.Loaded) {
      showTokenPanel = false
    }
  }

  val step1Done = tailscaleState is TailscaleDevicesState.Loaded || uiState.vpnSnapshot.isTailscaleLikely
  val step2Done = settings.hasExitNodeConfigured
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
      // Hero Header
      item {
        val heroBrush = Brush.linearGradient(
          colors = listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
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
              MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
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
                  text = "1. Tailscale Giriş  →  2. Exit Node  →  3. Exolve SIP",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              MonospaceBadge(
                text = if (uiState.vpnSnapshot.isVpnActive) "VPN AÇIK" else "VPN KAPALI",
                tint = if (uiState.vpnSnapshot.isVpnActive) statusColors.pass else statusColors.fail,
                containerColor = if (uiState.vpnSnapshot.isVpnActive) statusColors.passContainer else statusColors.failContainer,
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

      // STEP 1: Tailscale Google Sign-In + Token Fetch
      item {
        StepCard(
          stepNumber = "1",
          title = "Tailscale Google Girişi",
          subtitle = when (tailscaleState) {
            is TailscaleDevicesState.Loaded ->
              "Oturum bağlı • ${tailscaleState.accountEmail.ifBlank { "Tailnet" }} (${tailscaleState.devices.size} cihaz)"
            else -> "Google hesabınızla Tailscale'e girin ve cihaz listenizi çekin"
          },
          completed = step1Done,
        ) {
          // Real Google sign-in via system browser / Custom Tab (Google blocks raw WebView OAuth)
          Button(
            onClick = onOpenTailscaleGoogleLogin,
            modifier = Modifier
              .fillMaxWidth()
              .height(50.dp)
              .testTag("tailscale_google_login_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
          ) {
            Icon(
              imageVector = Icons.Rounded.AccountCircle,
              contentDescription = null,
              modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("Google ile Tailscale'de Oturum Aç")
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilledTonalButton(
              onClick = onOpenTailscaleKeysPage,
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("tailscale_keys_page_button"),
              shape = RoundedCornerShape(12.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Key,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(Modifier.width(6.dp))
              Text("API Anahtarı Al", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
              onClick = onOpenTailscaleAppOrVpn,
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("open_tailscale_app_button"),
              shape = RoundedCornerShape(12.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.OpenInBrowser,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(Modifier.width(6.dp))
              Text("Tailscale / VPN", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }

          Text(
            text = "Not: Google güvenlik politikası nedeniyle OAuth girişi sistem tarayıcısında açılır. Girdikten sonra \"API Anahtarı Al\" ile aldığınız anahtarı aşağıya yapıştırıp Exit Node listenizi doğrudan buraya çekebilirsiniz.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          if (tailscaleState is TailscaleDevicesState.Loaded && !showTokenPanel) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              TextButton(
                onClick = { showTokenPanel = true },
                modifier = Modifier.testTag("change_tailscale_token_button"),
              ) {
                Text("Anahtarı Değiştir")
              }
              TextButton(
                onClick = { onFetchDevices(settings.tailscaleApiToken) },
                modifier = Modifier.testTag("refresh_tailscale_devices_button"),
              ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Cihazları Yenile")
              }
            }
          }

          AnimatedVisibility(visible = showTokenPanel || tailscaleState !is TailscaleDevicesState.Loaded) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = tokenInput,
                onValueChange = { tokenInput = it },
                label = { Text("Tailscale API Anahtarı (tskey-api-...)") },
                placeholder = { Text("tskey-api-...", fontFamily = JetBrainsMono) },
                singleLine = true,
                visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                  IconButton(
                    onClick = { showToken = !showToken },
                    modifier = Modifier.testTag("toggle_tailscale_token_visibility"),
                  ) {
                    Icon(
                      imageVector = if (showToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                      contentDescription = "Anahtarı göster veya gizle",
                    )
                  }
                },
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("tailscale_api_token_input"),
              )

              Button(
                onClick = { onFetchDevices(tokenInput) },
                enabled = tokenInput.isNotBlank() && tailscaleState !is TailscaleDevicesState.Loading,
                modifier = Modifier
                  .fillMaxWidth()
                  .height(48.dp)
                  .testTag("fetch_tailscale_devices_button"),
                shape = RoundedCornerShape(12.dp),
              ) {
                if (tailscaleState is TailscaleDevicesState.Loading) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                  )
                  Spacer(Modifier.width(8.dp))
                  Text("Cihazlar getiriliyor…")
                } else {
                  Icon(Icons.Rounded.Devices, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(8.dp))
                  Text("Tailnet Cihazlarını Getir")
                }
              }

              if (tailscaleState is TailscaleDevicesState.Error) {
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(statusColors.failContainer)
                    .border(1.dp, statusColors.fail.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    .padding(10.dp),
                ) {
                  Text(
                    text = tailscaleState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = statusColors.fail,
                  )
                }
              }
            }
          }
        }
      }

      // STEP 2: Real Exit Node Selection
      item {
        StepCard(
          stepNumber = "2",
          title = "Exit Node Seçimi",
          subtitle = if (settings.hasExitNodeConfigured) {
            "Seçili: ${settings.selectedExitNodeName.ifBlank { settings.exitNodeHost }} (${settings.exitNodeHost})"
          } else {
            "Rusya'daki sunucunuzu listeden seçin"
          },
          completed = step2Done,
        ) {
          when (tailscaleState) {
            is TailscaleDevicesState.Loaded -> {
              if (tailscaleState.devices.isEmpty()) {
                Text(
                  text = "Bu hesapta kayıtlı Tailscale cihazı bulunamadı.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              } else {
                val exitNodes = tailscaleState.devices.filter { it.advertisesExitNode }
                val others = tailscaleState.devices.filterNot { it.advertisesExitNode }

                if (exitNodes.isNotEmpty()) {
                  Text(
                    text = "EXIT NODE REKLAM EDENLER",
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColors.pass,
                  )
                  exitNodes.forEach { device ->
                    DeviceOptionRow(
                      device = device,
                      selected = device.ipv4 == settings.exitNodeHost || device.name == settings.exitNodeHost,
                      onSelect = { onSelectExitNode(device) },
                    )
                  }
                } else {
                  Box(
                    modifier = Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(10.dp))
                      .background(statusColors.warnContainer)
                      .padding(10.dp),
                  ) {
                    Text(
                      text = "Hiçbir cihaz Exit Node olarak işaretlenmemiş görünüyor. Tailscale panelinde sunucunuz için 'Use as exit node' onayını açın veya aşağıdan cihaz seçin.",
                      style = MaterialTheme.typography.bodySmall,
                      color = statusColors.warn,
                    )
                  }
                }

                if (others.isNotEmpty()) {
                  Text(
                    text = "DİĞER CİHAZLAR (${others.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                  )
                  others.forEach { device ->
                    DeviceOptionRow(
                      device = device,
                      selected = device.ipv4 == settings.exitNodeHost || device.name == settings.exitNodeHost,
                      onSelect = { onSelectExitNode(device) },
                    )
                  }
                }
              }
            }
            is TailscaleDevicesState.Loading -> {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Tailscale cihazları okunuyor…", style = MaterialTheme.typography.bodyMedium)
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
                    text = if (settings.hasExitNodeConfigured) {
                      "Kayıtlı hedef: ${settings.exitNodeHost}. Tüm tailnet cihazlarını listelemek için 1. adımda API anahtarını girin."
                    } else {
                      "Cihaz listenizin burada görünmesi için 1. adımda Google ile Tailscale'e girip API anahtarınızı ekleyin."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          Text(
            text = "Not: Paketlerin yalnızca bu uygulamadan geçmesi (addAllowedApplication) için libtailscale.aar Go çekirdeği GitHub Actions'ta derlenmelidir; o zamana kadar burada seçtiğiniz Exit Node doğrulanır ve aktif Tailscale VPN tüneli kontrol edilir.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      // STEP 3: Exolve SIP Connection & Launch Phone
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

          // Inline verdict when last run detected an issue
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
              Icon(
                imageVector = Icons.Rounded.PhoneInTalk,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
              )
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
private fun DeviceOptionRow(
  device: TailscaleDevice,
  selected: Boolean,
  onSelect: () -> Unit,
) {
  val colors = MaterialTheme.statusColors
  val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
  val bg = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
  else MaterialTheme.colorScheme.surfaceContainerLow

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(bg)
      .border(1.dp, borderColor, RoundedCornerShape(14.dp))
      .clickable(onClick = onSelect)
      .padding(horizontal = 12.dp, vertical = 10.dp)
      .testTag("tailscale_device_${device.id}"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Icon(
      imageVector = if (selected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
      contentDescription = if (selected) "Seçili" else "Seç",
      tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(22.dp),
    )

    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Box(
          modifier = Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(if (device.online) colors.pass else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)),
        )
        Text(
          text = device.displayName,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (device.advertisesExitNode) {
          MonospaceBadge(
            text = "EXIT NODE",
            tint = colors.pass,
            containerColor = colors.passContainer,
          )
        }
      }
      Text(
        text = "${device.ipv4.ifBlank { device.name }} • ${device.os.ifBlank { "cihaz" }} • ${if (device.online) "Çevrimiçi" else "Çevrimdışı"}",
        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
