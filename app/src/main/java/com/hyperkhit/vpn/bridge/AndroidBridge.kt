package com.hyperkhit.vpn.bridge

import android.webkit.JavascriptInterface
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.hyperkhit.vpn.model.AppSettings
import com.hyperkhit.vpn.model.DnsPreset
import com.hyperkhit.vpn.model.VpnProfile
import java.net.URI

class AndroidBridge(
  private val onConnectRequested: (VpnProfile) -> Unit,
  private val onConnectError: (String) -> Unit,
  private val onDisconnectRequested: () -> Unit,
  private val onGetVpnStatus: () -> String,
  private val onOpenExternalUrl: (String) -> Unit,
  private val onNativeSyncRequested: () -> Unit = {},
  private val onPingServersRequested: (String) -> Unit = {},
  private val onGetAppVersion: () -> String = { "1.0" },
  private val onGetNetworkSettingsJson: () -> String = { "{}" },
  private val onRequestInstalledApps: () -> Unit = {},
  private val onSetSplitTunneling: (enabled: Boolean, bypassedPackages: Set<String>) -> Unit = { _, _ -> },
  private val onSetDnsConfig: (preset: DnsPreset, primary: String, secondary: String) -> Unit = { _, _, _ -> },
  private val onDnsValidationError: (String) -> Unit = {},
  private val onSetAutoReconnect: (Boolean) -> Unit = {},
  private val onSetKillSwitch: (Boolean) -> Unit = {},
  private val onCheckTunnelIp: () -> Unit = {},
  private val onRunDiagnostics: () -> Unit = {},
) {

  @JavascriptInterface
  fun connectVpn(configJson: String?) {
    val result = WebBridgeConfigParser.parse(configJson.orEmpty())
    result.fold(
      onSuccess = { profile -> onConnectRequested(profile) },
      onFailure = { error ->
        onConnectError(error.message ?: "Invalid VPN server configuration.")
      },
    )
  }

  @JavascriptInterface
  fun disconnectVpn() {
    onDisconnectRequested()
  }

  @JavascriptInterface
  fun getVpnStatus(): String = onGetVpnStatus()

  @JavascriptInterface
  fun openExternalUrl(url: String?) {
    val sanitized = sanitizeExternalUrl(url) ?: return
    onOpenExternalUrl(sanitized)
  }

  @JavascriptInterface
  fun requestNativeSync() {
    onNativeSyncRequested()
  }

  @JavascriptInterface
  fun pingServers(serversJson: String?) {
    val payload = serversJson?.trim().orEmpty()
    if (payload.isNotEmpty()) {
      onPingServersRequested(payload)
    }
  }

  @JavascriptInterface
  fun getAppVersion(): String = onGetAppVersion()

  @JavascriptInterface
  fun getNetworkSettings(): String = onGetNetworkSettingsJson()

  @JavascriptInterface
  fun requestInstalledApps() {
    onRequestInstalledApps()
  }

  @JavascriptInterface
  fun setSplitTunnelingConfig(enabled: Boolean, bypassedPackagesJson: String?) {
    val packages = parsePackageSet(bypassedPackagesJson)
    onSetSplitTunneling(enabled, packages)
  }

  @JavascriptInterface
  fun setDnsConfig(presetName: String?, primaryDns: String?, secondaryDns: String?): Boolean {
    val preset = parseDnsPreset(presetName)
    val primary = primaryDns?.trim().orEmpty()
    val secondary = secondaryDns?.trim().orEmpty()

    if (preset == DnsPreset.CUSTOM) {
      if (!AppSettings.isValidDnsIp(primary)) {
        onDnsValidationError("Enter a valid Primary IPv4 DNS address (e.g., 1.1.1.1).")
        return false
      }
      if (secondary.isNotEmpty() && !AppSettings.isValidDnsIp(secondary)) {
        onDnsValidationError("Enter a valid Secondary IPv4 DNS address or leave blank.")
        return false
      }
    }

    onSetDnsConfig(preset, primary, secondary)
    return true
  }

  @JavascriptInterface
  fun setAutoReconnect(enabled: Boolean) {
    onSetAutoReconnect(enabled)
  }

  @JavascriptInterface
  fun setKillSwitch(enabled: Boolean) {
    onSetKillSwitch(enabled)
  }

  @JavascriptInterface
  fun checkTunnelIp() {
    onCheckTunnelIp()
  }

  @JavascriptInterface
  fun runDiagnostics() {
    onRunDiagnostics()
  }

  companion object {
    private val ALLOWED_SCHEMES = setOf("http", "https", "tg")
    private val PACKAGE_NAME_REGEX = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")

    fun sanitizeExternalUrl(rawUrl: String?): String? {
      val trimmed = rawUrl?.trim().orEmpty()
      if (trimmed.isEmpty()) return null
      val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return null
      val scheme = parsed.scheme?.lowercase().orEmpty()
      if (scheme !in ALLOWED_SCHEMES) return null
      if ((scheme == "http" || scheme == "https") && parsed.host.isNullOrBlank()) {
        return null
      }
      return trimmed
    }

    fun parseDnsPreset(raw: String?): DnsPreset {
      val normalized = raw?.trim()?.uppercase().orEmpty()
      return DnsPreset.entries.firstOrNull { it.name == normalized } ?: DnsPreset.CLOUDFLARE
    }

    fun parsePackageSet(json: String?): Set<String> {
      val trimmed = json?.trim().orEmpty()
      if (trimmed.isEmpty()) return emptySet()
      return runCatching {
          val el = JsonParser.parseString(trimmed)
          if (!el.isJsonArray) return emptySet()
          val arr = el.asJsonArray
          val result = LinkedHashSet<String>(arr.size())
          for (item in arr) {
            if (!item.isJsonPrimitive) continue
            val pkg = item.asString.trim()
            if (PACKAGE_NAME_REGEX.matches(pkg)) {
              result.add(pkg)
            }
          }
          result
        }
        .getOrDefault(emptySet())
    }

    fun serializeNetworkSettings(settings: AppSettings): String {
      val bypassedArr = JsonArray().apply { settings.bypassedPackages.sorted().forEach { add(it) } }
      val dnsArr = JsonArray().apply { settings.effectiveDnsServers.forEach { add(it) } }
      return JsonObject()
        .apply {
          addProperty("splitTunnelingEnabled", settings.splitTunnelingEnabled)
          add("bypassedPackages", bypassedArr)
          addProperty("dnsPreset", settings.dnsPreset.name)
          addProperty("customPrimaryDns", settings.customPrimaryDns)
          addProperty("customSecondaryDns", settings.customSecondaryDns)
          add("effectiveDnsServers", dnsArr)
          addProperty("autoReconnectEnabled", settings.autoReconnect)
          addProperty("killSwitchEnabled", settings.killSwitchEnabled)
        }
        .toString()
    }
  }
}
