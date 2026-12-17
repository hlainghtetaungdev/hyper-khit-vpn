package com.hyperkhit.vpn.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.hyperkhit.vpn.model.AppLanguage
import com.hyperkhit.vpn.model.AppSettings
import com.hyperkhit.vpn.model.DataUsageStats
import com.hyperkhit.vpn.model.DnsPreset
import com.hyperkhit.vpn.model.PingHistorySample
import com.hyperkhit.vpn.model.ServerCategory
import com.hyperkhit.vpn.model.ThemeMode
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.network.SubscriptionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.profileDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "hyper_khit_vpn_profiles")

private val Context.settingsDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "hyper_khit_vpn_settings")

class ProfileStorage(private val context: Context) {

  private val gson = Gson()

  // Sensitive profile DataStore keys (excluded from cloud backup)
  private val profilesKey = stringPreferencesKey("saved_profiles_json")
  private val selectedIdKey = stringPreferencesKey("selected_profile_id")
  private val subscriptionUrlKey = stringPreferencesKey("subscription_url")
  private val mecSubscriptionUrlKey = stringPreferencesKey("mec_subscription_url")
  private val promoDismissedDateKey = stringPreferencesKey("promo_shop_dismissed_date_v2")
  private val favoriteIdsKey = stringSetPreferencesKey("favorite_profile_ids")
  private val pingHistoryJsonKey = stringPreferencesKey("ping_history_json")

  // App UI & feature settings DataStore keys
  private val themeModeKey = stringPreferencesKey("theme_mode")
  private val languageKey = stringPreferencesKey("app_language")
  private val smartConnectKey = booleanPreferencesKey("smart_connect_enabled")
  private val autoReconnectKey = booleanPreferencesKey("auto_reconnect_enabled")
  private val splitTunnelingKey = booleanPreferencesKey("split_tunneling_enabled")
  private val bypassedPackagesKey = stringSetPreferencesKey("split_tunnel_bypassed_packages")
  private val killSwitchKey = booleanPreferencesKey("kill_switch_enabled")
  private val notificationsEnabledKey = booleanPreferencesKey("notifications_enabled")
  private val dnsPresetKey = stringPreferencesKey("dns_preset")
  private val customPrimaryDnsKey = stringPreferencesKey("custom_primary_dns")
  private val customSecondaryDnsKey = stringPreferencesKey("custom_secondary_dns")
  private val animationsEnabledKey = booleanPreferencesKey("animations_enabled")
  private val hapticsEnabledKey = booleanPreferencesKey("haptics_enabled")

  private val lifetimeUpKey = longPreferencesKey("lifetime_upload_bytes")
  private val lifetimeDownKey = longPreferencesKey("lifetime_download_bytes")
  private val lifetimeSessionsKey = longPreferencesKey("lifetime_sessions_count")
  private val lifetimeDurationKey = longPreferencesKey("lifetime_connected_millis")

  private val profileListType = object : TypeToken<List<VpnProfile>>() {}.type
  private val pingHistoryMapType =
    object : TypeToken<Map<String, List<PingHistorySample>>>() {}.type

  val profilesFlow: Flow<List<VpnProfile>> =
    context.profileDataStore.data
      .map { prefs -> decodeProfiles(prefs[profilesKey]) }
      .distinctUntilChanged()

  val selectedProfileIdFlow: Flow<String?> =
    context.profileDataStore.data.map { prefs -> prefs[selectedIdKey] }.distinctUntilChanged()

  val subscriptionUrlFlow: Flow<String> =
    context.profileDataStore.data
      .map { prefs ->
        prefs[subscriptionUrlKey]
          ?.takeIf { it.isNotBlank() && !it.contains("hyperkhitvpn.hlainghtetaung.com") }
          ?: SubscriptionRepository.API_URL
      }
      .distinctUntilChanged()

  val mecSubscriptionUrlFlow: Flow<String> =
    context.profileDataStore.data
      .map { prefs ->
        prefs[mecSubscriptionUrlKey]
          ?.takeIf { it.isNotBlank() && !it.contains("hyperkhitvpn.hlainghtetaung.com") }
          ?: SubscriptionRepository.MEC_API_URL
      }
      .distinctUntilChanged()

  val promoDismissedDateFlow: Flow<String?> =
    context.profileDataStore.data
      .map { prefs -> prefs[promoDismissedDateKey] }
      .distinctUntilChanged()

  val favoriteIdsFlow: Flow<Set<String>> =
    context.profileDataStore.data
      .map { prefs -> prefs[favoriteIdsKey] ?: emptySet() }
      .distinctUntilChanged()

  val pingHistoryFlow: Flow<Map<String, List<PingHistorySample>>> =
    context.profileDataStore.data
      .map { prefs -> decodePingHistory(prefs[pingHistoryJsonKey]) }
      .distinctUntilChanged()

  val appSettingsFlow: Flow<AppSettings> =
    context.settingsDataStore.data
      .map { prefs ->
        AppSettings(
          themeMode =
            prefs[themeModeKey]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
              ?: ThemeMode.LIGHT,
          language =
            prefs[languageKey]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
              ?: AppLanguage.ENGLISH,
          smartConnectEnabled = prefs[smartConnectKey] ?: true,
          autoReconnect = prefs[autoReconnectKey] ?: false,
          splitTunnelingEnabled = prefs[splitTunnelingKey] ?: false,
          bypassedPackages = prefs[bypassedPackagesKey] ?: emptySet(),
          killSwitchEnabled = prefs[killSwitchKey] ?: false,
          notificationsEnabled = prefs[notificationsEnabledKey] ?: true,
          dnsPreset =
            prefs[dnsPresetKey]?.let { runCatching { DnsPreset.valueOf(it) }.getOrNull() }
              ?: DnsPreset.CLOUDFLARE,
          customPrimaryDns = prefs[customPrimaryDnsKey] ?: "1.1.1.1",
          customSecondaryDns = prefs[customSecondaryDnsKey] ?: "8.8.8.8",
          animationsEnabled = prefs[animationsEnabledKey] ?: true,
          hapticsEnabled = prefs[hapticsEnabledKey] ?: true,
        )
      }
      .distinctUntilChanged()

  val dataUsageStatsFlow: Flow<DataUsageStats> =
    context.settingsDataStore.data
      .map { prefs ->
        DataUsageStats(
          totalUploadBytes = prefs[lifetimeUpKey] ?: 0L,
          totalDownloadBytes = prefs[lifetimeDownKey] ?: 0L,
          sessionsCount = prefs[lifetimeSessionsKey] ?: 0L,
          totalConnectedMillis = prefs[lifetimeDurationKey] ?: 0L,
        )
      }
      .distinctUntilChanged()

  suspend fun replaceSubscriptionProfiles(fetchedProfiles: List<VpnProfile>): List<VpnProfile> =
    replaceCategoryProfiles(ServerCategory.ALL_SIM_WIFI, fetchedProfiles)

  suspend fun replaceCategoryProfiles(
    category: ServerCategory,
    fetchedProfiles: List<VpnProfile>,
  ): List<VpnProfile> =
    withContext(Dispatchers.IO) {
      var combinedResult: List<VpnProfile> = emptyList()
      context.profileDataStore.edit { prefs ->
        val current = decodeProfiles(prefs[profilesKey])
        val otherCategoryProfiles = current.filter { it.safeCategory != category }
        val existingByRawLink =
          current
            .filter { it.safeCategory == category && it.rawLink.isNotBlank() }
            .associateBy { it.rawLink }

        val updatedCategoryProfiles =
          fetchedProfiles.map { incoming ->
            val existing = existingByRawLink[incoming.rawLink]
            if (existing != null) {
              incoming.copy(id = existing.id, isFromSubscription = true, category = category)
            } else {
              incoming.copy(isFromSubscription = true, category = category)
            }
          }

        combinedResult =
          if (category == ServerCategory.ALL_SIM_WIFI) {
            updatedCategoryProfiles + otherCategoryProfiles
          } else {
            otherCategoryProfiles + updatedCategoryProfiles
          }

        prefs[profilesKey] = gson.toJson(combinedResult, profileListType)

        val validIds = combinedResult.mapTo(HashSet(combinedResult.size)) { it.id }
        val currentFavs = prefs[favoriteIdsKey] ?: emptySet()
        val prunedFavs = currentFavs.filterTo(HashSet()) { it in validIds }
        if (prunedFavs.size != currentFavs.size) {
          prefs[favoriteIdsKey] = prunedFavs
        }

        val currentSelectedId = prefs[selectedIdKey]
        val selectionStillExists = currentSelectedId != null && currentSelectedId in validIds
        if (!selectionStillExists) {
          val firstId = combinedResult.firstOrNull()?.id
          if (firstId != null) {
            prefs[selectedIdKey] = firstId
          } else {
            prefs.remove(selectedIdKey)
          }
        }
      }
      combinedResult
    }

  suspend fun setMecSubscriptionUrl(url: String) =
    withContext(Dispatchers.IO) {
      context.profileDataStore.edit { prefs ->
        val trimmed = url.trim()
        if (trimmed.isEmpty()) {
          prefs.remove(mecSubscriptionUrlKey)
        } else {
          prefs[mecSubscriptionUrlKey] = trimmed
        }
      }
    }

  private val apiCachePrefs by lazy {
    context.getSharedPreferences(API_CACHE_PREFS_NAME, Context.MODE_PRIVATE)
  }

  fun saveCachedDecodedApiJson(decodedJson: String) {
    if (decodedJson.isBlank()) return
    apiCachePrefs.edit().putString(KEY_CACHED_DECODED_JSON, decodedJson).apply()
  }

  fun getCachedDecodedApiJson(): String? {
    return apiCachePrefs.getString(KEY_CACHED_DECODED_JSON, null)?.takeIf { it.isNotBlank() }
  }

  suspend fun selectProfile(profileId: String) =
    withContext(Dispatchers.IO) {
      context.profileDataStore.edit { prefs -> prefs[selectedIdKey] = profileId }
    }

  suspend fun toggleFavorite(profileId: String): Boolean =
    withContext(Dispatchers.IO) {
      var nowFavorite = false
      context.profileDataStore.edit { prefs ->
        val current = prefs[favoriteIdsKey]?.toMutableSet() ?: mutableSetOf()
        if (current.contains(profileId)) {
          current.remove(profileId)
          nowFavorite = false
        } else {
          current.add(profileId)
          nowFavorite = true
        }
        prefs[favoriteIdsKey] = current
      }
      nowFavorite
    }

  suspend fun appendPingHistoryBatch(entries: Map<String, PingHistorySample>) {
    if (entries.isEmpty()) return
    withContext(Dispatchers.IO) {
      context.profileDataStore.edit { prefs ->
        val map = decodePingHistory(prefs[pingHistoryJsonKey]).toMutableMap()
        entries.forEach { (id, sample) ->
          val list = (map[id].orEmpty() + sample).takeLast(MAX_PING_HISTORY_PER_SERVER)
          map[id] = list
        }
        prefs[pingHistoryJsonKey] = gson.toJson(map, pingHistoryMapType)
      }
    }
  }

  suspend fun setPromoDismissedDate(dateKey: String) =
    withContext(Dispatchers.IO) {
      context.profileDataStore.edit { prefs -> prefs[promoDismissedDateKey] = dateKey }
    }

  suspend fun setThemeMode(mode: ThemeMode) =
    withContext(Dispatchers.IO) {
      context.settingsDataStore.edit { prefs -> prefs[themeModeKey] = mode.name }
    }

  suspend fun setLanguage(language: AppLanguage) =
    withContext(Dispatchers.IO) {
      context.settingsDataStore.edit { prefs -> prefs[languageKey] = language.name }
    }

  suspend fun setSmartConnect(enabled: Boolean) =
    withContext(Dispatchers.IO) {
      context.settingsDataStore.edit { prefs -> prefs[smartConnectKey] = enabled }
    }

  suspend fun setAutoReconnect(enabled: Boolean) =
    withContext(Dispatchers.IO) {
      context.settingsDataStore.edit { prefs -> prefs[autoReconnectKey] = enabled }
    }

  suspend fun setSplitTunneling(enabled: Boolean) =
    withContext(Dispatchers.IO) {
      context.settingsDataStore.edit { prefs -> prefs[splitTunnelingKey] = enabled }
    }

  suspend fun toggleBypassedPackage(packageName: String) =
    withContext(Dispatchers.IO) {
      context.settingsDataStore.edit { prefs ->
        val next = prefs[bypassedPackagesKey]?.toMutableSet() ?: mutableSetOf()
        if (!next.add(packageName)) {
          next.remove(packageName)
        }
        prefs[bypassedPackagesKey] = next
      }
    }

  suspend fun setBypassedPackages(packages: Set<String>) =
    withContext(Dispatchers.IO) {
      context.settingsDataStore.edit { prefs ->
        prefs[bypassedPackagesKey] =
          packages.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
      }
    }

  suspend fun setKillSwitch(enabled: Boolean) =
    withContext(Dispatchers.IO) {
      context.settingsDataStore.edit { prefs -> prefs[killSwitchKey] = enabled }
    }

  suspend fun setNotificationsEnabled(enabled: Boolean) =
    withContext(Dispatchers.IO) {
      context.settingsDataStore.edit { prefs -> prefs[notificationsEnabledKey] = enabled }
    }

  suspend fun setDnsConfig(preset: DnsPreset, primary: String, secondary: String) =
    withContext(Dispatchers.IO) {
      context.settingsDataStore.edit { prefs ->
        prefs[dnsPresetKey] = preset.name
        if (preset == DnsPreset.CUSTOM) {
          prefs[customPrimaryDnsKey] = primary.trim()
          prefs[customSecondaryDnsKey] = secondary.trim()
        }
      }
    }

  suspend fun setAnimationsEnabled(enabled: Boolean) =
    withContext(Dispatchers.IO) {
      context.settingsDataStore.edit { prefs -> prefs[animationsEnabledKey] = enabled }
    }

  suspend fun setHapticsEnabled(enabled: Boolean) =
    withContext(Dispatchers.IO) {
      context.settingsDataStore.edit { prefs -> prefs[hapticsEnabledKey] = enabled }
    }

  suspend fun incrementSessionCount() =
    withContext(Dispatchers.IO) {
      context.settingsDataStore.edit { prefs ->
        prefs[lifetimeSessionsKey] = (prefs[lifetimeSessionsKey] ?: 0L) + 1L
      }
    }

  suspend fun recordDataUsageDelta(
    deltaUploadBytes: Long,
    deltaDownloadBytes: Long,
    deltaDurationMillis: Long,
  ) {
    if (deltaUploadBytes <= 0L && deltaDownloadBytes <= 0L && deltaDurationMillis <= 0L) return
    withContext(Dispatchers.IO) {
      context.settingsDataStore.edit { prefs ->
        if (deltaUploadBytes > 0L) {
          prefs[lifetimeUpKey] = (prefs[lifetimeUpKey] ?: 0L) + deltaUploadBytes
        }
        if (deltaDownloadBytes > 0L) {
          prefs[lifetimeDownKey] = (prefs[lifetimeDownKey] ?: 0L) + deltaDownloadBytes
        }
        if (deltaDurationMillis > 0L) {
          prefs[lifetimeDurationKey] = (prefs[lifetimeDurationKey] ?: 0L) + deltaDurationMillis
        }
      }
    }
  }

  suspend fun resetDataUsage() =
    withContext(Dispatchers.IO) {
      context.settingsDataStore.edit { prefs ->
        prefs[lifetimeUpKey] = 0L
        prefs[lifetimeDownKey] = 0L
        prefs[lifetimeSessionsKey] = 0L
        prefs[lifetimeDurationKey] = 0L
      }
    }

  suspend fun getAppSettingsSnapshot(): AppSettings =
    withContext(Dispatchers.IO) { appSettingsFlow.first() }

  suspend fun getSelectedOrFirstProfile(): VpnProfile? =
    withContext(Dispatchers.IO) {
      val profiles = profilesFlow.first()
      val selectedId = selectedProfileIdFlow.first()
      profiles.firstOrNull { it.id == selectedId } ?: profiles.firstOrNull()
    }

  suspend fun getProfilesSnapshot(): List<VpnProfile> =
    withContext(Dispatchers.IO) { profilesFlow.first() }

  @Suppress("USELESS_ELVIS")
  private fun decodeProfiles(json: String?): List<VpnProfile> {
    if (json.isNullOrBlank()) return emptyList()
    return runCatching {
        val list = gson.fromJson<List<VpnProfile>>(json, profileListType) ?: emptyList()
        list.map { item ->
          item.copy(
            category = item.category ?: ServerCategory.ALL_SIM_WIFI,
            password = item.password ?: "",
            payload = item.payload ?: "",
          )
        }
      }
      .getOrDefault(emptyList())
  }

  private fun decodePingHistory(json: String?): Map<String, List<PingHistorySample>> {
    if (json.isNullOrBlank()) return emptyMap()
    return runCatching {
        gson.fromJson<Map<String, List<PingHistorySample>>>(json, pingHistoryMapType) ?: emptyMap()
      }
      .getOrDefault(emptyMap())
  }

  companion object {
    const val MAX_PING_HISTORY_PER_SERVER = 8
    private const val API_CACHE_PREFS_NAME = "hyper_khit_api_cache"
    private const val KEY_CACHED_DECODED_JSON = "decoded_api_json_v2"
  }
}
