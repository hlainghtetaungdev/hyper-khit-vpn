package com.hyperkhit.vpn.parser

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.model.VpnProtocol
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Base64

object LinkParser {

  fun parse(rawInput: String): Result<VpnProfile> {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) {
      return Result.failure(IllegalArgumentException("Server key cannot be empty."))
    }

    return runCatching {
      when {
        trimmed.startsWith("vmess://", ignoreCase = true) -> parseVmess(trimmed)
        trimmed.startsWith("vless://", ignoreCase = true) -> parseVless(trimmed)
        trimmed.startsWith("trojan://", ignoreCase = true) -> parseTrojan(trimmed)
        trimmed.startsWith("ss://", ignoreCase = true) -> parseShadowsocks(trimmed)
        else ->
          throw IllegalArgumentException(
            "Unsupported protocol. Expected vmess://, vless://, trojan://, or ss://"
          )
      }
    }
  }

  private fun parseVmess(rawLink: String): VpnProfile {
    val payload = rawLink.substringAfter("://").trim()
    if (payload.isEmpty()) {
      throw IllegalArgumentException("VMess link is missing its Base64 payload.")
    }

    val decodedJson =
      runCatching { decodeBase64Flexible(payload) }
        .getOrElse { throw IllegalArgumentException("Invalid Base64 in VMess link.") }

    val jsonObject =
      runCatching { JsonParser.parseString(decodedJson).asJsonObject }
        .getOrElse { throw IllegalArgumentException("VMess link does not contain valid JSON.") }

    val address = jsonObject.getString("add").trim()
    if (address.isEmpty()) {
      throw IllegalArgumentException("VMess config is missing server address ('add').")
    }

    val port = jsonObject.getInt("port")
    if (port !in 1..65535) {
      throw IllegalArgumentException("VMess config has an invalid port ($port).")
    }

    val uuid = jsonObject.getString("id").trim()
    if (uuid.isEmpty()) {
      throw IllegalArgumentException("VMess config is missing user ID ('id').")
    }

    val remark = jsonObject.getString("ps").trim().ifEmpty { "$address:$port" }
    val alterId = jsonObject.getInt("aid", default = 0).coerceAtLeast(0)
    val security = jsonObject.getString("scy").ifEmpty { jsonObject.getString("security") }.ifEmpty { "auto" }
    val network = jsonObject.getString("net").lowercase().ifEmpty { "tcp" }
    val headerType = jsonObject.getString("type").trim()
    val host = jsonObject.getString("host").trim()
    val path = jsonObject.getString("path").trim()
    val tls = jsonObject.getString("tls").lowercase().ifEmpty { "none" }
    val sni = jsonObject.getString("sni").trim()
    val alpn = jsonObject.getString("alpn").trim()
    val fp = jsonObject.getString("fp").trim()

    return VpnProfile(
      name = remark,
      protocol = VpnProtocol.VMESS,
      address = address,
      port = port,
      userId = uuid,
      alterId = alterId,
      security = security,
      network = network,
      transportSecurity = if (tls == "tls") "tls" else "none",
      sni = sni,
      host = host,
      path = path,
      alpn = alpn,
      fingerprint = fp,
      headerType = headerType,
      rawLink = rawLink,
    )
  }

  private fun parseVless(rawLink: String): VpnProfile {
    val uri =
      runCatching { URI(rawLink) }
        .getOrElse { throw IllegalArgumentException("Malformed VLESS URI syntax.") }

    val uuid = uri.userInfo?.trim().orEmpty()
    if (uuid.isEmpty()) {
      throw IllegalArgumentException("VLESS link is missing user UUID.")
    }

    val hostAddress = unwrapIpv6Brackets(uri.host?.trim().orEmpty())
    if (hostAddress.isEmpty()) {
      throw IllegalArgumentException("VLESS link is missing server address.")
    }

    val port = uri.port
    if (port !in 1..65535) {
      throw IllegalArgumentException("VLESS link has an invalid or missing port.")
    }

    val params = parseQueryParams(uri.rawQuery)
    val fragment = decodeUrlComponent(uri.rawFragment.orEmpty()).trim()
    val remark = fragment.ifEmpty { "$hostAddress:$port" }

    val network = params["type"]?.lowercase()?.ifEmpty { "tcp" } ?: "tcp"
    val transportSecurity = params["security"]?.lowercase()?.ifEmpty { "none" } ?: "none"
    val encryption = params["encryption"]?.ifEmpty { "none" } ?: "none"
    val flow = params["flow"].orEmpty()
    val sni = params["sni"].orEmpty()
    val hostHeader = params["host"].orEmpty()
    val path = params["path"].orEmpty()
    val serviceName = params["serviceName"].orEmpty()
    val alpn = params["alpn"].orEmpty()
    val fp = params["fp"].orEmpty()
    val pbk = params["pbk"].orEmpty()
    val sid = params["sid"].orEmpty()
    val spx = params["spx"].orEmpty()
    val headerType = params["headerType"].orEmpty()

    return VpnProfile(
      name = remark,
      protocol = VpnProtocol.VLESS,
      address = hostAddress,
      port = port,
      userId = uuid,
      encryption = encryption,
      flow = flow,
      network = network,
      transportSecurity = transportSecurity,
      sni = sni,
      host = hostHeader,
      path = path,
      serviceName = serviceName,
      alpn = alpn,
      fingerprint = fp,
      publicKey = pbk,
      shortId = sid,
      spiderX = spx,
      headerType = headerType,
      rawLink = rawLink,
    )
  }

  private fun parseTrojan(rawLink: String): VpnProfile {
    val uri =
      runCatching { URI(rawLink) }
        .getOrElse { throw IllegalArgumentException("Malformed Trojan URI syntax.") }

    val password = decodeUrlComponent(uri.rawUserInfo.orEmpty()).trim()
    if (password.isEmpty()) {
      throw IllegalArgumentException("Trojan link is missing password.")
    }

    val hostAddress = unwrapIpv6Brackets(uri.host?.trim().orEmpty())
    if (hostAddress.isEmpty()) {
      throw IllegalArgumentException("Trojan link is missing server address.")
    }

    val port = uri.port
    if (port !in 1..65535) {
      throw IllegalArgumentException("Trojan link has an invalid or missing port.")
    }

    val params = parseQueryParams(uri.rawQuery)
    val fragment = decodeUrlComponent(uri.rawFragment.orEmpty()).trim()
    val remark = fragment.ifEmpty { "$hostAddress:$port" }

    val network = params["type"]?.lowercase()?.ifEmpty { "tcp" } ?: "tcp"
    val transportSecurity = params["security"]?.lowercase()?.ifEmpty { "tls" } ?: "tls"
    val sni = params["sni"].orEmpty().ifBlank { params["peer"].orEmpty() }
    val hostHeader = params["host"].orEmpty()
    val path = params["path"].orEmpty()
    val serviceName = params["serviceName"].orEmpty()
    val alpn = params["alpn"].orEmpty()
    val fp = params["fp"].orEmpty()
    val pbk = params["pbk"].orEmpty()
    val sid = params["sid"].orEmpty()
    val spx = params["spx"].orEmpty()
    val headerType = params["headerType"].orEmpty()

    return VpnProfile(
      name = remark,
      protocol = VpnProtocol.TROJAN,
      address = hostAddress,
      port = port,
      userId = password,
      network = network,
      transportSecurity = transportSecurity,
      sni = sni,
      host = hostHeader,
      path = path,
      serviceName = serviceName,
      alpn = alpn,
      fingerprint = fp,
      publicKey = pbk,
      shortId = sid,
      spiderX = spx,
      headerType = headerType,
      rawLink = rawLink,
    )
  }

  private fun parseShadowsocks(rawLink: String): VpnProfile {
    val withoutScheme = rawLink.substringAfter("://")
    val hashIndex = withoutScheme.indexOf('#')
    val mainPart = if (hashIndex >= 0) withoutScheme.substring(0, hashIndex) else withoutScheme
    val remark =
      if (hashIndex >= 0) {
        decodeUrlComponent(withoutScheme.substring(hashIndex + 1)).trim()
      } else {
        ""
      }

    // Strip optional SIP002 query string (?plugin=...)
    val queryIndex = mainPart.indexOf('?')
    val authorityPart = if (queryIndex >= 0) mainPart.substring(0, queryIndex) else mainPart

    if (authorityPart.isEmpty()) {
      throw IllegalArgumentException("Shadowsocks link is empty.")
    }

    val method: String
    val password: String
    val address: String
    val port: Int

    if (authorityPart.contains("@")) {
      // SIP002 format: base64(method:password)@host:port (or plain method:password@host:port)
      val atIndex = authorityPart.lastIndexOf('@')
      val userInfoRaw = authorityPart.substring(0, atIndex).trim()
      val hostPortRaw = authorityPart.substring(atIndex + 1).trim().trimEnd('/')

      val userInfoDecoded =
        if (userInfoRaw.contains(":")) {
          decodeUrlComponent(userInfoRaw)
        } else {
          runCatching { decodeBase64Flexible(userInfoRaw) }
            .getOrElse {
              throw IllegalArgumentException("Invalid Base64 credentials in Shadowsocks link.")
            }
        }

      val colonIdx = userInfoDecoded.indexOf(':')
      if (colonIdx <= 0) {
        throw IllegalArgumentException("Shadowsocks credentials must be in method:password format.")
      }
      method = userInfoDecoded.substring(0, colonIdx).trim()
      password = userInfoDecoded.substring(colonIdx + 1)

      val (parsedHost, parsedPort) = parseHostPort(hostPortRaw)
      address = parsedHost
      port = parsedPort
    } else {
      // Legacy format: ss://base64(method:password@host:port)#name
      val decoded =
        runCatching { decodeBase64Flexible(authorityPart.trim().trimEnd('/')) }
          .getOrElse { throw IllegalArgumentException("Invalid Base64 in legacy Shadowsocks link.") }

      val atIndex = decoded.lastIndexOf('@')
      if (atIndex <= 0) {
        throw IllegalArgumentException("Malformed Shadowsocks link: missing '@' separator.")
      }
      val userInfo = decoded.substring(0, atIndex)
      val hostPortRaw = decoded.substring(atIndex + 1).trim()

      val colonIdx = userInfo.indexOf(':')
      if (colonIdx <= 0) {
        throw IllegalArgumentException("Shadowsocks credentials must be in method:password format.")
      }
      method = userInfo.substring(0, colonIdx).trim()
      password = userInfo.substring(colonIdx + 1)

      val (parsedHost, parsedPort) = parseHostPort(hostPortRaw)
      address = parsedHost
      port = parsedPort
    }

    if (method.isEmpty() || password.isEmpty()) {
      throw IllegalArgumentException("Shadowsocks cipher method or password cannot be empty.")
    }
    if (address.isEmpty()) {
      throw IllegalArgumentException("Shadowsocks link is missing server address.")
    }
    if (port !in 1..65535) {
      throw IllegalArgumentException("Shadowsocks link has an invalid port ($port).")
    }

    return VpnProfile(
      name = remark.ifEmpty { "$address:$port" },
      protocol = VpnProtocol.SHADOWSOCKS,
      address = address,
      port = port,
      userId = password,
      security = method,
      network = "tcp",
      transportSecurity = "none",
      rawLink = rawLink,
    )
  }

  private fun parseHostPort(hostPortRaw: String): Pair<String, Int> {
    if (hostPortRaw.startsWith("[")) {
      val closeBracket = hostPortRaw.indexOf(']')
      if (closeBracket < 0) {
        throw IllegalArgumentException("Malformed IPv6 host in server link.")
      }
      val host = hostPortRaw.substring(1, closeBracket).trim()
      val remainder = hostPortRaw.substring(closeBracket + 1)
      if (!remainder.startsWith(":")) {
        throw IllegalArgumentException("Missing port after IPv6 address.")
      }
      val port =
        remainder.substring(1).toIntOrNull()
          ?: throw IllegalArgumentException("Invalid port number.")
      return host to port
    }

    val lastColon = hostPortRaw.lastIndexOf(':')
    if (lastColon <= 0 || lastColon == hostPortRaw.length - 1) {
      throw IllegalArgumentException("Server endpoint must be in host:port format.")
    }
    val host = hostPortRaw.substring(0, lastColon).trim()
    val port =
      hostPortRaw.substring(lastColon + 1).toIntOrNull()
        ?: throw IllegalArgumentException("Invalid port number.")
    return host to port
  }

  private fun parseQueryParams(rawQuery: String?): Map<String, String> {
    if (rawQuery.isNullOrBlank()) return emptyMap()
    val result = linkedMapOf<String, String>()
    for (pair in rawQuery.split('&')) {
      if (pair.isBlank()) continue
      val eqIndex = pair.indexOf('=')
      if (eqIndex > 0) {
        val key = decodeUrlComponent(pair.substring(0, eqIndex))
        val value = decodeUrlComponent(pair.substring(eqIndex + 1))
        result[key] = value
      } else {
        result[decodeUrlComponent(pair)] = ""
      }
    }
    return result
  }

  private fun decodeUrlComponent(value: String): String {
    if (value.isEmpty()) return ""
    return runCatching { URLDecoder.decode(value, StandardCharsets.UTF_8.name()) }.getOrDefault(value)
  }

  private fun unwrapIpv6Brackets(host: String): String {
    return if (host.startsWith("[") && host.endsWith("]") && host.length > 2) {
      host.substring(1, host.length - 1)
    } else {
      host
    }
  }

  private fun decodeBase64Flexible(input: String): String {
    val clean = input.trim().replace("\n", "").replace("\r", "").replace(" ", "")
    val normalized = clean.replace('-', '+').replace('_', '/')
    val padLength = (4 - (normalized.length % 4)) % 4
    val padded = normalized + "=".repeat(padLength)
    val bytes = Base64.getDecoder().decode(padded)
    return String(bytes, StandardCharsets.UTF_8)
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
      }
      .getOrDefault(default)
  }
}
