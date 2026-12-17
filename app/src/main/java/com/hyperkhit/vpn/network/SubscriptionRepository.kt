package com.hyperkhit.vpn.network

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.hyperkhit.vpn.model.ServerCategory
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.model.VpnProtocol
import com.hyperkhit.vpn.parser.LinkParser
import com.hyperkhit.vpn.parser.MecServerParser
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

object SubscriptionRepository {

  const val API_URL = "https://api.hlainghtetaung.com/vpn-key/api.php"
  const val MEC_API_URL = "https://raw.githubusercontent.com/hlainghtetaungdev/mec/refs/heads/main/ssh.js"
  const val AUTO_UPDATE_INTERVAL_MS = 15L * 60L * 1000L
  const val API_SECRET_KEY = EncryptedApiDecoder.DEFAULT_SECRET_KEY

  suspend fun fetchEncryptedApi(
    apiUrl: String = API_URL,
    mecUrl: String = MEC_API_URL,
  ): Result<DecodedApiBundle> = fetchMainSubscription(apiUrl, mecUrl)

  suspend fun fetchMainSubscription(
    apiUrl: String = API_URL,
    mecUrl: String = MEC_API_URL,
  ): Result<DecodedApiBundle> =
    withContext(Dispatchers.IO) {
      runCatching {
        coroutineScope {
          val mainDeferred = async {
            runCatching {
              val rawBody = downloadTextWithRedirects(apiUrl.trim())
              parseSubscriptionToBundle(rawBody)
            }
          }
          val mecDeferred = async {
            val trimmedMec = mecUrl.trim()
            if (trimmedMec.isEmpty() || trimmedMec == apiUrl.trim()) {
              Result.success(emptyList())
            } else {
              runCatching {
                val rawMec = downloadTextWithRedirects(trimmedMec)
                parseMecSubscription(rawMec)
              }
            }
          }

          val mainResult = mainDeferred.await()
          val mecResult = mecDeferred.await()
          mergeMainAndMecResults(mainResult, mecResult)
        }
      }
    }

  internal fun mergeMainAndMecResults(
    mainResult: Result<DecodedApiBundle>,
    mecResult: Result<List<VpnProfile>>,
  ): DecodedApiBundle {
    val mainBundle = mainResult.getOrNull()
    val mecServers = mecResult.getOrNull().orEmpty()

    if (mainBundle == null && mecServers.isEmpty()) {
      throw (mainResult.exceptionOrNull()
        ?: mecResult.exceptionOrNull()
        ?: IllegalStateException("No valid servers found in subscription response."))
    }

    if (mainBundle == null) {
      return DecodedApiBundle(
        decodedJson = serializeProfilesToCanonicalJson(mecServers),
        notification = null,
        servers = mecServers,
      )
    }

    if (mecServers.isEmpty()) {
      return mainBundle
    }

    val simWifiServers = mainBundle.servers.filter { it.safeCategory == ServerCategory.ALL_SIM_WIFI }
    val mergedServers = simWifiServers + mecServers
    val mergedJson = mergeServersIntoDecodedJson(mainBundle.decodedJson, simWifiServers, mecServers)

    return DecodedApiBundle(
      decodedJson = mergedJson,
      notification = mainBundle.notification,
      servers = mergedServers,
    )
  }

  private fun mergeServersIntoDecodedJson(
    baseDecodedJson: String,
    simWifiServers: List<VpnProfile>,
    mecServers: List<VpnProfile>,
  ): String {
    val rootObj =
      runCatching { JsonParser.parseString(baseDecodedJson).asJsonObject }.getOrNull()
        ?: JsonObject()
    val existingServers = rootObj.get("servers")?.takeIf { it.isJsonArray }?.asJsonArray

    val combinedArray = JsonArray()
    if (existingServers != null) {
      for (entry in existingServers) {
        if (!entry.isJsonObject) continue
        val obj = entry.asJsonObject
        val proto =
          if (obj.has("protocol") && !obj.get("protocol").isJsonNull) {
            obj.get("protocol").asString.trim().lowercase()
          } else {
            ""
          }
        val isSsh =
          proto == "ssh" ||
            proto == "ssh-payload" ||
            proto == "mec ssh" ||
            (proto.isEmpty() && obj.has("payload") && obj.has("host"))
        if (!isSsh) {
          combinedArray.add(obj)
        }
      }
    } else {
      for (profile in simWifiServers) {
        combinedArray.add(profileToJsonObject(profile))
      }
    }

    for (mecProfile in mecServers) {
      combinedArray.add(profileToJsonObject(mecProfile))
    }

    rootObj.add("servers", combinedArray)
    return rootObj.toString()
  }

  suspend fun fetchProfiles(
    subscriptionUrl: String = API_URL
  ): Result<List<VpnProfile>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val rawBody = downloadTextWithRedirects(subscriptionUrl.trim())
        val bundle = parseSubscriptionToBundle(rawBody)
        if (bundle.servers.isEmpty()) {
          throw IllegalStateException("No valid servers found in subscription response.")
        }
        bundle.servers
      }
    }

  suspend fun fetchRawText(url: String): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching { downloadTextWithRedirects(url.trim()) }
    }

  fun parseMecSubscription(rawBody: String): List<VpnProfile> {
    return MecServerParser.parseMecContent(rawBody).map { profile ->
      profile.copy(id = deterministicId("ssh", profile.rawLink))
    }
  }

  fun parseSubscriptionToBundle(rawBody: String): DecodedApiBundle {
    val cleaned = rawBody.trim().removePrefix("\uFEFF")
    if (cleaned.isEmpty()) {
      throw IllegalStateException("Subscription API response is empty.")
    }

    if (cleaned.startsWith("{")) {
      val envelopeBundle = EncryptedApiDecoder.decodeEnvelope(cleaned, API_SECRET_KEY).getOrNull()
      if (envelopeBundle != null && (envelopeBundle.servers.isNotEmpty() || envelopeBundle.notification != null)) {
        return envelopeBundle
      }
    }

    val linkProfiles = parseSubscriptionContent(cleaned)
    if (linkProfiles.isNotEmpty()) {
      return DecodedApiBundle(
        decodedJson = serializeProfilesToCanonicalJson(linkProfiles),
        notification = null,
        servers = linkProfiles,
      )
    }

    val mecProfiles = parseMecSubscription(cleaned)
    if (mecProfiles.isNotEmpty()) {
      return DecodedApiBundle(
        decodedJson = serializeProfilesToCanonicalJson(mecProfiles),
        notification = null,
        servers = mecProfiles,
      )
    }

    throw IllegalStateException("No valid servers found in subscription response.")
  }

  fun parseSubscriptionContent(rawBody: String): List<VpnProfile> {
    val cleaned = rawBody.trim().removePrefix("\uFEFF")
    if (cleaned.isEmpty()) return emptyList()

    val contentToScan =
      if (containsScheme(cleaned)) {
        cleaned
      } else {
        decodeBase64Subscription(cleaned) ?: cleaned
      }

    val seenRawLinks = HashSet<String>()
    val profiles = mutableListOf<VpnProfile>()

    for (line in contentToScan.lines()) {
      val candidate = line.trim()
      if (candidate.isEmpty() || candidate.startsWith("#") || candidate.startsWith("//")) {
        continue
      }
      val parsed = LinkParser.parse(candidate).getOrNull() ?: continue
      if (seenRawLinks.add(parsed.rawLink)) {
        profiles.add(
          parsed.copy(
            id = deterministicId("v2", parsed.rawLink),
            isFromSubscription = true,
            category = ServerCategory.ALL_SIM_WIFI,
          )
        )
      }
    }
    return profiles
  }

  private fun profileToJsonObject(profile: VpnProfile): JsonObject {
    val obj = JsonObject()
    obj.addProperty("id", profile.id)
    obj.addProperty("name", profile.name)
    val protoStr =
      when (profile.protocol) {
        VpnProtocol.VLESS -> "vless"
        VpnProtocol.VMESS -> "vmess"
        VpnProtocol.TROJAN -> "trojan"
        VpnProtocol.SHADOWSOCKS -> "ss"
        VpnProtocol.SSH -> "ssh"
      }
    obj.addProperty("protocol", protoStr)
    if (profile.protocol == VpnProtocol.SSH) {
      obj.addProperty("country", "MEC")
      obj.addProperty("host", profile.address)
      obj.addProperty("port", profile.port)
      obj.addProperty("username", profile.userId)
      obj.addProperty("password", profile.password)
      obj.addProperty("payload", profile.payload)
    } else {
      obj.addProperty("country", profile.countryName)
      obj.addProperty("raw_uri", profile.rawLink)
    }
    return obj
  }

  fun serializeProfilesToCanonicalJson(profiles: List<VpnProfile>): String {
    val serversArray = JsonArray()
    for (profile in profiles) {
      serversArray.add(profileToJsonObject(profile))
    }
    val root = JsonObject()
    root.add("servers", serversArray)
    return root.toString()
  }

  suspend fun measureTcpPingMs(host: String, port: Int, timeoutMs: Int = 2500): Long? =
    withContext(Dispatchers.IO) {
      if (host.isBlank() || port !in 1..65535) return@withContext null
      runCatching {
          val startNanos = System.nanoTime()
          Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), timeoutMs)
          }
          val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L
          elapsedMs.coerceAtLeast(1L)
        }
        .getOrNull()
    }

  private fun deterministicId(prefix: String, seed: String): String {
    val digest =
      MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(StandardCharsets.UTF_8))
    val hex = digest.take(8).joinToString("") { "%02x".format(it) }
    return "${prefix}_$hex"
  }

  private fun containsScheme(text: String): Boolean {
    return text.contains("vmess://", ignoreCase = true) ||
      text.contains("vless://", ignoreCase = true) ||
      text.contains("trojan://", ignoreCase = true) ||
      text.contains("ss://", ignoreCase = true)
  }

  private fun decodeBase64Subscription(input: String): String? {
    val compact = input.replace("\n", "").replace("\r", "").replace(" ", "")
    if (compact.isEmpty()) return null
    val normalized = compact.replace('-', '+').replace('_', '/')
    val padLen = (4 - (normalized.length % 4)) % 4
    val padded = normalized + "=".repeat(padLen)
    return runCatching {
        val bytes = Base64.getDecoder().decode(padded)
        val decoded = String(bytes, StandardCharsets.UTF_8)
        if (containsScheme(decoded)) decoded else null
      }
      .getOrNull()
  }

  private fun downloadTextWithRedirects(initialUrl: String, maxRedirects: Int = 5): String {
    var currentUrl = initialUrl
    repeat(maxRedirects + 1) {
      val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 15_000
        readTimeout = 15_000
        instanceFollowRedirects = false
        useCaches = false
        setRequestProperty("User-Agent", "HyperKhitVPN/1.0")
        setRequestProperty("Accept", "application/json, text/plain, */*")
        setRequestProperty("Cache-Control", "no-cache, no-store, must-revalidate")
      }

      try {
        val code = conn.responseCode
        if (code in 300..399) {
          val location = conn.getHeaderField("Location")
            ?: throw IllegalStateException("Redirect missing Location header ($code).")
          currentUrl = URL(URL(currentUrl), location).toString()
        } else if (code in 200..299) {
          BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use { reader ->
            return reader.readText()
          }
        } else {
          throw IllegalStateException("API server returned HTTP $code.")
        }
      } finally {
        conn.disconnect()
      }
    }
    throw IllegalStateException("Too many redirects while fetching API.")
  }
}
