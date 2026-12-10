package com.hyperkhit.vpn

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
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
import com.google.gson.JsonParser
import com.google.gson.stream.JsonReader
import com.hyperkhit.vpn.bridge.AndroidBridge
import com.hyperkhit.vpn.bridge.PingTarget
import com.hyperkhit.vpn.bridge.WebBridgeConfigParser
import com.hyperkhit.vpn.data.PremiumStorage
import com.hyperkhit.vpn.data.ProfileStorage
import com.hyperkhit.vpn.model.ConnectionState
import com.hyperkhit.vpn.model.PremiumActivationResult
import com.hyperkhit.vpn.model.PremiumMembershipStatus
import com.hyperkhit.vpn.model.SanitizedServerMetadata
import com.hyperkhit.vpn.model.ServerCategory
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.network.PremiumRepository
import com.hyperkhit.vpn.network.SubscriptionRepository
import com.hyperkhit.vpn.util.TrafficFormatter
import com.hyperkhit.vpn.vpn.HyperKhitVpnService
import com.hyperkhit.vpn.vpn.TrafficStats
import com.hyperkhit.vpn.vpn.VpnStateHolder
import java.io.StringReader
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : ComponentActivity() {

  companion object {
    const val REMOTE_UI_URL = "https://hyperkhitvpn.hlainghtetaung.com/"
    const val LOCAL_FALLBACK_URL = "file:///android_asset/index.html"
    private const val REMOTE_HOST = "hyperkhitvpn.hlainghtetaung.com"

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

  private data class PendingConnectionRequest(
    val profile: VpnProfile,
    val isPremium: Boolean,
  )

  private lateinit var rootContainer: FrameLayout
  private lateinit var webView: WebView
  private lateinit var storage: ProfileStorage
  private lateinit var premiumStorage: PremiumStorage
  private var pendingConnectRequest: PendingConnectionRequest? = null
  private var notificationPromptedThisSession = false
  private var connectedTickerJob: Job? = null
  private var pingServersJob: Job? = null
  private var lastPushedSignature: String? = null

  private val vpnPermissionLauncher =
    registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      val req = pendingConnectRequest
      pendingConnectRequest = null
      if (result.resultCode == Activity.RESULT_OK && req != null) {
        startNativeVpn(req.profile, req.isPremium)
      } else {
        val deniedMsg = getString(R.string.error_vpn_permission_denied)
        VpnStateHolder.setError(deniedMsg)
        pushStateToWebView("ERROR", deniedMsg)
      }
    }

  private val notificationPermissionLauncher =
    registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
      val req = pendingConnectRequest ?: return@registerForActivityResult
      launchVpnWithPermissionCheck(req.profile, req.isPremium)
    }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    storage = ProfileStorage(applicationContext)
    premiumStorage = PremiumStorage(applicationContext)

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
    bootstrapDeviceRegistrationAndPremium()

    loadRemoteUiWithCacheBusting()
  }

  private fun bootstrapDeviceRegistrationAndPremium() {
    lifecycleScope.launch(Dispatchers.IO) {
      val wasPremium = premiumStorage.isPremiumActiveNow()
      val regResult =
        PremiumRepository.ensureDeviceRegistered(premiumStorage, BuildConfig.VERSION_NAME)
      if (regResult.isSuccess) {
        val refreshed =
          PremiumRepository.refreshMembershipStatus(premiumStorage, BuildConfig.VERSION_NAME)
            .getOrNull()
        if (refreshed != null) {
          pushPremiumStatusToWebView(refreshed)
          pushPremiumServersToWebView()
          if (wasPremium && !refreshed.isPremium) {
            pushPremiumExpiredToWebView(refreshed.message)
          }
        }
      }
    }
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
        onConnectRequested = { profile -> handleConnectFromBridge(profile, isPremium = false) },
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
        onGetDeviceId = { premiumStorage.getOrCreateDeviceId() },
        onGetPremiumStatus = {
          membershipToJson(premiumStorage.getMembershipStatus()).toString()
        },
        onActivatePremium = { key -> handleActivatePremiumRequest(key) },
        onRefreshPremiumStatus = { handleRefreshPremiumStatusRequest() },
        onGetPremiumServers = {
          sanitizedMetadataToJsonArray(premiumStorage.getSanitizedPremiumMetadata()).toString()
        },
        onConnectServerById = { serverId -> handleConnectServerById(serverId) },
        onGetAppVersion = { BuildConfig.VERSION_NAME },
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
          pushPremiumStatusToWebView(premiumStorage.getMembershipStatus())
          pushPremiumServersToWebView()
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

  private fun handleNativeSyncRequest() {
    lifecycleScope.launch(Dispatchers.IO) {
      val cachedJson = storage.getCachedDecodedApiJson()
      if (cachedJson != null && ::webView.isInitialized) {
        val cachedJs = JSONObject.quote(cachedJson)
        val cacheCall =
          "if (typeof window.onNativeApiSync === 'function') { window.onNativeApiSync($cachedJs, true); }"
        webView.post { webView.evaluateJavascript(cacheCall, null) }
      }

      val liveResult = SubscriptionRepository.fetchEncryptedApi()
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
          if (cachedJson == null && ::webView.isInitialized) {
            val errJs = JSONObject.quote(err.message ?: "Unable to sync servers.")
            val errCall =
              "if (typeof window.onNativeApiSyncError === 'function') { window.onNativeApiSyncError($errJs); }"
            webView.post { webView.evaluateJavascript(errCall, null) }
          }
        }

      // Sync public metadata for Premium directory + refresh membership status silently
      runCatching { fetchPublicPremiumDirectory() }
      val wasPremium = premiumStorage.isPremiumActiveNow()
      PremiumRepository.refreshMembershipStatus(premiumStorage, BuildConfig.VERSION_NAME)
        .onSuccess { status ->
          pushPremiumStatusToWebView(status)
          pushPremiumServersToWebView()
          if (wasPremium && !status.isPremium) {
            pushPremiumExpiredToWebView(status.message)
          }
        }
    }
  }

  private suspend fun fetchPublicPremiumDirectory() {
    val raw =
      SubscriptionRepository.fetchRawText(SubscriptionRepository.API_URL + "?view=public")
        .getOrNull()
        ?: return
    val el = runCatching { JsonParser.parseString(raw) }.getOrNull() ?: return
    if (!el.isJsonObject) return
    val servers = el.asJsonObject.get("servers")?.takeIf { it.isJsonArray }?.asJsonArray ?: return
    val list = mutableListOf<SanitizedServerMetadata>()
    for (item in servers) {
      if (!item.isJsonObject) continue
      val o = item.asJsonObject
      val tier = runCatching { o.get("access_tier")?.asString }.getOrNull()?.lowercase() ?: "free"
      if (tier != "premium") continue
      val id = runCatching { o.get("id")?.asString }.getOrNull()?.trim().orEmpty()
      if (id.isEmpty()) continue
      list.add(
        SanitizedServerMetadata(
          id = id,
          name = runCatching { o.get("name")?.asString }.getOrNull().orEmpty().ifBlank { "Premium Server" },
          protocol = runCatching { o.get("protocol")?.asString }.getOrNull().orEmpty().ifBlank { "vless" },
          country = runCatching { o.get("country")?.asString }.getOrNull().orEmpty().ifBlank { "Global" },
          accessTier = "premium",
          locked = true,
          priority = runCatching { o.get("priority")?.asInt }.getOrNull() ?: 0,
          recommended = (runCatching { o.get("recommended")?.asInt }.getOrNull() ?: 0) != 0,
          tag = runCatching { o.get("tag")?.asString }.getOrNull().orEmpty(),
          maintenance = (runCatching { o.get("maintenance")?.asInt }.getOrNull() ?: 0) != 0,
        )
      )
    }
    premiumStorage.savePublicPremiumDirectory(list)
  }

  private fun handleActivatePremiumRequest(rawKey: String) {
    lifecycleScope.launch(Dispatchers.IO) {
      val result =
        PremiumRepository.activatePremiumKey(premiumStorage, rawKey, BuildConfig.VERSION_NAME)
      pushActivationResultToWebView(result)
      pushPremiumStatusToWebView(result.membership)
      pushPremiumServersToWebView()
    }
  }

  private fun handleRefreshPremiumStatusRequest() {
    lifecycleScope.launch(Dispatchers.IO) {
      val wasPremium = premiumStorage.isPremiumActiveNow()
      runCatching { fetchPublicPremiumDirectory() }
      val result =
        PremiumRepository.refreshMembershipStatus(premiumStorage, BuildConfig.VERSION_NAME)
      val status = result.getOrElse { premiumStorage.getMembershipStatus() }
      pushPremiumStatusToWebView(status)
      pushPremiumServersToWebView()
      if (wasPremium && !status.isPremium) {
        pushPremiumExpiredToWebView(status.message)
      }
    }
  }

  private fun handleConnectServerById(serverId: String) {
    lifecycleScope.launch(Dispatchers.IO) {
      val premiumCandidate = premiumStorage.getPublicPremiumDirectory().any { it.id == serverId }
      val storedPremium = premiumStorage.getPremiumServerById(serverId)

      if (storedPremium != null) {
        if (!premiumStorage.isPremiumActiveNow()) {
          val status = premiumStorage.getMembershipStatus()
          pushPremiumStatusToWebView(status)
          pushPremiumServersToWebView()
          val msg = "Premium membership required or expired."
          pushPremiumExpiredToWebView(msg)
          runOnUiThread {
            VpnStateHolder.setError(msg)
            pushStateToWebView("ERROR", msg)
          }
          return@launch
        }
        handleConnectFromBridge(storedPremium, isPremium = true)
        return@launch
      }

      if (premiumCandidate || !premiumStorage.isPremiumActiveNow()) {
        // Attempted to connect to a Premium server without active membership, or server needs sync
        val isPremiumNow = premiumStorage.isPremiumActiveNow()
        if (isPremiumNow) {
          // Try fetching latest authorized Premium servers and resolve ID
          val synced = PremiumRepository.fetchAuthorizedPremiumServers(premiumStorage).getOrNull()
          val matched = synced?.firstOrNull { it.id == serverId }
          if (matched != null) {
            handleConnectFromBridge(matched, isPremium = true)
            return@launch
          }
        } else if (premiumCandidate) {
          val msg = "This server requires an active Premium membership."
          pushPremiumStatusToWebView(premiumStorage.getMembershipStatus())
          runOnUiThread {
            VpnStateHolder.setError(msg)
            pushStateToWebView("ERROR", msg)
          }
          return@launch
        }
      }

      // Check Free storage fallback
      val freeMatch = storage.getProfilesSnapshot().firstOrNull { it.id == serverId }
      if (freeMatch != null) {
        handleConnectFromBridge(freeMatch, isPremium = false)
      } else {
        val msg = "Server configuration not found. Please refresh servers."
        runOnUiThread {
          VpnStateHolder.setError(msg)
          pushStateToWebView("ERROR", msg)
        }
      }
    }
  }

  private fun handlePingServersRequest(serversJson: String) {
    pingServersJob?.cancel()
    pingServersJob =
      lifecycleScope.launch(Dispatchers.IO) {
        val directTargets = WebBridgeConfigParser.parsePingTargets(serversJson)
        val mergedById = LinkedHashMap<String, PingTarget>()
        for (t in directTargets) {
          mergedById[t.id] = t
        }

        // Resolve ID-only ping requests (used for unlocked Premium servers without exposing hosts to JS)
        if (premiumStorage.isPremiumActiveNow()) {
          val premiumVaultById = premiumStorage.getPremiumServers().associateBy { it.id }
          runCatching {
            val reader = JsonReader(StringReader(serversJson.trim())).apply { isLenient = true }
            val root = JsonParser.parseReader(reader)
            if (root.isJsonArray) {
              for (el in root.asJsonArray) {
                if (!el.isJsonObject) continue
                val id = runCatching { el.asJsonObject.get("id")?.asString }.getOrNull()?.trim().orEmpty()
                if (id.isNotEmpty() && !mergedById.containsKey(id)) {
                  val match = premiumVaultById[id]
                  if (match != null && match.address.isNotBlank() && match.port in 1..65535) {
                    mergedById[id] = PingTarget(id = id, host = match.address, port = match.port)
                  }
                }
              }
            }
          }
        }

        val targets = mergedById.values.toList()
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

  private fun handleConnectFromBridge(profile: VpnProfile, isPremium: Boolean = false) {
    lifecycleScope.launch(Dispatchers.IO) {
      if (!isPremium) {
        runCatching {
          storage.replaceCategoryProfiles(profile.safeCategory, listOf(profile))
          storage.selectProfile(profile.id)
        }
      } else {
        if (!premiumStorage.isPremiumActiveNow()) {
          val msg = "Premium membership required to connect to Premium servers."
          runOnUiThread {
            VpnStateHolder.notifyPremiumExpired(msg)
            pushStateToWebView("ERROR", msg)
          }
          return@launch
        }
      }

      runOnUiThread {
        pendingConnectRequest = PendingConnectionRequest(profile, isPremium)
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
          launchVpnWithPermissionCheck(profile, isPremium)
        }
      }
    }
  }

  private fun launchVpnWithPermissionCheck(profile: VpnProfile, isPremium: Boolean) {
    val prepareIntent = VpnService.prepare(this)
    if (prepareIntent != null) {
      pendingConnectRequest = PendingConnectionRequest(profile, isPremium)
      vpnPermissionLauncher.launch(prepareIntent)
    } else {
      pendingConnectRequest = null
      startNativeVpn(profile, isPremium)
    }
  }

  private fun startNativeVpn(profile: VpnProfile, isPremium: Boolean) {
    HyperKhitVpnService.start(applicationContext, profile, isPremium = isPremium)
  }

  private fun observeVpnStateForWebView() {
    lifecycleScope.launch {
      repeatOnLifecycle(Lifecycle.State.STARTED) {
        launch {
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

        launch {
          VpnStateHolder.premiumExpiredMessage.collect { expiredMsg ->
            if (!expiredMsg.isNullOrBlank()) {
              pushPremiumExpiredToWebView(expiredMsg)
              pushPremiumStatusToWebView(premiumStorage.getMembershipStatus())
              pushPremiumServersToWebView()
              VpnStateHolder.clearPremiumExpired()
            }
          }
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

  private fun pushActivationResultToWebView(result: PremiumActivationResult) {
    if (!::webView.isInitialized) return
    val json =
      JSONObject()
        .apply {
          put("success", result.success)
          put("code", result.code)
          put("message", result.message)
          put("membership", membershipToJson(result.membership))
        }
        .toString()
    val js = "if (typeof window.onPremiumActivationResult === 'function') { window.onPremiumActivationResult($json); }"
    webView.post { webView.evaluateJavascript(js, null) }
  }

  private fun pushPremiumStatusToWebView(status: PremiumMembershipStatus) {
    if (!::webView.isInitialized) return
    val json = membershipToJson(status).toString()
    val js = "if (typeof window.onPremiumStatusChanged === 'function') { window.onPremiumStatusChanged($json); }"
    webView.post { webView.evaluateJavascript(js, null) }
  }

  private fun pushPremiumServersToWebView() {
    if (!::webView.isInitialized) return
    val json =
      sanitizedMetadataToJsonArray(premiumStorage.getSanitizedPremiumMetadata()).toString()
    val js = "if (typeof window.onPremiumServersUpdated === 'function') { window.onPremiumServersUpdated($json); }"
    webView.post { webView.evaluateJavascript(js, null) }
  }

  private fun pushPremiumExpiredToWebView(reason: String) {
    if (!::webView.isInitialized) return
    val reasonJs = JSONObject.quote(reason)
    val js = "if (typeof window.onPremiumExpired === 'function') { window.onPremiumExpired($reasonJs); }"
    webView.post { webView.evaluateJavascript(js, null) }
  }

  private fun membershipToJson(status: PremiumMembershipStatus): JSONObject {
    return JSONObject().apply {
      put("deviceId", status.deviceId)
      put("isPremium", status.isPremium)
      put("status", status.status.wireValue)
      put("packageName", status.packageName)
      put("activatedAt", status.activatedAt)
      put("expiresAt", status.expiresAt)
      put("expiresAtEpochMs", status.expiresAtEpochMs)
      put("remainingDays", status.remainingDays)
      put("lastValidatedEpochMs", status.lastValidatedEpochMs)
      put("offlineGraceHours", status.offlineGraceHours)
      put("message", status.message)
    }
  }

  private fun sanitizedMetadataToJsonArray(list: List<SanitizedServerMetadata>): JSONArray {
    val arr = JSONArray()
    for (item in list) {
      arr.put(
        JSONObject().apply {
          put("id", item.id)
          put("name", item.name)
          put("protocol", item.protocol)
          put("country", item.country)
          put("access_tier", item.accessTier)
          put("locked", item.locked)
          put("priority", item.priority)
          put("recommended", item.recommended)
          put("tag", item.tag)
          put("maintenance", item.maintenance)
        }
      )
    }
    return arr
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
