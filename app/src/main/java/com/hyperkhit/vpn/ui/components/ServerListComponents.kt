package com.hyperkhit.vpn.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NetworkPing
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Sync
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.hyperkhit.vpn.model.PingHistorySample
import com.hyperkhit.vpn.model.PingStatus
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.ui.CountryFilterOption
import com.hyperkhit.vpn.ui.MainUiState
import com.hyperkhit.vpn.ui.theme.HyperKhitTheme
import com.hyperkhit.vpn.ui.theme.JetBrainsMonoFamily
import com.hyperkhit.vpn.ui.theme.PureWhite

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerSelectorBottomSheet(
  uiState: MainUiState,
  snackbarHostState: SnackbarHostState,
  onDismiss: () -> Unit,
  onRetrySync: () -> Unit,
  onAutoSelectFastest: () -> Unit,
  onPingAll: () -> Unit,
  onToggleSortByPing: () -> Unit,
  onToggleFavoritesOnly: () -> Unit,
  onToggleFavorite: (String) -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onSelectCountryFilter: (String?) -> Unit,
  onSelectServer: (VpnProfile) -> Unit,
  onPingSingleServer: (VpnProfile) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary
  val haptic = LocalHapticFeedback.current

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.background,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Box(
      modifier = Modifier.fillMaxWidth().fillMaxHeight(0.86f)
    ) {
      Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        SheetTopHeader(
          visibleCount = uiState.visibleProfiles.size,
          totalCount = uiState.profiles.size,
          sortByFastestPing = uiState.sortByFastestPing,
          isPinging = uiState.isPinging,
          onToggleSortByPing = onToggleSortByPing,
          onPingAll = onPingAll,
          onDismiss = onDismiss,
        )

        if (uiState.profiles.isNotEmpty()) {
          FilledTonalButton(
            onClick = {
              if (uiState.appSettings.hapticsEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
              }
              onAutoSelectFastest()
            },
            enabled = !uiState.isFindingFastest,
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("auto_select_fastest_button"),
            shape = RoundedCornerShape(14.dp),
            colors =
              ButtonDefaults.filledTonalButtonColors(
                containerColor = colors.softAccentBg,
                contentColor = primaryBlue,
              ),
          ) {
            if (uiState.isFindingFastest) {
              CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = primaryBlue,
              )
            } else {
              Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = stringResource(R.string.action_auto_fastest),
              style = MaterialTheme.typography.labelLarge,
            )
          }

          ServerSearchAndCountryBar(
            searchQuery = uiState.searchQuery,
            totalCount = uiState.profiles.size,
            favoritesCount = uiState.favoriteIds.size,
            favoritesOnly = uiState.favoritesOnly,
            countryFilters = uiState.countryFilters,
            selectedCountry = uiState.selectedCountry,
            onToggleFavoritesOnly = onToggleFavoritesOnly,
            onSearchQueryChange = onSearchQueryChange,
            onSelectCountryFilter = onSelectCountryFilter,
          )
        }

        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentPadding = PaddingValues(top = 2.dp, bottom = 28.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          when {
            uiState.profiles.isEmpty() && uiState.isSyncing -> {
              items(count = 5, key = { idx -> "skeleton_$idx" }, contentType = { "skeleton" }) {
                ServerSkeletonRow(animate = uiState.appSettings.animationsEnabled)
              }
            }
            uiState.profiles.isEmpty() -> {
              item(key = "empty_state", contentType = "empty") {
                EmptyServersCard(onRetry = onRetrySync)
              }
            }
            uiState.visibleProfiles.isEmpty() -> {
              item(key = "empty_filtered", contentType = "empty_filtered") {
                EmptyFilteredServersCard(
                  onClearFilters = {
                    onSearchQueryChange("")
                    if (uiState.favoritesOnly) onToggleFavoritesOnly()
                    onSelectCountryFilter(null)
                  }
                )
              }
            }
            else -> {
              items(
                items = uiState.visibleProfiles,
                key = { it.id },
                contentType = { "server_row" },
              ) { profile ->
                val isSelected =
                  (uiState.activeProfileId ?: uiState.selectedProfile?.id) == profile.id
                val isActiveTunnel =
                  uiState.activeProfileId == profile.id &&
                    (uiState.connectionState == ConnectionState.CONNECTED ||
                      uiState.connectionState == ConnectionState.CONNECTING)
                val isFavorite = profile.id in uiState.favoriteIds
                val history = uiState.pingHistoryMap[profile.id].orEmpty()

                ServerProfileRow(
                  profile = profile,
                  pingStatus = uiState.pingMap[profile.id] ?: PingStatus.Idle,
                  pingHistory = history,
                  isFavorite = isFavorite,
                  isSelected = isSelected,
                  isActiveTunnel = isActiveTunnel,
                  onSelect = {
                    if (uiState.appSettings.hapticsEnabled) {
                      haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    onSelectServer(profile)
                    onDismiss()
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

      SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
      ) { data ->
        Snackbar(
          snackbarData = data,
          containerColor = colors.textPrimary,
          contentColor = colors.cardSurface,
          shape = RoundedCornerShape(14.dp),
        )
      }
    }
  }
}

@Composable
private fun SheetTopHeader(
  visibleCount: Int,
  totalCount: Int,
  sortByFastestPing: Boolean,
  isPinging: Boolean,
  onToggleSortByPing: () -> Unit,
  onPingAll: () -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary

  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = stringResource(R.string.server_sheet_title),
        style = MaterialTheme.typography.titleLarge,
        color = colors.textPrimary,
      )
      Surface(
        shape = RoundedCornerShape(50),
        color = colors.softAccentBg,
      ) {
        val countLabel =
          if (visibleCount == totalCount) "$totalCount" else "$visibleCount/$totalCount"
        Text(
          text = countLabel,
          style = MaterialTheme.typography.labelSmall,
          color = primaryBlue,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
      }
    }

    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(50),
        color = if (sortByFastestPing) primaryBlue else colors.cardSurface,
        border = BorderStroke(1.dp, if (sortByFastestPing) primaryBlue else colors.borderSubtle),
        modifier =
          Modifier.clip(RoundedCornerShape(50))
            .clickable(onClick = onToggleSortByPing)
            .testTag("sort_fastest_ping_button"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Bolt,
            contentDescription = stringResource(R.string.sort_fastest_ping),
            tint = if (sortByFastestPing) PureWhite else primaryBlue,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = stringResource(R.string.sort_fastest_ping),
            style = MaterialTheme.typography.labelSmall,
            color = if (sortByFastestPing) PureWhite else primaryBlue,
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(50),
        color = colors.cardSurface,
        border = BorderStroke(1.dp, colors.borderSubtle),
        modifier =
          Modifier.clip(RoundedCornerShape(50))
            .clickable(enabled = !isPinging && totalCount > 0, onClick = onPingAll)
            .testTag("sheet_ping_all_button"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          if (isPinging) {
            CircularProgressIndicator(
              modifier = Modifier.size(12.dp),
              strokeWidth = 1.8.dp,
              color = primaryBlue,
            )
          } else {
            Icon(
              imageVector = Icons.Rounded.NetworkPing,
              contentDescription = stringResource(R.string.action_ping_all),
              tint = primaryBlue,
              modifier = Modifier.size(14.dp),
            )
          }
          Text(
            text = stringResource(R.string.action_ping),
            style = MaterialTheme.typography.labelSmall,
            color = primaryBlue,
          )
        }
      }

      IconButton(
        onClick = onDismiss,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("close_server_sheet_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Close,
          contentDescription = "Close",
          tint = colors.textSecondary,
        )
      }
    }
  }
}

@Composable
fun ServerSearchAndCountryBar(
  searchQuery: String,
  totalCount: Int,
  favoritesCount: Int,
  favoritesOnly: Boolean,
  countryFilters: List<CountryFilterOption>,
  selectedCountry: String?,
  onToggleFavoritesOnly: () -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onSelectCountryFilter: (String?) -> Unit,
) {
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    OutlinedTextField(
      value = searchQuery,
      onValueChange = onSearchQueryChange,
      modifier = Modifier.fillMaxWidth().testTag("server_search_input"),
      singleLine = true,
      shape = RoundedCornerShape(14.dp),
      placeholder = {
        Text(
          text = stringResource(R.string.search_servers_hint),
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
          tint = primaryBlue,
          modifier = Modifier.size(20.dp),
        )
      },
      trailingIcon = {
        if (searchQuery.isNotEmpty()) {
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

    LazyRow(
      modifier = Modifier.fillMaxWidth(),
      contentPadding = PaddingValues(horizontal = 2.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      item(key = "favorites_filter") {
        CountryFilterChip(
          flag = "★",
          label = stringResource(R.string.filter_favorites),
          count = favoritesCount,
          selected = favoritesOnly,
          testTag = "country_filter_favorites",
          onClick = onToggleFavoritesOnly,
        )
      }
      if (countryFilters.size > 1) {
        item(key = "all_countries") {
          CountryFilterChip(
            flag = "🌐",
            label = stringResource(R.string.filter_all_countries),
            count = totalCount,
            selected = selectedCountry == null && !favoritesOnly,
            testTag = "country_filter_all",
            onClick = {
              if (favoritesOnly) onToggleFavoritesOnly()
              onSelectCountryFilter(null)
            },
          )
        }
        items(items = countryFilters, key = { it.countryName }) { option ->
          CountryFilterChip(
            flag = option.flag,
            label = option.countryName,
            count = option.count,
            selected = selectedCountry == option.countryName,
            testTag = "country_filter_${option.countryName.lowercase().replace(' ', '_')}",
            onClick = { onSelectCountryFilter(option.countryName) },
          )
        }
      }
    }
  }
}

@Composable
private fun CountryFilterChip(
  flag: String,
  label: String,
  count: Int,
  selected: Boolean,
  testTag: String,
  onClick: () -> Unit,
) {
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary

  Surface(
    shape = RoundedCornerShape(50),
    color = if (selected) primaryBlue else colors.cardSurface,
    border = BorderStroke(1.dp, if (selected) primaryBlue else colors.borderSubtle),
    modifier =
      Modifier.heightIn(min = 34.dp)
        .clip(RoundedCornerShape(50))
        .clickable(onClick = onClick)
        .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Text(
        text = flag,
        fontSize = 14.sp,
        color = if (flag == "★" && !selected) colors.favoriteGold else Color.Unspecified,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (selected) PureWhite else colors.textPrimary,
        maxLines = 1,
      )
      Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) PureWhite.copy(alpha = 0.22f) else colors.softAccentBg,
      ) {
        Text(
          text = "$count",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
          color = if (selected) PureWhite else primaryBlue,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
      }
    }
  }
}

@Composable
private fun ServerProfileRow(
  profile: VpnProfile,
  pingStatus: PingStatus,
  pingHistory: List<PingHistorySample>,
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
        width = if (isSelected) 2.dp else 1.dp,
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
      modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      RadioButton(
        selected = isSelected,
        onClick = onSelect,
        colors =
          RadioButtonDefaults.colors(
            selectedColor = if (isActiveTunnel) colors.connected else primaryBlue,
            unselectedColor = colors.textSecondary,
          ),
        modifier = Modifier.minimumInteractiveComponentSize().testTag("radio_server_${profile.id}"),
      )

      Box(
        modifier =
          Modifier.size(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
              when {
                isActiveTunnel -> colors.connectedSoft
                isSelected -> colors.softAccentBg
                else -> MaterialTheme.colorScheme.background
              }
            ),
        contentAlignment = Alignment.Center,
      ) {
        Text(text = profile.locationFlag, fontSize = 21.sp)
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
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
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

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          PingBadge(status = pingStatus)
          if (pingHistory.isNotEmpty()) {
            PingHistoryMiniBars(samples = pingHistory)
          } else {
            Text(
              text = profile.countryName,
              style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
              color = colors.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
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
          modifier = Modifier.size(20.dp),
        )
      }

      IconButton(
        onClick = onPing,
        enabled = pingStatus !is PingStatus.Measuring,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("ping_server_${profile.id}"),
      ) {
        Icon(
          imageVector = Icons.Rounded.NetworkPing,
          contentDescription = stringResource(R.string.action_ping_server),
          tint = primaryBlue,
          modifier = Modifier.size(19.dp),
        )
      }
    }
  }
}

@Composable
private fun PingHistoryMiniBars(samples: List<PingHistorySample>) {
  val colors = HyperKhitTheme.colors
  Row(
    verticalAlignment = Alignment.Bottom,
    horizontalArrangement = Arrangement.spacedBy(2.dp),
    modifier = Modifier.height(14.dp),
  ) {
    samples.takeLast(6).forEach { sample ->
      val ms = sample.latencyMs
      val (barColor, ratio) =
        when {
          ms == null -> colors.danger.copy(alpha = 0.45f) to 0.3f
          ms < 120L -> colors.connected to (1f - (ms / 400f)).coerceIn(0.45f, 1f)
          ms <= 260L -> colors.warning to (1f - (ms / 500f)).coerceIn(0.35f, 0.75f)
          else -> colors.danger to 0.35f
        }
      Box(
        modifier =
          Modifier.width(3.dp)
            .height((14f * ratio).dp)
            .clip(RoundedCornerShape(1.5.dp))
            .background(barColor)
      )
    }
  }
}

@Composable
fun ServerSkeletonRow(animate: Boolean) {
  val colors = HyperKhitTheme.colors
  val pulseAlpha =
    if (animate) {
      val transition = rememberInfiniteTransition(label = "skeleton_pulse")
      val value by
        transition.animateFloat(
          initialValue = 0.35f,
          targetValue = 0.75f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(750, easing = FastOutSlowInEasing),
              repeatMode = RepeatMode.Reverse,
            ),
          label = "skeleton_alpha",
        )
      value
    } else {
      0.5f
    }

  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = colors.cardSurface),
    border = BorderStroke(1.dp, colors.borderSubtle),
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 14.dp)
          .graphicsLayer { alpha = pulseAlpha },
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier = Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(colors.softAccentBg)
      )
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Box(
          modifier =
            Modifier.fillMaxWidth(0.65f)
              .height(14.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(colors.softAccentBg)
        )
        Box(
          modifier =
            Modifier.fillMaxWidth(0.35f)
              .height(10.dp)
              .clip(RoundedCornerShape(5.dp))
              .background(colors.softAccentBg)
        )
      }
    }
  }
}

@Composable
fun EmptyServersCard(onRetry: () -> Unit) {
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary

  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(22.dp),
    colors = CardDefaults.cardColors(containerColor = colors.cardSurface),
    border = BorderStroke(1.dp, colors.borderSubtle),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier = Modifier.size(56.dp).clip(CircleShape).background(colors.softAccentBg),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Outlined.Dns,
          contentDescription = null,
          tint = primaryBlue,
          modifier = Modifier.size(28.dp),
        )
      }
      Text(
        text = stringResource(R.string.empty_servers_title),
        style = MaterialTheme.typography.titleMedium,
        color = colors.textPrimary,
        textAlign = TextAlign.Center,
      )
      Text(
        text = stringResource(R.string.empty_servers_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.textSecondary,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(4.dp))
      OutlinedButton(
        onClick = onRetry,
        modifier = Modifier.heightIn(min = 48.dp).testTag("empty_sync_button"),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, primaryBlue),
      ) {
        Icon(
          imageVector = Icons.Rounded.Sync,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(stringResource(R.string.action_retry_sync))
      }
    }
  }
}

@Composable
fun EmptyFilteredServersCard(onClearFilters: () -> Unit) {
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary

  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(22.dp),
    colors = CardDefaults.cardColors(containerColor = colors.cardSurface),
    border = BorderStroke(1.dp, colors.borderSubtle),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.SearchOff,
        contentDescription = null,
        tint = primaryBlue,
        modifier = Modifier.size(32.dp),
      )
      Text(
        text = stringResource(R.string.empty_filtered_title),
        style = MaterialTheme.typography.titleMedium,
        color = colors.textPrimary,
        textAlign = TextAlign.Center,
      )
      Text(
        text = stringResource(R.string.empty_filtered_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.textSecondary,
        textAlign = TextAlign.Center,
      )
      OutlinedButton(
        onClick = onClearFilters,
        modifier = Modifier.heightIn(min = 48.dp).testTag("reset_filters_button"),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, primaryBlue),
      ) {
        Text(stringResource(R.string.action_clear_filters))
      }
    }
  }
}

@Composable
fun PingBadge(status: PingStatus) {
  val colors = HyperKhitTheme.colors
  val primaryBlue = MaterialTheme.colorScheme.primary

  val (bg, fg, text) =
    when (status) {
      PingStatus.Idle -> Triple(MaterialTheme.colorScheme.background, colors.textSecondary, "-- ms")
      PingStatus.Measuring -> Triple(colors.softAccentBg, primaryBlue, "...")
      PingStatus.Timeout -> Triple(colors.dangerSoft, colors.danger, "Timeout")
      is PingStatus.Success -> {
        val ms = status.latencyMs
        when {
          ms < 120L -> Triple(colors.connectedSoft, colors.connected, "$ms ms")
          ms <= 260L -> Triple(colors.warningSoft, colors.warning, "$ms ms")
          else -> Triple(colors.dangerSoft, colors.danger, "$ms ms")
        }
      }
    }

  Surface(
    shape = RoundedCornerShape(8.dp),
    color = bg,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      if (status is PingStatus.Measuring) {
        CircularProgressIndicator(
          modifier = Modifier.size(10.dp),
          strokeWidth = 1.5.dp,
          color = fg,
        )
      }
      Text(
        text = text,
        style =
          MaterialTheme.typography.labelSmall.copy(
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            fontFeatureSettings = "tnum",
          ),
        color = fg,
      )
    }
  }
}
