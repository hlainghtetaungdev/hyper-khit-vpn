package com.hyperkhit.vpn.network

import android.os.Build
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.hyperkhit.vpn.bridge.WebBridgeConfigParser
import com.hyperkhit.vpn.data.PremiumStorage
import com.hyperkhit.vpn.model.PremiumActivationResult
import com.hyperkhit.vpn.model.PremiumMembershipStatus
import com.hyperkhit.vpn.model.PremiumState
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.security.KeystoreCryptoManager
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

object PremiumRepository {

  private val KEY_FORMAT_REGEX = Regex("^HK-VPN-[A-Z0-9]{6}$")

  fun isValidKeyFormat(rawKey: String): Boolean {
    return KEY_FORMAT_REGEX.matches(rawKey.trim().uppercase())
  }

  suspend fun ensureDeviceRegistered(
    storage: PremiumStorage,
    appVersion: String,
    apiUrl: String = SubscriptionRepository.API_URL,
  ): Result<PremiumMembershipStatus> =
    withContext(Dispatchers.IO) {
      runCatching {
        val deviceId = storage.getOrCreateDeviceId()
        val existingToken = storage.getDeviceToken().orEmpty()
        val reqBody =
          JSONObject().apply {
            put("action", "register_device")
            put("device_id", deviceId)
            put("app_version", appVersion)
            put("device_model", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
          }

        val (httpCode, responseText) =
          postJson(
            url = "$apiUrl?action=register_device",
            bodyJson = reqBody.toString(),
            deviceId = deviceId,
            deviceToken = existingToken,
          )

        val root = parseObject(responseText)
        if (httpCode !in 200..299 || root.getString("status") != "success") {
          val msg = root.getString("message").ifBlank { "Device registration failed ($httpCode)." }
          throw IllegalStateException(msg)
        }

        val returnedToken = root.getString("device_token")
        if (returnedToken.isNotBlank()) {
          storage.saveDeviceToken(returnedToken)
        }

        val membership =
          parseMembershipObject(
            obj = root.getObject("membership"),
            fallbackDeviceId = deviceId,
          )
        storage.saveMembershipStatus(membership)
        membership
      }
    }

  suspend fun refreshMembershipStatus(
    storage: PremiumStorage,
    appVersion: String,
    apiUrl: String = SubscriptionRepository.API_URL,
  ): Result<PremiumMembershipStatus> =
    withContext(Dispatchers.IO) {
      runCatching {
        val deviceId = storage.getOrCreateDeviceId()
        var token = storage.getDeviceToken()
        if (token.isNullOrBlank()) {
          ensureDeviceRegistered(storage, appVersion, apiUrl).getOrThrow()
          token = storage.getDeviceToken()
            ?: throw IllegalStateException("Unable to obtain device credential.")
        }

        val reqBody =
          JSONObject().apply {
            put("action", "membership_status")
            put("device_id", deviceId)
          }
        val (httpCode, responseText) =
          postJson(
            url = "$apiUrl?action=membership_status",
            bodyJson = reqBody.toString(),
            deviceId = deviceId,
            deviceToken = token,
          )

        val root = parseObject(responseText)
        if (httpCode == 401 && root.getString("code") == "DEVICE_NOT_REGISTERED") {
          storage.clearDeviceToken()
          ensureDeviceRegistered(storage, appVersion, apiUrl).getOrThrow()
          return@runCatching storage.getMembershipStatus()
        }
        if (httpCode !in 200..299 || root.getString("status") != "success") {
          val msg = root.getString("message").ifBlank { "Failed to refresh membership ($httpCode)." }
          throw IllegalStateException(msg)
        }

        val membership =
          parseMembershipObject(
            obj = root.getObject("membership"),
            fallbackDeviceId = deviceId,
          )
        storage.saveMembershipStatus(membership)

        if (membership.isPremium) {
          runCatching { fetchAuthorizedPremiumServers(storage, apiUrl).getOrThrow() }
        } else {
          storage.clearPremiumServers()
        }
        membership
      }
    }

  suspend fun activatePremiumKey(
    storage: PremiumStorage,
    rawKey: String,
    appVersion: String,
    apiUrl: String = SubscriptionRepository.API_URL,
  ): PremiumActivationResult =
    withContext(Dispatchers.IO) {
      val normalizedKey = rawKey.trim().uppercase()
      val deviceId = storage.getOrCreateDeviceId()
      val currentMembership = storage.getMembershipStatus()

      if (!isValidKeyFormat(normalizedKey)) {
        return@withContext PremiumActivationResult(
          success = false,
          code = "INVALID_KEY_FORMAT",
          message = "Invalid activation key format. Expected HK-VPN-XXXXXX.",
          membership = currentMembership,
        )
      }

      val regCheck =
        if (storage.getDeviceToken().isNullOrBlank()) {
          ensureDeviceRegistered(storage, appVersion, apiUrl)
        } else {
          Result.success(currentMembership)
        }

      if (regCheck.isFailure) {
        return@withContext PremiumActivationResult(
          success = false,
          code = "NETWORK_ERROR",
          message = regCheck.exceptionOrNull()?.message ?: "Unable to connect to activation server.",
          membership = currentMembership,
        )
      }

      val token = storage.getDeviceToken().orEmpty()
      val reqBody =
        JSONObject().apply {
          put("action", "activate_premium")
          put("device_id", deviceId)
          put("activation_key", normalizedKey)
        }

      val callResult = runCatching {
        postJson(
          url = "$apiUrl?action=activate_premium",
          bodyJson = reqBody.toString(),
          deviceId = deviceId,
          deviceToken = token,
        )
      }

      val (httpCode, responseText) =
        callResult.getOrElse { err ->
          return@withContext PremiumActivationResult(
            success = false,
            code = "NETWORK_ERROR",
            message = err.message ?: "Network error while activating key.",
            membership = storage.getMembershipStatus(),
          )
        }

      val root =
        runCatching { parseObject(responseText) }.getOrNull()
          ?: return@withContext PremiumActivationResult(
            success = false,
            code = "INVALID_RESPONSE",
            message = "Invalid response from activation server.",
            membership = storage.getMembershipStatus(),
          )

      val parsedMembership =
        root.getObject("membership")?.let { parseMembershipObject(it, deviceId) }
          ?: storage.getMembershipStatus()
      storage.saveMembershipStatus(parsedMembership)

      if (httpCode in 200..299 && root.getString("status") == "success") {
        // Fetch encrypted Premium servers immediately so user can ping & connect right away
        runCatching { fetchAuthorizedPremiumServers(storage, apiUrl).getOrThrow() }
        return@withContext PremiumActivationResult(
          success = true,
          code = root.getString("code").ifBlank { "ACTIVATED" },
          message = root.getString("message").ifBlank { "Premium membership activated!" },
          membership = storage.getMembershipStatus(),
        )
      }

      return@withContext PremiumActivationResult(
        success = false,
        code = root.getString("code").ifBlank { "ACTIVATION_FAILED" },
        message = root.getString("message").ifBlank { "Activation failed ($httpCode)." },
        membership = storage.getMembershipStatus(),
      )
    }

  suspend fun fetchAuthorizedPremiumServers(
    storage: PremiumStorage,
    apiUrl: String = SubscriptionRepository.API_URL,
  ): Result<List<VpnProfile>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val deviceId = storage.getOrCreateDeviceId()
        val token =
          storage.getDeviceToken()
            ?: throw IllegalStateException("Device authentication credential missing.")

        val reqBody =
          JSONObject().apply {
            put("action", "premium_servers")
            put("device_id", deviceId)
          }

        val (httpCode, responseText) =
          postJson(
            url = "$apiUrl?action=premium_servers",
            bodyJson = reqBody.toString(),
            deviceId = deviceId,
            deviceToken = token,
          )

        val root = parseObject(responseText)
        root.getObject("membership")?.let { memObj ->
          storage.saveMembershipStatus(parseMembershipObject(memObj, deviceId))
        }

        if (httpCode !in 200..299 || root.getString("status") != "success") {
          storage.clearPremiumServers()
          val msg = root.getString("message").ifBlank { "Premium access denied ($httpCode)." }
          throw IllegalStateException(msg)
        }

        val encryptedObj = root.getObject("encrypted")
        val serversRootObj =
          if (encryptedObj != null) {
            val iv = encryptedObj.getString("iv")
            val ct = encryptedObj.getString("ciphertext")
            val decrypted = KeystoreCryptoManager.decryptTransportEnvelope(token, iv, ct)
            parseObject(decrypted)
          } else {
            root
          }

        val profiles = parsePremiumServersArray(serversRootObj)
        storage.savePremiumServers(profiles)
        profiles
      }
    }

  private fun parsePremiumServersArray(root: JsonObject): List<VpnProfile> {
    val array = root.get("servers")?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
    val parsed = mutableListOf<VpnProfile>()
    for (el in array) {
      if (!el.isJsonObject) continue
      val profile = WebBridgeConfigParser.parse(el.asJsonObject.toString()).getOrNull() ?: continue
      parsed.add(profile)
    }
    return parsed
  }

  private fun parseMembershipObject(
    obj: JsonObject?,
    fallbackDeviceId: String,
  ): PremiumMembershipStatus {
    if (obj == null) return PremiumMembershipStatus(deviceId = fallbackDeviceId)
    val now = System.currentTimeMillis()
    val status = PremiumState.fromWire(obj.getString("status"))
    val expiresEpochMs = obj.getLong("expires_at_epoch_ms", 0L)
    val isPremium =
      obj.getBoolean("is_premium", false) && status == PremiumState.ACTIVE && expiresEpochMs > now
    return PremiumMembershipStatus(
      deviceId = obj.getString("device_id").ifBlank { fallbackDeviceId },
      isPremium = isPremium,
      status = if (!isPremium && status == PremiumState.ACTIVE) PremiumState.EXPIRED else status,
      packageName = obj.getString("package_name").ifBlank { "Free Plan" },
      activatedAt = obj.getString("activated_at"),
      expiresAt = obj.getString("expires_at"),
      expiresAtEpochMs = expiresEpochMs,
      remainingDays = obj.getInt("remaining_days", 0).coerceAtLeast(0),
      lastValidatedEpochMs = now,
      offlineGraceHours = obj.getInt("offline_grace_hours", 6).coerceAtLeast(1),
      message = obj.getString("message").ifBlank { "Free plan active" },
    )
  }

  private fun postJson(
    url: String,
    bodyJson: String,
    deviceId: String,
    deviceToken: String,
  ): Pair<Int, String> {
    require(url.startsWith("https://")) { "Premium API requires HTTPS." }
    val conn =
      (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 15_000
        readTimeout = 15_000
        doInput = true
        doOutput = true
        useCaches = false
        setRequestProperty("Content-Type", "application/json; charset=utf-8")
        setRequestProperty("Accept", "application/json")
        setRequestProperty("X-Device-Id", deviceId)
        if (deviceToken.isNotBlank()) {
          setRequestProperty("X-Device-Token", deviceToken)
        }
      }

    return try {
      OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { writer ->
        writer.write(bodyJson)
        writer.flush()
      }
      val code = conn.responseCode
      val stream = if (code in 200..299) conn.inputStream else conn.errorStream
      val text =
        if (stream != null) {
          BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { it.readText() }
        } else {
          ""
        }
      code to text
    } finally {
      conn.disconnect()
    }
  }

  private fun parseObject(raw: String): JsonObject {
    val el: JsonElement = JsonParser.parseString(raw.trim().removePrefix("\uFEFF"))
    if (!el.isJsonObject) throw IllegalStateException("Expected JSON object.")
    return el.asJsonObject
  }

  private fun JsonObject.getString(key: String): String {
    val el = get(key) ?: return ""
    if (el.isJsonNull) return ""
    return runCatching { el.asString }.getOrDefault("")
  }

  private fun JsonObject.getInt(key: String, default: Int): Int {
    val el = get(key) ?: return default
    if (el.isJsonNull) return default
    return runCatching { el.asInt }.getOrDefault(default)
  }

  private fun JsonObject.getLong(key: String, default: Long): Long {
    val el = get(key) ?: return default
    if (el.isJsonNull) return default
    return runCatching { el.asLong }.getOrDefault(default)
  }

  private fun JsonObject.getBoolean(key: String, default: Boolean): Boolean {
    val el = get(key) ?: return default
    if (el.isJsonNull) return default
    return runCatching { el.asBoolean }.getOrDefault(default)
  }

  private fun JsonObject.getObject(key: String): JsonObject? {
    val el = get(key) ?: return null
    return if (el.isJsonObject) el.asJsonObject else null
  }
}
