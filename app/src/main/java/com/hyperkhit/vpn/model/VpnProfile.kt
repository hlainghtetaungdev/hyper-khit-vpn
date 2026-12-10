package com.hyperkhit.vpn.model

import androidx.compose.runtime.Immutable
import com.hyperkhit.vpn.util.LocationFlagResolver
import java.util.UUID

enum class VpnProtocol(val displayName: String) {
  VMESS("VMess"),
  VLESS("VLESS"),
  TROJAN("Trojan"),
  SHADOWSOCKS("Shadowsocks"),
  SSH("SSH"),
}

enum class ServerCategory(val label: String) {
  ALL_SIM_WIFI("All SIM & WiFi"),
  MEC("MEC"),
}

enum class ConnectionState {
  DISCONNECTED,
  CONNECTING,
  CONNECTED,
  DISCONNECTING,
  ERROR,
}

@Immutable
sealed interface PingStatus {
  data object Idle : PingStatus
  data object Measuring : PingStatus
  @Immutable data class Success(val latencyMs: Long) : PingStatus
  data object Timeout : PingStatus
}

@Immutable
data class VpnProfile(
  val id: String = UUID.randomUUID().toString(),
  val name: String,
  val protocol: VpnProtocol,
  val address: String,
  val port: Int,
  val userId: String = "",
  val alterId: Int = 0,
  val security: String = "auto",
  val encryption: String = "none",
  val flow: String = "",
  val network: String = "tcp",
  val transportSecurity: String = "none",
  val sni: String = "",
  val host: String = "",
  val path: String = "",
  val serviceName: String = "",
  val alpn: String = "",
  val fingerprint: String = "",
  val publicKey: String = "",
  val shortId: String = "",
  val spiderX: String = "",
  val headerType: String = "",
  val rawLink: String = "",
  val importedAtMillis: Long = System.currentTimeMillis(),
  val isFromSubscription: Boolean = false,
  val category: ServerCategory = ServerCategory.ALL_SIM_WIFI,
  val password: String = "",
  val payload: String = "",
) {
  @Suppress("USELESS_ELVIS")
  val safeCategory: ServerCategory
    get() = category ?: ServerCategory.ALL_SIM_WIFI

  val isMec: Boolean
    get() = safeCategory == ServerCategory.MEC

  val endpointSummary: String
    get() = "$address:$port"

  val locationFlag: String
    get() =
      if (isMec) "📡"
      else LocationFlagResolver.resolveLocation(name = name, address = address).flag

  val countryName: String
    get() =
      if (isMec) "MEC"
      else LocationFlagResolver.resolveLocation(name = name, address = address).countryName

  val transportBadge: String
    get() {
      if (protocol == VpnProtocol.SSH) return "SSH • HTTP Payload"
      val net = network.uppercase()
      val tls =
        when (transportSecurity.lowercase()) {
          "tls" -> "TLS"
          "reality" -> "REALITY"
          else -> null
        }
      return if (tls != null) "$net • $tls" else net
    }
}
