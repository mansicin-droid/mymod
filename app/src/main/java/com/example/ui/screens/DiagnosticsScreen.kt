package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CheckStatus
import com.example.data.model.DiagnosticStepResult
import com.example.data.model.OverallVerdict
import com.example.ui.DiagnosticsUiState
import com.example.ui.components.CulpritPill
import com.example.ui.components.MonospaceBadge
import com.example.ui.components.ReadinessGauge
import com.example.ui.components.StatusIconBadge
import com.example.ui.components.statusColorFor
import com.example.ui.components.statusContainerFor
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.statusColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DiagnosticsScreen(
  uiState: DiagnosticsUiState,
  expectedCountry: String,
  onRunDiagnostics: () -> Unit,
  onToggleStep: (String) -> Unit,
  onOpenVpnSettings: () -> Unit,
  onShareReport: () -> Unit,
  onOpenSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val statusColors = MaterialTheme.statusColors
  val passedCount = uiState.steps.count { it.status == CheckStatus.PASS }
  val totalCount = uiState.steps.size.coerceAtLeast(1)

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 680.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Header Row
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.diag_title),
              style = MaterialTheme.typography.headlineMedium,
              color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
              text = stringResource(R.string.diag_subtitle),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          IconButton(
            onClick = onShareReport,
            modifier = Modifier.testTag("share_report_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Share,
              contentDescription = stringResource(R.string.diag_share_report),
              tint = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }

      // Verdict Hero Card
      item {
        val (accent, container, title, summary, hint) = when (val v = uiState.verdict) {
          is OverallVerdict.Ready -> VerdictVisual(
            accent = statusColors.pass,
            container = statusColors.passContainer,
            title = "Aramaya Hazır",
            summary = "Tünel aktif • ${v.countryCode} (${v.ip}) • SIP ${v.sipCode}",
            hint = "Tüm ağ katmanları doğrulandı. Çağrı merkezi hattı için yol açık.",
          )
          is OverallVerdict.Issue -> VerdictVisual(
            accent = if (v.isWarningOnly) statusColors.warn else statusColors.fail,
            container = if (v.isWarningOnly) statusColors.warnContainer else statusColors.failContainer,
            title = v.title,
            summary = v.summary,
            hint = v.actionHint,
          )
          is OverallVerdict.Running -> VerdictVisual(
            accent = MaterialTheme.colorScheme.primary,
            container = MaterialTheme.colorScheme.primaryContainer,
            title = "Bağlantı Test Ediliyor…",
            summary = "${v.completedSteps}/${v.totalSteps} katman gerçek ağ isteğiyle kontrol ediliyor.",
            hint = "VPN, sunucu, dış IP ülkesi ve Exolve SIP sırayla ölçülür.",
          )
          OverallVerdict.Idle -> VerdictVisual(
            accent = MaterialTheme.colorScheme.primary,
            container = MaterialTheme.colorScheme.surfaceContainer,
            title = "Teşhis Bekliyor",
            summary = "Tailscale, sunucu, $expectedCountry çıkışı ve Exolve SIP testi hazır.",
            hint = "Tek dokunuşla sorunun hangi katmanda olduğunu görün.",
          )
        }

        val heroBrush = Brush.linearGradient(
          colors = listOf(
            container.copy(alpha = 0.92f),
            MaterialTheme.colorScheme.surface,
          ),
        )

        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(heroBrush)
            .border(1.dp, accent.copy(alpha = 0.35f), MaterialTheme.shapes.extraLarge)
            .padding(18.dp),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
              ReadinessGauge(
                progressFraction = passedCount.toFloat() / totalCount.toFloat(),
                accentColor = accent,
                centerValue = "$passedCount/$totalCount",
                centerLabel = "GEÇTİ",
                isSpinning = uiState.isRunning,
              )

              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                if (uiState.verdict is OverallVerdict.Issue) {
                  CulpritPill(
                    source = uiState.verdict.source,
                    tint = accent,
                    container = container,
                  )
                } else {
                  MonospaceBadge(
                    text = if (uiState.vpnSnapshot.isVpnActive) "VPN AKTİF" else "VPN KAPALI",
                    tint = if (uiState.vpnSnapshot.isVpnActive) statusColors.pass else statusColors.fail,
                    containerColor = if (uiState.vpnSnapshot.isVpnActive) statusColors.passContainer else statusColors.failContainer,
                  )
                }
                Text(
                  text = title,
                  style = MaterialTheme.typography.titleLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = summary,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            Text(
              text = hint,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
            )

            // Live mini telemetry strip
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              MiniTelemetryChip(
                label = "VPN",
                value = if (uiState.vpnSnapshot.isTailscaleLikely) "Tailscale"
                else if (uiState.vpnSnapshot.isVpnActive) "Açık" else "Kapalı",
                tint = if (uiState.vpnSnapshot.isVpnActive) statusColors.pass else statusColors.fail,
                modifier = Modifier.weight(1f),
              )
              MiniTelemetryChip(
                label = "DIŞ ÜLKE",
                value = uiState.externalIp?.countryCode ?: "--",
                tint = when {
                  uiState.externalIp == null -> MaterialTheme.colorScheme.onSurfaceVariant
                  uiState.externalIp.countryCode == expectedCountry -> statusColors.pass
                  else -> statusColors.fail
                },
                modifier = Modifier.weight(1f),
              )
              MiniTelemetryChip(
                label = "SIP",
                value = uiState.sipProbe?.statusCode?.toString() ?: "--",
                tint = when {
                  uiState.sipProbe == null -> MaterialTheme.colorScheme.onSurfaceVariant
                  uiState.sipProbe.reachable -> statusColors.pass
                  else -> statusColors.fail
                },
                modifier = Modifier.weight(1f),
              )
            }

            // Action Buttons
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Button(
                onClick = onRunDiagnostics,
                enabled = !uiState.isRunning,
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("run_diagnostics_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                  containerColor = MaterialTheme.colorScheme.primary,
                  contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
              ) {
                Icon(
                  imageVector = Icons.Rounded.PlayArrow,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                  text = if (uiState.isRunning) {
                    stringResource(R.string.diag_running)
                  } else {
                    stringResource(R.string.diag_run_full)
                  },
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }

              FilledTonalButton(
                onClick = onOpenVpnSettings,
                modifier = Modifier
                  .height(48.dp)
                  .testTag("open_vpn_settings_button"),
                shape = RoundedCornerShape(14.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.VpnKey,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                  text = "VPN",
                  maxLines = 1,
                )
              }
            }
          }
        }
      }

      // Section label + last check timestamp
      item {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "KONTROL ZİNCİRİ",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          val lastText = uiState.lastRunAtMs?.let {
            val fmt = SimpleDateFormat("HH:mm:ss", Locale.forLanguageTag("tr-TR"))
            "Son ölçüm ${fmt.format(Date(it))}"
          } ?: "Ölçüm yok"
          Text(
            text = lastText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      // 5 Step Cards
      items(uiState.steps, key = { it.id }) { step ->
        DiagnosticStepCard(
          step = step,
          expanded = uiState.expandedStepId == step.id,
          onToggle = { onToggleStep(step.id) },
        )
      }

      // Quick helper to open settings when server / SIP isn't configured
      item {
        OutlinedButton(
          onClick = onOpenSettings,
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("diag_go_settings_button"),
          shape = RoundedCornerShape(14.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Shield,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text("Exit Node & Exolve Ayarlarını Düzenle")
        }
        Spacer(Modifier.height(12.dp))
      }
    }
  }
}

private data class VerdictVisual(
  val accent: Color,
  val container: Color,
  val title: String,
  val summary: String,
  val hint: String,
)

@Composable
private fun MiniTelemetryChip(
  label: String,
  value: String,
  tint: Color,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(12.dp))
      .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.85f))
      .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
      .padding(horizontal = 10.dp, vertical = 8.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.titleSmall.copy(
        fontFamily = JetBrainsMono,
        fontWeight = FontWeight.Bold,
      ),
      color = tint,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun DiagnosticStepCard(
  step: DiagnosticStepResult,
  expanded: Boolean,
  onToggle: () -> Unit,
) {
  val accent = statusColorFor(step.status)
  val container = statusContainerFor(step.status)

  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .clip(MaterialTheme.shapes.large)
      .border(
        width = 1.dp,
        color = if (step.status == CheckStatus.FAIL) accent.copy(alpha = 0.45f)
        else MaterialTheme.colorScheme.outlineVariant,
        shape = MaterialTheme.shapes.large,
      )
      .clickable(onClick = onToggle)
      .testTag("diag_step_${step.id}"),
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        StatusIconBadge(status = step.status, size = 40.dp)

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = "${step.order}.",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = step.title,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Text(
            text = step.headline,
            style = MaterialTheme.typography.bodyMedium,
            color = if (step.status == CheckStatus.FAIL || step.status == CheckStatus.WARN) accent
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Column(horizontalAlignment = Alignment.End) {
          if (step.metricChip.isNotBlank()) {
            MonospaceBadge(
              text = step.metricChip,
              tint = accent,
              containerColor = container,
            )
          }
          Icon(
            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = stringResource(R.string.cd_expand_details),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
              .padding(top = 4.dp)
              .size(20.dp),
          )
        }
      }

      AnimatedVisibility(
        visible = expanded,
        enter = expandVertically(),
        exit = shrinkVertically(),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          if (step.detail.isNotBlank()) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(10.dp),
            ) {
              Text(
                text = step.detail,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
          if (step.hint.isNotBlank()) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(container.copy(alpha = 0.65f))
                .padding(10.dp),
              verticalAlignment = Alignment.Top,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = "Öneri:",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = accent,
              )
              Text(
                text = step.hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }
    }
  }
}
