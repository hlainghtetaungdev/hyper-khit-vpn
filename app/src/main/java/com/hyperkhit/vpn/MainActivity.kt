package com.hyperkhit.vpn

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hyperkhit.vpn.model.ConnectionState
import com.hyperkhit.vpn.ui.HyperKhitScreen
import com.hyperkhit.vpn.ui.MainViewModel
import com.hyperkhit.vpn.ui.theme.HyperKhitVpnTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val viewModel: MainViewModel = viewModel()
      val uiState by viewModel.uiState.collectAsStateWithLifecycle()
      val diagnosticReport by viewModel.diagnosticReport.collectAsStateWithLifecycle()
      val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
      val showPromoDialog by viewModel.showPromoDialog.collectAsStateWithLifecycle()
      val snackbarHostState = remember { SnackbarHostState() }

      HyperKhitVpnTheme(themeMode = uiState.appSettings.themeMode) {
        val vpnPermissionLauncher =
          rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartActivityForResult()
          ) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
              viewModel.connectSmart()
            } else {
              viewModel.showError(getString(R.string.error_vpn_permission_denied))
            }
          }

        val launchVpnWithPermissionCheck = {
          val prepareIntent = VpnService.prepare(this@MainActivity)
          if (prepareIntent != null) {
            vpnPermissionLauncher.launch(prepareIntent)
          } else {
            viewModel.connectSmart()
          }
        }

        val notificationPermissionLauncher =
          rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
          ) {
            launchVpnWithPermissionCheck()
          }

        val settingsNotificationLauncher =
          rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
          ) { granted ->
            viewModel.setNotificationsEnabled(granted)
            if (!granted) {
              viewModel.showError("Notification permission denied.")
            }
          }

        LaunchedEffect(Unit) {
          viewModel.snackbarMessages.collect { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
          }
        }

        HyperKhitScreen(
          uiState = uiState,
          trafficStatsFlow = viewModel.trafficStatsFlow,
          trafficHistoryFlow = viewModel.trafficHistoryFlow,
          diagnosticReport = diagnosticReport,
          installedApps = installedApps,
          showPromoDialog = showPromoDialog,
          snackbarHostState = snackbarHostState,
          onOpenPromoDialog = { viewModel.openPromoDialog() },
          onDismissPromoDialog = { dontShowToday ->
            viewModel.dismissPromoDialog(dontShowToday)
          },
          onToggleConnection = {
            if (uiState.connectionState == ConnectionState.DISCONNECTING) {
              return@HyperKhitScreen
            }
            if (
              uiState.isFindingFastest ||
                uiState.connectionState == ConnectionState.CONNECTED ||
                uiState.connectionState == ConnectionState.CONNECTING
            ) {
              viewModel.disconnectVpn()
            } else {
              if (
                uiState.appSettings.notificationsEnabled &&
                  Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                  ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.POST_NOTIFICATIONS,
                  ) != PackageManager.PERMISSION_GRANTED
              ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
              } else {
                launchVpnWithPermissionCheck()
              }
            }
          },
          onSyncAndPingAll = { viewModel.autoUpdateSubscription(showFeedback = true) },
          onAutoSelectFastest = { viewModel.autoSelectFastestServer() },
          onSelectServerCategory = { category -> viewModel.onSelectServerCategory(category) },
          onSaveMecUrl = { url -> viewModel.setMecSubscriptionUrl(url) },
          onRefreshIpCheck = { viewModel.refreshIpCheck() },
          onSelectServer = { profile -> viewModel.selectProfile(profile) },
          onPingSingleServer = { profile -> viewModel.pingSingleServer(profile) },
          onToggleFavorite = { profileId -> viewModel.toggleFavorite(profileId) },
          onSetFavoritesOnly = { enabled -> viewModel.setFavoritesOnly(enabled) },
          onSearchQueryChange = { query -> viewModel.onSearchQueryChange(query) },
          onSelectCountryFilter = { country -> viewModel.onSelectCountryFilter(country) },
          onToggleSortByPing = { viewModel.onToggleSortByPing() },
          onToggleSmartConnect = { enabled -> viewModel.setSmartConnect(enabled) },
          onSelectThemeMode = { mode -> viewModel.setThemeMode(mode) },
          onSelectLanguage = { lang -> viewModel.setLanguage(lang) },
          onToggleAutoReconnect = { enabled -> viewModel.setAutoReconnect(enabled) },
          onSaveDnsConfig = { preset, primary, secondary ->
            viewModel.setDnsConfig(preset, primary, secondary)
          },
          onToggleSplitTunneling = { enabled -> viewModel.setSplitTunneling(enabled) },
          onToggleBypassedPackage = { pkg -> viewModel.toggleBypassedPackage(pkg) },
          onLoadInstalledApps = { viewModel.loadInstalledApps() },
          onToggleKillSwitch = { enabled -> viewModel.setKillSwitch(enabled) },
          onToggleNotifications = { enabled ->
            if (
              enabled &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                  this@MainActivity,
                  Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
              settingsNotificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
              viewModel.setNotificationsEnabled(enabled)
            }
          },
          onCheckForUpdate = { viewModel.checkForUpdate() },
          onToggleAnimations = { enabled -> viewModel.setAnimationsEnabled(enabled) },
          onToggleHaptics = { enabled -> viewModel.setHapticsEnabled(enabled) },
          onResetDataUsage = { viewModel.resetDataUsage() },
          onRunDiagnostics = { viewModel.runDiagnostics() },
          onShowMessage = { msg -> viewModel.showError(msg) },
        )
      }
    }
  }
}
