package com.hyperkhit.vpn.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsSuggest
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyperkhit.vpn.R
import com.hyperkhit.vpn.model.AppSettings
import com.hyperkhit.vpn.model.DataUsageStats
import com.hyperkhit.vpn.model.DiagnosticCheckItem
import com.hyperkhit.vpn.model.DiagnosticReport
import com.hyperkhit.vpn.model.DiagnosticStatus
import com.hyperkhit.vpn.model.DnsPreset
import com.hyperkhit.vpn.model.ThemeMode
import com.hyperkhit.vpn.ui.theme.HyperKhitTheme
import com.hyperkhit.vpn.ui.theme.JetBrainsMonoFamily
import com.hyperkhit.vpn.ui.theme.PureWhite
import com.hyperkhit.vpn.util.TrafficFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsBottomSheet(
  appSettings: AppSettings,
  dataUsageStats: DataUsageStats,
  onDismiss: () -> Unit,
  onSelectThemeMode: (ThemeMode) -> Unit,
  onToggleAutoReconnect: (Boolean) -> Unit,
  onSaveDnsConfig: (DnsPreset, String, String) -> Boolean,
  onToggleAnimations: (Boolean) -> Unit,
  onToggleHaptics: (Boolean) -> Unit,
  onResetDataUsage: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary

  var customPrimary by remember(appSettings.customPrimaryDns) {
    mutableStateOf(appSettings.customPrimaryDns)
  }
  var customSecondary by remember(appSettings.customSecondaryDns) {
    mutableStateOf(appSettings.customSecondaryDns)
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.background,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxWidth().fillMaxHeight(0.86f).padding(horizontal = 16.dp),
      contentPadding = PaddingValues(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.titleLarge,
            color = colors.textPrimary,
          )
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("close_settings_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "Close",
              tint = colors.textSecondary,
            )
          }
        }
      }

      // Theme Selection
      item {
        SettingsSectionCard(title = stringResource(R.string.settings_appearance)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ThemeMode.entries.forEach { mode ->
              val selected = appSettings.themeMode == mode
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (selected) primaryBlue else colors.softAccentBg,
                modifier =
                  Modifier.weight(1f)
                    .heightIn(min = 46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectThemeMode(mode) }
                    .testTag("theme_option_${mode.name.lowercase()}"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.Center,
                ) {
                  val icon =
                    when (mode) {
                      ThemeMode.LIGHT -> Icons.Rounded.LightMode
                      ThemeMode.DARK -> Icons.Rounded.DarkMode
                      ThemeMode.SYSTEM -> Icons.Rounded.SettingsSuggest
                    }
                  Icon(
                    imageVector = icon,
                    contentDescription = mode.label,
                    tint = if (selected) PureWhite else primaryBlue,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(
                    text = mode.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) PureWhite else colors.textPrimary,
                  )
                }
              }
            }
          }
        }
      }

      // Tunnel & Behavior Toggles
      item {
        SettingsSectionCard(title = stringResource(R.string.settings_connection_behavior)) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingToggleRow(
              icon = Icons.Rounded.Sync,
              title = stringResource(R.string.settings_auto_reconnect),
              subtitle = stringResource(R.string.settings_auto_reconnect_desc),
              checked = appSettings.autoReconnect,
              testTag = "switch_auto_reconnect",
              onCheckedChange = onToggleAutoReconnect,
            )
            SettingToggleRow(
              icon = Icons.Rounded.AutoAwesomeMotion,
              title = stringResource(R.string.settings_animations),
              subtitle = stringResource(R.string.settings_animations_desc),
              checked = appSettings.animationsEnabled,
              testTag = "switch_animations",
              onCheckedChange = onToggleAnimations,
            )
            SettingToggleRow(
              icon = Icons.Rounded.Vibration,
              title = stringResource(R.string.settings_haptics),
              subtitle = stringResource(R.string.settings_haptics_desc),
              checked = appSettings.hapticsEnabled,
              testTag = "switch_haptics",
              onCheckedChange = onToggleHaptics,
            )
          }
        }
      }

      // Custom DNS Settings
      item {
        SettingsSectionCard(title = stringResource(R.string.settings_custom_dns)) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              DnsPreset.entries.forEach { preset ->
                val selected = appSettings.dnsPreset == preset
                Surface(
                  shape = RoundedCornerShape(50),
                  color = if (selected) primaryBlue else colors.softAccentBg,
                  modifier =
                    Modifier.heightIn(min = 38.dp)
                      .clip(RoundedCornerShape(50))
                      .clickable {
                        onSaveDnsConfig(preset, customPrimary, customSecondary)
                      }
                      .testTag("dns_preset_${preset.name.lowercase()}"),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.Dns,
                      contentDescription = null,
                      tint = if (selected) PureWhite else primaryBlue,
                      modifier = Modifier.size(14.dp),
                    )
                    Text(
                      text = preset.label,
                      style = MaterialTheme.typography.labelMedium,
                      color = if (selected) PureWhite else colors.textPrimary,
                    )
                  }
                }
              }
            }

            if (appSettings.dnsPreset == DnsPreset.CUSTOM) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedTextField(
                  value = customPrimary,
                  onValueChange = { customPrimary = it },
                  label = { Text("Primary DNS") },
                  singleLine = true,
                  modifier = Modifier.weight(1f).testTag("custom_dns_primary_input"),
                  colors =
                    OutlinedTextFieldDefaults.colors(
                      focusedBorderColor = primaryBlue,
                      unfocusedBorderColor = colors.borderSubtle,
                    ),
                )
                OutlinedTextField(
                  value = customSecondary,
                  onValueChange = { customSecondary = it },
                  label = { Text("Secondary DNS") },
                  singleLine = true,
                  modifier = Modifier.weight(1f).testTag("custom_dns_secondary_input"),
                  colors =
                    OutlinedTextFieldDefaults.colors(
                      focusedBorderColor = primaryBlue,
                      unfocusedBorderColor = colors.borderSubtle,
                    ),
                )
              }

              Button(
                onClick = { onSaveDnsConfig(DnsPreset.CUSTOM, customPrimary, customSecondary) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("save_custom_dns_button"),
                shape = RoundedCornerShape(12.dp),
              ) {
                Text(text = stringResource(R.string.action_apply_dns))
              }
            } else {
              Text(
                text =
                  "Active Resolvers: ${appSettings.effectiveDnsServers.joinToString(" • ")}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
              )
            }
          }
        }
      }

      // Data Usage Statistics
      item {
        SettingsSectionCard(title = stringResource(R.string.settings_data_usage)) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              UsageMetricTile(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.traffic_upload_label),
                value = TrafficFormatter.formatBytes(dataUsageStats.totalUploadBytes),
              )
              UsageMetricTile(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.traffic_download_label),
                value = TrafficFormatter.formatBytes(dataUsageStats.totalDownloadBytes),
              )
              UsageMetricTile(
                modifier = Modifier.weight(1f),
                label = "Sessions",
                value = "${dataUsageStats.sessionsCount}",
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text =
                  "Combined: ${TrafficFormatter.formatBytes(dataUsageStats.combinedBytes)}",
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary,
              )
              TextButton(
                onClick = onResetDataUsage,
                modifier = Modifier.heightIn(min = 48.dp).testTag("reset_usage_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.DeleteSweep,
                  contentDescription = null,
                  tint = colors.danger,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = stringResource(R.string.action_reset_stats),
                  color = colors.danger,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SettingsSectionCard(
  title: String,
  content: @Composable () -> Unit,
) {
  val colors = HyperKhitTheme.colors
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = colors.cardSurface),
    border = BorderStroke(1.dp, colors.borderSubtle),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = colors.textPrimary,
      )
      content()
    }
  }
}

@Composable
private fun SettingToggleRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
  checked: Boolean,
  testTag: String,
  onCheckedChange: (Boolean) -> Unit,
) {
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary

  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .clickable { onCheckedChange(!checked) }
        .padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Box(
      modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(colors.softAccentBg),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = primaryBlue,
        modifier = Modifier.size(18.dp),
      )
    }
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = colors.textPrimary,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = colors.textSecondary,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
      colors = SwitchDefaults.colors(checkedTrackColor = primaryBlue),
    )
  }
}

@Composable
private fun UsageMetricTile(
  modifier: Modifier = Modifier,
  label: String,
  value: String,
) {
  val colors = HyperKhitTheme.colors
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(12.dp),
    color = colors.softAccentBg,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      Text(
        text = value,
        style =
          MaterialTheme.typography.labelLarge.copy(
            fontFamily = JetBrainsMonoFamily,
            fontFeatureSettings = "tnum",
            fontSize = 13.sp,
          ),
        color = colors.textPrimary,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
        color = colors.textSecondary,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsBottomSheet(
  report: DiagnosticReport,
  onDismiss: () -> Unit,
  onRunDiagnostics: () -> Unit,
  onCopiedReport: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary
  val clipboardManager = LocalClipboardManager.current

  LaunchedEffect(Unit) {
    if (report.items.isEmpty() && !report.isRunning) {
      onRunDiagnostics()
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.background,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().fillMaxHeight(0.82f).padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = stringResource(R.string.diagnostics_title),
          style = MaterialTheme.typography.titleLarge,
          color = colors.textPrimary,
        )
        IconButton(
          onClick = onDismiss,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("close_diagnostics_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "Close",
            tint = colors.textSecondary,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = onRunDiagnostics,
          enabled = !report.isRunning,
          modifier =
            Modifier.weight(1f).heightIn(min = 48.dp).testTag("run_diagnostics_button"),
          shape = RoundedCornerShape(14.dp),
        ) {
          if (report.isRunning) {
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              strokeWidth = 2.dp,
              color = PureWhite,
            )
          } else {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
          }
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text =
              if (report.isRunning) stringResource(R.string.diagnostics_running)
              else stringResource(R.string.action_run_diagnostics),
          )
        }

        if (report.sanitizedTextSummary.isNotBlank()) {
          FilledTonalButton(
            onClick = {
              clipboardManager.setText(AnnotatedString(report.sanitizedTextSummary))
              onCopiedReport()
            },
            modifier =
              Modifier.heightIn(min = 48.dp).testTag("copy_diagnostics_button"),
            shape = RoundedCornerShape(14.dp),
            colors =
              ButtonDefaults.filledTonalButtonColors(
                containerColor = colors.softAccentBg,
                contentColor = primaryBlue,
              ),
          ) {
            Icon(
              imageVector = Icons.Rounded.ContentCopy,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.action_copy))
          }
        }
      }

      LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        items(items = report.items, key = { it.id }) { item ->
          DiagnosticCheckCard(item = item)
        }
      }
    }
  }
}

@Composable
private fun DiagnosticCheckCard(item: DiagnosticCheckItem) {
  val colors = HyperKhitTheme.colors
  val (icon, tint, bg) =
    when (item.status) {
      DiagnosticStatus.PASS -> Triple(Icons.Rounded.CheckCircle, colors.connected, colors.connectedSoft)
      DiagnosticStatus.WARN -> Triple(Icons.Rounded.WarningAmber, colors.warning, colors.warningSoft)
      DiagnosticStatus.FAIL -> Triple(Icons.Rounded.Error, colors.danger, colors.dangerSoft)
      DiagnosticStatus.CHECKING ->
        Triple(Icons.Rounded.Refresh, MaterialTheme.colorScheme.primary, colors.softAccentBg)
    }

  Card(
    modifier = Modifier.fillMaxWidth().testTag("diagnostic_item_${item.id}"),
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = colors.cardSurface),
    border = BorderStroke(1.dp, colors.borderSubtle),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(bg),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = item.status.name,
          tint = tint,
          modifier = Modifier.size(20.dp),
        )
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = item.title,
          style = MaterialTheme.typography.titleSmall,
          color = colors.textPrimary,
        )
        Text(
          text = item.detail,
          style = MaterialTheme.typography.bodySmall,
          color = colors.textSecondary,
        )
      }
      if (item.latencyMs != null) {
        Surface(shape = RoundedCornerShape(8.dp), color = bg) {
          Text(
            text = "${item.latencyMs} ms",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = tint,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }
    }
  }
}
