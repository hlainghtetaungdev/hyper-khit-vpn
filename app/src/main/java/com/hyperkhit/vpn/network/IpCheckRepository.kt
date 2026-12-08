package com.hyperkhit.vpn.network

import androidx.compose.runtime.Immutable
import com.google.gson.JsonParser
import com.hyperkhit.vpn.util.LocationFlagResolver
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
data class IpCheckResult(
  val ip: String,
  val countryName: String,
  val countryFlag: String,
  val isp: String,
  val latencyMs: Long?,
)

@Immutable
sealed interface IpCheckState {
  data object Idle : IpCheckState
  data object Checking : IpCheckState
  @Immutable data class Success(val result: IpCheckResult) : IpCheckState
  @Immutable data class Error(val message: String) : IpCheckState
}

object IpCheckRepository {

  private const val LOCAL_SOCKS_HOST = "127.0.0.1"
  private const val LOCAL_SOCKS_PORT = 10808

  suspend fun checkTunnelIpAndLatency(): Result<IpCheckResult> =
    withContext(Dispatchers.IO) {
      runCatching {
        val socksProxy =
          Proxy(Proxy.Type.SOCKS, InetSocketAddress(LOCAL_SOCKS_HOST, LOCAL_SOCKS_PORT))

        val latencyMs = measure204ThroughProxy(socksProxy)
        val info = fetchIpInfoThroughProxy(socksProxy)
        info.copy(latencyMs = latencyMs ?: info.latencyMs)
      }
    }

  private fun measure204ThroughProxy(proxy: Proxy): Long? {
    return runCatching {
        val startNanos = System.nanoTime()
        val conn =
          (URL(SubscriptionRepository.DEFAULT_204_TEST_URL).openConnection(proxy) as HttpURLConnection)
            .apply {
              requestMethod = "GET"
              connectTimeout = 6_000
              readTimeout = 6_000
              instanceFollowRedirects = false
            }
        try {
          val code = conn.responseCode
          if (code in 200..299) {
            ((System.nanoTime() - startNanos) / 1_000_000L).coerceAtLeast(1L)
          } else {
            null
          }
        } finally {
          conn.disconnect()
        }
      }
      .getOrNull()
  }

  private fun fetchIpInfoThroughProxy(proxy: Proxy): IpCheckResult {
    val primary = runCatching { queryIpWhoIs(proxy) }.getOrNull()
    if (primary != null) return primary

    val secondary = runCatching { queryIpApiCo(proxy) }.getOrNull()
    if (secondary != null) return secondary

    val ipOnly = queryIpify(proxy)
    return IpCheckResult(
      ip = ipOnly,
      countryName = "Connected",
      countryFlag = "🌐",
      isp = "",
      latencyMs = null,
    )
  }

  private fun queryIpWhoIs(proxy: Proxy): IpCheckResult? {
    val body = getTextThroughProxy("https://ipwho.is/", proxy)
    val obj = JsonParser.parseString(body).asJsonObject
    val success = obj.get("success")?.asBoolean ?: true
    if (!success) return null
    val ip = obj.get("ip")?.asString?.trim().orEmpty()
    if (ip.isEmpty()) return null
    val countryCode = obj.get("country_code")?.asString?.trim().orEmpty()
    val countryName =
      obj.get("country")?.asString?.trim()?.takeIf { it.isNotEmpty() }
        ?: LocationFlagResolver.countryNameForIso(countryCode)
        ?: "Unknown"
    val flag =
      if (countryCode.length == 2) LocationFlagResolver.isoToFlagEmoji(countryCode) else "🌐"
    val isp =
      obj.getAsJsonObject("connection")?.get("isp")?.asString?.trim().orEmpty()
    return IpCheckResult(
      ip = ip,
      countryName = countryName,
      countryFlag = flag,
      isp = isp,
      latencyMs = null,
    )
  }

  private fun queryIpApiCo(proxy: Proxy): IpCheckResult? {
    val body = getTextThroughProxy("https://ipapi.co/json/", proxy)
    val obj = JsonParser.parseString(body).asJsonObject
    val ip = obj.get("ip")?.asString?.trim().orEmpty()
    if (ip.isEmpty()) return null
    val countryCode = obj.get("country_code")?.asString?.trim().orEmpty()
    val countryName =
      obj.get("country_name")?.asString?.trim()?.takeIf { it.isNotEmpty() }
        ?: LocationFlagResolver.countryNameForIso(countryCode)
        ?: "Unknown"
    val flag =
      if (countryCode.length == 2) LocationFlagResolver.isoToFlagEmoji(countryCode) else "🌐"
    val isp = obj.get("org")?.asString?.trim().orEmpty()
    return IpCheckResult(
      ip = ip,
      countryName = countryName,
      countryFlag = flag,
      isp = isp,
      latencyMs = null,
    )
  }

  private fun queryIpify(proxy: Proxy): String {
    val body = getTextThroughProxy("https://api.ipify.org?format=json", proxy)
    val obj = JsonParser.parseString(body).asJsonObject
    val ip = obj.get("ip")?.asString?.trim().orEmpty()
    if (ip.isEmpty()) throw IllegalStateException("Unable to verify tunnel IP.")
    return ip
  }

  private fun getTextThroughProxy(urlString: String, proxy: Proxy): String {
    val conn =
      (URL(urlString).openConnection(proxy) as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 8_000
        readTimeout = 8_000
        setRequestProperty("User-Agent", "HyperKhitVPN/1.0")
        setRequestProperty("Accept", "application/json")
      }
    try {
      val code = conn.responseCode
      if (code !in 200..299) {
        throw IllegalStateException("IP checker returned HTTP $code")
      }
      BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use { reader ->
        return reader.readText()
      }
    } finally {
      conn.disconnect()
    }
  }
}
