package com.example.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DiagnosticLogEntity
import com.example.data.model.CheckStatus
import com.example.data.model.DiagnosticSource
import com.example.data.model.SIP_ERROR_GUIDE
import com.example.ui.LogFilter
import com.example.ui.components.CulpritPill
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MonospaceBadge
import com.example.ui.components.statusColorFor
import com.example.ui.components.statusContainerFor
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.statusColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LogsScreen(
  logs: List<DiagnosticLogEntity>,
  activeFilter: LogFilter,
  onFilterChange: (LogFilter) -> Unit,
  onCopyLogs: (List<DiagnosticLogEntity>) -> Unit,
  onClearLogs: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedTab by remember { mutableIntStateOf(0) } // 0 = Günlük, 1 = SIP Rehberi

  val filteredLogs = remember(logs, activeFilter) {
    when (activeFilter) {
      LogFilter.ALL -> logs
      LogFilter.ERRORS -> logs.filter {
        it.severity == CheckStatus.FAIL.name || it.severity == CheckStatus.WARN.name
      }
      LogFilter.TAILSCALE -> logs.filter { it.source == DiagnosticSource.TAILSCALE.name }
      LogFilter.SERVER -> logs.filter { it.source == DiagnosticSource.SERVER.name }
      LogFilter.EXIT_IP -> logs.filter { it.source == DiagnosticSource.EXIT_IP.name }
      LogFilter.EXOLVE -> logs.filter { it.source == DiagnosticSource.EXOLVE.name }
    }
  }

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 680.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = stringResource(R.string.logs_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
          )
          if (selectedTab == 0 && filteredLogs.isNotEmpty()) {
            IconButton(
              onClick = { onCopyLogs(filteredLogs) },
              modifier = Modifier.testTag("copy_logs_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = stringResource(R.string.logs_copy),
                tint = MaterialTheme.colorScheme.primary,
              )
            }
            IconButton(
              onClick = onClearLogs,
              modifier = Modifier.testTag("clear_logs_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.DeleteSweep,
                contentDescription = stringResource(R.string.logs_clear),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      item {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          SegmentedButton(
            selected = selectedTab == 0,
            onClick = { selectedTab = 0 },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            icon = {
              Icon(
                imageVector = Icons.Rounded.History,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
            },
            modifier = Modifier.testTag("logs_tab_history"),
          ) {
            Text("Kayıtlar (${logs.size})")
          }
          SegmentedButton(
            selected = selectedTab == 1,
            onClick = { selectedTab = 1 },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            icon = {
              Icon(
                imageVector = Icons.Rounded.MenuBook,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
            },
            modifier = Modifier.testTag("logs_tab_guide"),
          ) {
            Text("SIP Kodları")
          }
        }
      }

      if (selectedTab == 0) {
        item {
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(LogFilter.entries) { filter ->
              FilterChip(
                selected = filter == activeFilter,
                onClick = { onFilterChange(filter) },
                label = { Text(filter.label) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                  selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                modifier = Modifier.testTag("log_filter_${filter.name.lowercase()}"),
              )
            }
          }
        }

        if (filteredLogs.isEmpty()) {
          item {
            EmptyStateCard(
              icon = Icons.Rounded.History,
              title = stringResource(R.string.logs_empty),
              hint = stringResource(R.string.logs_empty_hint),
            )
          }
        } else {
          items(filteredLogs, key = { it.id }) { log ->
            val severity = runCatching { CheckStatus.valueOf(log.severity) }.getOrDefault(CheckStatus.IDLE)
            val source = runCatching { DiagnosticSource.valueOf(log.source) }.getOrDefault(DiagnosticSource.SYSTEM)
            val tint = statusColorFor(severity)
            val container = statusContainerFor(severity)
            val timeText = remember(log.timestampMs) {
              SimpleDateFormat("dd.MM HH:mm:ss", Locale.forLanguageTag("tr-TR")).format(Date(log.timestampMs))
            }

            Surface(
              modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                .clickable { onCopyLogs(listOf(log)) },
              color = MaterialTheme.colorScheme.surface,
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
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
                    CulpritPill(source = source, tint = tint, container = container)
                    MonospaceBadge(text = log.code, tint = tint, containerColor = container)
                  }
                  Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Text(
                  text = log.title,
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
                if (log.detail.isNotBlank()) {
                  Box(
                    modifier = Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(8.dp))
                      .background(MaterialTheme.colorScheme.surfaceContainerLow)
                      .padding(8.dp),
                  ) {
                    Text(
                      text = log.detail,
                      style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }
        }
      } else {
        item {
          Text(
            text = "Şifre ve token bilgileri güvenlik nedeniyle günlüğe asla yazılmaz. Aşağıdaki kodlar sorunun Tailscale, Exit Node sunucusu veya Exolve tarafında olup olmadığını gösterir.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        items(SIP_ERROR_GUIDE, key = { it.code }) { item ->
          val colors = MaterialTheme.statusColors
          val (tint, container) = when (item.code) {
            200 -> colors.pass to colors.passContainer
            403, 408, 500, 503 -> colors.fail to colors.failContainer
            else -> colors.warn to colors.warnContainer
          }
          Surface(
            modifier = Modifier
              .fillMaxWidth()
              .clip(MaterialTheme.shapes.medium)
              .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium),
            color = MaterialTheme.colorScheme.surface,
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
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
                  MonospaceBadge(
                    text = "SIP ${item.code}",
                    tint = tint,
                    containerColor = container,
                  )
                  Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
              }
              CulpritPill(source = item.culprit, tint = tint, container = container)
              Text(
                text = item.explanation,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
              Text(
                text = "Çözüm: ${item.fixHint}",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      item { Spacer(Modifier.height(12.dp)) }
    }
  }
}
