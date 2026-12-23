package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.CheckStatus
import com.example.data.model.DiagnosticSource
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.statusColors

@Composable
fun statusColorFor(status: CheckStatus): Color {
  val s = MaterialTheme.statusColors
  return when (status) {
    CheckStatus.PASS -> s.pass
    CheckStatus.WARN -> s.warn
    CheckStatus.FAIL -> s.fail
    CheckStatus.CHECKING -> MaterialTheme.colorScheme.primary
    CheckStatus.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
  }
}

@Composable
fun statusContainerFor(status: CheckStatus): Color {
  val s = MaterialTheme.statusColors
  return when (status) {
    CheckStatus.PASS -> s.passContainer
    CheckStatus.WARN -> s.warnContainer
    CheckStatus.FAIL -> s.failContainer
    CheckStatus.CHECKING -> MaterialTheme.colorScheme.primaryContainer
    CheckStatus.IDLE -> MaterialTheme.colorScheme.surfaceContainerHigh
  }
}

@Composable
fun StatusIconBadge(
  status: CheckStatus,
  size: Dp = 36.dp,
) {
  val tint = statusColorFor(status)
  val bg = statusContainerFor(status)
  val infinite = rememberInfiniteTransition(label = "checking_spin")
  val rotation by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1000, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "rotation",
  )

  val icon = when (status) {
    CheckStatus.PASS -> Icons.Rounded.CheckCircle
    CheckStatus.WARN -> Icons.Rounded.Warning
    CheckStatus.FAIL -> Icons.Rounded.Error
    CheckStatus.CHECKING -> Icons.Rounded.Sync
    CheckStatus.IDLE -> Icons.Rounded.HourglassEmpty
  }

  Box(
    modifier = Modifier
      .size(size)
      .clip(CircleShape)
      .background(bg)
      .border(1.dp, tint.copy(alpha = 0.35f), CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = "Durum göstergesi",
      tint = tint,
      modifier = Modifier
        .size(size * 0.56f)
        .then(if (status == CheckStatus.CHECKING) Modifier.rotate(rotation) else Modifier),
    )
  }
}

@Composable
fun MonospaceBadge(
  text: String,
  tint: Color,
  containerColor: Color,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .clip(RoundedCornerShape(8.dp))
      .background(containerColor)
      .border(1.dp, tint.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
      .padding(horizontal = 8.dp, vertical = 4.dp),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall.copy(
        fontFamily = JetBrainsMono,
        fontWeight = FontWeight.SemiBold,
      ),
      color = tint,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun CulpritPill(
  source: DiagnosticSource,
  tint: Color,
  container: Color,
) {
  Row(
    modifier = Modifier
      .clip(RoundedCornerShape(100.dp))
      .background(container)
      .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(100.dp))
      .padding(horizontal = 10.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    Box(
      modifier = Modifier
        .size(6.dp)
        .clip(CircleShape)
        .background(tint),
    )
    Text(
      text = source.labelTr,
      style = MaterialTheme.typography.labelSmall.copy(fontFamily = MaterialTheme.typography.labelMedium.fontFamily),
      color = tint,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun ReadinessGauge(
  progressFraction: Float,
  accentColor: Color,
  centerValue: String,
  centerLabel: String,
  isSpinning: Boolean,
  modifier: Modifier = Modifier,
) {
  val animatedSweep by animateFloatAsState(
    targetValue = (progressFraction.coerceIn(0f, 1f)) * 270f,
    animationSpec = spring(stiffness = 120f),
    label = "gauge_sweep",
  )
  val infinite = rememberInfiniteTransition(label = "gauge_pulse")
  val spinOffset by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(
      animation = tween(1600, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "spin_offset",
  )
  val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)

  Box(
    modifier = modifier.size(104.dp),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.size(104.dp)) {
      val stroke = 9.dp.toPx()
      val pad = stroke / 2f + 3.dp.toPx()
      val arcSize = Size(size.width - pad * 2f, size.height - pad * 2f)
      val topLeft = Offset(pad, pad)

      // Background track
      drawArc(
        color = trackColor,
        startAngle = 135f,
        sweepAngle = 270f,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = stroke, cap = StrokeCap.Round),
      )

      if (isSpinning) {
        drawArc(
          color = accentColor,
          startAngle = spinOffset,
          sweepAngle = 110f,
          useCenter = false,
          topLeft = topLeft,
          size = arcSize,
          style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
      } else {
        drawArc(
          color = accentColor,
          startAngle = 135f,
          sweepAngle = animatedSweep.coerceAtLeast(10f),
          useCenter = false,
          topLeft = topLeft,
          size = arcSize,
          style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
      }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        text = centerValue,
        style = MaterialTheme.typography.titleLarge.copy(
          fontFamily = JetBrainsMono,
          fontWeight = FontWeight.Bold,
        ),
        color = accentColor,
      )
      Text(
        text = centerLabel,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
fun EmptyStateCard(
  icon: ImageVector,
  title: String,
  hint: String,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(MaterialTheme.shapes.large)
      .background(MaterialTheme.colorScheme.surface)
      .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
      .padding(horizontal = 24.dp, vertical = 28.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(
      modifier = Modifier
        .size(48.dp)
        .clip(CircleShape)
        .background(MaterialTheme.colorScheme.primaryContainer),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.size(24.dp),
      )
    }
    Spacer(Modifier.height(12.dp))
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onSurface,
      textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(6.dp))
    Text(
      text = hint,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
  }
}
