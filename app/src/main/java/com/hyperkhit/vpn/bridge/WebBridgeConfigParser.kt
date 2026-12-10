package com.hyperkhit.vpn.bridge

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.stream.JsonReader
import com.hyperkhit.vpn.model.ServerCategory
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.model.VpnProtocol
import com.hyperkhit.vpn.parser.LinkParser
import com.hyperkhit.vpn.parser.MecServerParser
import java.io.StringReader
import java.util.UUID

data class PingTarget(val id: String, val host: String, val port: Int)

object WebBridgeConfigParser {

  fun parsePingTargets(serversJson: String): List<PingTarget> {
    val trimmed = serversJson.trim()
    if (trimmed.isEmpty()) return emptyList()
    val root =
      runCatching {
          val reader = JsonReader(StringReader(trimmed)).apply { isLenient = true }
          JsonParser.parseReader(reader)
        }
        .getOrNull()
        ?: return emptyList()
    if (!root.isJsonArray) return emptyList()

    val targets = mutableListOf<PingTarget>()
    val seenIds = HashSet<String>()
    for (el in root.asJsonArray) {
      if (!el.isJsonObject) continue
      val obj = el.asJsonObject
      val id = obj.getString("id").trim()
      if (id.isEmpty() || !seenIds.add(id)) continue

      val directHost =
        obj.getString("host").ifBlank { obj.getString("address") }.ifBlank { obj.getString("ip") }.trim()
      val directPort = obj.getInt("port", default = -1)
      if (directHost.isNotEmpty() && directPort in 1..65535) {
        targets.add(PingTarget(id = id, host = directHost, port = directPort))
        continue
      }

      val embeddedUri =
        listOf("raw_uri", "rawLink", "raw_link", "uri", "link", "url", "key")
          .asSequence()
          .map { obj.getString(it).trim() }
          .firstOrNull { hasSupportedUriScheme(it) }
      if (embeddedUri != null) {
        val parsed = LinkParser.parse(embeddedUri).getOrNull()
        if (parsed != null && parsed.address.isNotBlank() && parsed.port in 1..65535) {
          targets.add(PingTarget(id = id, host = parsed.address, port = parsed.port))
          continue
        }
      }

      val fallback = parse(obj.toString()).getOrNull()
      if (fallback != null && fallback.address.isNotBlank() && fallback.port in 1..65535) {
        targets.add(PingTarget(id = id, host = fallback.address, port = fallback.port))
      }
    }
    return targets
  }

  fun parse(configInput: String): Result<VpnProfile> {
    val trimmed = configInput.trim()
    if (trimmed.isEmpty()) {
      return Result.failure(IllegalArgumentException("Server configuration cannot be empty."))
    }

    if (hasSupportedUriScheme(trimmed)) {
      return LinkParser.parse(trimmed)
    }

    return runCatching {
      val root =
        runCatching {
            val reader = JsonReader(StringReader(trimmed)).apply { isLenient = true }
            JsonParser.parseReader(reader)
          }
          .getOrNull()
          ?: throw IllegalArgumentException("Invalid server JSON configuration.")

      if (!root.isJsonObject) {
        throw IllegalArgumentException("Expected a JSON server object or VPN key URI.")
      }
      val obj = root.asJsonObject

      val overrideId = obj.getString("id").trim()
      val overrideName =
        obj
          .getString("name")
          .ifBlank { obj.getString("remark") }
          .ifBlank { obj.getString("ps") }
          .trim()

      // 1. JSON wrapping a raw URI ("raw_uri", "rawLink", "uri", "link", "url", "key")
      val embeddedUri =
        listOf("raw_uri", "rawLink", "raw_link", "uri", "link", "url", "key")
          .asSequence()
          .map { obj.getString(it).trim() }
          .firstOrNull { hasSupportedUriScheme(it) }

      if (embeddedUri != null) {
        val parsed = LinkParser.parse(embeddedUri).getOrThrow()
        return@runCatching parsed.copy(
          id = overrideId.ifEmpty { parsed.id },
          name = overrideName.ifEmpty { parsed.name },
          category = ServerCategory.ALL_SIM_WIFI,
          isFromSubscription = true,
        )
      }

      // 2. MEC SSH + Custom HTTP Payload config
      val protocolRaw = obj.getString("protocol").trim().lowercase()
      val looksLikeSsh =
        protocolRaw == "ssh" ||
          protocolRaw == "ssh-payload" ||
          protocolRaw == "mec ssh" ||
          (obj.has("payload") &&
            (obj.has("host") || obj.has("address") || obj.has("ip")) &&
            (obj.has("username") || obj.has("user")))

      if (looksLikeSsh) {
        val parsedSsh =
          MecServerParser.parseMecContent(trimmed).firstOrNull()
            ?: throw IllegalArgumentException(
              "SSH config requires host, port, username, password, and payload."
            )
        return@runCatching parsedSsh.copy(
          id = overrideId.ifEmpty { parsedSsh.id },
          name = overrideName.ifEmpty { parsedSsh.name },
          category = ServerCategory.MEC,
          isFromSubscription = true,
        )
      }

      // 3. Structured VLESS / VMess / Trojan / Shadowsocks JSON object
      parseStructuredV2RayObject(obj, protocolRaw, overrideId, overrideName)
    }
  }

  private fun parseStructuredV2RayObject(
    obj: JsonObject,
    protocolRaw: String,
    overrideId: String,
    overrideName: String,
  ): VpnProfile {
    val protocol =
      when (protocolRaw) {
        "vless" -> VpnProtocol.VLESS
        "vmess" -> VpnProtocol.VMESS
        "trojan" -> VpnProtocol.TROJAN
        "ss",
        "shadowsocks" -> VpnProtocol.SHADOWSOCKS
        else ->
          throw IllegalArgumentException(
            "Unsupported protocol '$protocolRaw'. Expected vless, vmess, trojan, ss, or ssh."
          )
      }

    val address =
      obj
        .getString("address")
        .ifBlank { obj.getString("add") }
        .ifBlank { obj.getString("host") }
        .ifBlank { obj.getString("server") }
        .trim()
    if (address.isEmpty()) {
      throw IllegalArgumentException("Server address is missing.")
    }

    val port = obj.getInt("port", default = -1)
    if (port !in 1..65535) {
      throw IllegalArgumentException("Invalid server port ($port).")
    }

    val userId =
      when (protocol) {
        VpnProtocol.SHADOWSOCKS,
        VpnProtocol.TROJAN ->
          obj
            .getString("password")
            .ifBlank { obj.getString("userId") }
            .ifBlank { obj.getString("uuid") }
            .ifBlank { obj.getString("id") }
        else ->
          obj
            .getString("userId")
            .ifBlank { obj.getString("uuid") }
            .ifBlank { obj.getString("id") }
      }.trim()

    if (userId.isEmpty()) {
      throw IllegalArgumentException("Credentials/UUID missing for ${protocol.displayName}.")
    }

    val network =
      obj.getString("network").ifBlank { obj.getString("net") }.lowercase().ifBlank { "tcp" }
    val transportSecurity =
      obj
        .getString("transportSecurity")
        .ifBlank { obj.getString("tls") }
        .ifBlank { obj.getString("security") }
        .lowercase()
        .let { if (it == "tls" || it == "reality") it else "none" }

    val cipher =
      obj
        .getString("method")
        .ifBlank { obj.getString("scy") }
        .ifBlank { obj.getString("security") }
        .ifBlank { if (protocol == VpnProtocol.SHADOWSOCKS) "aes-256-gcm" else "auto" }

    val name = overrideName.ifEmpty { "$address:$port" }
    val id = overrideId.ifEmpty { UUID.randomUUID().toString() }

    return VpnProfile(
      id = id,
      name = name,
      protocol = protocol,
      address = address,
      port = port,
      userId = userId,
      alterId = obj.getInt("alterId", obj.getInt("aid", 0)).coerceAtLeast(0),
      security = cipher,
      encryption = obj.getString("encryption").ifBlank { "none" },
      flow = obj.getString("flow"),
      network = network,
      transportSecurity = transportSecurity,
      sni = obj.getString("sni"),
      host = obj.getString("host"),
      path = obj.getString("path"),
      serviceName = obj.getString("serviceName"),
      alpn = obj.getString("alpn"),
      fingerprint = obj.getString("fingerprint").ifBlank { obj.getString("fp") },
      publicKey = obj.getString("publicKey").ifBlank { obj.getString("pbk") },
      shortId = obj.getString("shortId").ifBlank { obj.getString("sid") },
      spiderX = obj.getString("spiderX").ifBlank { obj.getString("spx") },
      headerType = obj.getString("headerType").ifBlank { obj.getString("type") },
      rawLink = obj.getString("raw_uri").ifBlank { obj.getString("rawLink") },
      isFromSubscription = true,
      category = ServerCategory.ALL_SIM_WIFI,
    )
  }

  private fun hasSupportedUriScheme(value: String): Boolean {
    val lower = value.lowercase()
    return lower.startsWith("vless://") ||
      lower.startsWith("vmess://") ||
      lower.startsWith("trojan://") ||
      lower.startsWith("ss://")
  }

  private fun JsonObject.getString(key: String): String {
    val el: JsonElement = get(key) ?: return ""
    if (el.isJsonNull) return ""
    return runCatching { el.asString }.getOrDefault("")
  }

  private fun JsonObject.getInt(key: String, default: Int = -1): Int {
    val el: JsonElement = get(key) ?: return default
    if (el.isJsonNull) return default
    return runCatching {
      if (el.asJsonPrimitive.isNumber) el.asInt else el.asString.trim().toInt()
    }.getOrDefault(default)
  }
}
