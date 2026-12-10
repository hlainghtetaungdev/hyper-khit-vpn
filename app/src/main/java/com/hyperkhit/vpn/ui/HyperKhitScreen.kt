package com.hyperkhit.vpn.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hyperkhit.vpn.R
import com.hyperkhit.vpn.model.AppLanguage
import com.hyperkhit.vpn.model.DiagnosticReport
import com.hyperkhit.vpn.model.DnsPreset
import com.hyperkhit.vpn.model.InstalledAppInfo
import com.hyperkhit.vpn.model.MainTab
import com.hyperkhit.vpn.model.ServerCategory
import com.hyperkhit.vpn.model.ThemeMode
import com.hyperkhit.vpn.model.TrafficSample
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.ui.components.AboutUsageDialog
import com.hyperkhit.vpn.ui.components.ConnectionSettingsSheet
import com.hyperkhit.vpn.ui.components.DiagnosticsBottomSheet
import com.hyperkhit.vpn.ui.components.DnsSelectorSheet
import com.hyperkhit.vpn.ui.components.HomeTabScreen
import com.hyperkhit.vpn.ui.components.KillSwitchGuideDialog
import com.hyperkhit.vpn.ui.components.LanguagePickerDialog
import com.hyperkhit.vpn.ui.components.PrivacyPolicyDialog
import com.hyperkhit.vpn.ui.components.PromoWelcomeDialog
import com.hyperkhit.vpn.ui.components.ServersTabScreen
import com.hyperkhit.vpn.ui.components.SettingsTabScreen
import com.hyperkhit.vpn.ui.components.SplitTunnelingSheet
import com.hyperkhit.vpn.ui.components.ThemePickerDialog
import com.hyperkhit.vpn.ui.theme.AppLocaleStrings
import com.hyperkhit.vpn.ui.theme.HyperKhitTheme
import com.hyperkhit.vpn.ui.theme.ProvideAppLocaleStrings
import com.hyperkhit.vpn.vpn.TrafficStats
import kotlinx.coroutines.flow.StateFlow

@Composable
fun HyperKhitScreen(
  uiState: MainUiState,
  trafficStatsFlow: StateFlow<TrafficStats>,
  trafficHistoryFlow: StateFlow<List<TrafficSample>>,
  diagnosticReport: DiagnosticReport,
  installedApps: List<InstalledAppInfo>,
  showPromoDialog: Boolean,
  snackbarHostState: SnackbarHostState,
  onOpenPromoDialog: () -> Unit,
  onDismissPromoDialog: (dontShowToday: Boolean) -> Unit,
  onToggleConnection: () -> Unit,
  onSyncAndPingAll: () -> Unit,
  onAutoSelectFastest: () -> Unit,
  onSelectServerCategory: (ServerCategory) -> Unit,
  onSaveMecUrl: (String) -> Unit,
  onRefreshIpCheck: () -> Unit,
  onSelectServer: (VpnProfile) -> Unit,
  onPingSingleServer: (VpnProfile) -> Unit,
  onToggleFavorite: (String) -> Unit,
  onSetFavoritesOnly: (Boolean) -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onSelectCountryFilter: (String?) -> Unit,
  onToggleSortByPing: () -> Unit,
  onToggleSmartConnect: (Boolean) -> Unit,
  onSelectThemeMode: (ThemeMode) -> Unit,
  onSelectLanguage: (AppLanguage) -> Unit,
  onToggleAutoReconnect: (Boolean) -> Unit,
  onSaveDnsConfig: (DnsPreset, String, String) -> Boolean,
  onToggleSplitTunneling: (Boolean) -> Unit,
  onToggleBypassedPackage: (String) -> Unit,
  onLoadInstalledApps: () -> Unit,
  onToggleKillSwitch: (Boolean) -> Unit,
  onToggleNotifications: (Boolean) -> Unit,
  onCheckForUpdate: () -> Unit,
  onToggleAnimations: (Boolean) -> Unit,
  onToggleHaptics: (Boolean) -> Unit,
  onResetDataUsage: () -> Unit,
  onRunDiagnostics: () -> Unit,
  onShowMessage: (String) -> Unit,
) {
  ProvideAppLocaleStrings(language = uiState.appSettings.language) {
    val colors = HyperKhitTheme.colors
    var currentTab by rememberSaveable { mutableStateOf(MainTab.HOME) }

    var showConnectionSettingsSheet by rememberSaveable { mutableStateOf(false) }
    var showDnsSheet by rememberSaveable { mutableStateOf(false) }
    var showSplitTunnelingSheet by rememberSaveable { mutableStateOf(false) }
    var showDiagnosticsSheet by rememberSaveable { mutableStateOf(false) }
    var showThemeDialog by rememberSaveable { mutableStateOf(false) }
    var showLanguageDialog by rememberSaveable { mutableStateOf(false) }
    var showKillSwitchDialog by rememberSaveable { mutableStateOf(false) }
    var showAboutDialog by rememberSaveable { mutableStateOf(false) }
    var showPrivacyDialog by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = currentTab != MainTab.HOME) {
      currentTab = MainTab.HOME
    }

    Scaffold(
      modifier = Modifier.fillMaxSize(),
      containerColor = MaterialTheme.colorScheme.background,
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = {
        SnackbarHost(hostState = snackbarHostState) { data ->
          Snackbar(
            snackbarData = data,
            containerColor = colors.textPrimary,
            contentColor = colors.cardSurface,
            shape = RoundedCornerShape(14.dp),
          )
        }
      },
      bottomBar = {
        HyperKhitBottomBar(
          currentTab = currentTab,
          onSelectTab = { currentTab = it },
        )
      },
    ) { innerPadding ->
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        Box(modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp)) {
          when (currentTab) {
            MainTab.HOME -> {
              HomeTabScreen(
                uiState = uiState,
                trafficStatsFlow = trafficStatsFlow,
                trafficHistoryFlow = trafficHistoryFlow,
                onOpenPromoDialog = onOpenPromoDialog,
                onToggleConnection = onToggleConnection,
                onOpenServersTab = { currentTab = MainTab.SERVERS },
                onRefreshIpCheck = onRefreshIpCheck,
                onToggleSmartConnect = onToggleSmartConnect,
              )
            }
            MainTab.SERVERS -> {
              ServersTabScreen(
                uiState = uiState,
                onSyncAndPingAll = onSyncAndPingAll,
                onAutoSelectFastest = {
                  onAutoSelectFastest()
                  currentTab = MainTab.HOME
                },
                onSelectCategory = onSelectServerCategory,
                onSaveMecUrl = onSaveMecUrl,
                onSetFavoritesOnly = onSetFavoritesOnly,
                onSelectCountryFilter = onSelectCountryFilter,
                onSearchQueryChange = onSearchQueryChange,
                onToggleSortByPing = onToggleSortByPing,
                onSelectServer = { profile ->
                  onSelectServer(profile)
                  currentTab = MainTab.HOME
                },
                onToggleFavorite = onToggleFavorite,
                onPingSingleServer = onPingSingleServer,
              )
            }
            MainTab.SETTINGS -> {
              SettingsTabScreen(
                appSettings = uiState.appSettings,
                onOpenAboutStats = { showAboutDialog = true },
                onOpenConnectionSettings = { showConnectionSettingsSheet = true },
                onOpenDnsSelector = { showDnsSheet = true },
                onOpenSplitTunneling = { showSplitTunnelingSheet = true },
                onToggleKillSwitch = { enabled ->
                  onToggleKillSwitch(enabled)
                  if (enabled) {
                    showKillSwitchDialog = true
                  }
                },
                onOpenThemePicker = { showThemeDialog = true },
                onOpenLanguagePicker = { showLanguageDialog = true },
                onToggleNotifications = onToggleNotifications,
                onCheckForUpdate = onCheckForUpdate,
                onOpenPrivacyPolicy = { showPrivacyDialog = true },
              )
            }
          }
        }
      }
    }

    if (showConnectionSettingsSheet) {
      ConnectionSettingsSheet(
        appSettings = uiState.appSettings,
        onDismiss = { showConnectionSettingsSheet = false },
        onToggleAutoReconnect = onToggleAutoReconnect,
        onToggleAnimations = onToggleAnimations,
        onToggleHaptics = onToggleHaptics,
        onOpenDiagnostics = { showDiagnosticsSheet = true },
      )
    }

    if (showDnsSheet) {
      DnsSelectorSheet(
        appSettings = uiState.appSettings,
        onDismiss = { showDnsSheet = false },
        onSaveDnsConfig = onSaveDnsConfig,
      )
    }

    if (showSplitTunnelingSheet) {
      SplitTunnelingSheet(
        appSettings = uiState.appSettings,
        installedApps = installedApps,
        onLoadInstalledApps = onLoadInstalledApps,
        onToggleSplitTunneling = onToggleSplitTunneling,
        onToggleBypassedPackage = onToggleBypassedPackage,
        onDismiss = { showSplitTunnelingSheet = false },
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

    if (showThemeDialog) {
      ThemePickerDialog(
        currentTheme = uiState.appSettings.themeMode,
        onSelectTheme = onSelectThemeMode,
        onDismiss = { showThemeDialog = false },
      )
    }

    if (showLanguageDialog) {
      LanguagePickerDialog(
        currentLanguage = uiState.appSettings.language,
        onSelectLanguage = onSelectLanguage,
        onDismiss = { showLanguageDialog = false },
      )
    }

    if (showKillSwitchDialog) {
      KillSwitchGuideDialog(onDismiss = { showKillSwitchDialog = false })
    }

    if (showAboutDialog) {
      AboutUsageDialog(
        dataUsageStats = uiState.dataUsageStats,
        onResetDataUsage = onResetDataUsage,
        onOpenPromoDialog = onOpenPromoDialog,
        onDismiss = { showAboutDialog = false },
      )
    }

    if (showPrivacyDialog) {
      PrivacyPolicyDialog(onDismiss = { showPrivacyDialog = false })
    }

    if (showPromoDialog) {
      PromoWelcomeDialog(onDismiss = onDismissPromoDialog)
    }
  }
}

@Composable
private fun HyperKhitBottomBar(
  currentTab: MainTab,
  onSelectTab: (MainTab) -> Unit,
) {
  val strings = AppLocaleStrings.current
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary

  Surface(
    color = colors.cardSurface,
    tonalElevation = 0.dp,
    shadowElevation = if (colors.isDark) 0.dp else 8.dp,
    border = BorderStroke(1.dp, colors.borderSubtle),
    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 14.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      BottomNavItem(
        modifier = Modifier.weight(1f),
        selected = currentTab == MainTab.HOME,
        label = strings.navHome,
        selectedIcon = Icons.Rounded.Home,
        unselectedIcon = Icons.Outlined.Home,
        activeBg = colors.softAccentBg,
        activeTint = primaryBlue,
        inactiveTint = colors.textSecondary,
        testTag = "nav_tab_home",
        onClick = { onSelectTab(MainTab.HOME) },
      )
      BottomNavItem(
        modifier = Modifier.weight(1f),
        selected = currentTab == MainTab.SERVERS,
        label = strings.navServers,
        selectedIcon = Icons.Rounded.Language,
        unselectedIcon = Icons.Outlined.Language,
        activeBg = colors.softAccentBg,
        activeTint = primaryBlue,
        inactiveTint = colors.textSecondary,
        testTag = "nav_tab_servers",
        onClick = { onSelectTab(MainTab.SERVERS) },
      )
      BottomNavItem(
        modifier = Modifier.weight(1f),
        selected = currentTab == MainTab.SETTINGS,
        label = strings.navSettings,
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        activeBg = colors.softAccentBg,
        activeTint = primaryBlue,
        inactiveTint = colors.textSecondary,
        testTag = "nav_tab_settings",
        onClick = { onSelectTab(MainTab.SETTINGS) },
      )
    }
  }
}

@Composable
private fun BottomNavItem(
  modifier: Modifier = Modifier,
  selected: Boolean,
  label: String,
  selectedIcon: ImageVector,
  unselectedIcon: ImageVector,
  activeBg: Color,
  activeTint: Color,
  inactiveTint: Color,
  testTag: String,
  onClick: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = if (selected) activeBg else Color.Transparent,
    modifier =
      modifier
        .clip(RoundedCornerShape(18.dp))
        .selectable(selected = selected, onClick = onClick, role = Role.Tab)
        .testTag(testTag),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      Icon(
        imageVector = if (selected) selectedIcon else unselectedIcon,
        contentDescription = label,
        tint = if (selected) activeTint else inactiveTint,
        modifier = Modifier.size(22.dp),
      )
      Text(
        text = label,
        style =
          MaterialTheme.typography.labelMedium.copy(
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
          ),
        color = if (selected) activeTint else inactiveTint,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
