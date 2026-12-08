package com.hyperkhit.vpn.network

import android.content.Context
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.parser.LinkParser
import com.hyperkhit.vpn.xray.XrayConfigBuilder
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import libv2ray.Libv2ray

object SubscriptionRepository {

  const val DEFAULT_SUBSCRIPTION_URL = "https://api.hlainghtetaung.com/vpn-key/api.php"
  const val DEFAULT_204_TEST_URL = "https://www.gstatic.com/generate_204"

  @Volatile private var coreEnvInitialized = false

  suspend fun fetchProfiles(
    subscriptionUrl: String = DEFAULT_SUBSCRIPTION_URL
  ): Result<List<VpnProfile>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val rawBody = downloadTextWithRedirects(subscriptionUrl.trim())
        val profiles = parseSubscriptionContent(rawBody)
        if (profiles.isEmpty()) {
          throw IllegalStateException(
            "No valid VMess, VLESS, Trojan, or Shadowsocks keys found in subscription."
          )
        }
        profiles
      }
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
        profiles.add(parsed.copy(isFromSubscription = true))
      }
    }
    return profiles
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

  suspend fun measureRealProxyPingMs(
    context: Context,
    profile: VpnProfile,
    testUrl: String = DEFAULT_204_TEST_URL,
  ): Long? =
    withContext(Dispatchers.IO) {
      runCatching {
          if (!coreEnvInitialized) {
            synchronized(this@SubscriptionRepository) {
              if (!coreEnvInitialized) {
                Libv2ray.initCoreEnv(context.filesDir.absolutePath, "")
                coreEnvInitialized = true
              }
            }
          }
          val configJson = XrayConfigBuilder.buildDelayTestConfigJson(profile)
          val delayMs = Libv2ray.measureOutboundDelay(configJson, testUrl)
          if (delayMs > 0L) delayMs else null
        }
        .getOrNull()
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
        setRequestProperty("User-Agent", "HyperKhitVPN/1.0")
        setRequestProperty("Accept", "text/plain, */*")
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
          throw IllegalStateException("Subscription server returned HTTP $code.")
        }
      } finally {
        conn.disconnect()
      }
    }
    throw IllegalStateException("Too many redirects while fetching subscription.")
  }
}
