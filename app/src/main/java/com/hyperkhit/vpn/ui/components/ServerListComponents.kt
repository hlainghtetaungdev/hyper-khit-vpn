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
import androidx.compose.material.icons.outlined.ContentPasteGo
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NetworkPing
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.ui.CountryFilterOption
import com.hyperkhit.vpn.ui.MainUiState
import com.hyperkhit.vpn.ui.theme.AppBackground
import com.hyperkhit.vpn.ui.theme.ConnectedEmerald
import com.hyperkhit.vpn.ui.theme.ConnectedSoft
import com.hyperkhit.vpn.ui.theme.ConnectingAmber
import com.hyperkhit.vpn.ui.theme.DeepNavy
import com.hyperkhit.vpn.ui.theme.ErrorCrimson
import com.hyperkhit.vpn.ui.theme.ErrorSoft
import com.hyperkhit.vpn.ui.theme.MutedSlate
import com.hyperkhit.vpn.ui.theme.OutlineIce
import com.hyperkhit.vpn.ui.theme.PrimaryBlue
import com.hyperkhit.vpn.ui.theme.PureWhite
import com.hyperkhit.vpn.ui.theme.SoftIceBlue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerSelectorBottomSheet(
  uiState: MainUiState,
  snackbarHostState: SnackbarHostState,
  onDismiss: () -> Unit,
  onImportClipboard: () -> Unit,
  onSyncSubscription: () -> Unit,
  onAutoSelectFastest: () -> Unit,
  onPingAll204: () -> Unit,
  onToggleSortByPing: () -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onSelectCountryFilter: (String?) -> Unit,
  onSelectServer: (VpnProfile) -> Unit,
  onPingSingleServer: (VpnProfile) -> Unit,
  onDeleteServer: (VpnProfile) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = AppBackground,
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
          onPingAll204 = onPingAll204,
          onDismiss = onDismiss,
        )

        SheetActionRow(
          isSyncing = uiState.isSyncing,
          isFindingFastest = uiState.isFindingFastest,
          hasProfiles = uiState.profiles.isNotEmpty(),
          onImportClipboard = onImportClipboard,
          onSyncSubscription = onSyncSubscription,
          onAutoSelectFastest = onAutoSelectFastest,
        )

        if (uiState.profiles.isNotEmpty()) {
          ServerSearchAndCountryBar(
            searchQuery = uiState.searchQuery,
            totalCount = uiState.profiles.size,
            countryFilters = uiState.countryFilters,
            selectedCountry = uiState.selectedCountry,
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
            uiState.profiles.isEmpty() -> {
              item(key = "empty_state") {
                if (uiState.isSyncing) {
                  SyncingServersCard()
                } else {
                  EmptyServersCard(onSync = onSyncSubscription)
                }
              }
            }
            uiState.visibleProfiles.isEmpty() -> {
              item(key = "empty_filtered") {
                EmptyFilteredServersCard(
                  onClearFilters = {
                    onSearchQueryChange("")
                    onSelectCountryFilter(null)
                  }
                )
              }
            }
            else -> {
              items(items = uiState.visibleProfiles, key = { it.id }) { profile ->
                val isSelected =
                  (uiState.activeProfileId ?: uiState.selectedProfile?.id) == profile.id
                val isActiveTunnel =
                  uiState.activeProfileId == profile.id &&
                    (uiState.connectionState == ConnectionState.CONNECTED ||
                      uiState.connectionState == ConnectionState.CONNECTING)
                ServerProfileRow(
                  profile = profile,
                  pingStatus = uiState.pingMap[profile.id] ?: PingStatus.Idle,
                  isSelected = isSelected,
                  isActiveTunnel = isActiveTunnel,
                  onSelect = {
                    onSelectServer(profile)
                    onDismiss()
                  },
                  onPing = { onPingSingleServer(profile) },
                  onDelete = { onDeleteServer(profile) },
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
          containerColor = DeepNavy,
          contentColor = PureWhite,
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
  onPingAll204: () -> Unit,
  onDismiss: () -> Unit,
) {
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
        color = DeepNavy,
      )
      Surface(
        shape = RoundedCornerShape(50),
        color = SoftIceBlue,
      ) {
        val countLabel =
          if (visibleCount == totalCount) "$totalCount" else "$visibleCount/$totalCount"
        Text(
          text = countLabel,
          style = MaterialTheme.typography.labelSmall,
          color = PrimaryBlue,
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
        color = if (sortByFastestPing) PrimaryBlue else PureWhite,
        border = BorderStroke(1.dp, if (sortByFastestPing) PrimaryBlue else OutlineIce),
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
            tint = if (sortByFastestPing) PureWhite else PrimaryBlue,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = stringResource(R.string.sort_fastest_ping),
            style = MaterialTheme.typography.labelSmall,
            color = if (sortByFastestPing) PureWhite else PrimaryBlue,
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(50),
        color = PureWhite,
        border = BorderStroke(1.dp, OutlineIce),
        modifier =
          Modifier.clip(RoundedCornerShape(50))
            .clickable(enabled = !isPinging && totalCount > 0, onClick = onPingAll204)
            .testTag("sheet_ping_204_button"),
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
              color = PrimaryBlue,
            )
          } else {
            Icon(
              imageVector = Icons.Rounded.NetworkPing,
              contentDescription = stringResource(R.string.action_ping_all),
              tint = PrimaryBlue,
              modifier = Modifier.size(14.dp),
            )
          }
          Text(
            text = stringResource(R.string.action_ping_204),
            style = MaterialTheme.typography.labelSmall,
            color = PrimaryBlue,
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
          tint = MutedSlate,
        )
      }
    }
  }
}

@Composable
private fun SheetActionRow(
  isSyncing: Boolean,
  isFindingFastest: Boolean,
  hasProfiles: Boolean,
  onImportClipboard: () -> Unit,
  onSyncSubscription: () -> Unit,
  onAutoSelectFastest: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      FilledTonalButton(
        onClick = onImportClipboard,
        modifier =
          Modifier.weight(1f)
            .heightIn(min = 48.dp)
            .testTag("import_clipboard_button"),
        shape = RoundedCornerShape(14.dp),
        colors =
          ButtonDefaults.filledTonalButtonColors(
            containerColor = SoftIceBlue,
            contentColor = PrimaryBlue,
          ),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.ContentPasteGo,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
          text = stringResource(R.string.action_import_clipboard),
          style = MaterialTheme.typography.labelMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Button(
        onClick = onSyncSubscription,
        enabled = !isSyncing,
        modifier =
          Modifier.weight(1f)
            .heightIn(min = 48.dp)
            .testTag("update_subscription_button"),
        shape = RoundedCornerShape(14.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = PrimaryBlue,
            contentColor = PureWhite,
          ),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
      ) {
        if (isSyncing) {
          CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = PureWhite,
          )
        } else {
          Icon(
            imageVector = Icons.Rounded.Sync,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
        }
        Spacer(modifier = Modifier.width(5.dp))
        Text(
          text = stringResource(R.string.action_update_subscription),
          style = MaterialTheme.typography.labelMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    OutlinedButton(
      onClick = onAutoSelectFastest,
      enabled = hasProfiles && !isFindingFastest,
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = 46.dp)
          .testTag("auto_select_fastest_button"),
      shape = RoundedCornerShape(14.dp),
      border = BorderStroke(1.dp, PrimaryBlue),
      colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlue),
    ) {
      if (isFindingFastest) {
        CircularProgressIndicator(
          modifier = Modifier.size(16.dp),
          strokeWidth = 2.dp,
          color = PrimaryBlue,
        )
      } else {
        Icon(
          imageVector = Icons.Rounded.AutoAwesome,
          contentDescription = null,
          modifier = Modifier.size(17.dp),
        )
      }
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = stringResource(R.string.action_auto_fastest),
        style = MaterialTheme.typography.labelLarge,
      )
    }
  }
}

@Composable
fun ServerSearchAndCountryBar(
  searchQuery: String,
  totalCount: Int,
  countryFilters: List<CountryFilterOption>,
  selectedCountry: String?,
  onSearchQueryChange: (String) -> Unit,
  onSelectCountryFilter: (String?) -> Unit,
) {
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
          color = MutedSlate,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      },
      leadingIcon = {
        Icon(
          imageVector = Icons.Rounded.Search,
          contentDescription = null,
          tint = PrimaryBlue,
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
              tint = MutedSlate,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      },
      colors =
        OutlinedTextFieldDefaults.colors(
          focusedContainerColor = PureWhite,
          unfocusedContainerColor = PureWhite,
          focusedBorderColor = PrimaryBlue,
          unfocusedBorderColor = OutlineIce,
          focusedTextColor = DeepNavy,
          unfocusedTextColor = DeepNavy,
        ),
    )

    if (countryFilters.size > 1) {
      LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        item(key = "all_countries") {
          CountryFilterChip(
            flag = "🌐",
            label = stringResource(R.string.filter_all_countries),
            count = totalCount,
            selected = selectedCountry == null,
            testTag = "country_filter_all",
            onClick = { onSelectCountryFilter(null) },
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
  Surface(
    shape = RoundedCornerShape(50),
    color = if (selected) PrimaryBlue else PureWhite,
    border = BorderStroke(1.dp, if (selected) PrimaryBlue else OutlineIce),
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
      Text(text = flag, fontSize = 14.sp)
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (selected) PureWhite else DeepNavy,
        maxLines = 1,
      )
      Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) PureWhite.copy(alpha = 0.2f) else SoftIceBlue,
      ) {
        Text(
          text = "$count",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
          color = if (selected) PureWhite else PrimaryBlue,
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
  isSelected: Boolean,
  isActiveTunnel: Boolean,
  onSelect: () -> Unit,
  onPing: () -> Unit,
  onDelete: () -> Unit,
) {
  Card(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .clickable(onClick = onSelect)
        .testTag("server_card_${profile.id}"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = PureWhite),
    border =
      BorderStroke(
        width = if (isSelected) 2.dp else 1.dp,
        color =
          when {
            isActiveTunnel -> ConnectedEmerald
            isSelected -> PrimaryBlue
            else -> OutlineIce
          },
      ),
    elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 2.dp else 0.5.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      RadioButton(
        selected = isSelected,
        onClick = onSelect,
        colors =
          RadioButtonDefaults.colors(
            selectedColor = if (isActiveTunnel) ConnectedEmerald else PrimaryBlue,
            unselectedColor = MutedSlate,
          ),
        modifier = Modifier.minimumInteractiveComponentSize().testTag("radio_server_${profile.id}"),
      )

      Box(
        modifier =
          Modifier.size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
              when {
                isActiveTunnel -> ConnectedSoft
                isSelected -> SoftIceBlue
                else -> AppBackground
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
        Text(
          text = profile.name,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          color = DeepNavy,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        PingBadge(status = pingStatus)
      }

      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
          onClick = onPing,
          enabled = pingStatus !is PingStatus.Measuring,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("ping_server_${profile.id}"),
        ) {
          Icon(
            imageVector = Icons.Rounded.NetworkPing,
            contentDescription = stringResource(R.string.action_ping_server),
            tint = PrimaryBlue,
            modifier = Modifier.size(19.dp),
          )
        }
        IconButton(
          onClick = onDelete,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("delete_server_${profile.id}"),
        ) {
          Icon(
            imageVector = Icons.Outlined.DeleteOutline,
            contentDescription = stringResource(R.string.action_delete_server),
            tint = MutedSlate,
            modifier = Modifier.size(19.dp),
          )
        }
      }
    }
  }
}

@Composable
fun SyncingServersCard() {
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(22.dp),
    colors = CardDefaults.cardColors(containerColor = PureWhite),
    border = BorderStroke(1.dp, OutlineIce),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      CircularProgressIndicator(color = PrimaryBlue)
      Text(
        text = stringResource(R.string.loading_subscription),
        style = MaterialTheme.typography.bodyMedium,
        color = MutedSlate,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
fun EmptyServersCard(onSync: () -> Unit) {
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(22.dp),
    colors = CardDefaults.cardColors(containerColor = PureWhite),
    border = BorderStroke(1.dp, OutlineIce),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier = Modifier.size(56.dp).clip(CircleShape).background(SoftIceBlue),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Outlined.Dns,
          contentDescription = null,
          tint = PrimaryBlue,
          modifier = Modifier.size(28.dp),
        )
      }
      Text(
        text = stringResource(R.string.empty_servers_title),
        style = MaterialTheme.typography.titleMedium,
        color = DeepNavy,
        textAlign = TextAlign.Center,
      )
      Text(
        text = stringResource(R.string.empty_servers_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MutedSlate,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(4.dp))
      OutlinedButton(
        onClick = onSync,
        modifier = Modifier.heightIn(min = 48.dp).testTag("empty_sync_button"),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, PrimaryBlue),
      ) {
        Icon(
          imageVector = Icons.Rounded.Sync,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(stringResource(R.string.action_update_subscription))
      }
    }
  }
}

@Composable
fun EmptyFilteredServersCard(onClearFilters: () -> Unit) {
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(22.dp),
    colors = CardDefaults.cardColors(containerColor = PureWhite),
    border = BorderStroke(1.dp, OutlineIce),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.SearchOff,
        contentDescription = null,
        tint = PrimaryBlue,
        modifier = Modifier.size(32.dp),
      )
      Text(
        text = stringResource(R.string.empty_filtered_title),
        style = MaterialTheme.typography.titleMedium,
        color = DeepNavy,
        textAlign = TextAlign.Center,
      )
      Text(
        text = stringResource(R.string.empty_filtered_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MutedSlate,
        textAlign = TextAlign.Center,
      )
      OutlinedButton(
        onClick = onClearFilters,
        modifier = Modifier.heightIn(min = 48.dp).testTag("reset_filters_button"),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, PrimaryBlue),
      ) {
        Text(stringResource(R.string.action_clear_filters))
      }
    }
  }
}

@Composable
fun PingBadge(status: PingStatus) {
  val (bg, fg, text) =
    when (status) {
      PingStatus.Idle -> Triple(AppBackground, MutedSlate, "-- ms")
      PingStatus.Measuring -> Triple(SoftIceBlue, PrimaryBlue, "...")
      PingStatus.Timeout -> Triple(ErrorSoft, ErrorCrimson, "Timeout")
      is PingStatus.Success -> {
        val ms = status.latencyMs
        when {
          ms < 120L -> Triple(ConnectedSoft, ConnectedEmerald, "$ms ms")
          ms <= 260L -> Triple(Color(0xFFFEF3C7), ConnectingAmber, "$ms ms")
          else -> Triple(ErrorSoft, ErrorCrimson, "$ms ms")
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
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
          ),
        color = fg,
      )
    }
  }
}
