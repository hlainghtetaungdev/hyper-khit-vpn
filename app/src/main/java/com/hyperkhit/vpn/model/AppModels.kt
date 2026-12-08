package com.hyperkhit.vpn.model

import androidx.compose.runtime.Immutable

enum class MainTab {
  HOME,
  SERVERS,
  SETTINGS,
}

enum class ThemeMode(val label: String) {
  SYSTEM("System"),
  LIGHT("Light"),
  DARK("Dark"),
}

enum class AppLanguage(val label: String, val code: String) {
  ENGLISH("English", "en"),
  MYANMAR("မြန်မာ", "my"),
}

enum class DnsPreset(
  val label: String,
  val primary: String,
  val secondary: String,
) {
  CLOUDFLARE("Cloudflare", "1.1.1.1", "1.0.0.1"),
  GOOGLE("Google DNS", "8.8.8.8", "8.8.4.4"),
  QUAD9("Quad9", "9.9.9.9", "149.112.112.112"),
  ADGUARD("AdGuard", "94.140.14.14", "94.140.15.15"),
  CUSTOM("Custom", "1.1.1.1", "8.8.8.8"),
}

@Immutable
data class InstalledAppInfo(
  val packageName: String,
  val appName: String,
  val isSystemApp: Boolean = false,
)

@Immutable
data class AppSettings(
  val themeMode: ThemeMode = ThemeMode.LIGHT,
  val language: AppLanguage = AppLanguage.ENGLISH,
  val smartConnectEnabled: Boolean = true,
  val autoReconnect: Boolean = false,
  val splitTunnelingEnabled: Boolean = false,
  val bypassedPackages: Set<String> = emptySet(),
  val killSwitchEnabled: Boolean = false,
  val notificationsEnabled: Boolean = true,
  val dnsPreset: DnsPreset = DnsPreset.CLOUDFLARE,
  val customPrimaryDns: String = "1.1.1.1",
  val customSecondaryDns: String = "8.8.8.8",
  val animationsEnabled: Boolean = true,
  val hapticsEnabled: Boolean = true,
) {
  val effectiveDnsServers: List<String>
    get() =
      when (dnsPreset) {
        DnsPreset.CUSTOM ->
          listOfNotNull(
            customPrimaryDns.trim().takeIf { isValidDnsIp(it) },
            customSecondaryDns.trim().takeIf { isValidDnsIp(it) },
          ).ifEmpty { listOf("1.1.1.1", "8.8.8.8") }
        else -> listOf(dnsPreset.primary, dnsPreset.secondary)
      }

  companion object {
    private val ipv4Regex =
      Regex(
        "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$"
      )

    fun isValidDnsIp(value: String): Boolean {
      val trimmed = value.trim()
      if (trimmed.isEmpty()) return false
      return ipv4Regex.matches(trimmed)
    }
  }
}

@Immutable
data class TrafficSample(
  val timestampMillis: Long,
  val uploadBytesPerSec: Long,
  val downloadBytesPerSec: Long,
)

@Immutable
data class DataUsageStats(
  val totalUploadBytes: Long = 0L,
  val totalDownloadBytes: Long = 0L,
  val sessionsCount: Long = 0L,
  val totalConnectedMillis: Long = 0L,
) {
  val combinedBytes: Long
    get() = (totalUploadBytes + totalDownloadBytes).coerceAtLeast(0L)
}

@Immutable
data class PingHistorySample(
  val timestampMillis: Long,
  val latencyMs: Long?,
)

enum class DiagnosticStatus {
  PASS,
  WARN,
  FAIL,
  CHECKING,
}

@Immutable
data class DiagnosticCheckItem(
  val id: String,
  val title: String,
  val detail: String,
  val status: DiagnosticStatus,
  val latencyMs: Long? = null,
)

@Immutable
data class DiagnosticReport(
  val generatedAtMillis: Long = 0L,
  val isRunning: Boolean = false,
  val items: List<DiagnosticCheckItem> = emptyList(),
  val sanitizedTextSummary: String = "",
)
