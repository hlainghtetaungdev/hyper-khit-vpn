package com.hyperkhit.vpn.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hyperkhit.vpn.R
import com.hyperkhit.vpn.model.ConnectionState
import com.hyperkhit.vpn.model.PingStatus
import com.hyperkhit.vpn.model.TrafficSample
import com.hyperkhit.vpn.ui.MainUiState
import com.hyperkhit.vpn.ui.theme.HyperKhitTheme
import com.hyperkhit.vpn.vpn.TrafficStats
import kotlinx.coroutines.flow.StateFlow

@Composable
fun ConnectionHeroCard(
  uiState: MainUiState,
  trafficStatsFlow: StateFlow<TrafficStats>,
  trafficHistoryFlow: StateFlow<List<TrafficSample>>,
  onToggleConnection: () -> Unit,
  onOpenServerSelector: () -> Unit,
  onRefreshIpCheck: () -> Unit,
) {
  val colors = HyperKhitTheme.colors
  val effectiveState =
    if (
      uiState.isFindingFastest &&
        uiState.connectionState != ConnectionState.CONNECTED &&
        uiState.connectionState != ConnectionState.DISCONNECTING
    ) {
      ConnectionState.CONNECTING
    } else {
      uiState.connectionState
    }
  val isConnected = uiState.connectionState == ConnectionState.CONNECTED
  val activeProfile =
    uiState.profiles.firstOrNull { it.id == uiState.activeProfileId } ?: uiState.selectedProfile
  val activePing =
    activeProfile?.let { uiState.pingMap[it.id] ?: PingStatus.Idle } ?: PingStatus.Idle

  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(28.dp),
    colors = CardDefaults.cardColors(containerColor = colors.cardSurface),
    border = BorderStroke(1.dp, colors.borderSubtle),
    elevation = CardDefaults.cardElevation(defaultElevation = if (colors.isDark) 0.dp else 2.dp),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .background(
            Brush.verticalGradient(
              colors = listOf(colors.heroGradientTop, colors.heroGradientBottom)
            )
          )
          .padding(horizontal = 20.dp, vertical = 24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      ConnectionStatusIndicator(
        state = effectiveState,
        isFindingFastest = uiState.isFindingFastest,
        connectedSinceMillis = uiState.connectedSinceMillis,
        animationsEnabled = uiState.appSettings.animationsEnabled,
      )

      AnimatedConnectButton(
        state = effectiveState,
        enabled = effectiveState != ConnectionState.DISCONNECTING,
        animationsEnabled = uiState.appSettings.animationsEnabled,
        hapticsEnabled = uiState.appSettings.hapticsEnabled,
        onClick = onToggleConnection,
      )

      if (!isConnected) {
        Text(
          text =
            when {
              effectiveState == ConnectionState.DISCONNECTING ->
                stringResource(R.string.status_disconnecting)
              uiState.isFindingFastest -> stringResource(R.string.status_finding_fastest)
              uiState.isSyncing -> stringResource(R.string.loading_subscription)
              else -> stringResource(R.string.tap_connect_hint)
            },
          style = MaterialTheme.typography.bodyMedium,
          color = colors.textSecondary,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(horizontal = 12.dp),
        )
      }

      AnimatedVisibility(
        visible = isConnected && activeProfile != null,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
      ) {
        if (activeProfile != null) {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ActiveKeySelectorBox(
              profile = activeProfile,
              pingStatus = activePing,
              isFavorite = activeProfile.id in uiState.favoriteIds,
              onClick = onOpenServerSelector,
            )

            LiveTrafficMeter(trafficStatsFlow = trafficStatsFlow)

            TrafficSparklineGraphCard(trafficHistoryFlow = trafficHistoryFlow)

            IpCheckerHeroCard(
              ipCheckState = uiState.ipCheckState,
              onRefresh = onRefreshIpCheck,
            )
          }
        }
      }
    }
  }
}
