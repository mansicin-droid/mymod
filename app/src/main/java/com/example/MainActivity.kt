package com.example

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.MainViewModel
import com.example.ui.navigation.AramaDestination
import com.example.ui.screens.ConnectScreen
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.DialerScreen
import com.example.ui.screens.LogsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AramaTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      AramaTheme {
        AramaApp()
      }
    }
  }
}

@Composable
private fun AramaApp(vm: MainViewModel = viewModel()) {
  val context = LocalContext.current
  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = backStackEntry?.destination?.route ?: AramaDestination.CONNECT.route

  val uiState by vm.uiState.collectAsStateWithLifecycle()
  val embeddedState by vm.embeddedState.collectAsStateWithLifecycle()
  val tailscaleState by vm.tailscaleState.collectAsStateWithLifecycle()
  val settings by vm.settings.collectAsStateWithLifecycle()
  val logs by vm.logs.collectAsStateWithLifecycle()
  val recentCalls by vm.recentCalls.collectAsStateWithLifecycle()
  val logFilter by vm.logFilter.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }
  var autoStartedVpn by remember { mutableStateOf(false) }

  val vpnConsentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult(),
  ) { result ->
    if (result.resultCode == Activity.RESULT_OK) {
      vm.startEmbeddedTailscaleAfterPermission()
    } else {
      android.widget.Toast.makeText(
        context,
        "VPN izni verilmediği için Tailscale başlatılamadı.",
        android.widget.Toast.LENGTH_LONG,
      ).show()
    }
  }

  val notifPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) {
    // Proceed regardless — foreground service still runs
  }

  fun requestEmbeddedVpn(askNotificationPermission: Boolean = true) {
    if (!vm.embeddedTailscale.hasSelectedExitNode()) {
      android.widget.Toast.makeText(
        context,
        "Önce listeden bir çevrimiçi Exit Node seçin — tünel başlatılmadı.",
        android.widget.Toast.LENGTH_SHORT,
      ).show()
      return
    }
    val prepareIntent = VpnService.prepare(context)
    if (prepareIntent != null) {
      vpnConsentLauncher.launch(prepareIntent)
      return
    }
    if (askNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
      if (!granted) {
        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
    vm.startEmbeddedTailscaleAfterPermission()
  }

  LaunchedEffect(Unit) {
    if (!autoStartedVpn) {
      autoStartedVpn = true
      vm.prepareTailscaleWithoutVpn()
    }
  }

  fun navigateTo(destination: AramaDestination) {
    navController.navigate(destination.route) {
      popUpTo(navController.graph.findStartDestination().id) {
        saveState = true
      }
      launchSingleTop = true
      restoreState = true
    }
  }

  LaunchedEffect(Unit) {
    vm.toastMessage.collect { message ->
      snackbarHostState.showSnackbar(message)
    }
  }

  LaunchedEffect(Unit) {
    vm.openDialerEvent.collect {
      navigateTo(AramaDestination.DIALER)
    }
  }

  LaunchedEffect(Unit) {
    vm.requestStartVpnEvent.collect {
      requestEmbeddedVpn()
    }
  }

  fun copyToClipboard(label: String, text: String, toast: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    snackbarHostState.currentSnackbarData?.dismiss()
    android.widget.Toast.makeText(context, toast, android.widget.Toast.LENGTH_SHORT).show()
  }

  fun openVpnSettings() {
    runCatching {
      context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure {
      context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
  }

  fun shareReport() {
    val report = vm.buildShareReport()
    val intent = Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_SUBJECT, "Arama Bağlantı Teşhis Raporu")
      putExtra(Intent.EXTRA_TEXT, report)
    }
    runCatching {
      context.startActivity(Intent.createChooser(intent, "Raporu Paylaş"))
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 600.dp

    Scaffold(
      modifier = Modifier.fillMaxSize(),
      containerColor = MaterialTheme.colorScheme.background,
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      bottomBar = {
        if (!useRail) {
          NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            windowInsets = WindowInsets.navigationBars,
          ) {
            AramaDestination.entries.forEach { dest ->
              val selected = currentRoute == dest.route
              NavigationBarItem(
                selected = selected,
                onClick = { navigateTo(dest) },
                icon = {
                  Icon(
                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                    contentDescription = dest.label,
                  )
                },
                label = {
                  Text(
                    text = dest.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                modifier = Modifier.testTag("nav_${dest.route}"),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
      ) {
        if (useRail) {
          NavigationRail(
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
          ) {
            AramaDestination.entries.forEach { dest ->
              val selected = currentRoute == dest.route
              NavigationRailItem(
                selected = selected,
                onClick = { navigateTo(dest) },
                icon = {
                  Icon(
                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                    contentDescription = dest.label,
                  )
                },
                label = { Text(dest.label, maxLines = 1) },
                modifier = Modifier.testTag("rail_${dest.route}"),
              )
            }
          }
        }

        NavHost(
          navController = navController,
          startDestination = AramaDestination.CONNECT.route,
          modifier = Modifier
            .weight(1f)
            .fillMaxSize(),
        ) {
          composable(AramaDestination.CONNECT.route) {
            ConnectScreen(
              uiState = uiState,
              settings = settings,
              embeddedState = embeddedState,
              tailscaleState = tailscaleState,
              onStartEmbeddedVpn = vm::startVpnIfExitNodeSelected,
              onStopEmbeddedVpn = vm::stopEmbeddedTailscale,
              onRefreshAll = {
                vm.refreshEmbeddedTailscale()
                val token = settings.tailscaleApiToken.ifBlank {
                  val injected = BuildConfig.TAILSCALE_API_KEY.trim()
                  if (injected.equals("MY_TAILSCALE_API_KEY", ignoreCase = true)) "" else injected
                }
                if (token.isNotBlank()) {
                  vm.fetchTailscaleDevices(token, persistToken = false, silentToast = false)
                }
              },
              onSelectEmbeddedExitNode = vm::selectEmbeddedExitNode,
              onSelectRestExitNode = vm::selectExitNode,
              onClearEmbeddedExitNode = vm::clearEmbeddedExitNode,
              onSaveSipQuick = vm::saveSipQuick,
              onConnectAndOpenPhone = {
                if (!embeddedState.vpnTunnelUp && embeddedState.activeExitNodeId.isNotBlank()) {
                  requestEmbeddedVpn()
                }
                vm.connectAndOpenPhone()
              },
              onOpenDiagnostics = { navigateTo(AramaDestination.DIAGNOSTICS) },
            )
          }
          composable(AramaDestination.DIAGNOSTICS.route) {
            DiagnosticsScreen(
              uiState = uiState,
              expectedCountry = settings.expectedCountry,
              onRunDiagnostics = { vm.runFullDiagnostics() },
              onToggleStep = vm::toggleStepExpanded,
              onOpenVpnSettings = ::openVpnSettings,
              onShareReport = ::shareReport,
              onOpenSettings = { navigateTo(AramaDestination.SETTINGS) },
            )
          }
          composable(AramaDestination.DIALER.route) {
            DialerScreen(
              uiState = uiState,
              expectedCountry = settings.expectedCountry,
              hasSipCredentials = settings.hasSipCredentials,
              recentCalls = recentCalls,
              onNumberChange = vm::updateDialerNumber,
              onAppendKey = vm::appendDialerKey,
              onBackspace = vm::backspaceDialer,
              onClear = vm::clearDialer,
              onRecordCall = vm::recordCallAttempt,
              onDeleteCall = vm::deleteCallRecord,
              onRunDiagnostics = {
                vm.runFullDiagnostics()
                navigateTo(AramaDestination.DIAGNOSTICS)
              },
              onOpenSettings = { navigateTo(AramaDestination.SETTINGS) },
            )
          }
          composable(AramaDestination.LOGS.route) {
            LogsScreen(
              logs = logs,
              activeFilter = logFilter,
              onFilterChange = vm::setLogFilter,
              onCopyLogs = { items ->
                copyToClipboard(
                  label = "Arama Teşhis Günlüğü",
                  text = vm.buildLogsText(items),
                  toast = "Günlük panoya kopyalandı",
                )
              },
              onClearLogs = vm::clearLogs,
            )
          }
          composable(AramaDestination.SETTINGS.route) {
            SettingsScreen(
              settings = settings,
              onSaveSettings = vm::saveSettings,
              onOpenVpnSettings = ::openVpnSettings,
              onCopyWorkflow = {
                copyToClipboard(
                  label = "build.yml",
                  text = vm.buildGithubWorkflowYaml(),
                  toast = "build.yml panoya kopyalandı",
                )
              },
            )
          }
        }
      }
    }
  }
}
