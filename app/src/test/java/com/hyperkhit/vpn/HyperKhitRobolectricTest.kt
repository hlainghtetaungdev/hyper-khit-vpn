package com.hyperkhit.vpn

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.hyperkhit.vpn.model.AppSettings
import com.hyperkhit.vpn.model.ConnectionState
import com.hyperkhit.vpn.model.DiagnosticReport
import com.hyperkhit.vpn.model.InstalledAppInfo
import com.hyperkhit.vpn.model.ServerCategory
import com.hyperkhit.vpn.model.ThemeMode
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.model.VpnProtocol
import com.hyperkhit.vpn.ui.CountryFilterOption
import com.hyperkhit.vpn.ui.HyperKhitScreen
import com.hyperkhit.vpn.ui.MainUiState
import com.hyperkhit.vpn.ui.MainViewModel
import com.hyperkhit.vpn.ui.theme.HyperKhitVpnTheme
import com.hyperkhit.vpn.vpn.TrafficStats
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HyperKhitRobolectricTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun `app name matches Hyper Khit VPN`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Hyper Khit VPN", appName)
  }

  @Test
  fun `three tab navigation works without premium features and settings dialogs open`() {
    val trafficStats = MutableStateFlow(TrafficStats())
    val trafficHistory = MutableStateFlow(emptyList<com.hyperkhit.vpn.model.TrafficSample>())
    val sampleProfile =
      VpnProfile(
        id = "sg1",
        name = "Singapore 01",
        protocol = VpnProtocol.VLESS,
        address = "1.2.3.4",
        port = 443,
        rawLink = "vless://uuid@1.2.3.4:443#Singapore%2001",
      )
    var connectClicked = false
    var smartToggled = false

    composeTestRule.setContent {
      HyperKhitVpnTheme(themeMode = ThemeMode.LIGHT) {
        HyperKhitScreen(
          uiState =
            MainUiState(
              profiles = listOf(sampleProfile),
              visibleProfiles = listOf(sampleProfile),
              countryFilters = listOf(CountryFilterOption("Singapore", "🇸🇬", 1)),
              selectedProfile = sampleProfile,
              connectionState = ConnectionState.DISCONNECTED,
              appSettings = AppSettings(themeMode = ThemeMode.LIGHT, animationsEnabled = false),
            ),
          trafficStatsFlow = trafficStats,
          trafficHistoryFlow = trafficHistory,
          diagnosticReport = DiagnosticReport(),
          installedApps =
            listOf(InstalledAppInfo("com.example.browser", "Example Browser", isSystemApp = false)),
          showPromoDialog = false,
          snackbarHostState = SnackbarHostState(),
          onOpenPromoDialog = {},
          onDismissPromoDialog = {},
          onToggleConnection = { connectClicked = true },
          onSyncAndPingAll = {},
          onAutoSelectFastest = {},
          onSelectServerCategory = {},
          onSaveMecUrl = {},
          onRefreshIpCheck = {},
          onSelectServer = {},
          onPingSingleServer = {},
          onToggleFavorite = {},
          onSetFavoritesOnly = {},
          onSearchQueryChange = {},
          onSelectCountryFilter = {},
          onToggleSortByPing = {},
          onToggleSmartConnect = { smartToggled = true },
          onSelectThemeMode = {},
          onSelectLanguage = {},
          onToggleAutoReconnect = {},
          onSaveDnsConfig = { _, _, _ -> true },
          onToggleSplitTunneling = {},
          onToggleBypassedPackage = {},
          onLoadInstalledApps = {},
          onToggleKillSwitch = {},
          onToggleNotifications = {},
          onCheckForUpdate = {},
          onToggleAnimations = {},
          onToggleHaptics = {},
          onResetDataUsage = {},
          onRunDiagnostics = {},
          onShowMessage = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("connection_status_pill").assertIsDisplayed()
    composeTestRule.onNodeWithTag("connect_toggle_button").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertTrue(connectClicked)

    composeTestRule.onNodeWithTag("smart_connect_switch").performScrollTo().assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertTrue(smartToggled)

    // Switch to Servers tab and verify NO Premium chip/feature exists
    composeTestRule.onNodeWithTag("nav_tab_servers").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("country_filter_all").assertIsDisplayed()
    composeTestRule.onNodeWithTag("country_filter_favorites").assertIsDisplayed()
    composeTestRule.onNodeWithTag("auto_select_fastest_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("servers_lazy_column")
      .performScrollToNode(hasTestTag("server_card_sg1"))
    composeTestRule.onNodeWithTag("server_card_sg1").assertIsDisplayed()
    composeTestRule.onAllNodesWithText("Premium", substring = true, ignoreCase = true)
      .assertCountEquals(0)

    // Switch to Settings tab and verify new settings items + Connection Settings modal
    composeTestRule.onNodeWithTag("nav_tab_settings").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_dns_item").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_split_tunneling_item").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("switch_kill_switch").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_language_item").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_connection_item").performScrollTo().assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("switch_auto_reconnect").assertIsDisplayed()
  }

  @Test
  fun `switching to MEC category hides country filters and displays numbered Server 1 and Server 2`() {
    val trafficStats = MutableStateFlow(TrafficStats())
    val trafficHistory = MutableStateFlow(emptyList<com.hyperkhit.vpn.model.TrafficSample>())
    val allSimNode =
      VpnProfile(
        id = "sg1",
        name = "Singapore 01",
        protocol = VpnProtocol.VLESS,
        address = "1.2.3.4",
        port = 443,
        rawLink = "vless://uuid@1.2.3.4:443#Singapore%2001",
        category = ServerCategory.ALL_SIM_WIFI,
      )
    val mec1 =
      VpnProfile(
        id = "mec1",
        name = "Server 1",
        protocol = VpnProtocol.SSH,
        address = "hxi.knlvpn.com",
        port = 80,
        userId = "kkuu",
        password = "3333",
        payload = "PUT [host_port] [protocol][crlf]Host: www.mectel.com.mm[crlf][crlf]",
        rawLink = "mec-ssh://kkuu@hxi.knlvpn.com:80#1",
        category = ServerCategory.MEC,
      )
    val mec2 =
      VpnProfile(
        id = "mec2",
        name = "Server 2",
        protocol = VpnProtocol.SSH,
        address = "hx2.knlvpn.com",
        port = 80,
        userId = "kkuu",
        password = "3333",
        payload = "PUT [host_port] [protocol][crlf]Host: www.mectel.com.mm[crlf][crlf]",
        rawLink = "mec-ssh://kkuu@hx2.knlvpn.com:80#2",
        category = ServerCategory.MEC,
      )

    val allProfiles = listOf(allSimNode, mec1, mec2)
    var selectedCategory by mutableStateOf(ServerCategory.ALL_SIM_WIFI)

    composeTestRule.setContent {
      val visible =
        MainViewModel.computeVisibleProfiles(
          profiles = allProfiles,
          selectedCategory = selectedCategory,
          searchQuery = "",
          selectedCountry = null,
          favoritesOnly = false,
          favoriteIds = emptySet(),
          sortByFastestPing = false,
          pingMap = emptyMap(),
        )
      HyperKhitVpnTheme(themeMode = ThemeMode.LIGHT) {
        HyperKhitScreen(
          uiState =
            MainUiState(
              profiles = allProfiles,
              visibleProfiles = visible,
              countryFilters = listOf(CountryFilterOption("Singapore", "🇸🇬", 1)),
              selectedCategory = selectedCategory,
              selectedProfile = allSimNode,
              connectionState = ConnectionState.DISCONNECTED,
              appSettings = AppSettings(themeMode = ThemeMode.LIGHT, animationsEnabled = false),
            ),
          trafficStatsFlow = trafficStats,
          trafficHistoryFlow = trafficHistory,
          diagnosticReport = DiagnosticReport(),
          installedApps = emptyList(),
          showPromoDialog = false,
          snackbarHostState = SnackbarHostState(),
          onOpenPromoDialog = {},
          onDismissPromoDialog = {},
          onToggleConnection = {},
          onSyncAndPingAll = {},
          onAutoSelectFastest = {},
          onSelectServerCategory = { selectedCategory = it },
          onSaveMecUrl = {},
          onRefreshIpCheck = {},
          onSelectServer = {},
          onPingSingleServer = {},
          onToggleFavorite = {},
          onSetFavoritesOnly = {},
          onSearchQueryChange = {},
          onSelectCountryFilter = {},
          onToggleSortByPing = {},
          onToggleSmartConnect = {},
          onSelectThemeMode = {},
          onSelectLanguage = {},
          onToggleAutoReconnect = {},
          onSaveDnsConfig = { _, _, _ -> true },
          onToggleSplitTunneling = {},
          onToggleBypassedPackage = {},
          onLoadInstalledApps = {},
          onToggleKillSwitch = {},
          onToggleNotifications = {},
          onCheckForUpdate = {},
          onToggleAnimations = {},
          onToggleHaptics = {},
          onResetDataUsage = {},
          onRunDiagnostics = {},
          onShowMessage = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("nav_tab_servers").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("category_tab_all_sim_wifi").assertIsDisplayed()
    composeTestRule.onNodeWithTag("category_tab_mec").assertIsDisplayed()
    composeTestRule.onNodeWithTag("country_filter_all").assertIsDisplayed()

    // Switch to MEC tab
    composeTestRule.onNodeWithTag("category_tab_mec").performClick()
    composeTestRule.waitForIdle()

    // Country filter row should be hidden on MEC tab
    composeTestRule.onAllNodesWithTag("country_filter_all").assertCountEquals(0)
    composeTestRule.onNodeWithTag("servers_lazy_column").performScrollToNode(hasTestTag("server_card_mec1"))
    composeTestRule.onNodeWithText("Server 1").assertIsDisplayed()
    composeTestRule.onNodeWithTag("servers_lazy_column").performScrollToNode(hasTestTag("server_card_mec2"))
    composeTestRule.onNodeWithText("Server 2").assertIsDisplayed()
  }
}
