package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.model.AppSettings
import com.example.data.model.SipTransport
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.statusColors

@Composable
fun SettingsScreen(
  settings: AppSettings,
  onSaveSettings: (AppSettings) -> Unit,
  onOpenVpnSettings: () -> Unit,
  onCopyWorkflow: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var exitHost by remember { mutableStateOf(settings.exitNodeHost) }
  var exitPort by remember { mutableStateOf(settings.exitNodePort.toString()) }
  var expectedCountry by remember { mutableStateOf(settings.expectedCountry) }
  var sipDomain by remember { mutableStateOf(settings.sipDomain) }
  var sipPort by remember { mutableStateOf(settings.sipPort.toString()) }
  var sipTransport by remember { mutableStateOf(settings.sipTransport) }
  var sipUser by remember { mutableStateOf(settings.sipUsername) }
  var sipPass by remember { mutableStateOf(settings.sipPassword) }
  var callerId by remember { mutableStateOf(settings.callerId) }
  var showPassword by remember { mutableStateOf(false) }

  LaunchedEffect(settings.lastSavedAtMs, settings.exitNodeHost, settings.sipUsername) {
    exitHost = settings.exitNodeHost
    exitPort = settings.exitNodePort.toString()
    expectedCountry = settings.expectedCountry
    sipDomain = settings.sipDomain
    sipPort = settings.sipPort.toString()
    sipTransport = settings.sipTransport
    sipUser = settings.sipUsername
    sipPass = settings.sipPassword
    callerId = settings.callerId
  }

  val statusColors = MaterialTheme.statusColors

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
      item {
        Text(
          text = stringResource(R.string.settings_title),
          style = MaterialTheme.typography.headlineMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
      }

      // Section 1: Tailscale / Exit Node Server
      item {
        SettingsSectionCard(
          icon = Icons.Rounded.VpnKey,
          title = stringResource(R.string.settings_section_tailscale),
          subtitle = "Gerçek TCP erişim testi ve beklenen çıkış ülkesi",
        ) {
          OutlinedTextField(
            value = exitHost,
            onValueChange = { exitHost = it },
            label = { Text("Exit Node IP veya Host") },
            placeholder = { Text("100.x.x.x veya sunucu.ts.net", fontFamily = JetBrainsMono) },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("settings_exit_host"),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            OutlinedTextField(
              value = exitPort,
              onValueChange = { exitPort = it.filter(Char::isDigit).take(5) },
              label = { Text("TCP Port") },
              placeholder = { Text("443") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier
                .weight(1f)
                .testTag("settings_exit_port"),
            )
            OutlinedTextField(
              value = expectedCountry,
              onValueChange = { expectedCountry = it.uppercase().filter(Char::isLetter).take(2) },
              label = { Text("Beklenen Ülke") },
              placeholder = { Text("RU") },
              singleLine = true,
              modifier = Modifier
                .weight(1f)
                .testTag("settings_expected_country"),
            )
          }
          FilledTonalButton(
            onClick = onOpenVpnSettings,
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("settings_open_vpn_button"),
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.VpnKey,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("Android VPN Ayarlarını Aç")
          }
        }
      }

      // Section 2: MTS Exolve / SIP Credentials
      item {
        SettingsSectionCard(
          icon = Icons.Rounded.PhoneInTalk,
          title = stringResource(R.string.settings_section_exolve),
          subtitle = "Şifre Android Keystore (AES-256-GCM) ile cihazda şifreli saklanır",
        ) {
          OutlinedTextField(
            value = sipDomain,
            onValueChange = { sipDomain = it },
            label = { Text("SIP Sunucu / Domain") },
            placeholder = { Text("sip.exolve.ru", fontFamily = JetBrainsMono) },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("settings_sip_domain"),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedTextField(
              value = sipPort,
              onValueChange = { sipPort = it.filter(Char::isDigit).take(5) },
              label = { Text("SIP Port") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier
                .weight(1f)
                .testTag("settings_sip_port"),
            )
            SingleChoiceSegmentedButtonRow(
              modifier = Modifier
                .weight(1f)
                .padding(top = 6.dp),
            ) {
              SipTransport.entries.forEachIndexed { index, tr ->
                SegmentedButton(
                  selected = sipTransport == tr,
                  onClick = { sipTransport = tr },
                  shape = SegmentedButtonDefaults.itemShape(
                    index = index,
                    count = SipTransport.entries.size,
                  ),
                  modifier = Modifier.testTag("settings_transport_${tr.name.lowercase()}"),
                ) {
                  Text(tr.label)
                }
              }
            }
          }
          OutlinedTextField(
            value = sipUser,
            onValueChange = { sipUser = it },
            label = { Text("SIP Kullanıcı Adı") },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("settings_sip_user"),
          )
          OutlinedTextField(
            value = sipPass,
            onValueChange = { sipPass = it },
            label = { Text("SIP Şifresi") },
            singleLine = true,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
              IconButton(
                onClick = { showPassword = !showPassword },
                modifier = Modifier.testTag("settings_toggle_password"),
              ) {
                Icon(
                  imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                  contentDescription = stringResource(R.string.cd_toggle_password),
                )
              }
            },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("settings_sip_password"),
          )
          OutlinedTextField(
            value = callerId,
            onValueChange = { callerId = it },
            label = { Text("Arayan Numara / Caller ID (opsiyonel)") },
            placeholder = { Text("+7...", fontFamily = JetBrainsMono) },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("settings_caller_id"),
          )
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(statusColors.passContainer.copy(alpha = 0.7f))
              .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Lock,
              contentDescription = null,
              tint = statusColors.pass,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = "SIP şifresi koda gömülmez ve günlüğe yazılmaz.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }

      // Save Button
      item {
        Button(
          onClick = {
            onSaveSettings(
              AppSettings(
                tailscaleApiToken = settings.tailscaleApiToken,
                selectedExitNodeName = settings.selectedExitNodeName,
                exitNodeHost = exitHost.trim(),
                exitNodePort = exitPort.toIntOrNull()?.coerceIn(1, 65535) ?: 443,
                expectedCountry = expectedCountry.trim().uppercase().ifBlank { "RU" },
                sipDomain = sipDomain.trim().ifBlank { "sip.exolve.ru" },
                sipPort = sipPort.toIntOrNull()?.coerceIn(1, 65535) ?: 5060,
                sipTransport = sipTransport,
                sipUsername = sipUser.trim(),
                sipPassword = sipPass,
                callerId = callerId.trim(),
              ),
            )
          },
          modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .testTag("settings_save_button"),
          shape = RoundedCornerShape(14.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Save,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text(stringResource(R.string.settings_save))
        }
      }

      // Section 3: Native SDK & GitHub Actions Status
      item {
        SettingsSectionCard(
          icon = Icons.Rounded.Code,
          title = stringResource(R.string.settings_section_github),
          subtitle = "Bu ortamda çalışanlar vs. GitHub Actions gerektiren ikili paketler",
        ) {
          StatusChecklistLine(
            ok = true,
            text = "Gerçek VPN / Tailscale arayüz tespiti (ConnectivityManager + 100.64.0.0/10)",
          )
          StatusChecklistLine(
            ok = true,
            text = "Gerçek Exit Node TCP erişim testi ve gecikme ölçümü (ms)",
          )
          StatusChecklistLine(
            ok = true,
            text = "Gerçek Dış IP ve ülke doğrulaması (ipwho.is / ipapi.co / ipify)",
          )
          StatusChecklistLine(
            ok = true,
            text = "Gerçek SIP OPTIONS paketi ve yanıt kodu okuma (UDP / TCP)",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          StatusChecklistLine(
            ok = BuildConfig.HAS_EMBEDDED_TAILSCALE,
            text = if (BuildConfig.HAS_EMBEDDED_TAILSCALE) {
              "Gömülü libtailscale.aar bu APK içinde bağlı."
            } else {
              "Gömülü libtailscale.aar (Go çekirdeği) — bu önizlemede yok; GitHub Actions build.yml ile otomatik derlenip eklenir."
            },
          )
          StatusChecklistLine(
            ok = BuildConfig.HAS_EXOLVE_SDK,
            text = if (BuildConfig.HAS_EXOLVE_SDK) {
              "MTS Exolve Voice SDK (com.exolve:voicesdk:1.+) bu APK içinde bağlı."
            } else {
              "MTS Exolve Voice SDK (com.exolve:voicesdk:1.+) — GitHub Actions'ta EXOLVE_TOKEN secret'ı ile otomatik bağlanır."
            },
          )
          OutlinedButton(
            onClick = onCopyWorkflow,
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("settings_copy_workflow_button"),
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.ContentCopy,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.settings_copy_workflow))
          }
        }
      }

      item { Spacer(Modifier.height(12.dp)) }
    }
  }
}

@Composable
private fun SettingsSectionCard(
  icon: ImageVector,
  title: String,
  subtitle: String,
  content: @Composable () -> Unit,
) {
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .clip(MaterialTheme.shapes.large)
      .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large),
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.primaryContainer),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(20.dp),
          )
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
private fun StatusChecklistLine(
  ok: Boolean,
  text: String,
) {
  val colors = MaterialTheme.statusColors
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.Top,
  ) {
    Text(
      text = if (ok) "AKTİF" else "CI/GH",
      style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
      color = if (ok) colors.pass else colors.warn,
      modifier = Modifier
        .clip(RoundedCornerShape(6.dp))
        .background(if (ok) colors.passContainer else colors.warnContainer)
        .padding(horizontal = 6.dp, vertical = 2.dp),
    )
    Text(
      text = text,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.weight(1f),
    )
  }
}
