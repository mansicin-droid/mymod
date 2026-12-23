package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.CallRecordEntity
import com.example.ui.DiagnosticsUiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MonospaceBadge
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.statusColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DIAL_KEYS = listOf(
  listOf("1" to "", "2" to "ABC", "3" to "DEF"),
  listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
  listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
  listOf("*" to "", "0" to "+", "#" to ""),
)

@Composable
fun DialerScreen(
  uiState: DiagnosticsUiState,
  expectedCountry: String,
  hasSipCredentials: Boolean,
  recentCalls: List<CallRecordEntity>,
  onNumberChange: (String) -> Unit,
  onAppendKey: (String) -> Unit,
  onBackspace: () -> Unit,
  onClear: () -> Unit,
  onRecordCall: (String, Boolean) -> Unit,
  onDeleteCall: (Long) -> Unit,
  onRunDiagnostics: () -> Unit,
  onOpenSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val haptics = LocalHapticFeedback.current
  val statusColors = MaterialTheme.statusColors
  var showWarningDialog by remember { mutableStateOf(false) }

  val currentCountry = uiState.externalIp?.countryCode
  val isRouteSafe = uiState.vpnSnapshot.isVpnActive &&
    (currentCountry == null || currentCountry == expectedCountry)

  fun launchSystemDialer(number: String) {
    onRecordCall(number, true)
    runCatching {
      val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(number)}"))
      context.startActivity(intent)
    }
  }

  if (showWarningDialog) {
    val reason = when {
      !uiState.vpnSnapshot.isVpnActive -> "Tailscale / VPN şu anda kapalı."
      currentCountry != null && currentCountry != expectedCountry ->
        "Dış IP ülkeniz $currentCountry olarak görünüyor ($expectedCountry bekleniyordu)."
      else -> "Bağlantı teşhisi henüz tamamlanmadı."
    }
    AlertDialog(
      onDismissRequest = { showWarningDialog = false },
      icon = {
        Icon(
          imageVector = Icons.Rounded.Warning,
          contentDescription = null,
          tint = statusColors.warn,
        )
      },
      title = { Text("Arama öncesi rota uyarısı") },
      text = {
        Text("$reason Çağrı merkezi yurt dışından gelen aramaları reddedebilir. Yine de kaydı oluşturup sistem çeviricisinde açmak ister misiniz?")
      },
      confirmButton = {
        TextButton(
          onClick = {
            showWarningDialog = false
            launchSystemDialer(uiState.dialerNumber)
          },
          modifier = Modifier.testTag("confirm_warn_dial_button"),
        ) {
          Text("Yine de Aç")
        }
      },
      dismissButton = {
        TextButton(onClick = { showWarningDialog = false }) {
          Text("Vazgeç")
        }
      },
    )
  }

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 560.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Text(
          text = stringResource(R.string.dialer_title),
          style = MaterialTheme.typography.headlineMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
      }

      // Live route readiness banner
      item {
        val bannerColor = when {
          !uiState.vpnSnapshot.isVpnActive -> statusColors.fail
          currentCountry != null && currentCountry != expectedCountry -> statusColors.warn
          hasSipCredentials && uiState.sipProbe?.reachable == true -> statusColors.pass
          else -> statusColors.info
        }
        val bannerContainer = when {
          !uiState.vpnSnapshot.isVpnActive -> statusColors.failContainer
          currentCountry != null && currentCountry != expectedCountry -> statusColors.warnContainer
          hasSipCredentials && uiState.sipProbe?.reachable == true -> statusColors.passContainer
          else -> statusColors.infoContainer
        }

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(bannerContainer)
            .border(1.dp, bannerColor.copy(alpha = 0.35f), MaterialTheme.shapes.medium)
            .padding(horizontal = 14.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = when {
                !uiState.vpnSnapshot.isVpnActive -> "Tailscale / VPN Kapalı"
                currentCountry != null && currentCountry != expectedCountry ->
                  "Çıkış ülkesi: $currentCountry ($expectedCountry bekleniyor)"
                hasSipCredentials -> "Exolve SIP profili hazır"
                else -> "Exolve SDK henüz bağlı değil"
              },
              style = MaterialTheme.typography.titleSmall,
              color = bannerColor,
            )
            Text(
              text = if (hasSipCredentials) {
                "SIP sesi için GitHub Actions üzerinden Exolve AAR gerekir."
              } else {
                "Ayarlar'dan Exolve SIP bilgilerini girip teşhis çalıştırın."
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
            )
          }
          TextButton(
            onClick = if (!hasSipCredentials) onOpenSettings else onRunDiagnostics,
            modifier = Modifier.testTag("dialer_banner_action"),
          ) {
            Text(if (!hasSipCredentials) "Ayarla" else "Test Et")
          }
        }
      }

      // Number input field
      item {
        OutlinedTextField(
          value = uiState.dialerNumber,
          onValueChange = onNumberChange,
          placeholder = {
            Text(
              text = stringResource(R.string.dialer_placeholder),
              fontFamily = JetBrainsMono,
            )
          },
          singleLine = true,
          textStyle = MaterialTheme.typography.headlineSmall.copy(
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            letterSpacing = 1.sp,
          ),
          trailingIcon = {
            if (uiState.dialerNumber.isNotEmpty()) {
              IconButton(
                onClick = {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onBackspace()
                },
                modifier = Modifier.testTag("dialer_backspace_button"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.Backspace,
                  contentDescription = stringResource(R.string.dialer_backspace),
                )
              }
            }
          },
          shape = MaterialTheme.shapes.large,
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("dialer_number_input"),
        )
      }

      // Keypad Grid
      item {
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          DIAL_KEYS.forEach { row ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              row.forEach { (digit, letters) ->
                Surface(
                  modifier = Modifier
                    .weight(1f)
                    .height(64.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .border(
                      1.dp,
                      MaterialTheme.colorScheme.outlineVariant,
                      RoundedCornerShape(18.dp),
                    )
                    .clickable {
                      haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                      onAppendKey(digit)
                    }
                    .testTag("dial_key_$digit"),
                  color = MaterialTheme.colorScheme.surface,
                  tonalElevation = 1.dp,
                ) {
                  Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                  ) {
                    Text(
                      text = digit,
                      style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.SemiBold,
                      ),
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (letters.isNotEmpty()) {
                      Text(
                        text = letters,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }

      // Call + System Dialer Buttons
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = {
              val num = uiState.dialerNumber.trim()
              if (num.isNotEmpty()) {
                onRecordCall(num, false)
              }
            },
            enabled = uiState.dialerNumber.isNotBlank(),
            modifier = Modifier
              .weight(1f)
              .height(54.dp)
              .testTag("dialer_sip_check_button"),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
          ) {
            Icon(
              imageVector = Icons.Rounded.Call,
              contentDescription = null,
              modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("SIP Kontrol & Kaydet")
          }

          FilledTonalButton(
            onClick = {
              val num = uiState.dialerNumber.trim()
              if (num.isNotEmpty()) {
                if (!isRouteSafe) showWarningDialog = true
                else launchSystemDialer(num)
              }
            },
            enabled = uiState.dialerNumber.isNotBlank(),
            modifier = Modifier
              .height(54.dp)
              .testTag("dialer_system_button"),
            shape = RoundedCornerShape(16.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.OpenInNew,
              contentDescription = stringResource(R.string.dialer_system_dialer),
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text("Aç")
          }
        }
        if (uiState.dialerNumber.isNotEmpty()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
          ) {
            TextButton(
              onClick = onClear,
              modifier = Modifier.testTag("dialer_clear_button"),
            ) {
              Text(stringResource(R.string.dialer_clear))
            }
          }
        }
      }

      // Recent Calls Header
      item {
        Text(
          text = stringResource(R.string.dialer_recent_calls).uppercase(),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(top = 8.dp),
        )
      }

      if (recentCalls.isEmpty()) {
        item {
          EmptyStateCard(
            icon = Icons.Rounded.History,
            title = stringResource(R.string.dialer_empty_calls),
            hint = stringResource(R.string.dialer_empty_calls_hint),
          )
        }
      } else {
        items(recentCalls, key = { it.id }) { record ->
          val timeText = remember(record.timestampMs) {
            SimpleDateFormat("dd.MM HH:mm", Locale.forLanguageTag("tr-TR")).format(Date(record.timestampMs))
          }
          val tint = when {
            record.statusCode == "200" || record.statusCode == "OK" || record.statusCode == "DIAL" -> statusColors.pass
            record.statusCode == "VPN_OFF" || record.statusCode == "SIP_ERR" -> statusColors.fail
            else -> statusColors.warn
          }
          val container = when (tint) {
            statusColors.pass -> statusColors.passContainer
            statusColors.fail -> statusColors.failContainer
            else -> statusColors.warnContainer
          }

          Surface(
            modifier = Modifier
              .fillMaxWidth()
              .clip(MaterialTheme.shapes.medium)
              .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
              .clickable { onNumberChange(record.number) },
            color = MaterialTheme.colorScheme.surface,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Box(
                modifier = Modifier
                  .size(38.dp)
                  .clip(CircleShape)
                  .background(container),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Rounded.Call,
                  contentDescription = null,
                  tint = tint,
                  modifier = Modifier.size(18.dp),
                )
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = record.number,
                  style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "$timeText • Ülke: ${record.egressCountry}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              MonospaceBadge(
                text = record.statusCode,
                tint = tint,
                containerColor = container,
              )
              IconButton(
                onClick = { onDeleteCall(record.id) },
                modifier = Modifier.testTag("delete_call_${record.id}"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.DeleteOutline,
                  contentDescription = stringResource(R.string.cd_delete_call),
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
          }
        }
      }
      item { Spacer(Modifier.height(12.dp)) }
    }
  }
}
