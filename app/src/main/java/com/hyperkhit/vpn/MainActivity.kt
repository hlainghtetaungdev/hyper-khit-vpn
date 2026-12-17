package com.hyperkhit.vpn

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.hyperkhit.vpn.bridge.AndroidBridge
import com.hyperkhit.vpn.bridge.WebBridgeConfigParser
import com.hyperkhit.vpn.data.ProfileStorage
import com.hyperkhit.vpn.model.AppSettings
import com.hyperkhit.vpn.model.ConnectionState
import com.hyperkhit.vpn.model.DnsPreset
import com.hyperkhit.vpn.model.InstalledAppInfo
import com.hyperkhit.vpn.model.ServerCategory
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.network.DiagnosticsRepository
import com.hyperkhit.vpn.network.IpCheckRepository
import com.hyperkhit.vpn.network.SubscriptionRepository
import com.hyperkhit.vpn.util.TrafficFormatter
import com.hyperkhit.vpn.vpn.HyperKhitVpnService
import com.hyperkhit.vpn.vpn.TrafficStats
import com.hyperkhit.vpn.vpn.VpnStateHolder
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : ComponentActivity() {

  companion object {
    const val REMOTE_UI_URL = "https://hlainghtetaungdev.github.io/hyper-khit-vpn/"
    const val LOCAL_FALLBACK_URL = "file:///android_asset/index.html"
    private const val REMOTE_HOST = "hlainghtetaungdev.github.io"

    fun buildCacheBustedRemoteUrl(timestampMillis: Long = System.currentTimeMillis()): String {
      return Uri.parse(REMOTE_UI_URL)
        .buildUpon()
        .appendQueryParameter("v", timestampMillis.toString())
        .build()
        .toString()
    }

    fun mapBridgeStatus(state: ConnectionState): String {
      return when (state) {
        ConnectionState.CONNECTED -> "CONNECTED"
        ConnectionState.CONNECTING -> "CONNECTING"
        ConnectionState.DISCONNECTED,
        ConnectionState.DISCONNECTING,
        ConnectionState.ERROR -> "DISCONNECTED"
      }
    }

    fun formatDuration(elapsedMillis: Long): String {
      val totalSeconds = (elapsedMillis / 1000L).coerceAtLeast(0L)
      val hours = totalSeconds / 3600L
      val minutes = (totalSeconds % 3600L) / 60L
      val seconds = totalSeconds % 60L
      return if (hours > 0L) {
        String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
      } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
      }
    }
  }

  private lateinit var rootContainer: FrameLayout
  private lateinit var webView: WebView
  private lateinit var storage: ProfileStorage
  private var pendingConnectProfile: VpnProfile? = null
  private var notificationPromptedThisSession = false
  private var connectedTickerJob: Job? = null
  private var pingServersJob: Job? = null
  private val syncMutex = Mutex()
  private val settingsMutex = Mutex()
  @Volatile private var lastSyncEpochMs: Long = 0L
  @Volatile private var currentAppSettings: AppSettings = AppSettings()
  private var lastPushedSignature: String? = null
  private var installedAppsJob: Job? = null
  private var ipCheckJob: Job? = null
  private var diagnosticsJob: Job? = null

  private val vpnPermissionLauncher =
    registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      val profile = pendingConnectProfile
      pendingConnectProfile = null
      if (result.resultCode == Activity.RESULT_OK && profile != null) {
        startNativeVpn(profile)
      } else {
        val deniedMsg = getString(R.string.error_vpn_permission_denied)
        VpnStateHolder.setError(deniedMsg)
        pushStateToWebView("ERROR", deniedMsg)
      }
    }

  private val notificationPermissionLauncher =
    registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
      val profile = pendingConnectProfile ?: return@registerForActivityResult
      launchVpnWithPermissionCheck(profile)
    }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    storage = ProfileStorage(applicationContext)

    rootContainer =
      FrameLayout(this).apply {
        setBackgroundColor(Color.WHITE)
        layoutParams =
          ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
          )
      }

    ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { view, insets ->
      val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
      view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
      insets
    }

    webView =
      WebView(this).apply {
        layoutParams =
          FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
          )
        setBackgroundColor(Color.WHITE)
      }

    configureWebView(webView)
    rootContainer.addView(webView)
    setContentView(rootContainer)

    setupBackNavigation()
    observeVpnStateForWebView()
    observeNetworkSettingsForWebView()
    startPeriodicApiSync()

    loadRemoteUiWithCacheBusting()
  }

  @SuppressLint("SetJavaScriptEnabled")
  private fun configureWebView(targetWebView: WebView) {
    targetWebView.settings.apply {
      javaScriptEnabled = true
      domStorageEnabled = true
      cacheMode = WebSettings.LOAD_DEFAULT
      loadsImagesAutomatically = true
      useWideViewPort = true
      loadWithOverviewMode = true
      allowFileAccess = false
      allowContentAccess = false
      mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
      setSupportZoom(false)
      builtInZoomControls = false
      displayZoomControls = false
    }

    val bridge =
      AndroidBridge(
        onConnectRequested = { profile -> handleConnectFromBridge(profile) },
        onConnectError = { errorMsg ->
          runOnUiThread {
            VpnStateHolder.setError(errorMsg)
            pushStateToWebView("ERROR", errorMsg)
          }
        },
        onDisconnectRequested = {
          runOnUiThread { HyperKhitVpnService.stop(applicationContext) }
        },
        onGetVpnStatus = { mapBridgeStatus(VpnStateHolder.connectionState.value) },
        onOpenExternalUrl = { safeUrl -> runOnUiThread { openExternalBrowser(safeUrl) } },
        onNativeSyncRequested = { handleNativeSyncRequest() },
        onPingServersRequested = { serversJson -> handlePingServersRequest(serversJson) },
        onGetAppVersion = { BuildConfig.VERSION_NAME },
        onGetNetworkSettingsJson = { AndroidBridge.serializeNetworkSettings(currentAppSettings) },
        onRequestInstalledApps = { handleInstalledAppsRequest() },
        onSetSplitTunneling = { enabled, packages ->
          handleSaveSplitTunneling(enabled, packages)
        },
        onSetDnsConfig = { preset, primary, secondary ->
          handleSaveDnsConfig(preset, primary, secondary)
        },
        onDnsValidationError = { msg -> pushNetworkSettingsFeedback(ok = false, message = msg) },
        onSetAutoReconnect = { enabled -> handleSaveAutoReconnect(enabled) },
        onSetKillSwitch = { enabled -> handleSaveKillSwitch(enabled) },
        onCheckTunnelIp = { handleCheckTunnelIp() },
        onRunDiagnostics = { handleRunDiagnostics() },
      )
    targetWebView.addJavascriptInterface(bridge, "AndroidBridge")

    targetWebView.webViewClient =
      object : WebViewClient() {
        override fun shouldOverrideUrlLoading(
          view: WebView?,
          request: WebResourceRequest?,
        ): Boolean {
          val uri = request?.url ?: return false
          val urlString = uri.toString()
          if (urlString.startsWith("file:///android_asset/")) {
            return false
          }
          val host = uri.host?.lowercase().orEmpty()
          if (host == REMOTE_HOST || host == "www.$REMOTE_HOST") {
            return false
          }
          AndroidBridge.sanitizeExternalUrl(urlString)?.let { openExternalBrowser(it) }
          return true
        }

        override fun onReceivedError(
          view: WebView?,
          request: WebResourceRequest?,
          error: WebResourceError?,
        ) {
          super.onReceivedError(view, request, error)
          if (request?.isForMainFrame == true) {
            triggerOfflineFallback(view)
          }
        }

        override fun onReceivedHttpError(
          view: WebView?,
          request: WebResourceRequest?,
          errorResponse: WebResourceResponse?,
        ) {
          super.onReceivedHttpError(view, request, errorResponse)
          if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 200) >= 400) {
            triggerOfflineFallback(view)
          }
        }

        override fun onPageFinished(view: WebView?, url: String?) {
          super.onPageFinished(view, url)
          lastPushedSignature = null
          emitCurrentVpnSnapshot()
          pushNetworkSettingsToWebView(currentAppSettings)
        }
      }
  }

  private fun loadRemoteUiWithCacheBusting() {
    val cacheBustUrl = buildCacheBustedRemoteUrl()
    val noCacheHeaders =
      mapOf(
        "Cache-Control" to "no-cache, no-store, must-revalidate",
        "Pragma" to "no-cache",
      )
    webView.loadUrl(cacheBustUrl, noCacheHeaders)
  }

  private fun triggerOfflineFallback(view: WebView?) {
    val target = view ?: webView
    if (target.url != LOCAL_FALLBACK_URL) {
      target.loadUrl(LOCAL_FALLBACK_URL)
    }
  }

  private fun setupBackNavigation() {
    onBackPressedDispatcher.addCallback(
      this,
      object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
          if (::webView.isInitialized && webView.canGoBack()) {
            webView.goBack()
          } else {
            isEnabled = false
            onBackPressedDispatcher.onBackPressed()
          }
        }
      },
    )
  }

  private fun startPeriodicApiSync() {
    lastSyncEpochMs = System.currentTimeMillis()
    lifecycleScope.launch {
      repeatOnLifecycle(Lifecycle.State.STARTED) {
        while (isActive) {
          val elapsed = System.currentTimeMillis() - lastSyncEpochMs
          val remaining =
            (SubscriptionRepository.AUTO_UPDATE_INTERVAL_MS - elapsed).coerceAtLeast(0L)
          if (remaining > 0L) {
            delay(remaining)
          }
          performNativeSync(emitCacheFirst = false)
        }
      }
    }
  }

  private fun handleNativeSyncRequest() {
    lifecycleScope.launch(Dispatchers.IO) {
      performNativeSync(emitCacheFirst = true)
    }
  }

  private suspend fun performNativeSync(emitCacheFirst: Boolean) {
    syncMutex.withLock {
      val cachedJson = if (emitCacheFirst) storage.getCachedDecodedApiJson() else null
      if (cachedJson != null && ::webView.isInitialized) {
        val cachedJs = JSONObject.quote(cachedJson)
        val cacheCall =
          "if (typeof window.onNativeApiSync === 'function') { window.onNativeApiSync($cachedJs, true); }"
        webView.post { webView.evaluateJavascript(cacheCall, null) }
      }

      lastSyncEpochMs = System.currentTimeMillis()
      val liveResult =
        SubscriptionRepository.fetchMainSubscription(
          apiUrl = SubscriptionRepository.API_URL,
          mecUrl = SubscriptionRepository.MEC_API_URL,
        )
      liveResult
        .onSuccess { bundle ->
          storage.saveCachedDecodedApiJson(bundle.decodedJson)
          runCatching {
            val simWifi =
              bundle.servers.filter { it.safeCategory == ServerCategory.ALL_SIM_WIFI }
            val mec = bundle.servers.filter { it.safeCategory == ServerCategory.MEC }
            storage.replaceCategoryProfiles(ServerCategory.ALL_SIM_WIFI, simWifi)
            storage.replaceCategoryProfiles(ServerCategory.MEC, mec)
          }
          val liveJs = JSONObject.quote(bundle.decodedJson)
          val liveCall =
            "if (typeof window.onNativeApiSync === 'function') { window.onNativeApiSync($liveJs, false); }"
          if (::webView.isInitialized) {
            webView.post { webView.evaluateJavascript(liveCall, null) }
          }
        }
        .onFailure { err ->
          if (emitCacheFirst && ::webView.isInitialized) {
            val errJs = JSONObject.quote(err.message ?: "Unable to sync servers.")
            val errCall =
              "if (typeof window.onNativeApiSyncError === 'function') { window.onNativeApiSyncError($errJs); }"
            webView.post { webView.evaluateJavascript(errCall, null) }
          }
        }
    }
  }

  private fun handlePingServersRequest(serversJson: String) {
    pingServersJob?.cancel()
    pingServersJob =
      lifecycleScope.launch(Dispatchers.IO) {
        val targets = WebBridgeConfigParser.parsePingTargets(serversJson)
        if (targets.isEmpty()) {
          if (::webView.isInitialized) {
            webView.post {
              webView.evaluateJavascript(
                "if (typeof window.onServerPingsComplete === 'function') { window.onServerPingsComplete(); }",
                null,
              )
            }
          }
          return@launch
        }

        val semaphore = Semaphore(6)
        coroutineScope {
          for (target in targets) {
            launch {
              val pingMs =
                semaphore.withPermit {
                  SubscriptionRepository.measureTcpPingMs(
                    host = target.host,
                    port = target.port,
                    timeoutMs = 2500,
                  )
                }
              val idJs = JSONObject.quote(target.id)
              val msValue = pingMs ?: -1L
              val jsCall =
                "if (typeof window.onServerPingUpdated === 'function') { window.onServerPingUpdated($idJs, $msValue); }"
              if (::webView.isInitialized) {
                webView.post { webView.evaluateJavascript(jsCall, null) }
              }
            }
          }
        }

        if (::webView.isInitialized) {
          webView.post {
            webView.evaluateJavascript(
              "if (typeof window.onServerPingsComplete === 'function') { window.onServerPingsComplete(); }",
              null,
            )
          }
        }
      }
  }

  private fun observeNetworkSettingsForWebView() {
    lifecycleScope.launch {
      repeatOnLifecycle(Lifecycle.State.STARTED) {
        storage.appSettingsFlow.collect { settings ->
          currentAppSettings = settings
          pushNetworkSettingsToWebView(settings)
        }
      }
    }
  }

  private fun pushNetworkSettingsToWebView(settings: AppSettings) {
    if (!::webView.isInitialized) return
    val settingsJson = AndroidBridge.serializeNetworkSettings(settings)
    val call =
      "if (typeof window.onNativeNetworkSettingsUpdated === 'function') { window.onNativeNetworkSettingsUpdated($settingsJson); }"
    webView.post { webView.evaluateJavascript(call, null) }
  }

  private fun pushNetworkSettingsFeedback(ok: Boolean, message: String) {
    if (!::webView.isInitialized) return
    val payload =
      JSONObject()
        .apply {
          put("ok", ok)
          put("message", message)
        }
        .toString()
    val call =
      "if (typeof window.onNativeSettingsFeedback === 'function') { window.onNativeSettingsFeedback($payload); }"
    webView.post { webView.evaluateJavascript(call, null) }
  }

  private fun handleSaveSplitTunneling(enabled: Boolean, bypassedPackages: Set<String>) {
    lifecycleScope.launch(Dispatchers.IO) {
      settingsMutex.withLock {
        storage.setSplitTunneling(enabled)
        storage.setBypassedPackages(bypassedPackages)
        val updated = storage.getAppSettingsSnapshot()
        currentAppSettings = updated
        pushNetworkSettingsToWebView(updated)
      }
      if (VpnStateHolder.connectionState.value == ConnectionState.CONNECTED) {
        pushNetworkSettingsFeedback(
          ok = true,
          message = "Split Tunneling saved. Reconnect VPN to apply.",
        )
      }
    }
  }

  private fun handleSaveDnsConfig(preset: DnsPreset, primary: String, secondary: String) {
    lifecycleScope.launch(Dispatchers.IO) {
      settingsMutex.withLock {
        storage.setDnsConfig(preset, primary, secondary)
        val updated = storage.getAppSettingsSnapshot()
        currentAppSettings = updated
        pushNetworkSettingsToWebView(updated)
      }
      val msg =
        if (VpnStateHolder.connectionState.value == ConnectionState.CONNECTED) {
          "DNS updated (${preset.label}). Reconnect VPN to apply."
        } else {
          "DNS updated to ${preset.label}."
        }
      pushNetworkSettingsFeedback(ok = true, message = msg)
    }
  }

  private fun handleSaveAutoReconnect(enabled: Boolean) {
    lifecycleScope.launch(Dispatchers.IO) {
      settingsMutex.withLock {
        storage.setAutoReconnect(enabled)
        val updated = storage.getAppSettingsSnapshot()
        currentAppSettings = updated
        pushNetworkSettingsToWebView(updated)
      }
    }
  }

  private fun handleSaveKillSwitch(enabled: Boolean) {
    lifecycleScope.launch(Dispatchers.IO) {
      settingsMutex.withLock {
        storage.setKillSwitch(enabled)
        val updated = storage.getAppSettingsSnapshot()
        currentAppSettings = updated
        pushNetworkSettingsToWebView(updated)
      }
      val msg =
        if (enabled) {
          "Kill Switch enabled. Also enable Android 'Block connections without VPN' for OS-level lockdown."
        } else {
          "Kill Switch disabled."
        }
      pushNetworkSettingsFeedback(ok = true, message = msg)
    }
  }

  private fun handleCheckTunnelIp() {
    if (VpnStateHolder.connectionState.value != ConnectionState.CONNECTED) {
      val payload =
        JSONObject()
          .apply {
            put("ok", false)
            put("message", "Connect to a VPN server first to verify your tunnel IP.")
          }
          .toString()
      val call =
        "if (typeof window.onNativeIpCheckResult === 'function') { window.onNativeIpCheckResult($payload); }"
      if (::webView.isInitialized) {
        webView.post { webView.evaluateJavascript(call, null) }
      }
      return
    }
    ipCheckJob?.cancel()
    ipCheckJob =
      lifecycleScope.launch(Dispatchers.IO) {
        val result = IpCheckRepository.checkTunnelIpAndCountry()
        val payload =
          result
            .fold(
              onSuccess = { info ->
                JSONObject().apply {
                  put("ok", true)
                  put("ip", info.ip)
                  put("countryName", info.countryName)
                  put("countryFlag", info.countryFlag)
                  put("isp", info.isp)
                  put("rttMs", info.rttMs ?: 0L)
                }
              },
              onFailure = { err ->
                JSONObject().apply {
                  put("ok", false)
                  put("message", err.message ?: "Unable to verify tunnel IP.")
                }
              },
            )
            .toString()
        val call =
          "if (typeof window.onNativeIpCheckResult === 'function') { window.onNativeIpCheckResult($payload); }"
        if (::webView.isInitialized) {
          webView.post { webView.evaluateJavascript(call, null) }
        }
      }
  }

  private fun handleRunDiagnostics() {
    diagnosticsJob?.cancel()
    diagnosticsJob =
      lifecycleScope.launch(Dispatchers.IO) {
        val selected = runCatching { storage.getSelectedOrFirstProfile() }.getOrNull()
        val settings =
          runCatching { storage.getAppSettingsSnapshot() }.getOrDefault(currentAppSettings)
        val report =
          DiagnosticsRepository.runDiagnostics(
            context = applicationContext,
            selectedProfile = selected,
            subscriptionUrl = SubscriptionRepository.API_URL,
            dnsServers = settings.effectiveDnsServers,
          )
        val itemsArr = JSONArray()
        for (item in report.items) {
          itemsArr.put(
            JSONObject().apply {
              put("id", item.id)
              put("title", item.title)
              put("detail", item.detail)
              put("status", item.status.name)
              if (item.latencyMs != null) {
                put("latencyMs", item.latencyMs)
              }
            }
          )
        }
        val payload =
          JSONObject()
            .apply {
              put("generatedAtMillis", report.generatedAtMillis)
              put("summary", report.sanitizedTextSummary)
              put("items", itemsArr)
            }
            .toString()
        val call =
          "if (typeof window.onNativeDiagnosticsResult === 'function') { window.onNativeDiagnosticsResult($payload); }"
        if (::webView.isInitialized) {
          webView.post { webView.evaluateJavascript(call, null) }
        }
      }
  }

  private fun handleInstalledAppsRequest() {
    installedAppsJob?.cancel()
    installedAppsJob =
      lifecycleScope.launch(Dispatchers.IO) {
        val pm = packageManager
        val selfPkg = packageName
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
              launcherIntent,
              PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()),
            )
          } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
          }

        val apps =
          resolveInfos
            .mapNotNull { info ->
              val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
              if (pkg == selfPkg) return@mapNotNull null
              val label = info.loadLabel(pm).toString().trim().ifEmpty { pkg }
              val appFlags = info.activityInfo?.applicationInfo?.flags ?: 0
              val isSys = (appFlags and ApplicationInfo.FLAG_SYSTEM) != 0
              InstalledAppInfo(
                packageName = pkg,
                appName = label,
                isSystemApp = isSys,
              )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.appName.lowercase(Locale.ROOT) }

        val arr = JSONArray()
        for (app in apps) {
          arr.put(
            JSONObject().apply {
              put("packageName", app.packageName)
              put("appName", app.appName)
              put("isSystemApp", app.isSystemApp)
            }
          )
        }
        val appsJson = arr.toString()
        val call =
          "if (typeof window.onNativeInstalledAppsLoaded === 'function') { window.onNativeInstalledAppsLoaded($appsJson); }"
        if (::webView.isInitialized) {
          webView.post { webView.evaluateJavascript(call, null) }
        }
      }
  }

  private fun handleConnectFromBridge(profile: VpnProfile) {
    lifecycleScope.launch(Dispatchers.IO) {
      settingsMutex.withLock {
        currentAppSettings = storage.getAppSettingsSnapshot()
      }
      runCatching {
        storage.replaceCategoryProfiles(profile.safeCategory, listOf(profile))
        storage.selectProfile(profile.id)
      }

      runOnUiThread {
        pendingConnectProfile = profile
        if (
          !notificationPromptedThisSession &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
              this@MainActivity,
              Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
          notificationPromptedThisSession = true
          notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
          launchVpnWithPermissionCheck(profile)
        }
      }
    }
  }

  private fun launchVpnWithPermissionCheck(profile: VpnProfile) {
    val prepareIntent = VpnService.prepare(this)
    if (prepareIntent != null) {
      pendingConnectProfile = profile
      vpnPermissionLauncher.launch(prepareIntent)
    } else {
      pendingConnectProfile = null
      startNativeVpn(profile)
    }
  }

  private fun startNativeVpn(profile: VpnProfile) {
    HyperKhitVpnService.start(applicationContext, profile)
  }

  private fun observeVpnStateForWebView() {
    lifecycleScope.launch {
      repeatOnLifecycle(Lifecycle.State.STARTED) {
        combine(
            VpnStateHolder.connectionState,
            VpnStateHolder.lastError,
            VpnStateHolder.activeServerName,
            VpnStateHolder.connectedSinceMillis,
            VpnStateHolder.trafficStats,
          ) { state, error, serverName, connectedSince, stats ->
            BridgeSyncSnapshot(state, error, serverName, connectedSince, stats)
          }
          .collect { snapshot ->
            if (snapshot.state == ConnectionState.CONNECTED) {
              ensureConnectedTickerRunning()
            } else {
              connectedTickerJob?.cancel()
              connectedTickerJob = null
            }
            pushSnapshot(snapshot)
          }
      }
    }
  }

  private fun ensureConnectedTickerRunning() {
    if (connectedTickerJob?.isActive == true) return
    connectedTickerJob =
      lifecycleScope.launch {
        while (isActive && VpnStateHolder.connectionState.value == ConnectionState.CONNECTED) {
          emitCurrentVpnSnapshot()
          delay(1_000L)
        }
      }
  }

  private fun emitCurrentVpnSnapshot() {
    pushSnapshot(
      BridgeSyncSnapshot(
        state = VpnStateHolder.connectionState.value,
        error = VpnStateHolder.lastError.value,
        serverName = VpnStateHolder.activeServerName.value,
        connectedSinceMillis = VpnStateHolder.connectedSinceMillis.value,
        stats = VpnStateHolder.trafficStats.value,
      )
    )
  }

  private fun pushSnapshot(snapshot: BridgeSyncSnapshot) {
    val serverLabel = snapshot.serverName?.takeIf { it.isNotBlank() } ?: "Hyper Khit"
    val durationMillis =
      snapshot.connectedSinceMillis?.let { (System.currentTimeMillis() - it).coerceAtLeast(0L) }
        ?: 0L
    val durationStr = formatDuration(durationMillis)
    val downSpeed = TrafficFormatter.formatSpeed(snapshot.stats.downloadSpeedBytesPerSec)
    val upSpeed = TrafficFormatter.formatSpeed(snapshot.stats.uploadSpeedBytesPerSec)

    val (bridgeState, bridgeMessage) =
      when (snapshot.state) {
        ConnectionState.CONNECTING -> "CONNECTING" to "Connecting to $serverLabel..."
        ConnectionState.CONNECTED ->
          "CONNECTED" to "$serverLabel • $durationStr • ↓ $downSpeed ↑ $upSpeed"
        ConnectionState.DISCONNECTING -> "DISCONNECTED" to "Disconnecting..."
        ConnectionState.DISCONNECTED -> "DISCONNECTED" to "Disconnected"
        ConnectionState.ERROR ->
          "ERROR" to (snapshot.error?.takeIf { it.isNotBlank() } ?: "Connection failed.")
      }

    val signature =
      "$bridgeState|$bridgeMessage|${snapshot.stats.totalDownloadBytes}|${snapshot.stats.totalUploadBytes}"
    if (signature == lastPushedSignature) return
    lastPushedSignature = signature

    pushStateToWebView(
      state = bridgeState,
      message = bridgeMessage,
      durationSeconds = durationMillis / 1000L,
      serverName = serverLabel,
      stats = snapshot.stats,
    )
  }

  private fun pushStateToWebView(
    state: String,
    message: String,
    durationSeconds: Long = 0L,
    serverName: String = "",
    stats: TrafficStats = TrafficStats(),
  ) {
    if (!::webView.isInitialized) return
    val stateJs = JSONObject.quote(state)
    val messageJs = JSONObject.quote(message)
    val statsJson =
      JSONObject()
        .apply {
          put("state", state)
          put("message", message)
          put("serverName", serverName)
          put("durationSeconds", durationSeconds)
          put("downloadBps", stats.downloadSpeedBytesPerSec)
          put("uploadBps", stats.uploadSpeedBytesPerSec)
          put("totalDownloadBytes", stats.totalDownloadBytes)
          put("totalUploadBytes", stats.totalUploadBytes)
        }
        .toString()

    val jsCall =
      """
      (function() {
        if (typeof window.onVpnStateChanged === 'function') {
          window.onVpnStateChanged($stateJs, $messageJs);
        }
        if (typeof window.onVpnStatsUpdated === 'function') {
          window.onVpnStatsUpdated($statsJson);
        }
      })();
      """
        .trimIndent()

    webView.post { webView.evaluateJavascript(jsCall, null) }
  }

  private fun openExternalBrowser(url: String) {
    val intent =
      Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    runCatching { startActivity(intent) }
      .onFailure {
        Toast.makeText(this, "No app available to open link.", Toast.LENGTH_SHORT).show()
      }
  }

  override fun onDestroy() {
    connectedTickerJob?.cancel()
    pingServersJob?.cancel()
    installedAppsJob?.cancel()
    ipCheckJob?.cancel()
    diagnosticsJob?.cancel()
    if (::webView.isInitialized) {
      webView.removeJavascriptInterface("AndroidBridge")
      webView.stopLoading()
      rootContainer.removeView(webView)
      webView.destroy()
    }
    super.onDestroy()
  }

  private data class BridgeSyncSnapshot(
    val state: ConnectionState,
    val error: String?,
    val serverName: String?,
    val connectedSinceMillis: Long?,
    val stats: TrafficStats,
  )
}
