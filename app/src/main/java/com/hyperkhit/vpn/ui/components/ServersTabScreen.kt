package com.hyperkhit.vpn.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyperkhit.vpn.R
import com.hyperkhit.vpn.model.ConnectionState
import com.hyperkhit.vpn.model.PingStatus
import com.hyperkhit.vpn.model.ServerCategory
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.ui.MainUiState
import com.hyperkhit.vpn.ui.theme.AppLocaleStrings
import com.hyperkhit.vpn.ui.theme.HyperKhitTheme
import com.hyperkhit.vpn.ui.theme.JetBrainsMonoFamily
import com.hyperkhit.vpn.ui.theme.PureWhite

@Composable
fun ServersTabScreen(
  uiState: MainUiState,
  onSyncAndPingAll: () -> Unit,
  onAutoSelectFastest: () -> Unit,
  onSelectCategory: (ServerCategory) -> Unit,
  onSaveMecUrl: (String) -> Unit,
  onSetFavoritesOnly: (Boolean) -> Unit,
  onSelectCountryFilter: (String?) -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onToggleSortByPing: () -> Unit,
  onSelectServer: (VpnProfile) -> Unit,
  onToggleFavorite: (String) -> Unit,
  onPingSingleServer: (VpnProfile) -> Unit,
) {
  val strings = AppLocaleStrings.current
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary
  val haptic = LocalHapticFeedback.current
  val isMecTab = uiState.selectedCategory == ServerCategory.MEC

  val allSimProfilesCount =
    remember(uiState.profiles) { uiState.profiles.count { it.safeCategory == ServerCategory.ALL_SIM_WIFI } }
  val mecProfilesCount =
    remember(uiState.profiles) { uiState.profiles.count { it.safeCategory == ServerCategory.MEC } }

  Column(
    modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Header ("Servers" + Refresh)
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = strings.serversTitle,
        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
        color = colors.textPrimary,
      )

      IconButton(
        onClick = onSyncAndPingAll,
        enabled = !uiState.isSyncing && !uiState.isPinging,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("servers_refresh_button"),
      ) {
        if (uiState.isSyncing || uiState.isPinging) {
          CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            strokeWidth = 2.2.dp,
            color = primaryBlue,
          )
        } else {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = "Refresh servers & ping",
            tint = colors.textPrimary,
            modifier = Modifier.size(26.dp),
          )
        }
      }
    }

    // Category Switcher ("All SIM & WiFi" | "MEC")
    ServerCategoryTabs(
      selectedCategory = uiState.selectedCategory,
      allSimCount = allSimProfilesCount,
      mecCount = mecProfilesCount,
      onSelectCategory = onSelectCategory,
    )

    // Scrollable Server List (includes Search, Filter Chips, and Fastest Server so compact screens never pinch the list)
    LazyColumn(
      modifier = Modifier.weight(1f).fillMaxWidth().testTag("servers_lazy_column"),
      contentPadding = PaddingValues(bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item(key = "server_search_bar", contentType = "search") {
        OutlinedTextField(
          value = uiState.searchQuery,
          onValueChange = onSearchQueryChange,
          modifier = Modifier.fillMaxWidth().testTag("server_search_input"),
          singleLine = true,
          shape = RoundedCornerShape(16.dp),
          placeholder = {
            Text(
              text = if (isMecTab) "Search MEC server..." else strings.searchServersHint,
              style = MaterialTheme.typography.bodyMedium,
              color = colors.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          },
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.Search,
              contentDescription = null,
              tint = colors.textSecondary,
              modifier = Modifier.size(20.dp),
            )
          },
          trailingIcon = {
            if (uiState.searchQuery.isNotEmpty()) {
              IconButton(
                onClick = { onSearchQueryChange("") },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("clear_search_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = "Clear search",
                  tint = colors.textSecondary,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          },
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedContainerColor = colors.cardSurface,
              unfocusedContainerColor = colors.cardSurface,
              focusedBorderColor = primaryBlue,
              unfocusedBorderColor = colors.borderSubtle,
              focusedTextColor = colors.textPrimary,
              unfocusedTextColor = colors.textPrimary,
            ),
        )
      }

      if (!isMecTab) {
        item(key = "server_filter_chips", contentType = "filters") {
          // Filter Chips Row (All Servers + Favorites + Country filters)
          LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            item(key = "filter_all_servers") {
              val selected = !uiState.favoritesOnly && uiState.selectedCountry == null
              Surface(
                shape = RoundedCornerShape(50),
                color = if (selected) primaryBlue else colors.cardSurface,
                border = BorderStroke(1.dp, if (selected) primaryBlue else colors.borderSubtle),
                modifier =
                  Modifier.heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable {
                      onSetFavoritesOnly(false)
                      onSelectCountryFilter(null)
                    }
                    .testTag("country_filter_all"),
              ) {
                Box(
                  modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = strings.allServersChip,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) PureWhite else colors.textPrimary,
                  )
                }
              }
            }

            item(key = "filter_favorites") {
              val selected = uiState.favoritesOnly
              Surface(
                shape = RoundedCornerShape(50),
                color = if (selected) primaryBlue else colors.cardSurface,
                border = BorderStroke(1.dp, if (selected) primaryBlue else colors.borderSubtle),
                modifier =
                  Modifier.heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable { onSetFavoritesOnly(!uiState.favoritesOnly) }
                    .testTag("country_filter_favorites"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(
                    imageVector = if (selected) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    contentDescription = null,
                    tint = if (selected) PureWhite else colors.textPrimary,
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    text = strings.favoritesChip,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) PureWhite else colors.textPrimary,
                  )
                }
              }
            }

            items(items = uiState.countryFilters, key = { it.countryName }) { option ->
              val selected = uiState.selectedCountry == option.countryName
              Surface(
                shape = RoundedCornerShape(50),
                color = if (selected) primaryBlue else colors.cardSurface,
                border = BorderStroke(1.dp, if (selected) primaryBlue else colors.borderSubtle),
                modifier =
                  Modifier.heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable { onSelectCountryFilter(option.countryName) }
                    .testTag("country_filter_${option.countryName.lowercase().replace(' ', '_')}"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                  Text(text = option.flag, fontSize = 14.sp)
                  Text(
                    text = option.countryName,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) PureWhite else colors.textPrimary,
                    maxLines = 1,
                  )
                }
              }
            }
          }
        }
      }

      item(key = "fastest_server_card", contentType = "fastest") {
        // Fastest Server Quick Card
        Card(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(18.dp))
              .clickable(enabled = !uiState.isFindingFastest) {
                if (uiState.appSettings.hapticsEnabled) {
                  haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                onAutoSelectFastest()
              }
              .testTag("auto_select_fastest_button"),
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = colors.softAccentBg),
          border = BorderStroke(1.dp, colors.borderSubtle),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Bolt,
              contentDescription = null,
              tint = colors.favoriteGold,
              modifier = Modifier.size(28.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = strings.fastestServerTitle,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
              )
              Text(
                text = strings.fastestServerSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
              )
            }
            if (uiState.isFindingFastest) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = primaryBlue,
              )
            } else {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(22.dp),
              )
            }
          }
        }
      }

      item(key = "available_locations_header", contentType = "section_header") {
        // Available Locations / MEC Servers Header + Sort Toggle
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = if (isMecTab) strings.mecServersHeader else strings.availableLocations,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary,
          )
          Surface(
            shape = RoundedCornerShape(50),
            color = if (uiState.sortByFastestPing) colors.softAccentBg else colors.cardSurface,
            border = BorderStroke(1.dp, colors.borderSubtle),
            modifier =
              Modifier.clip(RoundedCornerShape(50))
                .clickable(onClick = onToggleSortByPing)
                .testTag("sort_fastest_ping_button"),
          ) {
            Text(
              text =
                if (uiState.sortByFastestPing) "⚡ ${stringResource(R.string.sort_fastest_ping)}"
                else stringResource(R.string.sort_fastest_ping),
              style = MaterialTheme.typography.labelSmall,
              color = primaryBlue,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
          }
        }
      }

      val categoryTotalCount = if (isMecTab) mecProfilesCount else allSimProfilesCount

      when {
        isMecTab && mecProfilesCount == 0 && uiState.mecSubscriptionUrl.isBlank() && !uiState.isSyncing -> {
          item(key = "mec_setup_card", contentType = "mec_setup") {
            MecEndpointSetupCard(onSaveMecUrl = onSaveMecUrl)
          }
        }
        categoryTotalCount == 0 && uiState.isSyncing -> {
          items(count = 5, key = { idx -> "skeleton_$idx" }, contentType = { "skeleton" }) {
            ServerSkeletonRow(animate = uiState.appSettings.animationsEnabled)
          }
        }
        categoryTotalCount == 0 -> {
          item(key = "empty_state", contentType = "empty") {
            EmptyServersCard(onRetry = onSyncAndPingAll)
          }
        }
        uiState.visibleProfiles.isEmpty() -> {
          item(key = "empty_filtered", contentType = "empty_filtered") {
            EmptyFilteredServersCard(
              onClearFilters = {
                onSearchQueryChange("")
                onSetFavoritesOnly(false)
                onSelectCountryFilter(null)
              }
            )
          }
        }
        else -> {
          items(
            items = uiState.visibleProfiles,
            key = { it.id },
            contentType = { "server_location_row" },
          ) { profile ->
            val isSelected =
              (uiState.activeProfileId ?: uiState.selectedProfile?.id) == profile.id
            val isActiveTunnel =
              uiState.activeProfileId == profile.id &&
                (uiState.connectionState == ConnectionState.CONNECTED ||
                  uiState.connectionState == ConnectionState.CONNECTING)
            val isFavorite = profile.id in uiState.favoriteIds
            val pingStatus = uiState.pingMap[profile.id] ?: PingStatus.Idle

            ServerLocationCardRow(
              profile = profile,
              pingStatus = pingStatus,
              isFavorite = isFavorite,
              isSelected = isSelected,
              isActiveTunnel = isActiveTunnel,
              onSelect = {
                if (uiState.appSettings.hapticsEnabled) {
                  haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                onSelectServer(profile)
              },
              onToggleFavorite = {
                if (uiState.appSettings.hapticsEnabled) {
                  haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onToggleFavorite(profile.id)
              },
              onPing = { onPingSingleServer(profile) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ServerCategoryTabs(
  selectedCategory: ServerCategory,
  allSimCount: Int,
  mecCount: Int,
  onSelectCategory: (ServerCategory) -> Unit,
) {
  val strings = AppLocaleStrings.current
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = colors.cardSurface,
    border = BorderStroke(1.dp, colors.borderSubtle),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(4.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      CategorySegmentPill(
        modifier = Modifier.weight(1f),
        selected = selectedCategory == ServerCategory.ALL_SIM_WIFI,
        icon = Icons.Rounded.SimCard,
        label = strings.categoryAllSimWifi,
        count = allSimCount,
        selectedBg = primaryBlue,
        testTag = "category_tab_all_sim_wifi",
        onClick = { onSelectCategory(ServerCategory.ALL_SIM_WIFI) },
      )
      CategorySegmentPill(
        modifier = Modifier.weight(1f),
        selected = selectedCategory == ServerCategory.MEC,
        icon = Icons.Rounded.CellTower,
        label = strings.categoryMec,
        count = mecCount,
        selectedBg = primaryBlue,
        testTag = "category_tab_mec",
        onClick = { onSelectCategory(ServerCategory.MEC) },
      )
    }
  }
}

@Composable
private fun CategorySegmentPill(
  modifier: Modifier = Modifier,
  selected: Boolean,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  count: Int,
  selectedBg: Color,
  testTag: String,
  onClick: () -> Unit,
) {
  val colors = HyperKhitTheme.colors
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = if (selected) selectedBg else Color.Transparent,
    modifier =
      modifier
        .heightIn(min = 44.dp)
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onClick)
        .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (selected) PureWhite else colors.textSecondary,
        modifier = Modifier.size(17.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        color = if (selected) PureWhite else colors.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (count > 0) {
        Spacer(modifier = Modifier.width(5.dp))
        Surface(
          shape = RoundedCornerShape(50),
          color = if (selected) PureWhite.copy(alpha = 0.22f) else colors.softAccentBg,
        ) {
          Text(
            text = "$count",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = if (selected) PureWhite else selectedBg,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun MecEndpointSetupCard(onSaveMecUrl: (String) -> Unit) {
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary
  var urlInput by remember { mutableStateOf("") }

  Card(
    modifier = Modifier.fillMaxWidth().testTag("mec_setup_card"),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = colors.cardSurface),
    border = BorderStroke(1.dp, colors.borderSubtle),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier = Modifier.size(48.dp).clip(CircleShape).background(colors.softAccentBg),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.CellTower,
          contentDescription = null,
          tint = primaryBlue,
          modifier = Modifier.size(24.dp),
        )
      }
      Text(
        text = "MEC JS Server Link",
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = colors.textPrimary,
      )
      Text(
        text = "Enter your MEC server JS/JSON URL to load Server 1, Server 2 nodes with SSH HTTP Payload.",
        style = MaterialTheme.typography.bodySmall,
        color = colors.textSecondary,
        textAlign = TextAlign.Center,
      )
      OutlinedTextField(
        value = urlInput,
        onValueChange = { urlInput = it },
        modifier = Modifier.fillMaxWidth().testTag("mec_url_input"),
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        placeholder = { Text("https://.../mec.js", color = colors.textSecondary) },
        leadingIcon = {
          Icon(
            imageVector = Icons.Rounded.Link,
            contentDescription = null,
            tint = primaryBlue,
          )
        },
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = primaryBlue,
            unfocusedBorderColor = colors.borderSubtle,
          ),
      )
      Button(
        onClick = {
          if (urlInput.isNotBlank()) {
            onSaveMecUrl(urlInput.trim())
          }
        },
        enabled = urlInput.isNotBlank(),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("save_mec_url_button"),
        shape = RoundedCornerShape(14.dp),
      ) {
        Text("Sync MEC Servers")
      }
    }
  }
}

@Composable
private fun ServerLocationCardRow(
  profile: VpnProfile,
  pingStatus: PingStatus,
  isFavorite: Boolean,
  isSelected: Boolean,
  isActiveTunnel: Boolean,
  onSelect: () -> Unit,
  onToggleFavorite: () -> Unit,
  onPing: () -> Unit,
) {
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary

  Card(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .clickable(onClick = onSelect)
        .testTag("server_card_${profile.id}"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = colors.cardSurface),
    border =
      BorderStroke(
        width = if (isSelected || isActiveTunnel) 1.8.dp else 1.dp,
        color =
          when {
            isActiveTunnel -> colors.connected
            isSelected -> primaryBlue
            else -> colors.borderSubtle
          },
      ),
    elevation = CardDefaults.cardElevation(defaultElevation = if (colors.isDark) 0.dp else 1.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 11.dp, bottom = 11.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier.size(42.dp)
            .clip(CircleShape)
            .background(
              when {
                isActiveTunnel -> colors.connectedSoft
                isSelected -> colors.softAccentBg
                else -> MaterialTheme.colorScheme.background
              }
            ),
        contentAlignment = Alignment.Center,
      ) {
        if (profile.isMec) {
          val numberBadge = profile.name.removePrefix("Server").trim()
          if (numberBadge.isNotEmpty() && numberBadge.all { it.isDigit() }) {
            Text(
              text = numberBadge,
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
              color = if (isActiveTunnel) colors.connected else primaryBlue,
            )
          } else {
            Icon(
              imageVector = Icons.Rounded.CellTower,
              contentDescription = "MEC",
              tint = if (isActiveTunnel) colors.connected else primaryBlue,
              modifier = Modifier.size(20.dp),
            )
          }
        } else {
          Text(text = profile.locationFlag, fontSize = 22.sp)
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = profile.name,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          if (isActiveTunnel) {
            Surface(
              shape = RoundedCornerShape(50),
              color = colors.connectedSoft,
            ) {
              Text(
                text = stringResource(R.string.badge_active),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = colors.connected,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
        }
        if (!profile.isMec) {
          Text(
            text = profile.countryName,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      // Ping ms text + Signal strength bars (tappable to re-ping)
      Row(
        modifier =
          Modifier.clip(RoundedCornerShape(10.dp))
            .clickable(enabled = pingStatus !is PingStatus.Measuring, onClick = onPing)
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .testTag("ping_server_${profile.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        val (pingText, signalColor, bars) =
          when (pingStatus) {
            PingStatus.Idle -> Triple("-- ms", colors.textSecondary, 0)
            PingStatus.Measuring -> Triple("…", primaryBlue, 2)
            PingStatus.Timeout -> Triple("Timeout", colors.danger, 1)
            is PingStatus.Success -> {
              val ms = pingStatus.latencyMs
              when {
                ms < 120L -> Triple("$ms ms", colors.connected, 4)
                ms <= 260L -> Triple("$ms ms", colors.warning, 3)
                else -> Triple("$ms ms", colors.danger, 2)
              }
            }
          }

        Text(
          text = pingText,
          style =
            MaterialTheme.typography.labelMedium.copy(
              fontFamily = JetBrainsMonoFamily,
              fontWeight = FontWeight.Bold,
              fontFeatureSettings = "tnum",
            ),
          color = signalColor,
        )

        SignalStrengthBars(activeBars = bars, activeColor = signalColor)
      }

      IconButton(
        onClick = onToggleFavorite,
        modifier =
          Modifier.minimumInteractiveComponentSize().testTag("favorite_server_${profile.id}"),
      ) {
        Icon(
          imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
          contentDescription = stringResource(R.string.label_favorite),
          tint = if (isFavorite) colors.favoriteGold else colors.textSecondary,
          modifier = Modifier.size(21.dp),
        )
      }
    }
  }
}

@Composable
private fun SignalStrengthBars(
  activeBars: Int,
  activeColor: Color,
) {
  val inactiveColor = HyperKhitTheme.colors.borderSubtle
  Row(
    verticalAlignment = Alignment.Bottom,
    horizontalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    val heights = listOf(6.dp, 9.dp, 12.dp, 15.dp)
    heights.forEachIndexed { index, barHeight ->
      val filled = (index + 1) <= activeBars
      Box(
        modifier =
          Modifier.width(3.dp)
            .height(barHeight)
            .clip(RoundedCornerShape(1.5.dp))
            .background(if (filled) activeColor else inactiveColor)
      )
    }
  }
}
