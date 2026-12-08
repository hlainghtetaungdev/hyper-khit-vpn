package com.hyperkhit.vpn.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.network.SubscriptionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.profileDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "hyper_khit_vpn_profiles")

class ProfileStorage(private val context: Context) {

  private val gson = Gson()
  private val profilesKey = stringPreferencesKey("saved_profiles_json")
  private val selectedIdKey = stringPreferencesKey("selected_profile_id")
  private val subscriptionUrlKey = stringPreferencesKey("subscription_url")
  private val promoDismissedDateKey = stringPreferencesKey("promo_shop_dismissed_date_v2")
  private val autoReconnectKey = booleanPreferencesKey("auto_reconnect_enabled")
  private val wasConnectedByUserKey = booleanPreferencesKey("was_connected_by_user")
  private val profileListType = object : TypeToken<List<VpnProfile>>() {}.type

  val profilesFlow: Flow<List<VpnProfile>> =
    context.profileDataStore.data.map { prefs -> decodeProfiles(prefs[profilesKey]) }

  val selectedProfileIdFlow: Flow<String?> =
    context.profileDataStore.data.map { prefs -> prefs[selectedIdKey] }

  val subscriptionUrlFlow: Flow<String> =
    context.profileDataStore.data.map { prefs ->
      prefs[subscriptionUrlKey]?.takeIf { it.isNotBlank() }
        ?: SubscriptionRepository.DEFAULT_SUBSCRIPTION_URL
    }

  val promoDismissedDateFlow: Flow<String?> =
    context.profileDataStore.data.map { prefs -> prefs[promoDismissedDateKey] }

  val autoReconnectFlow: Flow<Boolean> =
    context.profileDataStore.data.map { prefs -> prefs[autoReconnectKey] ?: false }

  val wasConnectedByUserFlow: Flow<Boolean> =
    context.profileDataStore.data.map { prefs -> prefs[wasConnectedByUserKey] ?: false }

  suspend fun saveOrSelectProfile(profile: VpnProfile): VpnProfile =
    withContext(Dispatchers.IO) {
      var resultProfile = profile
      context.profileDataStore.edit { prefs ->
        val current = decodeProfiles(prefs[profilesKey]).toMutableList()
        val existing =
          current.firstOrNull { it.rawLink.isNotBlank() && it.rawLink == profile.rawLink }
        if (existing != null) {
          resultProfile = existing
          prefs[selectedIdKey] = existing.id
        } else {
          current.add(0, profile)
          prefs[profilesKey] = gson.toJson(current, profileListType)
          prefs[selectedIdKey] = profile.id
        }
      }
      resultProfile
    }

  suspend fun replaceSubscriptionProfiles(fetchedProfiles: List<VpnProfile>): List<VpnProfile> =
    withContext(Dispatchers.IO) {
      var mergedResult: List<VpnProfile> = emptyList()
      context.profileDataStore.edit { prefs ->
        val current = decodeProfiles(prefs[profilesKey])
        val existingByRawLink =
          current.filter { it.rawLink.isNotBlank() }.associateBy { it.rawLink }
        val manualProfiles = current.filter { !it.isFromSubscription }

        val refreshedSubProfiles =
          fetchedProfiles.map { incoming ->
            val existing = existingByRawLink[incoming.rawLink]
            if (existing != null) {
              incoming.copy(id = existing.id, isFromSubscription = true)
            } else {
              incoming.copy(isFromSubscription = true)
            }
          }

        val subRawLinks = refreshedSubProfiles.map { it.rawLink }.toSet()
        val uniqueManual = manualProfiles.filterNot { it.rawLink in subRawLinks }
        mergedResult = uniqueManual + refreshedSubProfiles

        prefs[profilesKey] = gson.toJson(mergedResult, profileListType)

        val currentSelectedId = prefs[selectedIdKey]
        val selectionStillExists =
          currentSelectedId != null && mergedResult.any { it.id == currentSelectedId }
        if (!selectionStillExists) {
          val firstId = mergedResult.firstOrNull()?.id
          if (firstId != null) {
            prefs[selectedIdKey] = firstId
          } else {
            prefs.remove(selectedIdKey)
          }
        }
      }
      mergedResult
    }

  suspend fun selectProfile(profileId: String) =
    withContext(Dispatchers.IO) {
      context.profileDataStore.edit { prefs -> prefs[selectedIdKey] = profileId }
    }

  suspend fun deleteProfile(profileId: String) =
    withContext(Dispatchers.IO) {
      context.profileDataStore.edit { prefs ->
        val updated = decodeProfiles(prefs[profilesKey]).filterNot { it.id == profileId }
        prefs[profilesKey] = gson.toJson(updated, profileListType)
        if (prefs[selectedIdKey] == profileId) {
          val nextId = updated.firstOrNull()?.id
          if (nextId != null) {
            prefs[selectedIdKey] = nextId
          } else {
            prefs.remove(selectedIdKey)
          }
        }
      }
    }

  suspend fun setPromoDismissedDate(dateKey: String) =
    withContext(Dispatchers.IO) {
      context.profileDataStore.edit { prefs -> prefs[promoDismissedDateKey] = dateKey }
    }

  suspend fun setAutoReconnect(enabled: Boolean) =
    withContext(Dispatchers.IO) {
      context.profileDataStore.edit { prefs -> prefs[autoReconnectKey] = enabled }
    }

  suspend fun setWasConnectedByUser(connected: Boolean) =
    withContext(Dispatchers.IO) {
      context.profileDataStore.edit { prefs -> prefs[wasConnectedByUserKey] = connected }
    }

  suspend fun getSelectedOrFirstProfile(): VpnProfile? =
    withContext(Dispatchers.IO) {
      val profiles = profilesFlow.first()
      val selectedId = selectedProfileIdFlow.first()
      profiles.firstOrNull { it.id == selectedId } ?: profiles.firstOrNull()
    }

  suspend fun getProfilesSnapshot(): List<VpnProfile> =
    withContext(Dispatchers.IO) { profilesFlow.first() }

  private fun decodeProfiles(json: String?): List<VpnProfile> {
    if (json.isNullOrBlank()) return emptyList()
    return runCatching { gson.fromJson<List<VpnProfile>>(json, profileListType) ?: emptyList() }
      .getOrDefault(emptyList())
  }
}
