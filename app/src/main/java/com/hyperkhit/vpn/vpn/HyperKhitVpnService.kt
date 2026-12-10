package com.hyperkhit.vpn.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.service.quicksettings.TileService
import android.util.Log
import androidx.core.app.NotificationCompat
import com.google.gson.Gson
import com.hyperkhit.vpn.BuildConfig
import com.hyperkhit.vpn.MainActivity
import com.hyperkhit.vpn.R
import com.hyperkhit.vpn.data.PremiumStorage
import com.hyperkhit.vpn.data.ProfileStorage
import com.hyperkhit.vpn.model.ConnectionState
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.model.VpnProtocol
import com.hyperkhit.vpn.network.PremiumRepository
import com.hyperkhit.vpn.ssh.SshTunnelManager
import com.hyperkhit.vpn.util.TrafficFormatter
import com.hyperkhit.vpn.xray.XrayConfigBuilder
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray

class HyperKhitVpnService : VpnService() {

  companion object {
    private const val TAG = "HyperKhitVpnService"
    private const val NOTIFICATION_ID = 1001
    private const val CHANNEL_ID = "hyper_khit_vpn_tunnel"
    private const val USAGE_FLUSH_INTERVAL_TICKS = 15

    const val ACTION_CONNECT = "com.hyperkhit.vpn.action.CONNECT"
    const val ACTION_DISCONNECT = "com.hyperkhit.vpn.action.DISCONNECT"
    const val EXTRA_PROFILE_JSON = "extra_profile_json"
    const val EXTRA_IS_PREMIUM = "extra_is_premium"

    fun start(context: Context, profile: VpnProfile, isPremium: Boolean = false) {
      val intent =
        Intent(context, HyperKhitVpnService::class.java).apply {
          action = ACTION_CONNECT
          putExtra(EXTRA_PROFILE_JSON, Gson().toJson(profile))
          putExtra(EXTRA_IS_PREMIUM, isPremium)
        }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.startForegroundService(intent)
      } else {
        context.startService(intent)
      }
    }

    fun stop(context: Context) {
      val intent =
        Intent(context, HyperKhitVpnService::class.java).apply { action = ACTION_DISCONNECT }
      context.startService(intent)
    }

    fun requestTileUpdate(context: Context) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        runCatching {
          TileService.requestListeningState(
            context,
            ComponentName(context, HyperKhitTileService::class.java),
          )
        }
      }
    }

    fun parseTrafficStatsString(statsRaw: String?): Pair<Long, Long> {
      if (statsRaw.isNullOrBlank()) return 0L to 0L
      var uplink = 0L
      var downlink = 0L
      for (entry in statsRaw.split(';')) {
        if (entry.isBlank()) continue
        val parts = entry.split(',')
        if (parts.size < 3) continue
        val tag = parts[0].trim()
        val direction = parts[1].trim()
        val value = parts[2].trim().toLongOrNull() ?: 0L
        if (tag == "proxy" && value > 0L) {
          when (direction) {
            "uplink" -> uplink += value
            "downlink" -> downlink += value
          }
        }
      }
      return uplink to downlink
    }
  }

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val gson = Gson()
  private lateinit var storage: ProfileStorage
  private lateinit var premiumStorage: PremiumStorage
  private lateinit var openAppPendingIntent: PendingIntent
  private lateinit var disconnectPendingIntent: PendingIntent

  @Volatile private var vpnInterface: ParcelFileDescriptor? = null
  @Volatile private var coreController: CoreController? = null
  @Volatile private var activeProfile: VpnProfile? = null
  @Volatile private var activeProfileIsPremium: Boolean = false
  @Volatile private var activeDnsServers: List<String> = XrayConfigBuilder.DEFAULT_DNS_SERVERS
  private val sshTunnelManager = SshTunnelManager()

  private var connectJob: Job? = null
  private var statsJob: Job? = null
  private var reconnectJob: Job? = null

  private var pendingUpBytes = 0L
  private var pendingDownBytes = 0L
  private var pendingDurationMillis = 0L
  private val usageLock = Any()

  private var connectivityManager: ConnectivityManager? = null
  private var networkCallback: ConnectivityManager.NetworkCallback? = null
  private val callbackRegistered = AtomicBoolean(false)
  private val networkLostObserved = AtomicBoolean(false)
  private var autoReconnectAttempts = 0

  override fun onCreate() {
    super.onCreate()
    storage = ProfileStorage(applicationContext)
    premiumStorage = PremiumStorage(applicationContext)
    createNotificationChannel()
    initCachedPendingIntents()
    registerNetworkCallbackSafe()
  }

  private fun initCachedPendingIntents() {
    val openAppIntent =
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    openAppPendingIntent =
      PendingIntent.getActivity(
        this,
        0,
        openAppIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val disconnectIntent =
      Intent(this, HyperKhitVpnService::class.java).apply { action = ACTION_DISCONNECT }
    disconnectPendingIntent =
      PendingIntent.getService(
        this,
        1,
        disconnectIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_DISCONNECT -> {
        disconnectAndStop(userRequested = true)
        return START_NOT_STICKY
      }

      ACTION_CONNECT -> {
        val profileJson = intent.getStringExtra(EXTRA_PROFILE_JSON)
        val isPremium = intent.getBooleanExtra(EXTRA_IS_PREMIUM, false)
        val profile =
          profileJson?.let { runCatching { gson.fromJson(it, VpnProfile::class.java) }.getOrNull() }
        if (profile == null) {
          VpnStateHolder.setError("Invalid VPN server profile.")
          requestTileUpdate(applicationContext)
          stopSelf()
          return START_NOT_STICKY
        }

        if (isPremium && !premiumStorage.isPremiumActiveNow()) {
          val msg = "Active Premium membership required to connect to Premium servers."
          VpnStateHolder.notifyPremiumExpired(msg)
          requestTileUpdate(applicationContext)
          stopSelf()
          return START_NOT_STICKY
        }

        activeProfile = profile
        activeProfileIsPremium = isPremium
        networkLostObserved.set(false)
        autoReconnectAttempts = 0

        VpnStateHolder.setConnecting(profile, activeDnsServers)
        requestTileUpdate(applicationContext)
        promoteToForeground(
          title = getString(R.string.vpn_notification_connecting),
          subtitle = "${profile.locationFlag} ${profile.name}",
        )

        startTunnel(profile)
        return START_STICKY
      }

      else -> {
        stopSelf()
        return START_NOT_STICKY
      }
    }
  }

  private fun startTunnel(profile: VpnProfile) {
    connectJob?.cancel()
    statsJob?.cancel()
    reconnectJob?.cancel()

    connectJob =
      serviceScope.launch {
        try {
          flushPendingUsageStats()
          stopCoreAndCloseTun()

          val settings = storage.getAppSettingsSnapshot()
          val dnsServers = XrayConfigBuilder.sanitizeDnsServers(settings.effectiveDnsServers)
          activeDnsServers = dnsServers
          VpnStateHolder.setConnecting(profile, dnsServers)

          val localSocksPort =
            if (profile.protocol == VpnProtocol.SSH) {
              sshTunnelManager.start(profile) { socket -> protect(socket) }
            } else {
              10809
            }

          val tunPfd = establishTunInterface(profile, dnsServers, settings)
          vpnInterface = tunPfd
          val tunFd = tunPfd.fd

          Libv2ray.initCoreEnv(filesDir.absolutePath, "")
          val controller =
            Libv2ray.newCoreController(
              object : CoreCallbackHandler {
                override fun startup(): Long {
                  Log.i(TAG, "Xray core started")
                  VpnStateHolder.setConnected(profile, dnsServers)
                  requestTileUpdate(applicationContext)
                  promoteToForeground(
                    title = getString(R.string.vpn_notification_title),
                    subtitle = "${profile.locationFlag} ${profile.name}",
                  )
                  return 0L
                }

                override fun shutdown(): Long {
                  Log.i(TAG, "Xray core shutdown")
                  return 0L
                }

                override fun onEmitStatus(code: Long, message: String?): Long {
                  return 0L
                }
              }
            )
          coreController = controller

          val xrayConfigJson =
            XrayConfigBuilder.buildConfigJson(
              profile = profile,
              dnsServers = dnsServers,
              localSocksPort = localSocksPort,
            )
          controller.startLoop(xrayConfigJson, tunFd)

          if (controller.isRunning) {
            autoReconnectAttempts = 0
            VpnStateHolder.setConnected(profile, dnsServers)
            storage.incrementSessionCount()
            requestTileUpdate(applicationContext)
            promoteToForeground(
              title = getString(R.string.vpn_notification_title),
              subtitle = "${profile.locationFlag} ${profile.name}",
            )
            startTrafficPolling(controller, profile)
          } else {
            throw IllegalStateException("Xray core did not enter running state.")
          }
        } catch (t: Throwable) {
          Log.e(TAG, "Failed to establish VPN tunnel: ${t.javaClass.simpleName}")
          stopCoreAndCloseTun()
          val settings = runCatching { storage.getAppSettingsSnapshot() }.getOrNull()
          val canAttemptAutoReconnect =
            (settings?.autoReconnect == true || settings?.killSwitchEnabled == true) &&
              !VpnStateHolder.lastDisconnectWasUserRequested &&
              autoReconnectAttempts < 2

          if (canAttemptAutoReconnect) {
            scheduleAutoReconnect(profile, delayMs = 2_500L)
          } else {
            VpnStateHolder.setError("Failed to start secure VPN tunnel.")
            requestTileUpdate(applicationContext)
            stopForegroundCompat()
            stopSelf()
          }
        }
      }
  }

  private fun startTrafficPolling(controller: CoreController, profile: VpnProfile) {
    statsJob?.cancel()
    statsJob =
      serviceScope.launch {
        var lastTick = System.currentTimeMillis()
        var tickCount = 0
        while (isActive && controller.isRunning) {
          delay(1_000L)
          val now = System.currentTimeMillis()
          val elapsed = (now - lastTick).coerceAtLeast(250L)
          lastTick = now

          val rawStats =
            runCatching { controller.queryAllOutboundTrafficStats() }.getOrNull()
          val (deltaUp, deltaDown) = parseTrafficStatsString(rawStats)
          VpnStateHolder.addTrafficDelta(deltaUp, deltaDown, elapsed)

          synchronized(usageLock) {
            pendingUpBytes += deltaUp
            pendingDownBytes += deltaDown
            pendingDurationMillis += elapsed
          }

          tickCount++
          if (tickCount >= USAGE_FLUSH_INTERVAL_TICKS) {
            tickCount = 0
            flushPendingUsageStats()
          }

          if (activeProfileIsPremium) {
            val statusNow = premiumStorage.getMembershipStatus()
            if (!statusNow.isPremium) {
              VpnStateHolder.notifyPremiumExpired(
                statusNow.message.ifBlank { "Premium membership has expired." }
              )
              disconnectAndStop(userRequested = false)
              break
            }
            if (tickCount == 0 && (now - statusNow.lastValidatedEpochMs) >= 300_000L) {
              val refreshed =
                PremiumRepository.refreshMembershipStatus(premiumStorage, BuildConfig.VERSION_NAME)
                  .getOrNull()
              if (refreshed != null && !refreshed.isPremium) {
                VpnStateHolder.notifyPremiumExpired(
                  refreshed.message.ifBlank { "Premium membership expired or revoked." }
                )
                disconnectAndStop(userRequested = false)
                break
              }
            }
          }

          val snapshot = VpnStateHolder.trafficStats.value
          val speedSummary =
            "${profile.locationFlag} ${profile.name}  •  ↑ ${TrafficFormatter.formatSpeed(snapshot.uploadSpeedBytesPerSec)}  ↓ ${TrafficFormatter.formatSpeed(snapshot.downloadSpeedBytesPerSec)}"
          updateNotification(
            title = getString(R.string.vpn_notification_title),
            subtitle = speedSummary,
          )
        }
      }
  }

  private suspend fun flushPendingUsageStats() {
    val up: Long
    val down: Long
    val duration: Long
    synchronized(usageLock) {
      up = pendingUpBytes
      down = pendingDownBytes
      duration = pendingDurationMillis
      pendingUpBytes = 0L
      pendingDownBytes = 0L
      pendingDurationMillis = 0L
    }
    if (up > 0L || down > 0L || duration > 0L) {
      storage.recordDataUsageDelta(up, down, duration)
    }
  }

  private fun registerNetworkCallbackSafe() {
    val cm = getSystemService(ConnectivityManager::class.java) ?: return
    connectivityManager = cm
    val callback =
      object : ConnectivityManager.NetworkCallback() {
        override fun onLost(network: Network) {
          if (VpnStateHolder.connectionState.value == ConnectionState.CONNECTED) {
            networkLostObserved.set(true)
          }
        }

        override fun onAvailable(network: Network) {
          if (!networkLostObserved.compareAndSet(true, false)) return
          val profile = activeProfile ?: return
          if (VpnStateHolder.lastDisconnectWasUserRequested) return

          serviceScope.launch {
            val settings = runCatching { storage.getAppSettingsSnapshot() }.getOrNull()
            if (settings?.autoReconnect == true && autoReconnectAttempts < 3) {
              scheduleAutoReconnect(profile, delayMs = 1_200L)
            }
          }
        }
      }
    networkCallback = callback

    val request =
      NetworkRequest.Builder()
        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        .build()

    runCatching {
      cm.registerNetworkCallback(request, callback)
      callbackRegistered.set(true)
    }
  }

  private fun unregisterNetworkCallbackSafe() {
    if (!callbackRegistered.compareAndSet(true, false)) return
    val cm = connectivityManager ?: return
    val cb = networkCallback ?: return
    runCatching { cm.unregisterNetworkCallback(cb) }
    networkCallback = null
  }

  private fun scheduleAutoReconnect(profile: VpnProfile, delayMs: Long) {
    reconnectJob?.cancel()
    autoReconnectAttempts++
    reconnectJob =
      serviceScope.launch {
        VpnStateHolder.setConnecting(profile, activeDnsServers)
        requestTileUpdate(applicationContext)
        promoteToForeground(
          title = getString(R.string.vpn_notification_connecting),
          subtitle = "${profile.locationFlag} ${profile.name}",
        )
        delay(delayMs * autoReconnectAttempts)
        if (!VpnStateHolder.lastDisconnectWasUserRequested) {
          startTunnel(profile)
        }
      }
  }

  private fun establishTunInterface(
    profile: VpnProfile,
    dnsServers: List<String>,
    settings: com.hyperkhit.vpn.model.AppSettings,
  ): ParcelFileDescriptor {
    val builder =
      Builder()
        .setSession("Hyper Khit - ${profile.name}")
        .setMtu(1500)
        .addAddress("10.0.0.2", 30)
        .addRoute("0.0.0.0", 0)

    XrayConfigBuilder.sanitizeDnsServers(dnsServers).forEach { dns ->
      builder.addDnsServer(dns)
    }

    // Exempt app process (WebView UI + subscription API fetches) from TUN routing to prevent loops
    try {
      builder.addDisallowedApplication(packageName)
    } catch (e: Exception) {
      Log.w(TAG, "Could not disallow own package from VPN")
    }

    if (settings.splitTunnelingEnabled && settings.bypassedPackages.isNotEmpty()) {
      for (bypassPkg in settings.bypassedPackages) {
        if (bypassPkg != packageName) {
          runCatching { builder.addDisallowedApplication(bypassPkg) }
        }
      }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      builder.setMetered(false)
    }

    return builder.establish()
      ?: throw IllegalStateException("Android VpnService.Builder.establish() returned null.")
  }

  private fun disconnectAndStop(userRequested: Boolean) {
    connectJob?.cancel()
    statsJob?.cancel()
    reconnectJob?.cancel()
    VpnStateHolder.setDisconnecting(userRequested = userRequested)
    requestTileUpdate(applicationContext)
    serviceScope.launch {
      flushPendingUsageStats()
      stopCoreAndCloseTun()
      VpnStateHolder.setDisconnected(userRequested = userRequested)
      requestTileUpdate(applicationContext)
      stopForegroundCompat()
      stopSelf()
    }
  }

  private fun stopCoreAndCloseTun() {
    statsJob?.cancel()
    statsJob = null
    runCatching { sshTunnelManager.stop() }
    try {
      coreController?.let { controller ->
        if (controller.isRunning) {
          controller.stopLoop()
        }
      }
    } catch (e: Throwable) {
      Log.w(TAG, "Error stopping Xray core loop")
    } finally {
      coreController = null
    }

    try {
      vpnInterface?.close()
    } catch (e: Throwable) {
      Log.w(TAG, "Error closing TUN interface")
    } finally {
      vpnInterface = null
    }
  }

  override fun onRevoke() {
    super.onRevoke()
    disconnectAndStop(userRequested = true)
  }

  override fun onDestroy() {
    unregisterNetworkCallbackSafe()
    connectJob?.cancel()
    reconnectJob?.cancel()
    statsJob?.cancel()
    stopCoreAndCloseTun()
    VpnStateHolder.setDisconnected(userRequested = true)
    requestTileUpdate(applicationContext)
    serviceScope.cancel()
    super.onDestroy()
  }

  private fun promoteToForeground(title: String, subtitle: String) {
    val notification = buildNotification(title, subtitle)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      startForeground(
        NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
      )
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }
  }

  private fun updateNotification(title: String, subtitle: String) {
    val manager = getSystemService(NotificationManager::class.java) ?: return
    manager.notify(NOTIFICATION_ID, buildNotification(title, subtitle))
  }

  private fun stopForegroundCompat() {
    stopForeground(STOP_FOREGROUND_REMOVE)
  }

  private fun buildNotification(title: String, subtitle: String): Notification {
    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_vpn_notification)
      .setContentTitle(title)
      .setContentText(subtitle)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setContentIntent(openAppPendingIntent)
      .addAction(
        R.drawable.ic_vpn_notification,
        getString(R.string.action_disconnect),
        disconnectPendingIntent,
      )
      .build()
  }

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = getSystemService(NotificationManager::class.java) ?: return
      val channel =
        NotificationChannel(
            CHANNEL_ID,
            getString(R.string.vpn_notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
          )
          .apply {
            description = getString(R.string.vpn_notification_channel_desc)
            setShowBadge(false)
          }
      manager.createNotificationChannel(channel)
    }
  }
}
