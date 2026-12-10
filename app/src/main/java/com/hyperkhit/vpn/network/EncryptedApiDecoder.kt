package com.hyperkhit.vpn.network

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.stream.JsonReader
import com.hyperkhit.vpn.model.ServerCategory
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.model.VpnProtocol
import com.hyperkhit.vpn.parser.LinkParser
import java.io.StringReader
import java.nio.charset.StandardCharsets
import java.util.Base64

data class ApiNotification(
  val title: String,
  val message: String,
  val actionUrl: String,
  val isActive: Boolean,
)

data class DecodedApiBundle(
  val decodedJson: String,
  val notification: ApiNotification?,
  val servers: List<VpnProfile>,
)

object EncryptedApiDecoder {

  const val DEFAULT_SECRET_KEY = "hsuhsumyat"

  fun decodeEnvelope(
    rawEnvelope: String,
    secretKey: String = DEFAULT_SECRET_KEY,
  ): Result<DecodedApiBundle> = runCatching {
    val cleaned = rawEnvelope.trim().removePrefix("\uFEFF")
    if (cleaned.isEmpty()) {
      throw IllegalStateException("API response is empty.")
    }

    val envelopeElement = parseLenientJson(cleaned)
      ?: throw IllegalStateException("API response is not valid JSON.")
    if (!envelopeElement.isJsonObject) {
      throw IllegalStateException("API response must be a JSON object.")
    }
    val envelopeObj = envelopeElement.asJsonObject

    val decodedJson =
      if (envelopeObj.has("payload")) {
        val encodedPayload = envelopeObj.getString("payload").trim()
        if (encodedPayload.isEmpty()) {
          throw IllegalStateException("Encrypted API payload is empty.")
        }
        decryptPayload(encodedPayload, secretKey)
      } else if (envelopeObj.has("servers") || envelopeObj.has("notification")) {
        // Fallback if backend returns unencrypted JSON directly
        cleaned
      } else {
        throw IllegalStateException("API response missing encrypted payload.")
      }

    parseDecodedJson(decodedJson)
  }

  fun decryptPayload(
    base64Payload: String,
    secretKey: String = DEFAULT_SECRET_KEY,
  ): String {
    val encryptedBytes = decodeFlexibleBase64(base64Payload)
    val keyBytes = secretKey.toByteArray(StandardCharsets.UTF_8)
    if (keyBytes.isEmpty()) {
      throw IllegalStateException("API decryption key must not be empty.")
    }
    val out = ByteArray(encryptedBytes.size)
    for (i in encryptedBytes.indices) {
      val cipherByte = encryptedBytes[i].toInt() and 0xFF
      val keyByte = keyBytes[i % keyBytes.size].toInt() and 0xFF
      out[i] = (cipherByte xor keyByte).toByte()
    }
    return String(out, StandardCharsets.UTF_8)
  }

  fun parseDecodedJson(decodedJson: String): DecodedApiBundle {
    val cleanJson = decodedJson.trim().removePrefix("\uFEFF")
    val rootEl =
      parseLenientJson(cleanJson)
        ?: throw IllegalStateException("Decoded API payload is not valid JSON.")
    if (!rootEl.isJsonObject) {
      throw IllegalStateException("Decoded API payload must be a JSON object.")
    }
    val root = rootEl.asJsonObject

    val notification =
      root.get("notification")?.takeIf { it.isJsonObject }?.asJsonObject?.let { notifObj ->
        ApiNotification(
          title = notifObj.getString("title").trim(),
          message = notifObj.getString("message").trim(),
          actionUrl = notifObj.getString("action_url").trim(),
          isActive = notifObj.getBooleanFlexible("is_active"),
        )
      }

    val servers = mutableListOf<VpnProfile>()
    val seenIds = HashSet<String>()
    var sshCounter = 0

    val serversArray = root.get("servers")?.takeIf { it.isJsonArray }?.asJsonArray
    if (serversArray != null) {
      for (entry in serversArray) {
        if (!entry.isJsonObject) continue
        val obj = entry.asJsonObject
        val idRaw = obj.getString("id").trim()
        val nameRaw = obj.getString("name").trim()
        val protocolRaw = obj.getString("protocol").trim().lowercase()

        val profile =
          if (
            protocolRaw == "ssh" ||
              protocolRaw == "ssh-payload" ||
              protocolRaw == "mec ssh" ||
              (protocolRaw.isEmpty() && obj.getString("payload").isNotBlank() && obj.getString("host").isNotBlank())
          ) {
            sshCounter += 1
            parseSshServerObject(obj, idRaw, nameRaw, sshCounter)
          } else {
            parseV2RayServerObject(obj, idRaw, nameRaw)
          }

        if (profile != null && seenIds.add(profile.id)) {
          servers.add(profile)
        }
      }
    }

    return DecodedApiBundle(
      decodedJson = cleanJson,
      notification = notification,
      servers = servers,
    )
  }

  private fun parseV2RayServerObject(
    obj: JsonObject,
    idRaw: String,
    nameRaw: String,
  ): VpnProfile? {
    val rawUri =
      listOf("raw_uri", "rawLink", "raw_link", "uri", "link")
        .asSequence()
        .map { obj.getString(it).trim() }
        .firstOrNull { it.isNotEmpty() }
        ?: return null

    val parsed = LinkParser.parse(rawUri).getOrNull() ?: return null
    val resolvedId = idRaw.ifBlank { parsed.id }
    val resolvedName = nameRaw.ifBlank { parsed.name }
    return parsed.copy(
      id = resolvedId,
      name = resolvedName,
      isFromSubscription = true,
      category = ServerCategory.ALL_SIM_WIFI,
    )
  }

  private fun parseSshServerObject(
    obj: JsonObject,
    idRaw: String,
    nameRaw: String,
    sshNumber: Int,
  ): VpnProfile? {
    val host =
      obj
        .getString("host")
        .ifBlank { obj.getString("address") }
        .ifBlank { obj.getString("ip") }
        .trim()
    val port = obj.getIntFlexible("port", 80)
    val username = obj.getString("username").ifBlank { obj.getString("user") }.trim()
    val password = obj.getString("password").ifBlank { obj.getString("pass") }
    val payload = obj.getString("payload")
    if (host.isEmpty() || port !in 1..65535 || username.isEmpty() || payload.isBlank()) {
      return null
    }
    val rawLink = "mec-ssh://$username@$host:$port#${payload.hashCode()}"
    return VpnProfile(
      id = idRaw.ifBlank { "ssh_${host}_${port}_$sshNumber" },
      name = nameRaw.ifBlank { "Server $sshNumber" },
      protocol = VpnProtocol.SSH,
      address = host,
      port = port,
      userId = username,
      password = password,
      payload = payload,
      network = "tcp",
      transportSecurity = "none",
      rawLink = rawLink,
      isFromSubscription = true,
      category = ServerCategory.MEC,
    )
  }

  private fun decodeFlexibleBase64(input: String): ByteArray {
    val compact = input.replace("\n", "").replace("\r", "").replace(" ", "")
    if (compact.isEmpty()) {
      throw IllegalStateException("Base64 payload is empty.")
    }
    val normalized = compact.replace('-', '+').replace('_', '/')
    val padLen = (4 - (normalized.length % 4)) % 4
    val padded = normalized + "=".repeat(padLen)
    return Base64.getDecoder().decode(padded)
  }

  private fun parseLenientJson(jsonText: String): JsonElement? =
    runCatching {
      val reader = JsonReader(StringReader(jsonText)).apply { isLenient = true }
      JsonParser.parseReader(reader)
    }.getOrNull()

  private fun JsonObject.getString(key: String): String {
    val el = get(key) ?: return ""
    if (el.isJsonNull) return ""
    return runCatching { el.asString }.getOrDefault("")
  }

  private fun JsonObject.getIntFlexible(key: String, default: Int): Int {
    val el = get(key) ?: return default
    if (el.isJsonNull) return default
    return runCatching {
      if (el.asJsonPrimitive.isNumber) el.asInt else el.asString.trim().toInt()
    }.getOrDefault(default)
  }

  private fun JsonObject.getBooleanFlexible(key: String): Boolean {
    val el = get(key) ?: return false
    if (el.isJsonNull || !el.isJsonPrimitive) return false
    val prim = el.asJsonPrimitive
    return when {
      prim.isBoolean -> prim.asBoolean
      prim.isNumber -> prim.asInt != 0
      prim.isString -> {
        val s = prim.asString.trim().lowercase()
        s == "true" || s == "1" || s == "yes"
      }
      else -> false
    }
  }
}
