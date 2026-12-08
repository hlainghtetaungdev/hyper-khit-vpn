package com.hyperkhit.vpn.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hyperkhit.vpn.R
import com.hyperkhit.vpn.model.ConnectionState
import com.hyperkhit.vpn.model.PingStatus
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.network.IpCheckState
import com.hyperkhit.vpn.ui.MainUiState
import com.hyperkhit.vpn.ui.theme.AccentBlue
import com.hyperkhit.vpn.ui.theme.ConnectedEmerald
import com.hyperkhit.vpn.ui.theme.ConnectedSoft
import com.hyperkhit.vpn.ui.theme.ConnectingAmber
import com.hyperkhit.vpn.ui.theme.DeepNavy
import com.hyperkhit.vpn.ui.theme.ErrorCrimson
import com.hyperkhit.vpn.ui.theme.ErrorSoft
import com.hyperkhit.vpn.ui.theme.JetBrainsMonoFamily
import com.hyperkhit.vpn.ui.theme.MutedSlate
import com.hyperkhit.vpn.ui.theme.OutlineIce
import com.hyperkhit.vpn.ui.theme.PrimaryBlue
import com.hyperkhit.vpn.ui.theme.PureWhite
import com.hyperkhit.vpn.ui.theme.SoftIceBlue
import com.hyperkhit.vpn.util.TrafficFormatter
import com.hyperkhit.vpn.vpn.TrafficStats
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

@Composable
fun ConnectionHeroCard(
  uiState: MainUiState,
  trafficStatsFlow: StateFlow<TrafficStats>,
  onToggleConnection: () -> Unit,
  onOpenServerSelector: () -> Unit,
  onRefreshIpCheck: () -> Unit,
) {
  val effectiveState =
    if (uiState.isFindingFastest && uiState.connectionState != ConnectionState.CONNECTED) {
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
    colors = CardDefaults.cardColors(containerColor = PureWhite),
    border = BorderStroke(1.dp, OutlineIce),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .background(
            Brush.verticalGradient(
              colors = listOf(PureWhite, SoftIceBlue.copy(alpha = 0.45f))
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
      )

      AnimatedConnectButton(
        state = effectiveState,
        enabled = true,
        onClick = onToggleConnection,
      )

      if (!isConnected) {
        Text(
          text =
            when {
              uiState.isFindingFastest -> stringResource(R.string.status_finding_fastest)
              uiState.isSyncing -> stringResource(R.string.loading_subscription)
              else -> stringResource(R.string.tap_connect_hint)
            },
          style = MaterialTheme.typography.bodyMedium,
          color = MutedSlate,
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
              onClick = onOpenServerSelector,
            )

            LiveTrafficMeter(trafficStatsFlow = trafficStatsFlow)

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

@Composable
private fun ActiveKeySelectorBox(
  profile: VpnProfile,
  pingStatus: PingStatus,
  onClick: () -> Unit,
) {
  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 64.dp)
        .clip(RoundedCornerShape(18.dp))
        .clickable(onClick = onClick)
        .testTag("selected_server_selector_bar"),
    shape = RoundedCornerShape(18.dp),
    color = PureWhite,
    border = BorderStroke(1.2.dp, OutlineIce),
    shadowElevation = 1.dp,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier.size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(ConnectedSoft),
        contentAlignment = Alignment.Center,
      ) {
        Text(text = profile.locationFlag, fontSize = 23.sp)
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = profile.name,
          style = MaterialTheme.typography.titleMedium,
          color = DeepNavy,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        PingBadge(status = pingStatus)
      }

      Icon(
        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = stringResource(R.string.server_sheet_title),
        tint = PrimaryBlue,
        modifier = Modifier.size(24.dp),
      )
    }
  }
}

@Composable
private fun IpCheckerHeroCard(
  ipCheckState: IpCheckState,
  onRefresh: () -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("ip_checker_card"),
    shape = RoundedCornerShape(16.dp),
    color = PureWhite,
    border = BorderStroke(1.dp, OutlineIce),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier.size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(SoftIceBlue),
        contentAlignment = Alignment.Center,
      ) {
        when (ipCheckState) {
          is IpCheckState.Success -> Text(text = ipCheckState.result.countryFlag, fontSize = 18.sp)
          IpCheckState.Checking ->
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              strokeWidth = 2.dp,
              color = PrimaryBlue,
            )
          else ->
            Icon(
              imageVector = Icons.Rounded.Public,
              contentDescription = null,
              tint = PrimaryBlue,
              modifier = Modifier.size(18.dp),
            )
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        when (ipCheckState) {
          is IpCheckState.Success -> {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = ipCheckState.result.countryName,
                style = MaterialTheme.typography.labelLarge,
                color = DeepNavy,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (ipCheckState.result.latencyMs != null) {
                PingBadge(status = PingStatus.Success(ipCheckState.result.latencyMs))
              }
            }
            Text(
              text =
                buildString {
                  append(ipCheckState.result.ip)
                  if (ipCheckState.result.isp.isNotBlank()) {
                    append(" • ")
                    append(ipCheckState.result.isp)
                  }
                },
              style =
                MaterialTheme.typography.bodySmall.copy(
                  fontFamily = JetBrainsMonoFamily,
                  fontSize = 11.sp,
                ),
              color = MutedSlate,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          IpCheckState.Checking -> {
            Text(
              text = stringResource(R.string.ip_checker_title),
              style = MaterialTheme.typography.labelLarge,
              color = DeepNavy,
            )
            Text(
              text = stringResource(R.string.ip_checker_checking),
              style = MaterialTheme.typography.bodySmall,
              color = MutedSlate,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          is IpCheckState.Error,
          IpCheckState.Idle -> {
            Text(
              text = stringResource(R.string.ip_checker_title),
              style = MaterialTheme.typography.labelLarge,
              color = DeepNavy,
            )
            Text(
              text = stringResource(R.string.ip_checker_retry),
              style = MaterialTheme.typography.bodySmall,
              color = MutedSlate,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      IconButton(
        onClick = onRefresh,
        enabled = ipCheckState !is IpCheckState.Checking,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("refresh_ip_check_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Refresh,
          contentDescription = stringResource(R.string.ip_checker_title),
          tint = PrimaryBlue,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

@Composable
private fun LiveTrafficMeter(trafficStatsFlow: StateFlow<TrafficStats>) {
  val trafficStats by trafficStatsFlow.collectAsStateWithLifecycle()

  Row(
    modifier = Modifier.fillMaxWidth().testTag("live_traffic_meter"),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    TrafficStatCard(
      modifier = Modifier.weight(1f),
      icon = Icons.Rounded.ArrowUpward,
      iconTint = PrimaryBlue,
      iconBg = SoftIceBlue,
      label = stringResource(R.string.traffic_upload_label),
      speedText = TrafficFormatter.formatSpeed(trafficStats.uploadSpeedBytesPerSec),
      totalText =
        "${stringResource(R.string.traffic_used_prefix)} ${TrafficFormatter.formatBytes(trafficStats.totalUploadBytes)}",
    )
    TrafficStatCard(
      modifier = Modifier.weight(1f),
      icon = Icons.Rounded.ArrowDownward,
      iconTint = ConnectedEmerald,
      iconBg = ConnectedSoft,
      label = stringResource(R.string.traffic_download_label),
      speedText = TrafficFormatter.formatSpeed(trafficStats.downloadSpeedBytesPerSec),
      totalText =
        "${stringResource(R.string.traffic_used_prefix)} ${TrafficFormatter.formatBytes(trafficStats.totalDownloadBytes)}",
    )
  }
}

@Composable
private fun TrafficStatCard(
  modifier: Modifier = Modifier,
  icon: ImageVector,
  iconTint: Color,
  iconBg: Color,
  label: String,
  speedText: String,
  totalText: String,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(16.dp),
    color = PureWhite,
    border = BorderStroke(1.dp, OutlineIce),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier = Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(iconBg),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = label,
          tint = iconTint,
          modifier = Modifier.size(18.dp),
        )
      }
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = speedText,
          style =
            MaterialTheme.typography.labelLarge.copy(
              fontFamily = JetBrainsMonoFamily,
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp,
            ),
          color = DeepNavy,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = totalText,
          style =
            MaterialTheme.typography.labelSmall.copy(
              fontFamily = JetBrainsMonoFamily,
              fontSize = 10.5.sp,
            ),
          color = MutedSlate,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun ConnectionStatusIndicator(
  state: ConnectionState,
  isFindingFastest: Boolean,
  connectedSinceMillis: Long?,
) {
  val (pillBg, dotColor, label) =
    when {
      state == ConnectionState.CONNECTED ->
        Triple(ConnectedSoft, ConnectedEmerald, stringResource(R.string.status_connected))
      isFindingFastest ->
        Triple(SoftIceBlue, ConnectingAmber, stringResource(R.string.status_finding_fastest))
      state == ConnectionState.CONNECTING ->
        Triple(SoftIceBlue, ConnectingAmber, stringResource(R.string.status_connecting))
      state == ConnectionState.ERROR ->
        Triple(ErrorSoft, ErrorCrimson, stringResource(R.string.status_error))
      else ->
        Triple(SoftIceBlue, MutedSlate, stringResource(R.string.status_disconnected))
    }

  val activePulse =
    state == ConnectionState.CONNECTED || state == ConnectionState.CONNECTING || isFindingFastest

  Surface(
    shape = RoundedCornerShape(50),
    color = pillBg,
    border = BorderStroke(1.dp, dotColor.copy(alpha = 0.28f)),
    modifier = Modifier.testTag("connection_status_pill"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      PulsingStatusDot(dotColor = dotColor, animate = activePulse)
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = if (state == ConnectionState.ERROR) ErrorCrimson else DeepNavy,
      )
      if (state == ConnectionState.CONNECTED && connectedSinceMillis != null) {
        ConnectionTimerText(connectedSinceMillis = connectedSinceMillis)
      }
    }
  }
}

@Composable
private fun PulsingStatusDot(dotColor: Color, animate: Boolean) {
  if (animate) {
    val infiniteTransition = rememberInfiniteTransition(label = "status_dot")
    val dotScale by
      infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.25f,
        animationSpec =
          infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
          ),
        label = "dot_scale",
      )
    Box(
      modifier =
        Modifier.size(10.dp)
          .graphicsLayer {
            scaleX = dotScale
            scaleY = dotScale
          }
          .clip(CircleShape)
          .background(dotColor)
    )
  } else {
    Box(
      modifier =
        Modifier.size(10.dp)
          .clip(CircleShape)
          .background(dotColor)
    )
  }
}

@Composable
private fun ConnectionTimerText(connectedSinceMillis: Long) {
  var nowMillis by remember(connectedSinceMillis) { mutableLongStateOf(System.currentTimeMillis()) }
  LaunchedEffect(connectedSinceMillis) {
    while (true) {
      nowMillis = System.currentTimeMillis()
      delay(1_000L)
    }
  }
  val elapsedText = formatElapsedTime((nowMillis - connectedSinceMillis).coerceAtLeast(0L))
  Text(
    text = "• $elapsedText",
    style =
      MaterialTheme.typography.labelLarge.copy(
        fontFamily = JetBrainsMonoFamily,
        fontSize = 13.sp,
      ),
    color = ConnectedEmerald,
  )
}

@Composable
private fun AnimatedConnectButton(
  state: ConnectionState,
  enabled: Boolean,
  onClick: () -> Unit,
) {
  val buttonScale by
    animateFloatAsState(
      targetValue =
        when (state) {
          ConnectionState.CONNECTED -> 1.03f
          ConnectionState.CONNECTING -> 0.97f
          else -> 1f
        },
      animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
      label = "button_scale",
    )

  val primaryCoreColor by
    animateColorAsState(
      targetValue =
        when (state) {
          ConnectionState.CONNECTED -> ConnectedEmerald
          ConnectionState.CONNECTING -> AccentBlue
          ConnectionState.ERROR -> ErrorCrimson
          ConnectionState.DISCONNECTED -> PrimaryBlue
        },
      animationSpec = tween(280),
      label = "core_color",
    )
  val secondaryCoreColor by
    animateColorAsState(
      targetValue =
        when (state) {
          ConnectionState.CONNECTED -> Color(0xFF057A55)
          ConnectionState.CONNECTING -> PrimaryBlue
          ConnectionState.ERROR -> Color(0xFFB71C1C)
          ConnectionState.DISCONNECTED -> AccentBlue
        },
      animationSpec = tween(280),
      label = "secondary_core_color",
    )

  val haloColor =
    when (state) {
      ConnectionState.CONNECTED -> ConnectedEmerald
      ConnectionState.CONNECTING -> AccentBlue
      else -> PrimaryBlue
    }

  Box(
    modifier = Modifier.size(188.dp),
    contentAlignment = Alignment.Center,
  ) {
    if (state == ConnectionState.CONNECTED || state == ConnectionState.CONNECTING) {
      PulseHaloRing(haloColor = haloColor)
    } else {
      Box(
        modifier =
          Modifier.size(164.dp)
            .clip(CircleShape)
            .background(SoftIceBlue)
      )
    }

    if (state == ConnectionState.CONNECTING) {
      ConnectingArcSpinner()
    }

    Box(
      modifier =
        Modifier.size(140.dp)
          .graphicsLayer {
            scaleX = buttonScale
            scaleY = buttonScale
          }
          .shadow(
            elevation = if (state == ConnectionState.CONNECTED) 14.dp else 8.dp,
            shape = CircleShape,
            ambientColor = primaryCoreColor,
            spotColor = primaryCoreColor,
          )
          .clip(CircleShape)
          .background(
            brush = Brush.linearGradient(listOf(primaryCoreColor, secondaryCoreColor)),
            alpha = if (enabled) 1f else 0.55f,
          )
          .clickable(
            enabled = enabled,
            role = Role.Button,
            onClick = onClick,
          )
          .testTag("connect_toggle_button"),
      contentAlignment = Alignment.Center,
    ) {
      AnimatedContent(
        targetState = state,
        label = "button_icon_label",
      ) { currentState ->
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          val icon =
            when (currentState) {
              ConnectionState.CONNECTED -> Icons.Rounded.VerifiedUser
              ConnectionState.CONNECTING -> Icons.Rounded.Shield
              else -> Icons.Rounded.PowerSettingsNew
            }
          val labelText =
            when (currentState) {
              ConnectionState.CONNECTED -> stringResource(R.string.action_disconnect)
              ConnectionState.CONNECTING -> stringResource(R.string.action_connecting)
              else -> stringResource(R.string.action_connect)
            }
          Icon(
            imageVector = icon,
            contentDescription = labelText,
            tint = PureWhite,
            modifier = Modifier.size(40.dp),
          )
          Text(
            text = labelText,
            style = MaterialTheme.typography.labelLarge,
            color = PureWhite,
          )
        }
      }
    }
  }
}

@Composable
private fun PulseHaloRing(haloColor: Color) {
  val infiniteTransition = rememberInfiniteTransition(label = "connect_halo")
  val pulseScale by
    infiniteTransition.animateFloat(
      initialValue = 1f,
      targetValue = 1.15f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(1400, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "halo_scale",
    )
  val pulseAlpha by
    infiniteTransition.animateFloat(
      initialValue = 0.35f,
      targetValue = 0.08f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(1400, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "halo_alpha",
    )

  Box(
    modifier =
      Modifier.size(166.dp)
        .graphicsLayer {
          scaleX = pulseScale
          scaleY = pulseScale
          alpha = pulseAlpha
        }
        .clip(CircleShape)
        .background(haloColor)
  )
}

@Composable
private fun ConnectingArcSpinner() {
  val infiniteTransition = rememberInfiniteTransition(label = "connect_spinner")
  val spinnerRotation by
    infiniteTransition.animateFloat(
      initialValue = 0f,
      targetValue = 360f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(1100, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "spinner_rotation",
    )
  Canvas(
    modifier =
      Modifier.size(158.dp).graphicsLayer { rotationZ = spinnerRotation }
  ) {
    drawArc(
      color = AccentBlue,
      startAngle = 0f,
      sweepAngle = 110f,
      useCenter = false,
      style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round),
    )
  }
}

private fun formatElapsedTime(millis: Long): String {
  val totalSeconds = millis / 1000L
  val hours = totalSeconds / 3600L
  val minutes = (totalSeconds % 3600L) / 60L
  val seconds = totalSeconds % 60L
  return if (hours > 0) {
    String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
  } else {
    String.format(Locale.US, "%02d:%02d", minutes, seconds)
  }
}
