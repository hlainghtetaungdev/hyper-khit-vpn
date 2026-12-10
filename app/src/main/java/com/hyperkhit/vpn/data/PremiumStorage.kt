package com.hyperkhit.vpn.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.hyperkhit.vpn.model.PremiumMembershipStatus
import com.hyperkhit.vpn.model.PremiumState
import com.hyperkhit.vpn.model.SanitizedServerMetadata
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.security.DeviceCryptoEngine
import com.hyperkhit.vpn.security.KeystoreCryptoManager
import java.security.SecureRandom
import kotlin.math.ceil

class PremiumStorage(
  context: Context,
  private val crypto: DeviceCryptoEngine = KeystoreCryptoManager(context),
) {

  private val prefs =
    context.applicationContext.getSharedPreferences(VAULT_PREFS_NAME, Context.MODE_PRIVATE)
  private val gson = Gson()
  private val profileListType = object : TypeToken<List<VpnProfile>>() {}.type
  private val metadataListType = object : TypeToken<List<SanitizedServerMetadata>>() {}.type

  @Synchronized
  fun getOrCreateDeviceId(): String {
    val encryptedExisting = prefs.getString(KEY_DEVICE_ID, null)
    val decrypted = encryptedExisting?.let { crypto.decrypt(it) }?.trim()?.uppercase()
    if (!decrypted.isNullOrBlank() && DEVICE_ID_REGEX.matches(decrypted)) {
      return decrypted
    }

    val generated = generateAppScopedDeviceId()
    prefs.edit().putString(KEY_DEVICE_ID, crypto.encrypt(generated)).apply()
    return generated
  }

  @Synchronized
  fun getDeviceToken(): String? {
    val encrypted = prefs.getString(KEY_DEVICE_TOKEN, null) ?: return null
    return crypto.decrypt(encrypted)?.trim()?.takeIf { it.isNotEmpty() }
  }

  @Synchronized
  fun saveDeviceToken(token: String) {
    val clean = token.trim()
    if (clean.isEmpty()) return
    prefs.edit().putString(KEY_DEVICE_TOKEN, crypto.encrypt(clean)).apply()
  }

  @Synchronized
  fun clearDeviceToken() {
    prefs.edit().remove(KEY_DEVICE_TOKEN).apply()
  }

  @Synchronized
  fun saveMembershipStatus(status: PremiumMembershipStatus) {
    val json = gson.toJson(status)
    prefs.edit().putString(KEY_MEMBERSHIP_STATUS, crypto.encrypt(json)).apply()
    if (!status.isPremium) {
      clearPremiumServers()
    }
  }

  @Synchronized
  fun getMembershipStatus(nowMillis: Long = System.currentTimeMillis()): PremiumMembershipStatus {
    val deviceId = getOrCreateDeviceId()
    val encrypted = prefs.getString(KEY_MEMBERSHIP_STATUS, null)
      ?: return PremiumMembershipStatus(deviceId = deviceId)

    val json = crypto.decrypt(encrypted)
      ?: return PremiumMembershipStatus(deviceId = deviceId)

    val stored =
      runCatching { gson.fromJson(json, PremiumMembershipStatus::class.java) }.getOrNull()
        ?: return PremiumMembershipStatus(deviceId = deviceId)

    return evaluateEffectiveStatus(stored.copy(deviceId = deviceId), nowMillis)
  }

  fun evaluateEffectiveStatus(
    stored: PremiumMembershipStatus,
    nowMillis: Long = System.currentTimeMillis(),
  ): PremiumMembershipStatus {
    if (stored.status == PremiumState.REVOKED) {
      return stored.copy(isPremium = false, remainingDays = 0)
    }
    if (stored.status != PremiumState.ACTIVE) {
      return stored.copy(isPremium = false, remainingDays = 0)
    }

    // Clock tampering / rollback protection against last server-validated timestamp
    if (stored.lastValidatedEpochMs > 0L && nowMillis < stored.lastValidatedEpochMs - CLOCK_SKEW_TOLERANCE_MS) {
      return stored.copy(
        isPremium = false,
        status = PremiumState.EXPIRED,
        remainingDays = 0,
        message = "System clock mismatch detected. Refresh membership online.",
      )
    }

    // Hard expiration check against authoritative UTC expires_at timestamp
    if (stored.expiresAtEpochMs <= 0L || nowMillis >= stored.expiresAtEpochMs) {
      return stored.copy(
        isPremium = false,
        status = PremiumState.EXPIRED,
        remainingDays = 0,
        message = "Premium membership has expired",
      )
    }

    // Offline grace window check: prevent indefinite offline usage if revoked remotely
    if (stored.lastValidatedEpochMs > 0L && stored.offlineGraceHours > 0) {
      val graceMillis = stored.offlineGraceHours.toLong() * 3_600_000L
      if (nowMillis - stored.lastValidatedEpochMs > graceMillis) {
        return stored.copy(
          isPremium = false,
          remainingDays = calculateRemainingDays(stored.expiresAtEpochMs, nowMillis),
          message = "Online verification required to continue Premium access.",
        )
      }
    }

    return stored.copy(
      isPremium = true,
      status = PremiumState.ACTIVE,
      remainingDays = calculateRemainingDays(stored.expiresAtEpochMs, nowMillis),
    )
  }

  fun isPremiumActiveNow(nowMillis: Long = System.currentTimeMillis()): Boolean {
    return getMembershipStatus(nowMillis).isPremium
  }

  @Synchronized
  fun savePremiumServers(servers: List<VpnProfile>) {
    if (servers.isEmpty()) {
      clearPremiumServers()
      return
    }
    val json = gson.toJson(servers, profileListType)
    prefs.edit().putString(KEY_PREMIUM_SERVERS_VAULT, crypto.encrypt(json)).apply()
  }

  @Synchronized
  fun getPremiumServers(nowMillis: Long = System.currentTimeMillis()): List<VpnProfile> {
    if (!isPremiumActiveNow(nowMillis)) return emptyList()
    val encrypted = prefs.getString(KEY_PREMIUM_SERVERS_VAULT, null) ?: return emptyList()
    val json = crypto.decrypt(encrypted) ?: return emptyList()
    return runCatching { gson.fromJson<List<VpnProfile>>(json, profileListType) ?: emptyList() }
      .getOrDefault(emptyList())
  }

  @Synchronized
  fun getPremiumServerById(
    serverId: String,
    nowMillis: Long = System.currentTimeMillis(),
  ): VpnProfile? {
    val cleanId = serverId.trim()
    if (cleanId.isEmpty() || !isPremiumActiveNow(nowMillis)) return null
    return getPremiumServers(nowMillis).firstOrNull { it.id == cleanId }
  }

  @Synchronized
  fun getSanitizedPremiumMetadata(nowMillis: Long = System.currentTimeMillis()): List<SanitizedServerMetadata> {
    val active = isPremiumActiveNow(nowMillis)
    val publicMeta = getPublicPremiumDirectory()
    if (publicMeta.isNotEmpty()) {
      return publicMeta.map { it.copy(locked = !active) }
    }
    // If online directory hasn't populated yet, derive ONLY non-secret metadata from active vault
    return getPremiumServers(nowMillis).map { p ->
      SanitizedServerMetadata(
        id = p.id,
        name = p.name,
        protocol = p.protocol.displayName.lowercase(),
        country = p.countryName,
        accessTier = "premium",
        locked = false,
      )
    }
  }

  @Synchronized
  fun savePublicPremiumDirectory(items: List<SanitizedServerMetadata>) {
    val sanitized = items.map { it.copy(accessTier = "premium", locked = true) }
    prefs.edit().putString(KEY_PUBLIC_PREMIUM_DIRECTORY, gson.toJson(sanitized, metadataListType)).apply()
  }

  @Synchronized
  fun getPublicPremiumDirectory(): List<SanitizedServerMetadata> {
    val raw = prefs.getString(KEY_PUBLIC_PREMIUM_DIRECTORY, null) ?: return emptyList()
    return runCatching {
      gson.fromJson<List<SanitizedServerMetadata>>(raw, metadataListType) ?: emptyList()
    }.getOrDefault(emptyList())
  }

  @Synchronized
  fun clearPremiumServers() {
    prefs.edit().remove(KEY_PREMIUM_SERVERS_VAULT).apply()
  }

  companion object {
    private const val VAULT_PREFS_NAME = "hyper_khit_premium_vault"
    private const val KEY_DEVICE_ID = "enc_device_id"
    private const val KEY_DEVICE_TOKEN = "enc_device_token"
    private const val KEY_MEMBERSHIP_STATUS = "enc_membership_status"
    private const val KEY_PREMIUM_SERVERS_VAULT = "enc_premium_servers"
    private const val KEY_PUBLIC_PREMIUM_DIRECTORY = "public_premium_directory"
    private const val CLOCK_SKEW_TOLERANCE_MS = 120_000L
    private const val DEVICE_ID_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val DEVICE_ID_REGEX = Regex("^HK-[A-Z0-9-]{8,48}$")

    private fun generateAppScopedDeviceId(): String {
      val rng = SecureRandom()
      val sb = StringBuilder("HK-")
      for (i in 0 until 16) {
        if (i == 4 || i == 8 || i == 12) sb.append('-')
        sb.append(DEVICE_ID_CHARS[rng.nextInt(DEVICE_ID_CHARS.length)])
      }
      return sb.toString()
    }

    private fun calculateRemainingDays(expiresAtEpochMs: Long, nowMillis: Long): Int {
      val diff = (expiresAtEpochMs - nowMillis).coerceAtLeast(0L)
      return if (diff == 0L) 0 else ceil(diff.toDouble() / 86_400_000.0).toInt().coerceAtLeast(1)
    }
  }
}
