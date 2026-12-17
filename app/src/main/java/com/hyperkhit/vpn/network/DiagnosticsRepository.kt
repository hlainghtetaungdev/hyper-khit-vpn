package com.hyperkhit.vpn.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import com.hyperkhit.vpn.model.ConnectionState
import com.hyperkhit.vpn.model.DiagnosticCheckItem
import com.hyperkhit.vpn.model.DiagnosticReport
import com.hyperkhit.vpn.model.DiagnosticStatus
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.vpn.VpnStateHolder
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

object DiagnosticsRepository {

  suspend fun runDiagnostics(
    context: Context,
    selectedProfile: VpnProfile?,
    subscriptionUrl: String,
    dnsServers: List<String>,
  ): DiagnosticReport =
    withContext(Dispatchers.IO) {
      val permissionGranted = runCatching { VpnService.prepare(context) == null }.getOrDefault(false)
      val permissionItem =
        DiagnosticCheckItem(
          id = "vpn_permission",
          title = "VPN Permission",
          detail =
            if (permissionGranted) "System VPN profile authorized"
            else "VPN authorization not yet granted",
          status = if (permissionGranted) DiagnosticStatus.PASS else DiagnosticStatus.WARN,
        )

      val networkItem = checkNetworkCapabilities(context)

      val (subItem, tcpItem, exitIpItem) =
        coroutineScope {
          val subDeferred = async { checkSubscriptionEndpoint(subscriptionUrl) }
          val tcpDeferred = async { checkServerTcpHandshake(selectedProfile) }
          val exitIpDeferred = async { checkTunnelExitIp() }
          Triple(subDeferred.await(), tcpDeferred.await(), exitIpDeferred.await())
        }

      val dnsItem =
        DiagnosticCheckItem(
          id = "dns_config",
          title = "Tunnel DNS Resolvers",
          detail = dnsServers.joinToString(" • ").ifBlank { "1.1.1.1 • 8.8.8.8" },
          status = DiagnosticStatus.PASS,
        )

      val items = listOf(permissionItem, networkItem, subItem, tcpItem, exitIpItem, dnsItem)
      val generatedAt = System.currentTimeMillis()
      val summary = buildSanitizedSummary(generatedAt, items)
      DiagnosticReport(
        generatedAtMillis = generatedAt,
        isRunning = false,
        items = items,
        sanitizedTextSummary = summary,
      )
    }

  private fun checkNetworkCapabilities(context: Context): DiagnosticCheckItem {
    val cm = context.getSystemService(ConnectivityManager::class.java)
    val network = cm?.activeNetwork
    val caps = network?.let { cm.getNetworkCapabilities(it) }
    if (caps == null) {
      return DiagnosticCheckItem(
        id = "network_transport",
        title = "Device Network",
        detail = "No active network detected",
        status = DiagnosticStatus.FAIL,
      )
    }

    val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    val transport =
      when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN Active"
        else -> "Network"
      }

    val status =
      when {
        hasInternet && validated -> DiagnosticStatus.PASS
        hasInternet -> DiagnosticStatus.WARN
        else -> DiagnosticStatus.FAIL
      }
    val detail =
      if (validated) "$transport connected & validated"
      else if (hasInternet) "$transport connected (validating)"
      else "$transport without internet capability"

    return DiagnosticCheckItem(
      id = "network_transport",
      title = "Device Network",
      detail = detail,
      status = status,
    )
  }

  private suspend fun checkSubscriptionEndpoint(url: String): DiagnosticCheckItem {
    val startNanos = System.nanoTime()
    val result =
      runCatching {
        val conn =
          (URL(url.trim()).openConnection() as HttpURLConnection).apply {
            requestMethod = "HEAD"
            connectTimeout = 6_000
            readTimeout = 6_000
            setRequestProperty("User-Agent", "HyperKhitVPN/1.0")
          }
        try {
          val code = conn.responseCode
          code in 200..399 || code == 405
        } finally {
          conn.disconnect()
        }
      }
    val elapsedMs = ((System.nanoTime() - startNanos) / 1_000_000L).coerceAtLeast(1L)
    return if (result.getOrDefault(false)) {
      DiagnosticCheckItem(
        id = "subscription_api",
        title = "Server Sync Endpoint",
        detail = "HTTPS endpoint reachable",
        status = DiagnosticStatus.PASS,
        latencyMs = elapsedMs,
      )
    } else {
      DiagnosticCheckItem(
        id = "subscription_api",
        title = "Server Sync Endpoint",
        detail = "Sync endpoint unreachable",
        status = DiagnosticStatus.WARN,
      )
    }
  }

  private suspend fun checkServerTcpHandshake(profile: VpnProfile?): DiagnosticCheckItem {
    if (profile == null) {
      return DiagnosticCheckItem(
        id = "server_tcp",
        title = "Selected Node Handshake",
        detail = "No server selected yet",
        status = DiagnosticStatus.WARN,
      )
    }

    val ms = SubscriptionRepository.measureTcpPingMs(profile.address, profile.port, timeoutMs = 2500)
    val label = if (profile.isMec) "SSH ${profile.name}" else "${profile.locationFlag} ${profile.name}"
    return if (ms != null) {
      DiagnosticCheckItem(
        id = "server_tcp",
        title = "Selected Node Handshake",
        detail = "$label reachable",
        status = if (ms <= 260L) DiagnosticStatus.PASS else DiagnosticStatus.WARN,
        latencyMs = ms,
      )
    } else {
      DiagnosticCheckItem(
        id = "server_tcp",
        title = "Selected Node Handshake",
        detail = "$label timed out",
        status = DiagnosticStatus.FAIL,
      )
    }
  }

  private suspend fun checkTunnelExitIp(): DiagnosticCheckItem {
    val state = VpnStateHolder.connectionState.value
    if (state != ConnectionState.CONNECTED) {
      return DiagnosticCheckItem(
        id = "tunnel_exit",
        title = "Xray Tunnel Exit",
        detail = "Tunnel inactive (${state.name.lowercase()})",
        status = DiagnosticStatus.WARN,
      )
    }

    val result = IpCheckRepository.checkTunnelIpAndCountry()
    return result.fold(
      onSuccess = { info ->
        DiagnosticCheckItem(
          id = "tunnel_exit",
          title = "Xray Tunnel Exit",
          detail = "${info.countryFlag} ${info.countryName} (${maskIpForSummary(info.ip)})",
          status = DiagnosticStatus.PASS,
          latencyMs = info.rttMs,
        )
      },
      onFailure = {
        DiagnosticCheckItem(
          id = "tunnel_exit",
          title = "Xray Tunnel Exit",
          detail = "SOCKS5 egress verification timed out",
          status = DiagnosticStatus.FAIL,
        )
      },
    )
  }

  fun maskIpForSummary(ip: String): String {
    val trimmed = ip.trim()
    val parts = trimmed.split('.')
    return if (parts.size == 4) {
      "${parts[0]}.${parts[1]}.*.*"
    } else if (trimmed.contains(':')) {
      trimmed.substringBefore(':') + ":*:*:*:*"
    } else {
      trimmed
    }
  }

  fun buildSanitizedSummary(timestampMillis: Long, items: List<DiagnosticCheckItem>): String {
    val timeStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(timestampMillis))
    return buildString {
      appendLine("Hyper Khit VPN Diagnostics ($timeStr)")
      appendLine("----------------------------------------")
      for (item in items) {
        val latency = item.latencyMs?.let { " [${it}ms]" }.orEmpty()
        appendLine("[${item.status.name}] ${item.title}$latency: ${item.detail}")
      }
    }.trim()
  }
}
