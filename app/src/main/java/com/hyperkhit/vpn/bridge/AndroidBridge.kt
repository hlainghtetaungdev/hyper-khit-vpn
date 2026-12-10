package com.hyperkhit.vpn.bridge

import android.webkit.JavascriptInterface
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
  private val onGetDeviceId: () -> String = { "" },
  private val onGetPremiumStatus: () -> String = { "{}" },
  private val onActivatePremium: (String) -> Unit = {},
  private val onRefreshPremiumStatus: () -> Unit = {},
  private val onGetPremiumServers: () -> String = { "[]" },
  private val onConnectServerById: (String) -> Unit = {},
  private val onGetAppVersion: () -> String = { "1.0" },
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
  fun getDeviceId(): String = onGetDeviceId()

  @JavascriptInterface
  fun getPremiumStatus(): String = onGetPremiumStatus()

  @JavascriptInterface
  fun activatePremium(key: String?) {
    onActivatePremium(key.orEmpty().trim())
  }

  @JavascriptInterface
  fun refreshPremiumStatus() {
    onRefreshPremiumStatus()
  }

  @JavascriptInterface
  fun getPremiumServers(): String = onGetPremiumServers()

  @JavascriptInterface
  fun connectServerById(serverId: String?) {
    val cleanId = serverId?.trim().orEmpty()
    if (cleanId.isEmpty()) {
      onConnectError("Invalid server ID.")
      return
    }
    onConnectServerById(cleanId)
  }

  @JavascriptInterface
  fun getAppVersion(): String = onGetAppVersion()

  companion object {
    private val ALLOWED_SCHEMES = setOf("http", "https", "tg")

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
  }
}
