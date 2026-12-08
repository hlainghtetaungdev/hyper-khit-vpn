package com.hyperkhit.vpn.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsSuggest
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hyperkhit.vpn.R
import com.hyperkhit.vpn.model.ConnectionState
import com.hyperkhit.vpn.model.DiagnosticReport
import com.hyperkhit.vpn.model.DnsPreset
import com.hyperkhit.vpn.model.ThemeMode
import com.hyperkhit.vpn.model.TrafficSample
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.ui.components.ConnectionHeroCard
import com.hyperkhit.vpn.ui.components.DiagnosticsBottomSheet
import com.hyperkhit.vpn.ui.components.PromoWelcomeDialog
import com.hyperkhit.vpn.ui.components.QuickStatsAndDnsSummaryBar
import com.hyperkhit.vpn.ui.components.ServerSelectorBottomSheet
import com.hyperkhit.vpn.ui.components.SettingsBottomSheet
import com.hyperkhit.vpn.ui.theme.HyperKhitTheme
import com.hyperkhit.vpn.vpn.TrafficStats
import kotlinx.coroutines.flow.StateFlow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HyperKhitScreen(
  uiState: MainUiState,
  trafficStatsFlow: StateFlow<TrafficStats>,
  trafficHistoryFlow: StateFlow<List<TrafficSample>>,
  diagnosticReport: DiagnosticReport,
  showPromoDialog: Boolean,
  snackbarHostState: SnackbarHostState,
  onOpenPromoDialog: () -> Unit,
  onDismissPromoDialog: (dontShowToday: Boolean) -> Unit,
  onToggleConnection: () -> Unit,
  onRetrySync: () -> Unit,
  onAutoSelectFastest: () -> Unit,
  onPingAll: () -> Unit,
  onRefreshIpCheck: () -> Unit,
  onSelectServer: (VpnProfile) -> Unit,
  onPingSingleServer: (VpnProfile) -> Unit,
  onToggleFavorite: (String) -> Unit,
  onToggleFavoritesOnly: () -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onSelectCountryFilter: (String?) -> Unit,
  onToggleSortByPing: () -> Unit,
  onCycleThemeMode: () -> Unit,
  onSelectThemeMode: (ThemeMode) -> Unit,
  onToggleAutoReconnect: (Boolean) -> Unit,
  onSaveDnsConfig: (DnsPreset, String, String) -> Boolean,
  onToggleAnimations: (Boolean) -> Unit,
  onToggleHaptics: (Boolean) -> Unit,
  onResetDataUsage: () -> Unit,
  onRunDiagnostics: () -> Unit,
  onShowMessage: (String) -> Unit,
) {
  var showServerSheet by rememberSaveable { mutableStateOf(false) }
  var showSettingsSheet by rememberSaveable { mutableStateOf(false) }
  var showDiagnosticsSheet by rememberSaveable { mutableStateOf(false) }

  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary

  LaunchedEffect(uiState.connectionState) {
    if (uiState.connectionState != ConnectionState.CONNECTED) {
      showServerSheet = false
    }
  }

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      TopAppBar(
        title = {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Image(
              painter = painterResource(id = R.drawable.ic_hyper_khit_logo_custom),
              contentDescription = stringResource(R.string.app_name),
              contentScale = ContentScale.Crop,
              modifier = Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)),
            )
            Text(
              text = stringResource(R.string.app_name),
              style = MaterialTheme.typography.titleLarge,
              color = colors.textPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        },
        actions = {
          IconButton(
            onClick = onCycleThemeMode,
            modifier =
              Modifier.minimumInteractiveComponentSize().testTag("top_theme_toggle_button"),
          ) {
            val themeIcon =
              when (uiState.appSettings.themeMode) {
                ThemeMode.DARK -> Icons.Rounded.DarkMode
                ThemeMode.LIGHT -> Icons.Rounded.LightMode
                ThemeMode.SYSTEM -> Icons.Rounded.SettingsSuggest
              }
            Icon(
              imageVector = themeIcon,
              contentDescription = stringResource(R.string.settings_appearance),
              tint = primaryBlue,
            )
          }
          IconButton(
            onClick = { showDiagnosticsSheet = true },
            modifier =
              Modifier.minimumInteractiveComponentSize().testTag("top_diagnostics_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.MonitorHeart,
              contentDescription = stringResource(R.string.diagnostics_title),
              tint = primaryBlue,
            )
          }
          IconButton(
            onClick = { showSettingsSheet = true },
            modifier =
              Modifier.minimumInteractiveComponentSize().testTag("top_settings_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Settings,
              contentDescription = stringResource(R.string.settings_title),
              tint = primaryBlue,
            )
          }
          IconButton(
            onClick = onOpenPromoDialog,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("top_shop_promo_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Storefront,
              contentDescription = stringResource(R.string.action_open_shop),
              tint = primaryBlue,
            )
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            titleContentColor = colors.textPrimary,
          ),
      )
    },
    snackbarHost = {
      if (!showServerSheet && !showSettingsSheet && !showDiagnosticsSheet) {
        SnackbarHost(hostState = snackbarHostState) { data ->
          Snackbar(
            snackbarData = data,
            containerColor = colors.textPrimary,
            contentColor = colors.cardSurface,
            shape = RoundedCornerShape(14.dp),
          )
        }
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .widthIn(max = 560.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        ConnectionHeroCard(
          uiState = uiState,
          trafficStatsFlow = trafficStatsFlow,
          trafficHistoryFlow = trafficHistoryFlow,
          onToggleConnection = onToggleConnection,
          onOpenServerSelector = {
            if (uiState.connectionState == ConnectionState.CONNECTED) {
              showServerSheet = true
            }
          },
          onRefreshIpCheck = onRefreshIpCheck,
        )

        Spacer(modifier = Modifier.height(14.dp))

        QuickStatsAndDnsSummaryBar(
          serverCount = uiState.profiles.size,
          dnsLabel = uiState.appSettings.dnsPreset.label,
          usageStats = uiState.dataUsageStats,
          onOpenSettings = { showSettingsSheet = true },
          onOpenDiagnostics = { showDiagnosticsSheet = true },
        )
      }
    }
  }

  if (showServerSheet && uiState.connectionState == ConnectionState.CONNECTED) {
    ServerSelectorBottomSheet(
      uiState = uiState,
      snackbarHostState = snackbarHostState,
      onDismiss = { showServerSheet = false },
      onRetrySync = onRetrySync,
      onAutoSelectFastest = onAutoSelectFastest,
      onPingAll = onPingAll,
      onToggleSortByPing = onToggleSortByPing,
      onToggleFavoritesOnly = onToggleFavoritesOnly,
      onToggleFavorite = onToggleFavorite,
      onSearchQueryChange = onSearchQueryChange,
      onSelectCountryFilter = onSelectCountryFilter,
      onSelectServer = onSelectServer,
      onPingSingleServer = onPingSingleServer,
    )
  }

  if (showSettingsSheet) {
    SettingsBottomSheet(
      appSettings = uiState.appSettings,
      dataUsageStats = uiState.dataUsageStats,
      onDismiss = { showSettingsSheet = false },
      onSelectThemeMode = onSelectThemeMode,
      onToggleAutoReconnect = onToggleAutoReconnect,
      onSaveDnsConfig = onSaveDnsConfig,
      onToggleAnimations = onToggleAnimations,
      onToggleHaptics = onToggleHaptics,
      onResetDataUsage = onResetDataUsage,
    )
  }

  if (showDiagnosticsSheet) {
    val copiedMsg = stringResource(R.string.diagnostics_copied)
    DiagnosticsBottomSheet(
      report = diagnosticReport,
      onDismiss = { showDiagnosticsSheet = false },
      onRunDiagnostics = onRunDiagnostics,
      onCopiedReport = { onShowMessage(copiedMsg) },
    )
  }

  if (showPromoDialog) {
    PromoWelcomeDialog(onDismiss = onDismissPromoDialog)
  }
}
