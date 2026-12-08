package com.hyperkhit.vpn.ui

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hyperkhit.vpn.data.ProfileStorage
import com.hyperkhit.vpn.model.ConnectionState
import com.hyperkhit.vpn.model.PingStatus
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.network.IpCheckRepository
import com.hyperkhit.vpn.network.IpCheckState
import com.hyperkhit.vpn.network.SubscriptionRepository
import com.hyperkhit.vpn.parser.LinkParser
import com.hyperkhit.vpn.vpn.HyperKhitVpnService
import com.hyperkhit.vpn.vpn.TrafficStats
import com.hyperkhit.vpn.vpn.VpnStateHolder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

@Immutable
data class CountryFilterOption(
  val countryName: String,
  val flag: String,
  val count: Int,
)

@Immutable
data class MainUiState(
  val profiles: List<VpnProfile> = emptyList(),
  val visibleProfiles: List<VpnProfile> = emptyList(),
  val countryFilters: List<CountryFilterOption> = emptyList(),
  val searchQuery: String = "",
  val selectedCountry: String? = null,
  val sortByFastestPing: Boolean = true,
  val selectedProfile: VpnProfile? = null,
  val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
  val activeProfileId: String? = null,
  val connectedSinceMillis: Long? = null,
  val subscriptionUrl: String = SubscriptionRepository.DEFAULT_SUBSCRIPTION_URL,
  val isSyncing: Boolean = false,
  val isPinging: Boolean = false,
  val isFindingFastest: Boolean = false,
  val autoReconnectEnabled: Boolean = false,
  val ipCheckState: IpCheckState = IpCheckState.Idle,
  val pingMap: Map<String, PingStatus> = emptyMap(),
)

private data class SyncAndPingState(
  val subscriptionUrl: String = SubscriptionRepository.DEFAULT_SUBSCRIPTION_URL,
  val isSyncing: Boolean = false,
  val isPinging: Boolean = false,
  val isFindingFastest: Boolean = false,
  val pingMap: Map<String, PingStatus> = emptyMap(),
)

private data class FilterAndSortState(
  val searchQuery: String = "",
  val selectedCountry: String? = null,
  val sortByFastestPing: Boolean = true,
)

private data class ExtraControlState(
  val autoReconnectEnabled: Boolean = false,
  val ipCheckState: IpCheckState = IpCheckState.Idle,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

  private val storage = ProfileStorage(application.applicationContext)

  private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 6)
  val snackbarMessages = _snackbarMessages.asSharedFlow()

  private val _showPromoDialog = MutableStateFlow(false)
  val showPromoDialog: StateFlow<Boolean> = _showPromoDialog.asStateFlow()

  val trafficStatsFlow: StateFlow<TrafficStats> = VpnStateHolder.trafficStats

  private val _isSyncing = MutableStateFlow(false)
  private val _isPinging = MutableStateFlow(false)
  private val _isFindingFastest = MutableStateFlow(false)
  private val _pingMap = MutableStateFlow<Map<String, PingStatus>>(emptyMap())
  private val _ipCheckState = MutableStateFlow<IpCheckState>(IpCheckState.Idle)

  private val _searchQuery = MutableStateFlow("")
  private val _selectedCountry = MutableStateFlow<String?>(null)
  private val _sortByFastestPing = MutableStateFlow(true)

  private var pingJob: Job? = null
  private var connectBestJob: Job? = null
  private var ipCheckJob: Job? = null

  private val syncPingStateFlow =
    combine(
      storage.subscriptionUrlFlow,
      _isSyncing,
      _isPinging,
      _isFindingFastest,
      _pingMap,
    ) { subUrl, syncing, pinging, findingFastest, pings ->
      SyncAndPingState(
        subscriptionUrl = subUrl,
        isSyncing = syncing,
        isPinging = pinging,
        isFindingFastest = findingFastest,
        pingMap = pings,
      )
    }

  private val filterSortStateFlow =
    combine(
      _searchQuery,
      _selectedCountry,
      _sortByFastestPing,
    ) { query, country, sortFastest ->
      FilterAndSortState(
        searchQuery = query,
        selectedCountry = country,
        sortByFastestPing = sortFastest,
      )
    }

  private val extraControlStateFlow =
    combine(
      storage.autoReconnectFlow,
      _ipCheckState,
    ) { autoReconnect, ipState ->
      ExtraControlState(
        autoReconnectEnabled = autoReconnect,
        ipCheckState = ipState,
      )
    }

  val uiState: StateFlow<MainUiState> =
    combine(
        storage.profilesFlow,
        storage.selectedProfileIdFlow,
        VpnStateHolder.connectionState,
        VpnStateHolder.activeProfileId,
        VpnStateHolder.connectedSinceMillis,
        syncPingStateFlow,
        filterSortStateFlow,
        extraControlStateFlow,
      ) { values ->
        @Suppress("UNCHECKED_CAST")
        val profiles = values[0] as List<VpnProfile>
        val selectedId = values[1] as String?
        val connState = values[2] as ConnectionState
        val activeId = values[3] as String?
        val connectedSince = values[4] as Long?
        val syncPing = values[5] as SyncAndPingState
        val filterSort = values[6] as FilterAndSortState
        val extra = values[7] as ExtraControlState

        val countryFilters = buildCountryFilters(profiles)
        val effectiveCountry =
          filterSort.selectedCountry?.takeIf { c -> countryFilters.any { it.countryName == c } }

        val visibleProfiles =
          computeVisibleProfiles(
            profiles = profiles,
            searchQuery = filterSort.searchQuery,
            selectedCountry = effectiveCountry,
            sortByFastestPing = filterSort.sortByFastestPing,
            pingMap = syncPing.pingMap,
          )

        val selected = profiles.firstOrNull { it.id == selectedId } ?: profiles.firstOrNull()
        MainUiState(
          profiles = profiles,
          visibleProfiles = visibleProfiles,
          countryFilters = countryFilters,
          searchQuery = filterSort.searchQuery,
          selectedCountry = effectiveCountry,
          sortByFastestPing = filterSort.sortByFastestPing,
          selectedProfile = selected,
          connectionState = connState,
          activeProfileId = activeId,
          connectedSinceMillis = connectedSince,
          subscriptionUrl = syncPing.subscriptionUrl,
          isSyncing = syncPing.isSyncing,
          isPinging = syncPing.isPinging,
          isFindingFastest = syncPing.isFindingFastest,
          autoReconnectEnabled = extra.autoReconnectEnabled,
          ipCheckState = extra.ipCheckState,
          pingMap = syncPing.pingMap,
        )
      }
      .flowOn(Dispatchers.Default)
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState(),
      )

  init {
    viewModelScope.launch {
      VpnStateHolder.lastError.collect { errorMsg ->
        if (!errorMsg.isNullOrBlank()) {
          _snackbarMessages.tryEmit(errorMsg)
        }
      }
    }

    // Automatically check exit IP and 204 tunnel latency whenever VPN connects
    viewModelScope.launch {
      combine(VpnStateHolder.connectionState, VpnStateHolder.activeProfileId) { state, profileId ->
          state to profileId
        }
        .distinctUntilChanged()
        .collect { (state, _) ->
          if (state == ConnectionState.CONNECTED) {
            delay(750L)
            refreshIpCheck()
          } else {
            ipCheckJob?.cancel()
            _ipCheckState.value = IpCheckState.Idle
          }
        }
    }

    viewModelScope.launch(Dispatchers.IO) {
      val dismissedDate = runCatching { storage.promoDismissedDateFlow.first() }.getOrNull()
      if (dismissedDate != todayDateKey()) {
        _showPromoDialog.value = true
      }
    }

    // Automatically load and pre-ping servers in the background on startup
    syncSubscription(showFeedback = false)
  }

  fun openPromoDialog() {
    _showPromoDialog.value = true
  }

  fun dismissPromoDialog(dontShowToday: Boolean) {
    _showPromoDialog.value = false
    if (dontShowToday) {
      viewModelScope.launch(Dispatchers.IO) {
        storage.setPromoDismissedDate(todayDateKey())
      }
    }
  }

  fun setAutoReconnect(enabled: Boolean) {
    viewModelScope.launch(Dispatchers.IO) {
      storage.setAutoReconnect(enabled)
    }
  }

  fun refreshIpCheck() {
    if (VpnStateHolder.connectionState.value != ConnectionState.CONNECTED) return
    ipCheckJob?.cancel()
    ipCheckJob =
      viewModelScope.launch(Dispatchers.IO) {
        _ipCheckState.value = IpCheckState.Checking
        val result = IpCheckRepository.checkTunnelIpAndLatency()
        if (VpnStateHolder.connectionState.value == ConnectionState.CONNECTED) {
          _ipCheckState.value =
            result.fold(
              onSuccess = { IpCheckState.Success(it) },
              onFailure = {
                IpCheckState.Error(it.message ?: "Unable to check tunnel IP")
              },
            )
        }
      }
  }

  fun syncSubscription(showFeedback: Boolean = true) {
    if (_isSyncing.value) return
    viewModelScope.launch(Dispatchers.IO) {
      _isSyncing.value = true
      val url = storage.subscriptionUrlFlow.first()
      val result = SubscriptionRepository.fetchProfiles(url)
      result.fold(
        onSuccess = { fetched ->
          val merged = storage.replaceSubscriptionProfiles(fetched)
          _isSyncing.value = false
          if (showFeedback) {
            _snackbarMessages.tryEmit("Updated ${fetched.size} servers from subscription.")
          }
          pingProfilesTcp(merged)
        },
        onFailure = { error ->
          _isSyncing.value = false
          val existing = storage.getProfilesSnapshot()
          if (showFeedback || existing.isEmpty()) {
            _snackbarMessages.tryEmit(error.message ?: "Failed to update subscription.")
          }
          if (existing.isNotEmpty()) {
            pingProfilesTcp(existing)
          }
        },
      )
    }
  }

  fun connectWithAutoFastest() {
    if (_isFindingFastest.value) return
    connectBestJob?.cancel()
    connectBestJob =
      viewModelScope.launch(Dispatchers.IO) {
        _isFindingFastest.value = true
        VpnStateHolder.clearError()

        try {
          var profiles = storage.getProfilesSnapshot()
          if (profiles.isEmpty()) {
            _isSyncing.value = true
            val url = storage.subscriptionUrlFlow.first()
            val fetched = SubscriptionRepository.fetchProfiles(url)
            _isSyncing.value = false
            profiles =
              fetched.fold(
                onSuccess = { storage.replaceSubscriptionProfiles(it) },
                onFailure = { err ->
                  _snackbarMessages.tryEmit(err.message ?: "Unable to fetch VPN servers.")
                  emptyList()
                },
              )
          }

          if (profiles.isEmpty()) {
            _isFindingFastest.value = false
            return@launch
          }

          val bestProfile = findFastestWorkingProfile(profiles)
          storage.selectProfile(bestProfile.id)
          _isFindingFastest.value = false
          HyperKhitVpnService.start(getApplication(), bestProfile)
        } catch (t: Throwable) {
          _isFindingFastest.value = false
          _snackbarMessages.tryEmit(t.message ?: "Failed to find a working server.")
        }
      }
  }

  fun autoSelectFastestServer() {
    if (_isFindingFastest.value) return
    viewModelScope.launch(Dispatchers.IO) {
      val profiles = storage.getProfilesSnapshot()
      if (profiles.isEmpty()) {
        _snackbarMessages.tryEmit("No servers available.")
        return@launch
      }
      _isFindingFastest.value = true
      val bestProfile = findFastestWorkingProfile(profiles)
      _isFindingFastest.value = false

      storage.selectProfile(bestProfile.id)
      val state = VpnStateHolder.connectionState.value
      if (
        state == ConnectionState.CONNECTED || state == ConnectionState.CONNECTING
      ) {
        HyperKhitVpnService.start(getApplication(), bestProfile)
      }
      val pingText =
        (_pingMap.value[bestProfile.id] as? PingStatus.Success)?.let { " (${it.latencyMs} ms)" }
          .orEmpty()
      _snackbarMessages.tryEmit(
        "Auto-selected fastest: ${bestProfile.locationFlag} ${bestProfile.name}$pingText"
      )
    }
  }

  private suspend fun findFastestWorkingProfile(profiles: List<VpnProfile>): VpnProfile {
    val currentPings = _pingMap.value.toMutableMap()
    val needsMeasure = profiles.filter { currentPings[it.id] !is PingStatus.Success }

    if (needsMeasure.isNotEmpty()) {
      _pingMap.update { map ->
        val next = map.toMutableMap()
        needsMeasure.forEach { next[it.id] = PingStatus.Measuring }
        next
      }
      val tcpSemaphore = Semaphore(8)
      val measured =
        needsMeasure
          .map { profile ->
            viewModelScope.async(Dispatchers.IO) {
              tcpSemaphore.withPermit {
                val ms = SubscriptionRepository.measureTcpPingMs(profile.address, profile.port, 2000)
                val status = if (ms != null) PingStatus.Success(ms) else PingStatus.Timeout
                profile.id to status
              }
            }
          }
          .awaitAll()

      _pingMap.update { map ->
        val next = map.toMutableMap()
        measured.forEach { (id, status) ->
          next[id] = status
          currentPings[id] = status
        }
        next
      }
    }

    // Verify top 3 lowest-latency candidates via real Xray 204 proxy delay test
    val topCandidates =
      profiles
        .mapNotNull { profile ->
          val ping = currentPings[profile.id] as? PingStatus.Success ?: return@mapNotNull null
          profile to ping.latencyMs
        }
        .sortedBy { it.second }
        .take(3)
        .map { it.first }

    val candidatesToTest = topCandidates.ifEmpty { profiles.take(3) }
    val appContext = getApplication<Application>()

    var best204Profile: VpnProfile? = null
    var best204Ms = Long.MAX_VALUE

    for (candidate in candidatesToTest) {
      _pingMap.update { it + (candidate.id to PingStatus.Measuring) }
      val delay204 = SubscriptionRepository.measureRealProxyPingMs(appContext, candidate)
      if (delay204 != null) {
        _pingMap.update { it + (candidate.id to PingStatus.Success(delay204)) }
        if (delay204 < best204Ms) {
          best204Ms = delay204
          best204Profile = candidate
        }
      } else {
        // Restore TCP ping if available, else mark Timeout
        val tcpFallback = currentPings[candidate.id] as? PingStatus.Success
        _pingMap.update { it + (candidate.id to (tcpFallback ?: PingStatus.Timeout)) }
      }
    }

    return best204Profile ?: topCandidates.firstOrNull() ?: profiles.first()
  }

  fun importKey(rawInput: String) {
    viewModelScope.launch(Dispatchers.IO) {
      val parsed = LinkParser.parse(rawInput)
      parsed.fold(
        onSuccess = { profile ->
          val saved = storage.saveOrSelectProfile(profile)
          _snackbarMessages.tryEmit("Imported ${saved.name}")
          val state = VpnStateHolder.connectionState.value
          if (state == ConnectionState.CONNECTED || state == ConnectionState.CONNECTING) {
            HyperKhitVpnService.start(getApplication(), saved)
          }
          pingSingleServerInternal(saved)
        },
        onFailure = { error ->
          _snackbarMessages.tryEmit(error.message ?: "Invalid or malformed server key.")
        },
      )
    }
  }

  fun pingAllRealProxy204() {
    val profiles = uiState.value.profiles
    if (profiles.isEmpty()) {
      _snackbarMessages.tryEmit("No servers available to ping.")
      return
    }
    pingJob?.cancel()
    pingJob =
      viewModelScope.launch(Dispatchers.IO) {
        _isPinging.value = true
        _pingMap.update { current ->
          val next = current.toMutableMap()
          profiles.forEach { next[it.id] = PingStatus.Measuring }
          next
        }

        val appContext = getApplication<Application>()
        val semaphore = Semaphore(3)
        profiles
          .map { profile ->
            async(Dispatchers.IO) {
              semaphore.withPermit {
                val ms = SubscriptionRepository.measureRealProxyPingMs(appContext, profile)
                val status = if (ms != null) PingStatus.Success(ms) else PingStatus.Timeout
                _pingMap.update { current -> current + (profile.id to status) }
              }
            }
          }
          .awaitAll()

        _isPinging.value = false
      }
  }

  fun pingSingleServer(profile: VpnProfile) {
    viewModelScope.launch(Dispatchers.IO) {
      pingSingleServerInternal(profile)
    }
  }

  private suspend fun pingSingleServerInternal(profile: VpnProfile) {
    _pingMap.update { it + (profile.id to PingStatus.Measuring) }
    val appContext = getApplication<Application>()
    val ms = SubscriptionRepository.measureRealProxyPingMs(appContext, profile)
    val status = if (ms != null) PingStatus.Success(ms) else PingStatus.Timeout
    _pingMap.update { it + (profile.id to status) }
  }

  private fun pingProfilesTcp(profiles: List<VpnProfile>) {
    if (profiles.isEmpty()) return
    pingJob?.cancel()
    pingJob =
      viewModelScope.launch(Dispatchers.IO) {
        _isPinging.value = true
        _pingMap.update { current ->
          val next = current.toMutableMap()
          profiles.forEach { next[it.id] = PingStatus.Measuring }
          next
        }

        val semaphore = Semaphore(6)
        profiles
          .map { profile ->
            async(Dispatchers.IO) {
              semaphore.withPermit {
                val ms = SubscriptionRepository.measureTcpPingMs(profile.address, profile.port)
                val status =
                  if (ms != null) PingStatus.Success(ms) else PingStatus.Timeout
                _pingMap.update { current -> current + (profile.id to status) }
              }
            }
          }
          .awaitAll()

        _isPinging.value = false
      }
  }

  fun onSearchQueryChange(query: String) {
    _searchQuery.value = query
  }

  fun onSelectCountryFilter(countryName: String?) {
    _selectedCountry.value =
      if (_selectedCountry.value == countryName) null else countryName
  }

  fun onToggleSortByPing() {
    _sortByFastestPing.update { !it }
  }

  fun selectProfile(profile: VpnProfile) {
    viewModelScope.launch(Dispatchers.IO) {
      storage.selectProfile(profile.id)
      val state = VpnStateHolder.connectionState.value
      if (
        (state == ConnectionState.CONNECTED || state == ConnectionState.CONNECTING) &&
          VpnStateHolder.activeProfileId.value != profile.id
      ) {
        HyperKhitVpnService.start(getApplication(), profile)
        _snackbarMessages.tryEmit("Switched to ${profile.locationFlag} ${profile.name}")
      }
    }
  }

  fun deleteProfile(profile: VpnProfile) {
    viewModelScope.launch(Dispatchers.IO) {
      val state = VpnStateHolder.connectionState.value
      if (
        (state == ConnectionState.CONNECTED || state == ConnectionState.CONNECTING) &&
          VpnStateHolder.activeProfileId.value == profile.id
      ) {
        HyperKhitVpnService.stop(getApplication())
      }
      storage.deleteProfile(profile.id)
      _snackbarMessages.tryEmit("Removed ${profile.name}")
    }
  }

  fun disconnectVpn() {
    connectBestJob?.cancel()
    _isFindingFastest.value = false
    HyperKhitVpnService.stop(getApplication())
  }

  fun showError(message: String) {
    _snackbarMessages.tryEmit(message)
  }

  companion object {
    fun todayDateKey(): String =
      SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun buildCountryFilters(profiles: List<VpnProfile>): List<CountryFilterOption> {
      return profiles
        .groupBy { it.countryName }
        .map { (country, group) ->
          CountryFilterOption(
            countryName = country,
            flag = group.first().locationFlag,
            count = group.size,
          )
        }
        .sortedWith(
          compareBy<CountryFilterOption> { it.countryName == "Other" }
            .thenByDescending { it.count }
            .thenBy { it.countryName }
        )
    }

    fun computeVisibleProfiles(
      profiles: List<VpnProfile>,
      searchQuery: String,
      selectedCountry: String?,
      sortByFastestPing: Boolean,
      pingMap: Map<String, PingStatus>,
    ): List<VpnProfile> {
      val trimmedQuery = searchQuery.trim().lowercase()
      val filtered =
        profiles.filter { profile ->
          val matchesCountry =
            selectedCountry == null || profile.countryName == selectedCountry
          val matchesQuery =
            trimmedQuery.isEmpty() ||
              profile.name.lowercase().contains(trimmedQuery) ||
              profile.countryName.lowercase().contains(trimmedQuery)
          matchesCountry && matchesQuery
        }

      if (!sortByFastestPing) return filtered

      return filtered.sortedWith(
        compareBy<VpnProfile> { profile ->
          when (val status = pingMap[profile.id]) {
            is PingStatus.Success -> status.latencyMs
            PingStatus.Measuring,
            PingStatus.Idle,
            null -> Long.MAX_VALUE - 1
            PingStatus.Timeout -> Long.MAX_VALUE
          }
        }
      )
    }
  }
}
