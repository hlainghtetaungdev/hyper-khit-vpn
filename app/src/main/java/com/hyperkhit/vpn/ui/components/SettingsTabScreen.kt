package com.hyperkhit.vpn.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hyperkhit.vpn.BuildConfig
import com.hyperkhit.vpn.R
import com.hyperkhit.vpn.model.AppSettings
import com.hyperkhit.vpn.ui.theme.AppLocaleStrings
import com.hyperkhit.vpn.ui.theme.HyperKhitTheme

@Composable
fun SettingsTabScreen(
  appSettings: AppSettings,
  onOpenAboutStats: () -> Unit,
  onOpenConnectionSettings: () -> Unit,
  onOpenDnsSelector: () -> Unit,
  onOpenSplitTunneling: () -> Unit,
  onToggleKillSwitch: (Boolean) -> Unit,
  onOpenThemePicker: () -> Unit,
  onOpenLanguagePicker: () -> Unit,
  onToggleNotifications: (Boolean) -> Unit,
  onCheckForUpdate: () -> Unit,
  onOpenPrivacyPolicy: () -> Unit,
) {
  val strings = AppLocaleStrings.current
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary

  Column(
    modifier =
      Modifier.fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 18.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Text(
      text = strings.settingsTitle,
      style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
      color = colors.textPrimary,
    )

    // Hero App Version Header Card
    Card(
      modifier =
        Modifier.fillMaxWidth()
          .clip(RoundedCornerShape(20.dp))
          .clickable(onClick = onOpenAboutStats)
          .testTag("settings_header_card"),
      shape = RoundedCornerShape(20.dp),
      colors = CardDefaults.cardColors(containerColor = colors.cardSurface),
      border = BorderStroke(1.dp, colors.borderSubtle),
      elevation = CardDefaults.cardElevation(defaultElevation = if (colors.isDark) 0.dp else 1.5.dp),
    ) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .background(
              Brush.horizontalGradient(
                colors = listOf(colors.heroGradientTop, colors.softAccentBg.copy(alpha = 0.6f))
              )
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Image(
          painter = painterResource(id = R.drawable.ic_hyper_khit_logo_custom),
          contentDescription = "Hyper Khit VPN",
          contentScale = ContentScale.Crop,
          modifier = Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = "Hyper Khit VPN",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary,
          )
          Text(
            text = "Version ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
          )
        }
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
          contentDescription = null,
          tint = colors.textSecondary,
        )
      }
    }

    // Connection Section
    SettingsGroupHeader(title = strings.sectionConnection)
    SettingsGroupCard {
      SettingsNavRow(
        icon = Icons.Rounded.RocketLaunch,
        title = strings.connectionSettings,
        trailingValue = null,
        testTag = "settings_connection_item",
        onClick = onOpenConnectionSettings,
      )
      SettingsRowDivider()
      SettingsNavRow(
        icon = Icons.Rounded.Dns,
        title = strings.dnsLabel,
        trailingValue = appSettings.dnsPreset.label,
        testTag = "settings_dns_item",
        onClick = onOpenDnsSelector,
      )
      SettingsRowDivider()
      val splitSummary =
        if (appSettings.splitTunnelingEnabled && appSettings.bypassedPackages.isNotEmpty()) {
          "${appSettings.bypassedPackages.size} apps"
        } else if (appSettings.splitTunnelingEnabled) {
          "On"
        } else {
          "Off"
        }
      SettingsNavRow(
        icon = Icons.AutoMirrored.Rounded.CallSplit,
        title = strings.splitTunneling,
        trailingValue = splitSummary,
        testTag = "settings_split_tunneling_item",
        onClick = onOpenSplitTunneling,
      )
      SettingsRowDivider()
      SettingsToggleItemRow(
        icon = Icons.Rounded.VerifiedUser,
        title = strings.killSwitch,
        checked = appSettings.killSwitchEnabled,
        testTag = "switch_kill_switch",
        onCheckedChange = onToggleKillSwitch,
      )
    }

    // App Section
    SettingsGroupHeader(title = strings.sectionApp)
    SettingsGroupCard {
      SettingsNavRow(
        icon = Icons.Outlined.Palette,
        title = strings.themeLabel,
        trailingValue = appSettings.themeMode.label,
        testTag = "settings_theme_item",
        onClick = onOpenThemePicker,
      )
      SettingsRowDivider()
      SettingsNavRow(
        icon = Icons.Rounded.Language,
        title = strings.languageLabel,
        trailingValue = appSettings.language.label,
        testTag = "settings_language_item",
        onClick = onOpenLanguagePicker,
      )
      SettingsRowDivider()
      SettingsToggleItemRow(
        icon = Icons.Outlined.Notifications,
        title = strings.notificationsLabel,
        checked = appSettings.notificationsEnabled,
        testTag = "switch_notifications",
        onCheckedChange = onToggleNotifications,
      )
      SettingsRowDivider()
      SettingsNavRow(
        icon = Icons.Rounded.Sync,
        title = strings.checkForUpdate,
        trailingValue = null,
        testTag = "settings_check_update_item",
        onClick = onCheckForUpdate,
      )
    }

    // About Section
    SettingsGroupHeader(title = strings.sectionAbout)
    SettingsGroupCard {
      SettingsNavRow(
        icon = Icons.Outlined.Info,
        title = strings.aboutLabel,
        trailingValue = null,
        testTag = "settings_about_item",
        onClick = onOpenAboutStats,
      )
      SettingsRowDivider()
      SettingsNavRow(
        icon = Icons.Outlined.PrivacyTip,
        title = strings.privacyPolicyLabel,
        trailingValue = null,
        testTag = "settings_privacy_item",
        onClick = onOpenPrivacyPolicy,
      )
    }

    Spacer(modifier = Modifier.height(8.dp))
  }
}

@Composable
private fun SettingsGroupHeader(title: String) {
  Text(
    text = title,
    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
    color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(horizontal = 4.dp),
  )
}

@Composable
private fun SettingsGroupCard(content: @Composable () -> Unit) {
  val colors = HyperKhitTheme.colors
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = colors.cardSurface),
    border = BorderStroke(1.dp, colors.borderSubtle),
    elevation = CardDefaults.cardElevation(defaultElevation = if (colors.isDark) 0.dp else 1.dp),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      content()
    }
  }
}

@Composable
private fun SettingsRowDivider() {
  HorizontalDivider(
    modifier = Modifier.padding(horizontal = 16.dp),
    thickness = 0.8.dp,
    color = HyperKhitTheme.colors.borderSubtle,
  )
}

@Composable
private fun SettingsNavRow(
  icon: ImageVector,
  title: String,
  trailingValue: String?,
  testTag: String,
  onClick: () -> Unit,
) {
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary

  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 14.dp)
        .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = primaryBlue,
      modifier = Modifier.size(22.dp),
    )
    Text(
      text = title,
      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
      color = colors.textPrimary,
      modifier = Modifier.weight(1f),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    if (!trailingValue.isNullOrBlank()) {
      Text(
        text = trailingValue,
        style = MaterialTheme.typography.bodySmall,
        color = colors.textSecondary,
        maxLines = 1,
      )
    }
    Icon(
      imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
      contentDescription = null,
      tint = colors.textSecondary,
      modifier = Modifier.size(20.dp),
    )
  }
}

@Composable
private fun SettingsToggleItemRow(
  icon: ImageVector,
  title: String,
  checked: Boolean,
  testTag: String,
  onCheckedChange: (Boolean) -> Unit,
) {
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary

  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clickable { onCheckedChange(!checked) }
        .padding(start = 14.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = primaryBlue,
      modifier = Modifier.size(22.dp),
    )
    Text(
      text = title,
      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
      color = colors.textPrimary,
      modifier = Modifier.weight(1f),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
      colors = SwitchDefaults.colors(checkedTrackColor = primaryBlue),
    )
  }
}
