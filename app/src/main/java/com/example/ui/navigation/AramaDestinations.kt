package com.example.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VpnLock
import androidx.compose.ui.graphics.vector.ImageVector

enum class AramaDestination(
  val route: String,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
) {
  CONNECT(
    route = "connect",
    label = "Bağlan",
    selectedIcon = Icons.Filled.VpnLock,
    unselectedIcon = Icons.Outlined.VpnLock,
  ),
  DIAGNOSTICS(
    route = "diagnostics",
    label = "Teşhis",
    selectedIcon = Icons.Filled.HealthAndSafety,
    unselectedIcon = Icons.Outlined.HealthAndSafety,
  ),
  DIALER(
    route = "dialer",
    label = "Arama",
    selectedIcon = Icons.Filled.Dialpad,
    unselectedIcon = Icons.Outlined.Dialpad,
  ),
  LOGS(
    route = "logs",
    label = "Günlük",
    selectedIcon = Icons.Filled.History,
    unselectedIcon = Icons.Outlined.History,
  ),
  SETTINGS(
    route = "settings",
    label = "Ayarlar",
    selectedIcon = Icons.Filled.Settings,
    unselectedIcon = Icons.Outlined.Settings,
  ),
}
