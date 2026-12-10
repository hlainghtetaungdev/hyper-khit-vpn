package com.hyperkhit.vpn.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hyperkhit.vpn.R
import com.hyperkhit.vpn.model.ConnectionState
import com.hyperkhit.vpn.model.PingStatus
import com.hyperkhit.vpn.model.TrafficSample
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.ui.MainUiState
import com.hyperkhit.vpn.ui.theme.AppLocaleStrings
import com.hyperkhit.vpn.ui.theme.HyperKhitTheme
import com.hyperkhit.vpn.ui.theme.JetBrainsMonoFamily
import com.hyperkhit.vpn.util.TrafficFormatter
import com.hyperkhit.vpn.vpn.TrafficStats
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

@Composable
fun HomeTabScreen(
  uiState: MainUiState,
  trafficStatsFlow: StateFlow<TrafficStats>,
  trafficHistoryFlow: StateFlow<List<TrafficSample>>,
  onOpenPromoDialog: () -> Unit,
  onToggleConnection: () -> Unit,
  onOpenServersTab: () -> Unit,
  onRefreshIpCheck: () -> Unit,
  onToggleSmartConnect: (Boolean) -> Unit,
) {
  val strings = AppLocaleStrings.current
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary
  val haptic = LocalHapticFeedback.current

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

  val activeOrSelectedProfile =
    uiState.profiles.firstOrNull { it.id == uiState.activeProfileId } ?: uiState.selectedProfile
  val activePing =
    activeOrSelectedProfile?.let { uiState.pingMap[it.id] ?: PingStatus.Idle } ?: PingStatus.Idle

  Box(modifier = Modifier.fillMaxSize()) {
    DottedGlobeHeroBackdrop(
      isDark = colors.isDark,
      accentColor =
        when (effectiveState) {
          ConnectionState.CONNECTED -> colors.connected
          else -> primaryBlue
        },
      modifier = Modifier.fillMaxWidth().height(370.dp),
    )

    Column(
      modifier =
        Modifier.fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 18.dp, vertical = 12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Top Brand Header + Notification Bell
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Image(
            painter = painterResource(id = R.drawable.ic_hyper_khit_logo_custom),
            contentDescription = "Hyper Khit VPN",
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)),
          )
          Column {
            Text(
              text = "HYPER KHIT",
              style =
                MaterialTheme.typography.titleLarge.copy(
                  fontWeight = FontWeight.ExtraBold,
                  letterSpacing = 0.6.sp,
                ),
              color = colors.textPrimary,
            )
            Text(
              text = strings.brandSubtitle,
              style =
                MaterialTheme.typography.labelSmall.copy(
                  fontWeight = FontWeight.Bold,
                  letterSpacing = 1.2.sp,
                  fontSize = 10.sp,
                ),
              color = primaryBlue,
            )
          }
        }

        IconButton(
          onClick = onOpenPromoDialog,
          modifier =
            Modifier.minimumInteractiveComponentSize().testTag("top_shop_promo_button"),
        ) {
          Box {
            Icon(
              imageVector = Icons.Outlined.Notifications,
              contentDescription = "Notices",
              tint = colors.textPrimary,
              modifier = Modifier.size(25.dp),
            )
            Box(
              modifier =
                Modifier.size(8.dp)
                  .align(Alignment.TopEnd)
                  .clip(CircleShape)
                  .background(colors.danger)
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(2.dp))

      // Connection Status Headline ("Your connection is / Unprotected" or "Protected")
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.testTag("connection_status_pill"),
      ) {
        Text(
          text = strings.yourConnectionIs,
          style = MaterialTheme.typography.bodyLarge,
          color = colors.textSecondary,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          val (statusTitle, statusColor) =
            when {
              effectiveState == ConnectionState.CONNECTED ->
                strings.statusProtected to colors.connected
              effectiveState == ConnectionState.DISCONNECTING ->
                strings.statusDisconnecting to colors.warning
              uiState.isFindingFastest ->
                strings.statusFindingFastest to primaryBlue
              effectiveState == ConnectionState.CONNECTING ->
                strings.statusConnecting to primaryBlue
              effectiveState == ConnectionState.ERROR ->
                strings.statusError to colors.danger
              else -> strings.statusUnprotected to colors.danger
            }

          Text(
            text = statusTitle,
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = statusColor,
          )
          if (
            effectiveState == ConnectionState.CONNECTED && uiState.connectedSinceMillis != null
          ) {
            HomeSessionTimerBadge(connectedSinceMillis = uiState.connectedSinceMillis)
          }
        }
      }

      // Main Circular Connect / Disconnect Button
      AnimatedConnectButton(
        state = effectiveState,
        enabled = effectiveState != ConnectionState.DISCONNECTING,
        animationsEnabled = uiState.appSettings.animationsEnabled,
        hapticsEnabled = uiState.appSettings.hapticsEnabled,
        onClick = onToggleConnection,
      )

      Text(
        text =
          when {
            effectiveState == ConnectionState.CONNECTED -> strings.tapToDisconnect
            uiState.isFindingFastest -> strings.statusFindingFastest
            uiState.isSyncing -> "Updating servers…"
            else -> strings.tapToConnect
          },
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
        color = colors.textSecondary,
        textAlign = TextAlign.Center,
      )

      // Selected Server Card (navigates to Servers tab)
      SelectedServerCompactCard(
        label = strings.selectedServer,
        profile = activeOrSelectedProfile,
        pingStatus = activePing,
        isConnected = effectiveState == ConnectionState.CONNECTED,
        isSyncing = uiState.isSyncing,
        onClick = onOpenServersTab,
      )

      // Live IP & Country Checker appears cleanly when tunnel is active
      AnimatedVisibility(
        visible = effectiveState == ConnectionState.CONNECTED,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
      ) {
        IpCheckerHeroCard(
          ipCheckState = uiState.ipCheckState,
          onRefresh = onRefreshIpCheck,
        )
      }

      // 2-Column Download & Upload Speed Cards with Real-Time Sparklines
      HomeDownloadUploadGrid(
        downloadLabel = strings.downloadLabel,
        uploadLabel = strings.uploadLabel,
        trafficStatsFlow = trafficStatsFlow,
        trafficHistoryFlow = trafficHistoryFlow,
      )

      // Smart Connect Card
      Surface(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable {
              if (uiState.appSettings.hapticsEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              }
              onToggleSmartConnect(!uiState.appSettings.smartConnectEnabled)
            }
            .testTag("smart_connect_card"),
        shape = RoundedCornerShape(20.dp),
        color = colors.cardSurface,
        border = BorderStroke(1.dp, colors.borderSubtle),
        shadowElevation = if (colors.isDark) 0.dp else 1.dp,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Box(
            modifier =
              Modifier.size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.softAccentBg),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.Bolt,
              contentDescription = null,
              tint = primaryBlue,
              modifier = Modifier.size(22.dp),
            )
          }

          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = strings.smartConnectTitle,
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              color = colors.textPrimary,
            )
            Text(
              text = strings.smartConnectSubtitle,
              style = MaterialTheme.typography.bodySmall,
              color = colors.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Switch(
            checked = uiState.appSettings.smartConnectEnabled,
            onCheckedChange = { enabled ->
              if (uiState.appSettings.hapticsEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              }
              onToggleSmartConnect(enabled)
            },
            modifier = Modifier.testTag("smart_connect_switch"),
            colors = SwitchDefaults.colors(checkedTrackColor = primaryBlue),
          )
        }
      }

      Spacer(modifier = Modifier.height(6.dp))
    }
  }
}

@Composable
private fun HomeSessionTimerBadge(connectedSinceMillis: Long) {
  val colors = HyperKhitTheme.colors
  var nowMillis by remember(connectedSinceMillis) { mutableLongStateOf(System.currentTimeMillis()) }
  LaunchedEffect(connectedSinceMillis) {
    while (true) {
      nowMillis = System.currentTimeMillis()
      delay(1_000L)
    }
  }
  val totalSec = ((nowMillis - connectedSinceMillis).coerceAtLeast(0L)) / 1000L
  val hrs = totalSec / 3600L
  val mins = (totalSec % 3600L) / 60L
  val secs = totalSec % 60L
  val text =
    if (hrs > 0) String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
    else String.format(Locale.US, "%02d:%02d", mins, secs)

  Surface(
    shape = RoundedCornerShape(50),
    color = colors.connectedSoft,
  ) {
    Text(
      text = text,
      style =
        MaterialTheme.typography.labelSmall.copy(
          fontFamily = JetBrainsMonoFamily,
          fontFeatureSettings = "tnum",
          fontWeight = FontWeight.Bold,
        ),
      color = colors.connected,
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
    )
  }
}

@Composable
private fun SelectedServerCompactCard(
  label: String,
  profile: VpnProfile?,
  pingStatus: PingStatus,
  isConnected: Boolean,
  isSyncing: Boolean,
  onClick: () -> Unit,
) {
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary

  Card(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 68.dp)
        .clip(RoundedCornerShape(20.dp))
        .clickable(onClick = onClick)
        .testTag("selected_server_selector_bar"),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = colors.cardSurface),
    border =
      BorderStroke(
        width = if (isConnected) 1.5.dp else 1.dp,
        color = if (isConnected) colors.connected else colors.borderSubtle,
      ),
    elevation = CardDefaults.cardElevation(defaultElevation = if (colors.isDark) 0.dp else 1.5.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier.size(44.dp)
            .clip(CircleShape)
            .background(if (isConnected) colors.connectedSoft else colors.softAccentBg),
        contentAlignment = Alignment.Center,
      ) {
        if (profile?.isMec == true) {
          Icon(
            imageVector = Icons.Rounded.CellTower,
            contentDescription = "MEC",
            tint = if (isConnected) colors.connected else primaryBlue,
            modifier = Modifier.size(22.dp),
          )
        } else {
          Text(text = profile?.locationFlag ?: "🌐", fontSize = 23.sp)
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = if (profile?.isMec == true) "$label • MEC" else label,
          style = MaterialTheme.typography.bodySmall,
          color = colors.textSecondary,
        )
        Text(
          text =
            when {
              profile != null -> profile.name
              isSyncing -> "Updating server list…"
              else -> "Auto-select fastest node"
            },
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = colors.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (profile != null) {
        PingBadge(status = pingStatus)
      }

      Icon(
        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = label,
        tint = primaryBlue,
        modifier = Modifier.size(22.dp),
      )
    }
  }
}

@Composable
private fun HomeDownloadUploadGrid(
  downloadLabel: String,
  uploadLabel: String,
  trafficStatsFlow: StateFlow<TrafficStats>,
  trafficHistoryFlow: StateFlow<List<TrafficSample>>,
) {
  val trafficStats by trafficStatsFlow.collectAsStateWithLifecycle()
  val history by trafficHistoryFlow.collectAsStateWithLifecycle()
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary

  val peakDownload =
    remember(history) { history.maxOfOrNull { it.downloadBytesPerSec }?.coerceAtLeast(1024L) ?: 1024L }
  val peakUpload =
    remember(history) { history.maxOfOrNull { it.uploadBytesPerSec }?.coerceAtLeast(1024L) ?: 1024L }

  Row(
    modifier = Modifier.fillMaxWidth().testTag("live_traffic_meter"),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    SpeedSparklineCard(
      modifier = Modifier.weight(1f),
      title = downloadLabel,
      icon = Icons.Rounded.ArrowDownward,
      accentColor = colors.connected,
      speedText = TrafficFormatter.formatSpeed(trafficStats.downloadSpeedBytesPerSec),
      totalText = TrafficFormatter.formatBytes(trafficStats.totalDownloadBytes),
      values = remember(history) { history.map { it.downloadBytesPerSec } },
      peakValue = peakDownload,
    )
    SpeedSparklineCard(
      modifier = Modifier.weight(1f),
      title = uploadLabel,
      icon = Icons.Rounded.ArrowUpward,
      accentColor = primaryBlue,
      speedText = TrafficFormatter.formatSpeed(trafficStats.uploadSpeedBytesPerSec),
      totalText = TrafficFormatter.formatBytes(trafficStats.totalUploadBytes),
      values = remember(history) { history.map { it.uploadBytesPerSec } },
      peakValue = peakUpload,
    )
  }
}

@Composable
private fun SpeedSparklineCard(
  modifier: Modifier = Modifier,
  title: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  accentColor: Color,
  speedText: String,
  totalText: String,
  values: List<Long>,
  peakValue: Long,
) {
  val colors = HyperKhitTheme.colors
  val linePath = remember { Path() }
  val fillPath = remember { Path() }

  Card(
    modifier = modifier,
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = colors.cardSurface),
    border = BorderStroke(1.dp, colors.borderSubtle),
    elevation = CardDefaults.cardElevation(defaultElevation = if (colors.isDark) 0.dp else 1.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = icon,
            contentDescription = title,
            tint = accentColor,
            modifier = Modifier.size(15.dp),
          )
          Text(
            text = title,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = colors.textSecondary,
          )
        }
        Text(
          text = totalText,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
          color = colors.textSecondary,
        )
      }

      Text(
        text = speedText,
        style =
          MaterialTheme.typography.titleMedium.copy(
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = "tnum",
          ),
        color = colors.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      Canvas(modifier = Modifier.fillMaxWidth().height(26.dp)) {
        val w = size.width
        val h = size.height
        if (values.size < 2) {
          drawLine(
            color = accentColor.copy(alpha = 0.45f),
            start = Offset(0f, h - 2.dp.toPx()),
            end = Offset(w, h - 2.dp.toPx()),
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round,
          )
          return@Canvas
        }

        linePath.reset()
        fillPath.reset()
        val maxIdx = (values.size - 1).coerceAtLeast(1)
        val scale = peakValue.toFloat().coerceAtLeast(1024f)
        val usableH = (h - 4.dp.toPx()).coerceAtLeast(4f)

        values.forEachIndexed { idx, v ->
          val x = (idx.toFloat() / maxIdx) * w
          val y = h - ((v.toFloat() / scale).coerceIn(0f, 1f) * usableH) - 2.dp.toPx()
          if (idx == 0) {
            linePath.moveTo(x, y)
            fillPath.moveTo(x, h)
            fillPath.lineTo(x, y)
          } else {
            linePath.lineTo(x, y)
            fillPath.lineTo(x, y)
          }
          if (idx == values.lastIndex) {
            fillPath.lineTo(x, h)
            fillPath.close()
          }
        }

        drawPath(
          path = fillPath,
          brush =
            Brush.verticalGradient(
              colors = listOf(accentColor.copy(alpha = 0.25f), Color.Transparent)
            ),
        )
        drawPath(
          path = linePath,
          color = accentColor,
          style =
            Stroke(
              width = 1.8.dp.toPx(),
              cap = StrokeCap.Round,
              join = StrokeJoin.Round,
            ),
        )
      }
    }
  }
}

@Composable
private fun DottedGlobeHeroBackdrop(
  isDark: Boolean,
  accentColor: Color,
  modifier: Modifier = Modifier,
) {
  // Precompute normalized dotted globe coordinates once so draw calls allocate zero objects
  val globeDots =
    remember {
      buildList {
        val rings = 10
        for (lat in -rings..rings) {
          val latAngle = (lat.toDouble() / (rings + 1)) * (Math.PI / 2.0)
          val radiusAtLat = cos(latAngle)
          val y = 0.5 + 0.44 * sin(latAngle)
          val dotsInRow = (radiusAtLat * 24).toInt().coerceAtLeast(4)
          for (i in 0 until dotsInRow) {
            val lon = (i.toDouble() / dotsInRow) * Math.PI - Math.PI / 2.0
            // Slight organic continent clustering mask for realistic world-dot texture
            val waveMask = sin(lon * 2.7 + lat * 0.9) + cos(lon * 1.4 - lat * 0.6)
            if (waveMask > -0.45) {
              val x = 0.5 + 0.44 * radiusAtLat * sin(lon)
              add(Offset(x.toFloat(), y.toFloat()))
            }
          }
        }
      }
    }

  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val globeSize = minOf(w * 0.88f, h * 0.92f)
    val left = (w - globeSize) / 2f
    val top = h * 0.08f
    val dotAlpha = if (isDark) 0.20f else 0.17f

    drawCircle(
      brush =
        Brush.radialGradient(
          colors = listOf(accentColor.copy(alpha = if (isDark) 0.14f else 0.11f), Color.Transparent),
          center = Offset(w / 2f, top + globeSize * 0.52f),
          radius = globeSize * 0.55f,
        ),
      radius = globeSize * 0.55f,
      center = Offset(w / 2f, top + globeSize * 0.52f),
    )

    val dotRadius = 2.1.dp.toPx()
    globeDots.forEach { norm ->
      drawCircle(
        color = accentColor.copy(alpha = dotAlpha),
        radius = dotRadius,
        center = Offset(left + norm.x * globeSize, top + norm.y * globeSize),
      )
    }
  }
}
