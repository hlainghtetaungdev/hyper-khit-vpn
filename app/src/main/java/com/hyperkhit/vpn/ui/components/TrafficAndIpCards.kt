package com.hyperkhit.vpn.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hyperkhit.vpn.R
import com.hyperkhit.vpn.model.DataUsageStats
import com.hyperkhit.vpn.model.PingStatus
import com.hyperkhit.vpn.model.TrafficSample
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.network.IpCheckState
import com.hyperkhit.vpn.ui.theme.HyperKhitTheme
import com.hyperkhit.vpn.ui.theme.JetBrainsMonoFamily
import com.hyperkhit.vpn.util.TrafficFormatter
import com.hyperkhit.vpn.vpn.TrafficStats
import kotlinx.coroutines.flow.StateFlow

@Composable
fun ActiveKeySelectorBox(
  profile: VpnProfile,
  pingStatus: PingStatus,
  isFavorite: Boolean,
  onClick: () -> Unit,
) {
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary

  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 66.dp)
        .clip(RoundedCornerShape(18.dp))
        .clickable(onClick = onClick)
        .testTag("selected_server_selector_bar"),
    shape = RoundedCornerShape(18.dp),
    color = colors.cardElevated,
    border = BorderStroke(1.2.dp, colors.borderSubtle),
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
            .background(colors.connectedSoft),
        contentAlignment = Alignment.Center,
      ) {
        Text(text = profile.locationFlag, fontSize = 23.sp)
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = profile.name,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          if (isFavorite) {
            Icon(
              imageVector = Icons.Rounded.Star,
              contentDescription = stringResource(R.string.label_favorite),
              tint = colors.favoriteGold,
              modifier = Modifier.size(16.dp),
            )
          }
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          PingBadge(status = pingStatus)
          Text(
            text = profile.countryName,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Icon(
        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = stringResource(R.string.server_sheet_title),
        tint = primaryBlue,
        modifier = Modifier.size(24.dp),
      )
    }
  }
}

@Composable
fun LiveTrafficMeter(trafficStatsFlow: StateFlow<TrafficStats>) {
  val trafficStats by trafficStatsFlow.collectAsStateWithLifecycle()
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary

  Row(
    modifier = Modifier.fillMaxWidth().testTag("live_traffic_meter"),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    TrafficStatCard(
      modifier = Modifier.weight(1f),
      icon = Icons.Rounded.ArrowUpward,
      iconTint = primaryBlue,
      iconBg = colors.softAccentBg,
      label = stringResource(R.string.traffic_upload_label),
      speedText = TrafficFormatter.formatSpeed(trafficStats.uploadSpeedBytesPerSec),
      totalText =
        "${stringResource(R.string.traffic_used_prefix)} ${TrafficFormatter.formatBytes(trafficStats.totalUploadBytes)}",
    )
    TrafficStatCard(
      modifier = Modifier.weight(1f),
      icon = Icons.Rounded.ArrowDownward,
      iconTint = colors.connected,
      iconBg = colors.connectedSoft,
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
  val colors = HyperKhitTheme.colors

  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(16.dp),
    color = colors.cardElevated,
    border = BorderStroke(1.dp, colors.borderSubtle),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier = Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(iconBg),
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
              fontFeatureSettings = "tnum",
            ),
          color = colors.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = totalText,
          style =
            MaterialTheme.typography.labelSmall.copy(
              fontFamily = JetBrainsMonoFamily,
              fontSize = 10.5.sp,
              fontFeatureSettings = "tnum",
            ),
          color = colors.textSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
fun TrafficSparklineGraphCard(trafficHistoryFlow: StateFlow<List<TrafficSample>>) {
  val samples by trafficHistoryFlow.collectAsStateWithLifecycle()
  val colors = HyperKhitTheme.colors
  val uploadColor = MaterialTheme.colorScheme.primary
  val downloadColor = colors.connected

  val peakBps =
    remember(samples) {
      samples.maxOfOrNull { maxOf(it.downloadBytesPerSec, it.uploadBytesPerSec) }
        ?.coerceAtLeast(1024L) ?: 1024L
    }

  val downloadPath = remember { Path() }
  val downloadFillPath = remember { Path() }
  val uploadPath = remember { Path() }

  Surface(
    modifier = Modifier.fillMaxWidth().testTag("traffic_graph_card"),
    shape = RoundedCornerShape(16.dp),
    color = colors.cardElevated,
    border = BorderStroke(1.dp, colors.borderSubtle),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.ShowChart,
            contentDescription = null,
            tint = uploadColor,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = stringResource(R.string.traffic_graph_title),
            style = MaterialTheme.typography.labelMedium,
            color = colors.textPrimary,
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          LegendDot(color = downloadColor, label = "↓")
          LegendDot(color = uploadColor, label = "↑")
          Text(
            text = "Peak ${TrafficFormatter.formatSpeed(peakBps)}",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = colors.textSecondary,
          )
        }
      }

      if (samples.size < 2) {
        Box(
          modifier = Modifier.fillMaxWidth().height(56.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = stringResource(R.string.traffic_graph_waiting),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
          )
        }
      } else {
        Canvas(
          modifier = Modifier.fillMaxWidth().height(64.dp)
        ) {
          val w = size.width
          val h = size.height
          val gridColor = colors.borderSubtle.copy(alpha = 0.7f)
          val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

          drawLine(
            color = gridColor,
            start = Offset(0f, h * 0.5f),
            end = Offset(w, h * 0.5f),
            strokeWidth = 1.dp.toPx(),
            pathEffect = dash,
          )
          drawLine(
            color = gridColor,
            start = Offset(0f, h - 1.dp.toPx()),
            end = Offset(w, h - 1.dp.toPx()),
            strokeWidth = 1.dp.toPx(),
          )

          downloadPath.reset()
          downloadFillPath.reset()
          uploadPath.reset()

          val maxIndex = (samples.size - 1).coerceAtLeast(1)
          val scaleMax = peakBps.toFloat().coerceAtLeast(1024f)
          val usableHeight = (h - 6.dp.toPx()).coerceAtLeast(4f)

          samples.forEachIndexed { idx, sample ->
            val x = (idx.toFloat() / maxIndex) * w
            val downY = h - ((sample.downloadBytesPerSec.toFloat() / scaleMax).coerceIn(0f, 1f) * usableHeight) - 2.dp.toPx()
            val upY = h - ((sample.uploadBytesPerSec.toFloat() / scaleMax).coerceIn(0f, 1f) * usableHeight) - 2.dp.toPx()

            if (idx == 0) {
              downloadPath.moveTo(x, downY)
              downloadFillPath.moveTo(x, h)
              downloadFillPath.lineTo(x, downY)
              uploadPath.moveTo(x, upY)
            } else {
              downloadPath.lineTo(x, downY)
              downloadFillPath.lineTo(x, downY)
              uploadPath.lineTo(x, upY)
            }
            if (idx == samples.lastIndex) {
              downloadFillPath.lineTo(x, h)
              downloadFillPath.close()
            }
          }

          drawPath(
            path = downloadFillPath,
            brush =
              Brush.verticalGradient(
                colors = listOf(downloadColor.copy(alpha = 0.25f), Color.Transparent)
              ),
          )
          drawPath(
            path = downloadPath,
            color = downloadColor,
            style =
              Stroke(
                width = 2.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
              ),
          )
          drawPath(
            path = uploadPath,
            color = uploadColor,
            style =
              Stroke(
                width = 1.6.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
              ),
          )
        }
      }
    }
  }
}

@Composable
private fun LegendDot(color: Color, label: String) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(3.dp),
  ) {
    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(color))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
      color = HyperKhitTheme.colors.textSecondary,
    )
  }
}

@Composable
fun IpCheckerHeroCard(
  ipCheckState: IpCheckState,
  onRefresh: () -> Unit,
) {
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary

  Surface(
    modifier = Modifier.fillMaxWidth().testTag("ip_checker_card"),
    shape = RoundedCornerShape(16.dp),
    color = colors.cardElevated,
    border = BorderStroke(1.dp, colors.borderSubtle),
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
            .background(colors.softAccentBg),
        contentAlignment = Alignment.Center,
      ) {
        when (ipCheckState) {
          is IpCheckState.Success -> Text(text = ipCheckState.result.countryFlag, fontSize = 18.sp)
          IpCheckState.Checking ->
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              strokeWidth = 2.dp,
              color = primaryBlue,
            )
          else ->
            Icon(
              imageVector = Icons.Rounded.Public,
              contentDescription = null,
              tint = primaryBlue,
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
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (ipCheckState.result.rttMs != null) {
                PingBadge(status = PingStatus.Success(ipCheckState.result.rttMs))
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
              color = colors.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          IpCheckState.Checking -> {
            Text(
              text = stringResource(R.string.ip_checker_title),
              style = MaterialTheme.typography.labelLarge,
              color = colors.textPrimary,
            )
            Text(
              text = stringResource(R.string.ip_checker_checking),
              style = MaterialTheme.typography.bodySmall,
              color = colors.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          is IpCheckState.Error,
          IpCheckState.Idle -> {
            Text(
              text = stringResource(R.string.ip_checker_title),
              style = MaterialTheme.typography.labelLarge,
              color = colors.textPrimary,
            )
            Text(
              text = stringResource(R.string.ip_checker_retry),
              style = MaterialTheme.typography.bodySmall,
              color = colors.textSecondary,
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
          tint = primaryBlue,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

@Composable
fun QuickStatsAndDnsSummaryBar(
  serverCount: Int,
  dnsLabel: String,
  usageStats: DataUsageStats,
  onOpenSettings: () -> Unit,
  onOpenDiagnostics: () -> Unit,
) {
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary

  Surface(
    modifier = Modifier.fillMaxWidth().testTag("quick_summary_bar"),
    shape = RoundedCornerShape(18.dp),
    color = colors.cardSurface,
    border = BorderStroke(1.dp, colors.borderSubtle),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = "$serverCount ${stringResource(R.string.summary_nodes_ready)} • DNS: $dnsLabel",
          style = MaterialTheme.typography.labelLarge,
          color = colors.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text =
            "${stringResource(R.string.summary_total_protected)}: ${TrafficFormatter.formatBytes(usageStats.combinedBytes)} (${usageStats.sessionsCount} sessions)",
          style = MaterialTheme.typography.bodySmall,
          color = colors.textSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = colors.softAccentBg,
          modifier =
            Modifier.heightIn(min = 40.dp)
              .clip(RoundedCornerShape(10.dp))
              .clickable(onClick = onOpenDiagnostics)
              .testTag("summary_diagnostics_chip"),
        ) {
          Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = stringResource(R.string.action_diagnose),
              style = MaterialTheme.typography.labelMedium,
              color = primaryBlue,
            )
          }
        }
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = colors.softAccentBg,
          modifier =
            Modifier.heightIn(min = 40.dp)
              .clip(RoundedCornerShape(10.dp))
              .clickable(onClick = onOpenSettings)
              .testTag("summary_settings_chip"),
        ) {
          Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = stringResource(R.string.action_settings),
              style = MaterialTheme.typography.labelMedium,
              color = primaryBlue,
            )
          }
        }
      }
    }
  }
}
