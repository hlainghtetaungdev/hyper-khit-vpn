package com.hyperkhit.vpn.ui.components

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SettingsSuggest
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyperkhit.vpn.BuildConfig
import com.hyperkhit.vpn.R
import com.hyperkhit.vpn.model.AppLanguage
import com.hyperkhit.vpn.model.AppSettings
import com.hyperkhit.vpn.model.DataUsageStats
import com.hyperkhit.vpn.model.DnsPreset
import com.hyperkhit.vpn.model.InstalledAppInfo
import com.hyperkhit.vpn.model.ThemeMode
import com.hyperkhit.vpn.ui.theme.AppLocaleStrings
import com.hyperkhit.vpn.ui.theme.HyperKhitTheme
import com.hyperkhit.vpn.ui.theme.JetBrainsMonoFamily
import com.hyperkhit.vpn.ui.theme.PureWhite
import com.hyperkhit.vpn.util.TrafficFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionSettingsSheet(
  appSettings: AppSettings,
  onDismiss: () -> Unit,
  onToggleAutoReconnect: (Boolean) -> Unit,
  onToggleAnimations: (Boolean) -> Unit,
  onToggleHaptics: (Boolean) -> Unit,
  onOpenDiagnostics: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary
  val strings = AppLocaleStrings.current

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.background,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      SheetHeaderRow(
        title = strings.connectionSettings,
        closeTag = "close_connection_settings_button",
        onDismiss = onDismiss,
      )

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
          SheetToggleItem(
            icon = Icons.Rounded.Sync,
            title = stringResource(R.string.settings_auto_reconnect),
            subtitle = stringResource(R.string.settings_auto_reconnect_desc),
            checked = appSettings.autoReconnect,
            testTag = "switch_auto_reconnect",
            onCheckedChange = onToggleAutoReconnect,
          )
          SheetToggleItem(
            icon = Icons.Rounded.AutoAwesomeMotion,
            title = stringResource(R.string.settings_animations),
            subtitle = stringResource(R.string.settings_animations_desc),
            checked = appSettings.animationsEnabled,
            testTag = "switch_animations",
            onCheckedChange = onToggleAnimations,
          )
          SheetToggleItem(
            icon = Icons.Rounded.Vibration,
            title = stringResource(R.string.settings_haptics),
            subtitle = stringResource(R.string.settings_haptics_desc),
            checked = appSettings.hapticsEnabled,
            testTag = "switch_haptics",
            onCheckedChange = onToggleHaptics,
          )
        }
      }

      FilledTonalButton(
        onClick = {
          onDismiss()
          onOpenDiagnostics()
        },
        modifier =
          Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("open_diagnostics_button"),
        shape = RoundedCornerShape(16.dp),
        colors =
          ButtonDefaults.filledTonalButtonColors(
            containerColor = colors.softAccentBg,
            contentColor = primaryBlue,
          ),
      ) {
        Icon(
          imageVector = Icons.Rounded.MonitorHeart,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = stringResource(R.string.diagnostics_title),
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        )
      }

      Spacer(modifier = Modifier.size(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DnsSelectorSheet(
  appSettings: AppSettings,
  onDismiss: () -> Unit,
  onSaveDnsConfig: (DnsPreset, String, String) -> Boolean,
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
      modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
      contentPadding = PaddingValues(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      item {
        SheetHeaderRow(
          title = stringResource(R.string.settings_custom_dns),
          closeTag = "close_dns_sheet_button",
          onDismiss = onDismiss,
        )
      }

      items(items = DnsPreset.entries, key = { it.name }) { preset ->
        val selected = appSettings.dnsPreset == preset
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = if (selected) colors.softAccentBg else colors.cardSurface,
          border =
            BorderStroke(
              width = if (selected) 1.5.dp else 1.dp,
              color = if (selected) primaryBlue else colors.borderSubtle,
            ),
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(16.dp))
              .clickable {
                onSaveDnsConfig(preset, customPrimary, customSecondary)
                if (preset != DnsPreset.CUSTOM) {
                  onDismiss()
                }
              }
              .testTag("dns_preset_${preset.name.lowercase()}"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Dns,
              contentDescription = null,
              tint = if (selected) primaryBlue else colors.textSecondary,
              modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = preset.label,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
              )
              Text(
                text =
                  if (preset == DnsPreset.CUSTOM) "Specify custom IPv4 resolvers"
                  else "${preset.primary} • ${preset.secondary}",
                style =
                  MaterialTheme.typography.bodySmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                  ),
                color = colors.textSecondary,
              )
            }
            if (selected) {
              Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Selected",
                tint = primaryBlue,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }

      if (appSettings.dnsPreset == DnsPreset.CUSTOM) {
        item {
          Column(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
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
              onClick = {
                if (onSaveDnsConfig(DnsPreset.CUSTOM, customPrimary, customSecondary)) {
                  onDismiss()
                }
              },
              modifier =
                Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("save_custom_dns_button"),
              shape = RoundedCornerShape(14.dp),
            ) {
              Text(text = stringResource(R.string.action_apply_dns))
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SplitTunnelingSheet(
  appSettings: AppSettings,
  installedApps: List<InstalledAppInfo>,
  onLoadInstalledApps: () -> Unit,
  onToggleSplitTunneling: (Boolean) -> Unit,
  onToggleBypassedPackage: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary
  val strings = AppLocaleStrings.current
  var query by remember { mutableStateOf("") }

  LaunchedEffect(Unit) { onLoadInstalledApps() }

  val filteredApps =
    remember(installedApps, query, appSettings.bypassedPackages) {
      val q = query.trim().lowercase(Locale.ROOT)
      installedApps
        .filter { app ->
          q.isEmpty() ||
            app.appName.lowercase(Locale.ROOT).contains(q) ||
            app.packageName.lowercase(Locale.ROOT).contains(q)
        }
        .sortedWith(
          compareByDescending<InstalledAppInfo> { it.packageName in appSettings.bypassedPackages }
            .thenBy { it.appName.lowercase(Locale.ROOT) }
        )
    }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.background,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().fillMaxHeight(0.86f).padding(horizontal = 18.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      SheetHeaderRow(
        title = strings.splitTunneling,
        closeTag = "close_split_tunneling_button",
        onDismiss = onDismiss,
      )

      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardSurface),
        border = BorderStroke(1.dp, colors.borderSubtle),
      ) {
        Box(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
          SheetToggleItem(
            icon = Icons.AutoMirrored.Rounded.CallSplit,
            title = "Bypass VPN for selected apps",
            subtitle =
              if (appSettings.splitTunnelingEnabled) {
                "${appSettings.bypassedPackages.size} apps bypassed (reconnect VPN to apply)"
              } else {
                "Route all device traffic through VPN"
              },
            checked = appSettings.splitTunnelingEnabled,
            testTag = "switch_split_tunneling",
            onCheckedChange = onToggleSplitTunneling,
          )
        }
      }

      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        modifier = Modifier.fillMaxWidth().testTag("split_tunneling_search_input"),
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        placeholder = { Text("Filter installed apps...", color = colors.textSecondary) },
        leadingIcon = {
          Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = colors.textSecondary,
          )
        },
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.cardSurface,
            unfocusedContainerColor = colors.cardSurface,
            focusedBorderColor = primaryBlue,
            unfocusedBorderColor = colors.borderSubtle,
          ),
      )

      if (installedApps.isEmpty()) {
        Box(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentAlignment = Alignment.Center,
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            CircularProgressIndicator(color = primaryBlue, modifier = Modifier.size(28.dp))
            Text(
              text = "Loading installed apps…",
              style = MaterialTheme.typography.bodySmall,
              color = colors.textSecondary,
            )
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentPadding = PaddingValues(bottom = 24.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(items = filteredApps, key = { it.packageName }) { app ->
            val isBypassed = app.packageName in appSettings.bypassedPackages
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = if (isBypassed) colors.softAccentBg else colors.cardSurface,
              border =
                BorderStroke(
                  1.dp,
                  if (isBypassed) primaryBlue else colors.borderSubtle,
                ),
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(14.dp))
                  .clickable(enabled = appSettings.splitTunnelingEnabled) {
                    onToggleBypassedPackage(app.packageName)
                  }
                  .testTag("split_app_${app.packageName}"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Box(
                  modifier =
                    Modifier.size(34.dp)
                      .clip(CircleShape)
                      .background(
                        if (isBypassed) primaryBlue.copy(alpha = 0.14f)
                        else colors.softAccentBg
                      ),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = app.appName.take(1).uppercase(Locale.ROOT),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = primaryBlue,
                  )
                }

                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = app.appName,
                    style = MaterialTheme.typography.titleSmall,
                    color =
                      if (appSettings.splitTunnelingEnabled) colors.textPrimary
                      else colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = app.packageName,
                    style =
                      MaterialTheme.typography.bodySmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.5.sp,
                      ),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }

                Checkbox(
                  checked = isBypassed,
                  enabled = appSettings.splitTunnelingEnabled,
                  onCheckedChange = { onToggleBypassedPackage(app.packageName) },
                  colors = CheckboxDefaults.colors(checkedColor = primaryBlue),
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
fun ThemePickerDialog(
  currentTheme: ThemeMode,
  onSelectTheme: (ThemeMode) -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary
  val strings = AppLocaleStrings.current

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = colors.cardSurface,
    title = {
      Text(
        text = strings.themeLabel,
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        color = colors.textPrimary,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ThemeMode.entries.forEach { mode ->
          val selected = mode == currentTheme
          val icon =
            when (mode) {
              ThemeMode.LIGHT -> Icons.Rounded.LightMode
              ThemeMode.DARK -> Icons.Rounded.DarkMode
              ThemeMode.SYSTEM -> Icons.Rounded.SettingsSuggest
            }
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                  onSelectTheme(mode)
                  onDismiss()
                }
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .testTag("theme_option_${mode.name.lowercase()}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(imageVector = icon, contentDescription = null, tint = primaryBlue)
            Text(
              text = mode.label,
              style = MaterialTheme.typography.titleSmall,
              color = colors.textPrimary,
              modifier = Modifier.weight(1f),
            )
            RadioButton(
              selected = selected,
              onClick = {
                onSelectTheme(mode)
                onDismiss()
              },
              colors = RadioButtonDefaults.colors(selectedColor = primaryBlue),
            )
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Close") }
    },
  )
}

@Composable
fun LanguagePickerDialog(
  currentLanguage: AppLanguage,
  onSelectLanguage: (AppLanguage) -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary
  val strings = AppLocaleStrings.current

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = colors.cardSurface,
    title = {
      Text(
        text = strings.languageLabel,
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        color = colors.textPrimary,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AppLanguage.entries.forEach { lang ->
          val selected = lang == currentLanguage
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                  onSelectLanguage(lang)
                  onDismiss()
                }
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .testTag("language_option_${lang.name.lowercase()}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = if (lang == AppLanguage.MYANMAR) "🇲🇲" else "🇺🇸",
              fontSize = 20.sp,
            )
            Text(
              text = lang.label,
              style = MaterialTheme.typography.titleSmall,
              color = colors.textPrimary,
              modifier = Modifier.weight(1f),
            )
            RadioButton(
              selected = selected,
              onClick = {
                onSelectLanguage(lang)
                onDismiss()
              },
              colors = RadioButtonDefaults.colors(selectedColor = primaryBlue),
            )
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Close") }
    },
  )
}

@Composable
fun KillSwitchGuideDialog(onDismiss: () -> Unit) {
  val colors = HyperKhitTheme.colors
  val context = LocalContext.current

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = colors.cardSurface,
    icon = {
      Icon(
        imageVector = Icons.Rounded.VerifiedUser,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(32.dp),
      )
    },
    title = {
      Text(
        text = "Kill Switch Active",
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        color = colors.textPrimary,
      )
    },
    text = {
      Text(
        text =
          "In-app fail-safe tunnel guard is now active and will attempt automatic recovery on drops.\n\nFor strict OS-level traffic blocking when VPN is off, enable \"Block connections without VPN\" in Android System VPN Settings.",
        style = MaterialTheme.typography.bodyMedium,
        color = colors.textSecondary,
      )
    },
    confirmButton = {
      Button(
        onClick = {
          runCatching {
            val intent =
              Intent(Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
          }
          onDismiss()
        },
        shape = RoundedCornerShape(12.dp),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("VPN Settings")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("OK") }
    },
  )
}

@Composable
fun AboutUsageDialog(
  dataUsageStats: DataUsageStats,
  onResetDataUsage: () -> Unit,
  onOpenPromoDialog: () -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = HyperKhitTheme.colors
  val strings = AppLocaleStrings.current

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = colors.cardSurface,
    title = {
      Text(
        text = strings.aboutLabel,
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        color = colors.textPrimary,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
          text =
            "Hyper Khit VPN v${BuildConfig.VERSION_NAME}\nPowered by Xray-core (VLESS / VMess / Trojan / Shadowsocks) with local encrypted tunnel routing.",
          style = MaterialTheme.typography.bodySmall,
          color = colors.textSecondary,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          AboutMetricTile(
            modifier = Modifier.weight(1f),
            label = strings.uploadLabel,
            value = TrafficFormatter.formatBytes(dataUsageStats.totalUploadBytes),
          )
          AboutMetricTile(
            modifier = Modifier.weight(1f),
            label = strings.downloadLabel,
            value = TrafficFormatter.formatBytes(dataUsageStats.totalDownloadBytes),
          )
          AboutMetricTile(
            modifier = Modifier.weight(1f),
            label = "Sessions",
            value = "${dataUsageStats.sessionsCount}",
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          TextButton(
            onClick = {
              onDismiss()
              onOpenPromoDialog()
            },
            modifier = Modifier.testTag("about_open_notices_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Notifications,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Notices")
          }

          TextButton(
            onClick = onResetDataUsage,
            modifier = Modifier.testTag("reset_usage_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.DeleteSweep,
              contentDescription = null,
              tint = colors.danger,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = stringResource(R.string.action_reset_stats),
              color = colors.danger,
            )
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Close") }
    },
  )
}

@Composable
fun PrivacyPolicyDialog(onDismiss: () -> Unit) {
  val colors = HyperKhitTheme.colors
  val strings = AppLocaleStrings.current

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = colors.cardSurface,
    title = {
      Text(
        text = strings.privacyPolicyLabel,
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        color = colors.textPrimary,
      )
    },
    text = {
      Text(
        text =
          "• Zero Activity Logs: Hyper Khit VPN does not record browsing history, DNS queries, or traffic contents.\n\n" +
            "• Local Preferences: Favorites, DNS presets, Split Tunneling selections, and usage totals remain stored locally in private app storage (excluded from cloud backup).\n\n" +
            "• Encrypted Transport: All VPN tunnel traffic is encrypted end-to-end between your device and the selected node.",
        style = MaterialTheme.typography.bodySmall,
        color = colors.textSecondary,
      )
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Got it") }
    },
  )
}

@Composable
private fun SheetHeaderRow(
  title: String,
  closeTag: String,
  onDismiss: () -> Unit,
) {
  val colors = HyperKhitTheme.colors
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
      color = colors.textPrimary,
    )
    IconButton(
      onClick = onDismiss,
      modifier = Modifier.minimumInteractiveComponentSize().testTag(closeTag),
    ) {
      Icon(
        imageVector = Icons.Rounded.Close,
        contentDescription = "Close",
        tint = colors.textSecondary,
      )
    }
  }
}

@Composable
private fun SheetToggleItem(
  icon: ImageVector,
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
private fun AboutMetricTile(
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
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = value,
        style =
          MaterialTheme.typography.labelLarge.copy(
            fontFamily = JetBrainsMonoFamily,
            fontFeatureSettings = "tnum",
            fontSize = 12.sp,
          ),
        color = colors.textPrimary,
        maxLines = 1,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
        color = colors.textSecondary,
        maxLines = 1,
      )
    }
  }
}
