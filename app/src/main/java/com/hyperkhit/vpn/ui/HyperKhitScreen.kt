package com.hyperkhit.vpn.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hyperkhit.vpn.R
import com.hyperkhit.vpn.model.ConnectionState
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.ui.components.ConnectionHeroCard
import com.hyperkhit.vpn.ui.components.PromoWelcomeDialog
import com.hyperkhit.vpn.ui.components.ServerSelectorBottomSheet
import com.hyperkhit.vpn.ui.theme.AppBackground
import com.hyperkhit.vpn.ui.theme.DeepNavy
import com.hyperkhit.vpn.ui.theme.MutedSlate
import com.hyperkhit.vpn.ui.theme.OutlineIce
import com.hyperkhit.vpn.ui.theme.PrimaryBlue
import com.hyperkhit.vpn.ui.theme.PureWhite
import com.hyperkhit.vpn.ui.theme.SoftIceBlue
import com.hyperkhit.vpn.vpn.TrafficStats
import kotlinx.coroutines.flow.StateFlow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HyperKhitScreen(
  uiState: MainUiState,
  trafficStatsFlow: StateFlow<TrafficStats>,
  showPromoDialog: Boolean,
  snackbarHostState: SnackbarHostState,
  onOpenPromoDialog: () -> Unit,
  onDismissPromoDialog: (dontShowToday: Boolean) -> Unit,
  onToggleConnection: () -> Unit,
  onImportClipboard: () -> Unit,
  onSyncSubscription: () -> Unit,
  onAutoSelectFastest: () -> Unit,
  onPingAll204: () -> Unit,
  onRefreshIpCheck: () -> Unit,
  onToggleAutoReconnect: (Boolean) -> Unit,
  onSelectServer: (VpnProfile) -> Unit,
  onPingSingleServer: (VpnProfile) -> Unit,
  onDeleteServer: (VpnProfile) -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onSelectCountryFilter: (String?) -> Unit,
  onToggleSortByPing: () -> Unit,
) {
  var showServerSheet by rememberSaveable { mutableStateOf(false) }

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
              modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)),
            )
            Text(
              text = stringResource(R.string.app_name),
              style = MaterialTheme.typography.titleLarge,
              color = DeepNavy,
            )
          }
        },
        actions = {
          IconButton(
            onClick = onOpenPromoDialog,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("top_shop_promo_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Storefront,
              contentDescription = stringResource(R.string.action_open_shop),
              tint = PrimaryBlue,
            )
          }

          TopSyncButton(
            isSyncing = uiState.isSyncing,
            onSync = onSyncSubscription,
          )
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = AppBackground,
            titleContentColor = DeepNavy,
          ),
      )
    },
    snackbarHost = {
      if (!showServerSheet) {
        SnackbarHost(hostState = snackbarHostState) { data ->
          Snackbar(
            snackbarData = data,
            containerColor = DeepNavy,
            contentColor = PureWhite,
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
            .padding(horizontal = 16.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        ConnectionHeroCard(
          uiState = uiState,
          trafficStatsFlow = trafficStatsFlow,
          onToggleConnection = onToggleConnection,
          onOpenServerSelector = {
            if (uiState.connectionState == ConnectionState.CONNECTED) {
              showServerSheet = true
            }
          },
          onRefreshIpCheck = onRefreshIpCheck,
        )

        AutoReconnectCard(
          enabled = uiState.autoReconnectEnabled,
          onToggle = onToggleAutoReconnect,
        )
      }
    }
  }

  if (showServerSheet && uiState.connectionState == ConnectionState.CONNECTED) {
    ServerSelectorBottomSheet(
      uiState = uiState,
      snackbarHostState = snackbarHostState,
      onDismiss = { showServerSheet = false },
      onImportClipboard = onImportClipboard,
      onSyncSubscription = onSyncSubscription,
      onAutoSelectFastest = onAutoSelectFastest,
      onPingAll204 = onPingAll204,
      onToggleSortByPing = onToggleSortByPing,
      onSearchQueryChange = onSearchQueryChange,
      onSelectCountryFilter = onSelectCountryFilter,
      onSelectServer = onSelectServer,
      onPingSingleServer = onPingSingleServer,
      onDeleteServer = onDeleteServer,
    )
  }

  if (showPromoDialog) {
    PromoWelcomeDialog(onDismiss = onDismissPromoDialog)
  }
}

@Composable
private fun AutoReconnectCard(
  enabled: Boolean,
  onToggle: (Boolean) -> Unit,
) {
  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(20.dp))
        .clickable { onToggle(!enabled) }
        .testTag("auto_reconnect_card"),
    shape = RoundedCornerShape(20.dp),
    color = PureWhite,
    border = BorderStroke(1.dp, OutlineIce),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier.size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(SoftIceBlue),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.Autorenew,
          contentDescription = null,
          tint = PrimaryBlue,
          modifier = Modifier.size(22.dp),
        )
      }
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = stringResource(R.string.auto_reconnect_title),
          style = MaterialTheme.typography.titleSmall,
          color = DeepNavy,
        )
        Text(
          text = stringResource(R.string.auto_reconnect_subtitle),
          style = MaterialTheme.typography.bodySmall,
          color = MutedSlate,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Switch(
        checked = enabled,
        onCheckedChange = onToggle,
        colors =
          SwitchDefaults.colors(
            checkedThumbColor = PureWhite,
            checkedTrackColor = PrimaryBlue,
            uncheckedThumbColor = PrimaryBlue,
            uncheckedTrackColor = SoftIceBlue,
          ),
        modifier = Modifier.testTag("auto_reconnect_switch"),
      )
    }
  }
}

@Composable
private fun TopSyncButton(
  isSyncing: Boolean,
  onSync: () -> Unit,
) {
  IconButton(
    onClick = onSync,
    enabled = !isSyncing,
    modifier = Modifier.minimumInteractiveComponentSize().testTag("top_sync_button"),
  ) {
    if (isSyncing) {
      val syncTransition = rememberInfiniteTransition(label = "sync_spin")
      val syncRotation by
        syncTransition.animateFloat(
          initialValue = 0f,
          targetValue = 360f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(900, easing = LinearEasing),
              repeatMode = RepeatMode.Restart,
            ),
          label = "sync_rotation",
        )
      Icon(
        imageVector = Icons.Rounded.Sync,
        contentDescription = stringResource(R.string.action_sync_servers),
        tint = PrimaryBlue,
        modifier = Modifier.graphicsLayer { rotationZ = syncRotation },
      )
    } else {
      Icon(
        imageVector = Icons.Rounded.Sync,
        contentDescription = stringResource(R.string.action_sync_servers),
        tint = PrimaryBlue,
      )
    }
  }
}
