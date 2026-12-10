package com.hyperkhit.vpn.ui

import android.app.Application
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hyperkhit.vpn.BuildConfig
import com.hyperkhit.vpn.data.ProfileStorage
import com.hyperkhit.vpn.model.AppLanguage
import com.hyperkhit.vpn.model.AppSettings
import com.hyperkhit.vpn.model.ConnectionState
import com.hyperkhit.vpn.model.DataUsageStats
import com.hyperkhit.vpn.model.DiagnosticReport
import com.hyperkhit.vpn.model.DnsPreset
import com.hyperkhit.vpn.model.InstalledAppInfo
import com.hyperkhit.vpn.model.PingHistorySample
import com.hyperkhit.vpn.model.PingStatus
import com.hyperkhit.vpn.model.ServerCategory
import com.hyperkhit.vpn.model.ThemeMode
import com.hyperkhit.vpn.model.TrafficSample
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.network.DiagnosticsRepository
import com.hyperkhit.vpn.network.IpCheckRepository
import com.hyperkhit.vpn.network.IpCheckState
import com.hyperkhit.vpn.network.SubscriptionRepository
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
import kotlinx.coroutines.channels.Channel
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
import kotlinx.coroutines.isActive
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
  val selectedCategory: ServerCategory = ServerCategory.ALL_SIM_WIFI,
  val favoriteIds: Set<String> = emptySet(),
  val favoritesOnly: Boolean = false,
  val searchQuery: String = "",
  val selectedCountry: String? = null,
  val sortByFastestPing: Boolean = true,
  val selectedProfile: VpnProfile? = null,
  val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
  val activeProfileId: String? = null,
  val connectedSinceMillis: Long? = null,
  val subscriptionUrl: String = SubscriptionRepository.DEFAULT_SUBSCRIPTION_URL,
  val mecSubscriptionUrl: String = SubscriptionRepository.DEFAULT_MEC_SUBSCRIPTION_URL,
  val isSyncing: Boolean = false,
  val isPinging: Boolean = false,
  val isFindingFastest: Boolean = false,
  val ipCheckState: IpCheckState = IpCheckState.Idle,
  val pingMap: Map<String, PingStatus> = emptyMap(),
  val pingHistoryMap: Map<String, List<PingHistorySample>> = emptyMap(),
  val appSettings: AppSettings = AppSettings(),
  val dataUsageStats: DataUsageStats = DataUsageStats(),
)

private data class SyncAndPingState(
  val subscriptionUrl: String = SubscriptionRepository.DEFAULT_SUBSCRIPTION_URL,
  val mecSubscriptionUrl: String = SubscriptionRepository.DEFAULT_MEC_SUBSCRIPTION_URL,
  val isSyncing: Boolean = false,
  val isPinging: Boolean = false,
  val isFindingFastest: Boolean = false,
  val pingMap: Map<String, PingStatus> = emptyMap(),
  val pingHistoryMap: Map<String, List<PingHistorySample>> = emptyMap(),
)

private data class FilterAndSortState(
  val selectedCategory: ServerCategory = ServerCategory.ALL_SIM_WIFI,
  val searchQuery: String = "",
  val selectedCountry: String? = null,
  val favoritesOnly: Boolean = false,
  val sortByFastestPing: Boolean = true,
)

private data class TunnelSessionState(
  val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
  val activeProfileId: String? = null,
  val connectedSinceMillis: Long? = null,
  val ipCheckState: IpCheckState = IpCheckState.Idle,
)

private data class PreferencesBundle(
  val favoriteIds: Set<String> = emptySet(),
  val appSettings: AppSettings = AppSettings(),
  val dataUsageStats: DataUsageStats = DataUsageStats(),
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

  private val storage = ProfileStorage(application.applicationContext)

  private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val snackbarMessages = _snackbarMessages.asSharedFlow()

  private val _showPromoDialog = MutableStateFlow(false)
  val showPromoDialog: StateFlow<Boolean> = _showPromoDialog.asStateFlow()

  val trafficStatsFlow: StateFlow<TrafficStats> = VpnStateHolder.trafficStats
  val trafficHistoryFlow: StateFlow<List<TrafficSample>> = VpnStateHolder.trafficHistory

  private val _diagnosticReport = MutableStateFlow(DiagnosticReport())
  val diagnosticReport: StateFlow<DiagnosticReport> = _diagnosticReport.asStateFlow()

  private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
  val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

  private val _isSyncing = MutableStateFlow(false)
  private val _isPinging = MutableStateFlow(false)
  private val _isFindingFastest = MutableStateFlow(false)
  private val _pingMap = MutableStateFlow<Map<String, PingStatus>>(emptyMap())
  private val _ipCheckState = MutableStateFlow<IpCheckState>(IpCheckState.Idle)

  private val _selectedCategory = MutableStateFlow(ServerCategory.ALL_SIM_WIFI)
  private val _searchQuery = MutableStateFlow("")
  private val _selectedCountry = MutableStateFlow<String?>(null)
  private val _favoritesOnly = MutableStateFlow(false)
  private val _sortByFastestPing = MutableStateFlow(true)

  private var syncJob: Job? = null
  private var pingJob: Job? = null
  private var connectBestJob: Job? = null
  private var ipCheckJob: Job? = null
  private var diagnosticsJob: Job? = null
  private var loadAppsJob: Job? = null

  private val syncPingStateFlow =
    combine(
        storage.subscriptionUrlFlow,
        storage.mecSubscriptionUrlFlow,
        _isSyncing,
        _isPinging,
        _isFindingFastest,
        _pingMap,
        storage.pingHistoryFlow,
      ) { values ->
        @Suppress("UNCHECKED_CAST")
        SyncAndPingState(
          subscriptionUrl = values[0] as String,
          mecSubscriptionUrl = values[1] as String,
          isSyncing = values[2] as Boolean,
          isPinging = values[3] as Boolean,
          isFindingFastest = values[4] as Boolean,
          pingMap = values[5] as Map<String, PingStatus>,
          pingHistoryMap = values[6] as Map<String, List<PingHistorySample>>,
        )
      }
      .distinctUntilChanged()

  private val filterSortStateFlow =
    combine(
        _selectedCategory,
        _searchQuery,
        _selectedCountry,
        _favoritesOnly,
        _sortByFastestPing,
      ) { category, query, country, favOnly, sortFastest ->
        FilterAndSortState(
          selectedCategory = category,
          searchQuery = query,
          selectedCountry = country,
          favoritesOnly = favOnly,
          sortByFastestPing = sortFastest,
        )
      }
      .distinctUntilChanged()

  private val tunnelSessionFlow =
    combine(
        VpnStateHolder.connectionState,
        VpnStateHolder.activeProfileId,
        VpnStateHolder.connectedSinceMillis,
        _ipCheckState,
      ) { connState, activeId, connectedSince, ipState ->
        TunnelSessionState(
          connectionState = connState,
          activeProfileId = activeId,
          connectedSinceMillis = connectedSince,
          ipCheckState = ipState,
        )
      }
      .distinctUntilChanged()

  private val preferencesBundleFlow =
    combine(
        storage.favoriteIdsFlow,
        storage.appSettingsFlow,
        storage.dataUsageStatsFlow,
      ) { favs, settings, usage ->
        PreferencesBundle(
          favoriteIds = favs,
          appSettings = settings,
          dataUsageStats = usage,
        )
      }
      .distinctUntilChanged()

  val uiState: StateFlow<MainUiState> =
    combine(
        storage.profilesFlow,
        storage.selectedProfileIdFlow,
        tunnelSessionFlow,
        syncPingStateFlow,
        filterSortStateFlow,
        preferencesBundleFlow,
      ) { values ->
        @Suppress("UNCHECKED_CAST")
        val profiles = values[0] as List<VpnProfile>
        val selectedId = values[1] as String?
        val tunnel = values[2] as TunnelSessionState
        val syncPing = values[3] as SyncAndPingState
        val filterSort = values[4] as FilterAndSortState
        val prefs = values[5] as PreferencesBundle

        val allSimProfiles = profiles.filter { it.safeCategory == ServerCategory.ALL_SIM_WIFI }
        val countryFilters = buildCountryFilters(allSimProfiles)
        val effectiveCountry =
          if (filterSort.selectedCategory == ServerCategory.MEC) {
            null
          } else {
            filterSort.selectedCountry?.takeIf { c -> countryFilters.any { it.countryName == c } }
          }

        val visibleProfiles =
          computeVisibleProfiles(
            profiles = profiles,
            selectedCategory = filterSort.selectedCategory,
            searchQuery = filterSort.searchQuery,
            selectedCountry = effectiveCountry,
            favoritesOnly = filterSort.favoritesOnly,
            favoriteIds = prefs.favoriteIds,
            sortByFastestPing = filterSort.sortByFastestPing,
            pingMap = syncPing.pingMap,
          )

        val selected = profiles.firstOrNull { it.id == selectedId } ?: profiles.firstOrNull()
        MainUiState(
          profiles = profiles,
          visibleProfiles = visibleProfiles,
          countryFilters = countryFilters,
          selectedCategory = filterSort.selectedCategory,
          favoriteIds = prefs.favoriteIds,
          favoritesOnly = filterSort.favoritesOnly,
          searchQuery = filterSort.searchQuery,
          selectedCountry = effectiveCountry,
          sortByFastestPing = filterSort.sortByFastestPing,
          selectedProfile = selected,
          connectionState = tunnel.connectionState,
          activeProfileId = tunnel.activeProfileId,
          connectedSinceMillis = tunnel.connectedSinceMillis,
          subscriptionUrl = syncPing.subscriptionUrl,
          mecSubscriptionUrl = syncPing.mecSubscriptionUrl,
          isSyncing = syncPing.isSyncing,
          isPinging = syncPing.isPinging,
          isFindingFastest = syncPing.isFindingFastest,
          ipCheckState = tunnel.ipCheckState,
          pingMap = syncPing.pingMap,
          pingHistoryMap = syncPing.pingHistoryMap,
          appSettings = prefs.appSettings,
          dataUsageStats = prefs.dataUsageStats,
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

    // Automatically check exit IP and country whenever VPN connects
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

    // Automatically update servers from the backend subscription on app launch
    autoUpdateSubscription(showFeedback = false)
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

  fun refreshIpCheck() {
    if (VpnStateHolder.connectionState.value != ConnectionState.CONNECTED) return
    ipCheckJob?.cancel()
    ipCheckJob =
      viewModelScope.launch(Dispatchers.IO) {
        _ipCheckState.value = IpCheckState.Checking
        val result = IpCheckRepository.checkTunnelIpAndCountry()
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

  fun autoUpdateSubscription(showFeedback: Boolean = false) {
    if (_isSyncing.value) return
    syncJob?.cancel()
    syncJob =
      viewModelScope.launch(Dispatchers.IO) {
        _isSyncing.value = true
        val url = storage.subscriptionUrlFlow.first()
        val mecUrl = storage.mecSubscriptionUrlFlow.first()

        val allSimDeferred = async { SubscriptionRepository.fetchProfiles(url) }
        val mecDeferred =
          if (mecUrl.isNotBlank()) async { SubscriptionRepository.fetchMecProfiles(mecUrl) }
          else null

        val allSimResult = allSimDeferred.await()
        val mecResult = mecDeferred?.await()

        var combined = storage.getProfilesSnapshot()
        var totalUpdated = 0

        allSimResult.onSuccess { fetched ->
          combined = storage.replaceCategoryProfiles(ServerCategory.ALL_SIM_WIFI, fetched)
          totalUpdated += fetched.size
        }
        mecResult?.onSuccess { fetchedMec ->
          combined = storage.replaceCategoryProfiles(ServerCategory.MEC, fetchedMec)
          totalUpdated += fetchedMec.size
        }

        _isSyncing.value = false

        val allSimErr = allSimResult.exceptionOrNull()
        val mecErr = mecResult?.exceptionOrNull()

        if (showFeedback) {
          when {
            totalUpdated > 0 -> _snackbarMessages.tryEmit("Updated $totalUpdated servers.")
            mecErr != null -> _snackbarMessages.tryEmit(mecErr.message ?: "Failed to update MEC servers.")
            allSimErr != null -> _snackbarMessages.tryEmit(allSimErr.message ?: "Failed to update servers.")
          }
        } else if (combined.isEmpty()) {
          val msg = allSimErr?.message ?: mecErr?.message
          if (!msg.isNullOrBlank()) {
            _snackbarMessages.tryEmit(msg)
          }
        }

        if (combined.isNotEmpty()) {
          pingProfilesTcp(combined)
        }
      }
  }

  fun connectSmart() {
    val smartConnect = uiState.value.appSettings.smartConnectEnabled
    if (smartConnect) {
      connectWithAutoFastest()
    } else {
      connectSelectedServer()
    }
  }

  fun connectSelectedServer() {
    if (_isFindingFastest.value) return
    connectBestJob?.cancel()
    connectBestJob =
      viewModelScope.launch(Dispatchers.IO) {
        _isFindingFastest.value = true
        VpnStateHolder.clearError()

        try {
          var profile = storage.getSelectedOrFirstProfile()
          if (profile == null) {
            _isSyncing.value = true
            val url = storage.subscriptionUrlFlow.first()
            val fetched = SubscriptionRepository.fetchProfiles(url)
            _isSyncing.value = false
            val saved =
              fetched.fold(
                onSuccess = { storage.replaceSubscriptionProfiles(it) },
                onFailure = { err ->
                  _snackbarMessages.tryEmit(err.message ?: "Unable to fetch VPN servers.")
                  emptyList()
                },
              )
            profile = saved.firstOrNull()
          }

          _isFindingFastest.value = false
          if (profile == null) {
            return@launch
          }
          storage.selectProfile(profile.id)
          HyperKhitVpnService.start(getApplication(), profile)
        } catch (t: Throwable) {
          _isFindingFastest.value = false
          _snackbarMessages.tryEmit(t.message ?: "Failed to connect.")
        }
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

          val activeCategory = _selectedCategory.value
          val candidates =
            profiles.filter { it.safeCategory == activeCategory }.ifEmpty { profiles }
          val bestProfile = findFastestTcpProfile(candidates, forceRefresh = false)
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
      val activeCategory = _selectedCategory.value
      val candidates =
        profiles.filter { it.safeCategory == activeCategory }.ifEmpty { profiles }
      _isFindingFastest.value = true
      val bestProfile = findFastestTcpProfile(candidates, forceRefresh = true)
      _isFindingFastest.value = false

      storage.selectProfile(bestProfile.id)
      val state = VpnStateHolder.connectionState.value
      if (state == ConnectionState.CONNECTED || state == ConnectionState.CONNECTING) {
        HyperKhitVpnService.start(getApplication(), bestProfile)
      }
      val pingText =
        (_pingMap.value[bestProfile.id] as? PingStatus.Success)?.let { " (${it.latencyMs} ms)" }
          .orEmpty()
      val label =
        if (bestProfile.isMec) "MEC ${bestProfile.name}$pingText"
        else "${bestProfile.locationFlag} ${bestProfile.name}$pingText"
      _snackbarMessages.tryEmit("Auto-selected fastest: $label")
    }
  }

  private suspend fun findFastestTcpProfile(
    profiles: List<VpnProfile>,
    forceRefresh: Boolean,
  ): VpnProfile {
    val currentPings = _pingMap.value.toMutableMap()
    val targets =
      if (forceRefresh) {
        profiles
      } else {
        profiles.filter { currentPings[it.id] !is PingStatus.Success }
      }

    if (targets.isNotEmpty()) {
      _pingMap.update { map ->
        val next = map.toMutableMap()
        targets.forEach { next[it.id] = PingStatus.Measuring }
        next
      }
      val tcpSemaphore = Semaphore(8)
      val measured =
        targets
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

      val now = System.currentTimeMillis()
      val historyBatch = LinkedHashMap<String, PingHistorySample>(measured.size)
      _pingMap.update { map ->
        val next = map.toMutableMap()
        measured.forEach { (id, status) ->
          next[id] = status
          currentPings[id] = status
          historyBatch[id] =
            PingHistorySample(now, (status as? PingStatus.Success)?.latencyMs)
        }
        next
      }
      storage.appendPingHistoryBatch(historyBatch)
    }

    return profiles
      .mapNotNull { profile ->
        val ping = currentPings[profile.id] as? PingStatus.Success ?: return@mapNotNull null
        profile to ping.latencyMs
      }
      .minByOrNull { it.second }
      ?.first ?: profiles.first()
  }

  fun pingAllServers() {
    val profiles = uiState.value.profiles
    if (profiles.isEmpty()) {
      _snackbarMessages.tryEmit("No servers available to ping.")
      return
    }
    pingProfilesTcp(profiles)
  }

  fun pingSingleServer(profile: VpnProfile) {
    viewModelScope.launch(Dispatchers.IO) {
      _pingMap.update { it + (profile.id to PingStatus.Measuring) }
      val ms = SubscriptionRepository.measureTcpPingMs(profile.address, profile.port)
      val status = if (ms != null) PingStatus.Success(ms) else PingStatus.Timeout
      _pingMap.update { it + (profile.id to status) }
      storage.appendPingHistoryBatch(
        mapOf(profile.id to PingHistorySample(System.currentTimeMillis(), ms))
      )
    }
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

        val resultChannel = Channel<Pair<String, PingStatus>>(Channel.UNLIMITED)
        val historyBatch = LinkedHashMap<String, PingHistorySample>(profiles.size)
        val now = System.currentTimeMillis()

        val collectorJob =
          launch {
            val pending = LinkedHashMap<String, PingStatus>()
            while (isActive) {
              val firstItem = resultChannel.receiveCatching().getOrNull() ?: break
              pending[firstItem.first] = firstItem.second
              historyBatch[firstItem.first] =
                PingHistorySample(now, (firstItem.second as? PingStatus.Success)?.latencyMs)

              delay(120L)
              while (true) {
                val extra = resultChannel.tryReceive().getOrNull() ?: break
                pending[extra.first] = extra.second
                historyBatch[extra.first] =
                  PingHistorySample(now, (extra.second as? PingStatus.Success)?.latencyMs)
              }

              val batchCopy = pending.toMap()
              pending.clear()
              _pingMap.update { current -> current + batchCopy }
            }
            if (pending.isNotEmpty()) {
              _pingMap.update { current -> current + pending }
            }
          }

        val semaphore = Semaphore(6)
        profiles
          .map { profile ->
            async(Dispatchers.IO) {
              semaphore.withPermit {
                val ms = SubscriptionRepository.measureTcpPingMs(profile.address, profile.port)
                val status = if (ms != null) PingStatus.Success(ms) else PingStatus.Timeout
                resultChannel.trySend(profile.id to status)
              }
            }
          }
          .awaitAll()

        resultChannel.close()
        collectorJob.join()
        storage.appendPingHistoryBatch(historyBatch)
        _isPinging.value = false
      }
  }

  fun onSelectServerCategory(category: ServerCategory) {
    _selectedCategory.value = category
    if (category == ServerCategory.MEC) {
      _selectedCountry.value = null
    }
  }

  fun setMecSubscriptionUrl(url: String) {
    viewModelScope.launch(Dispatchers.IO) {
      storage.setMecSubscriptionUrl(url)
      autoUpdateSubscription(showFeedback = true)
    }
  }

  fun onSearchQueryChange(query: String) {
    _searchQuery.value = query
  }

  fun onSelectCountryFilter(countryName: String?) {
    _selectedCountry.value =
      if (_selectedCountry.value == countryName) null else countryName
  }

  fun setFavoritesOnly(enabled: Boolean) {
    _favoritesOnly.value = enabled
  }

  fun onToggleFavoritesOnly() {
    _favoritesOnly.update { !it }
  }

  fun onToggleSortByPing() {
    _sortByFastestPing.update { !it }
  }

  fun toggleFavorite(profileId: String) {
    viewModelScope.launch(Dispatchers.IO) {
      storage.toggleFavorite(profileId)
    }
  }

  fun setThemeMode(mode: ThemeMode) {
    viewModelScope.launch(Dispatchers.IO) { storage.setThemeMode(mode) }
  }

  fun setLanguage(language: AppLanguage) {
    viewModelScope.launch(Dispatchers.IO) { storage.setLanguage(language) }
  }

  fun setSmartConnect(enabled: Boolean) {
    viewModelScope.launch(Dispatchers.IO) { storage.setSmartConnect(enabled) }
  }

  fun setAutoReconnect(enabled: Boolean) {
    viewModelScope.launch(Dispatchers.IO) { storage.setAutoReconnect(enabled) }
  }

  fun setSplitTunneling(enabled: Boolean) {
    viewModelScope.launch(Dispatchers.IO) {
      storage.setSplitTunneling(enabled)
      if (VpnStateHolder.connectionState.value == ConnectionState.CONNECTED) {
        _snackbarMessages.tryEmit("Reconnect VPN to apply Split Tunneling changes.")
      }
    }
  }

  fun toggleBypassedPackage(packageName: String) {
    viewModelScope.launch(Dispatchers.IO) {
      storage.toggleBypassedPackage(packageName)
    }
  }

  fun loadInstalledApps() {
    if (_installedApps.value.isNotEmpty()) return
    loadAppsJob?.cancel()
    loadAppsJob =
      viewModelScope.launch(Dispatchers.IO) {
        val ctx = getApplication<Application>()
        val pm = ctx.packageManager
        val selfPkg = ctx.packageName
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
              launcherIntent,
              PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()),
            )
          } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
          }

        val apps =
          resolveInfos
            .mapNotNull { info ->
              val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
              if (pkg == selfPkg) return@mapNotNull null
              val label = info.loadLabel(pm)?.toString()?.trim()?.ifEmpty { pkg } ?: pkg
              val appFlags = info.activityInfo?.applicationInfo?.flags ?: 0
              val isSys = (appFlags and ApplicationInfo.FLAG_SYSTEM) != 0
              InstalledAppInfo(
                packageName = pkg,
                appName = label,
                isSystemApp = isSys,
              )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.appName.lowercase(Locale.ROOT) }

        _installedApps.value = apps
      }
  }

  fun setKillSwitch(enabled: Boolean) {
    viewModelScope.launch(Dispatchers.IO) {
      storage.setKillSwitch(enabled)
      val msg =
        if (enabled) {
          "Kill Switch enabled. Also enable Android System 'Block connections without VPN' for OS-level lockdown."
        } else {
          "Kill Switch disabled."
        }
      _snackbarMessages.tryEmit(msg)
    }
  }

  fun setNotificationsEnabled(enabled: Boolean) {
    viewModelScope.launch(Dispatchers.IO) { storage.setNotificationsEnabled(enabled) }
  }

  fun setDnsConfig(preset: DnsPreset, primary: String, secondary: String): Boolean {
    if (preset == DnsPreset.CUSTOM) {
      if (!AppSettings.isValidDnsIp(primary)) {
        _snackbarMessages.tryEmit("Enter a valid Primary IPv4 DNS address (e.g., 1.1.1.1).")
        return false
      }
      if (secondary.isNotBlank() && !AppSettings.isValidDnsIp(secondary)) {
        _snackbarMessages.tryEmit("Enter a valid Secondary IPv4 DNS address or leave blank.")
        return false
      }
    }

    viewModelScope.launch(Dispatchers.IO) {
      storage.setDnsConfig(preset, primary, secondary)
      val message =
        if (VpnStateHolder.connectionState.value == ConnectionState.CONNECTED) {
          "DNS saved (${preset.label}). Reconnect to apply to active tunnel."
        } else {
          "DNS updated to ${preset.label}."
        }
      _snackbarMessages.tryEmit(message)
    }
    return true
  }

  fun setAnimationsEnabled(enabled: Boolean) {
    viewModelScope.launch(Dispatchers.IO) { storage.setAnimationsEnabled(enabled) }
  }

  fun setHapticsEnabled(enabled: Boolean) {
    viewModelScope.launch(Dispatchers.IO) { storage.setHapticsEnabled(enabled) }
  }

  fun resetDataUsage() {
    viewModelScope.launch(Dispatchers.IO) {
      storage.resetDataUsage()
      _snackbarMessages.tryEmit("Data usage statistics cleared.")
    }
  }

  fun checkForUpdate() {
    viewModelScope.launch(Dispatchers.IO) {
      val url = storage.subscriptionUrlFlow.first()
      _isSyncing.value = true
      val result = SubscriptionRepository.fetchProfiles(url)
      _isSyncing.value = false
      result.fold(
        onSuccess = { fetched ->
          val merged = storage.replaceSubscriptionProfiles(fetched)
          _snackbarMessages.tryEmit(
            "App v${BuildConfig.VERSION_NAME} up to date • Synced ${fetched.size} servers"
          )
          pingProfilesTcp(merged)
        },
        onFailure = { err ->
          _snackbarMessages.tryEmit(
            "App v${BuildConfig.VERSION_NAME} • Sync failed: ${err.message ?: "Offline"}"
          )
        },
      )
    }
  }

  fun runDiagnostics() {
    diagnosticsJob?.cancel()
    diagnosticsJob =
      viewModelScope.launch(Dispatchers.IO) {
        val currentUi = uiState.value
        _diagnosticReport.update { it.copy(isRunning = true) }
        val report =
          DiagnosticsRepository.runDiagnostics(
            context = getApplication(),
            selectedProfile =
              currentUi.profiles.firstOrNull { it.id == currentUi.activeProfileId }
                ?: currentUi.selectedProfile,
            subscriptionUrl = currentUi.subscriptionUrl,
            dnsServers = currentUi.appSettings.effectiveDnsServers,
          )
        _diagnosticReport.value = report
      }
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

  fun disconnectVpn() {
    connectBestJob?.cancel()
    _isFindingFastest.value = false
    HyperKhitVpnService.stop(getApplication())
  }

  fun showError(message: String) {
    _snackbarMessages.tryEmit(message)
  }

  override fun onCleared() {
    syncJob?.cancel()
    pingJob?.cancel()
    connectBestJob?.cancel()
    ipCheckJob?.cancel()
    diagnosticsJob?.cancel()
    loadAppsJob?.cancel()
    super.onCleared()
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
      selectedCategory: ServerCategory = ServerCategory.ALL_SIM_WIFI,
      searchQuery: String,
      selectedCountry: String?,
      favoritesOnly: Boolean = false,
      favoriteIds: Set<String> = emptySet(),
      sortByFastestPing: Boolean,
      pingMap: Map<String, PingStatus>,
    ): List<VpnProfile> {
      val trimmedQuery = searchQuery.trim().lowercase(Locale.ROOT)
      val filtered =
        profiles.filter { profile ->
          val matchesCategory = profile.safeCategory == selectedCategory
          val matchesFavorite = !favoritesOnly || profile.id in favoriteIds
          val matchesCountry =
            selectedCategory == ServerCategory.MEC ||
              selectedCountry == null ||
              profile.countryName == selectedCountry
          val matchesQuery =
            trimmedQuery.isEmpty() ||
              profile.name.lowercase(Locale.ROOT).contains(trimmedQuery) ||
              (selectedCategory != ServerCategory.MEC &&
                profile.countryName.lowercase(Locale.ROOT).contains(trimmedQuery))
          matchesCategory && matchesFavorite && matchesCountry && matchesQuery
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
