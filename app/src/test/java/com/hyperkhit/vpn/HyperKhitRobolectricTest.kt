package com.hyperkhit.vpn

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.hyperkhit.vpn.model.AppSettings
import com.hyperkhit.vpn.model.ConnectionState
import com.hyperkhit.vpn.model.DiagnosticReport
import com.hyperkhit.vpn.model.ThemeMode
import com.hyperkhit.vpn.ui.HyperKhitScreen
import com.hyperkhit.vpn.ui.MainUiState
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
  fun `home screen renders connect button and opens settings sheet in dark mode`() {
    val trafficStats = MutableStateFlow(TrafficStats())
    val trafficHistory = MutableStateFlow(emptyList<com.hyperkhit.vpn.model.TrafficSample>())
    var connectClicked = false

    composeTestRule.setContent {
      HyperKhitVpnTheme(themeMode = ThemeMode.DARK) {
        HyperKhitScreen(
          uiState =
            MainUiState(
              connectionState = ConnectionState.DISCONNECTED,
              appSettings = AppSettings(themeMode = ThemeMode.DARK, animationsEnabled = false),
            ),
          trafficStatsFlow = trafficStats,
          trafficHistoryFlow = trafficHistory,
          diagnosticReport = DiagnosticReport(),
          showPromoDialog = false,
          snackbarHostState = SnackbarHostState(),
          onOpenPromoDialog = {},
          onDismissPromoDialog = {},
          onToggleConnection = { connectClicked = true },
          onRetrySync = {},
          onAutoSelectFastest = {},
          onPingAll = {},
          onRefreshIpCheck = {},
          onSelectServer = {},
          onPingSingleServer = {},
          onToggleFavorite = {},
          onToggleFavoritesOnly = {},
          onSearchQueryChange = {},
          onSelectCountryFilter = {},
          onToggleSortByPing = {},
          onCycleThemeMode = {},
          onSelectThemeMode = {},
          onToggleAutoReconnect = {},
          onSaveDnsConfig = { _, _, _ -> true },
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

    composeTestRule.onNodeWithTag("top_settings_button").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("switch_auto_reconnect").assertIsDisplayed()
  }
}
