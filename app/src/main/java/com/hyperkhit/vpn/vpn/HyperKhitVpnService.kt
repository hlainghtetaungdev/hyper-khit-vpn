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
import com.hyperkhit.vpn.MainActivity
import com.hyperkhit.vpn.R
import com.hyperkhit.vpn.data.ProfileStorage
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.util.TrafficFormatter
import com.hyperkhit.vpn.xray.XrayConfigBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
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

    const val ACTION_CONNECT = "com.hyperkhit.vpn.action.CONNECT"
    const val ACTION_DISCONNECT = "com.hyperkhit.vpn.action.DISCONNECT"
    const val EXTRA_PROFILE_JSON = "extra_profile_json"

    fun start(context: Context, profile: VpnProfile) {
      val intent =
        Intent(context, HyperKhitVpnService::class.java).apply {
          action = ACTION_CONNECT
          putExtra(EXTRA_PROFILE_JSON, Gson().toJson(profile))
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

  private var vpnInterface: ParcelFileDescriptor? = null
  private var coreController: CoreController? = null
  private var connectJob: Job? = null
  private var statsJob: Job? = null
  private var reconnectJob: Job? = null
  private var currentProfile: VpnProfile? = null
  private var networkCallback: ConnectivityManager.NetworkCallback? = null
  @Volatile private var lastNetworkHandle: Long? = null
  @Volatile private var isDisconnecting = false

  override fun onCreate() {
    super.onCreate()
    storage = ProfileStorage(applicationContext)
    createNotificationChannel()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_DISCONNECT -> {
        isDisconnecting = true
        serviceScope.launch { storage.setWasConnectedByUser(false) }
        disconnectAndStop()
        return START_NOT_STICKY
      }

      ACTION_CONNECT -> {
        isDisconnecting = false
        val profileJson = intent.getStringExtra(EXTRA_PROFILE_JSON)
        val profile =
          profileJson?.let { runCatching { gson.fromJson(it, VpnProfile::class.java) }.getOrNull() }
        if (profile == null) {
          VpnStateHolder.setError("Invalid VPN server profile.")
          requestTileUpdate(applicationContext)
          stopSelf()
          return START_NOT_STICKY
        }

        currentProfile = profile
        serviceScope.launch { storage.setWasConnectedByUser(true) }
        VpnStateHolder.setConnecting(profile)
        requestTileUpdate(applicationContext)
        promoteToForeground(
          title = getString(R.string.vpn_notification_connecting),
          subtitle = "${profile.locationFlag} ${profile.name}",
        )

        registerNetworkObserver()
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
    connectJob =
      serviceScope.launch {
        try {
          stopCoreAndCloseTun()

          val tunPfd = establishTunInterface(profile)
          vpnInterface = tunPfd
          val tunFd = tunPfd.fd

          Libv2ray.initCoreEnv(filesDir.absolutePath, "")
          val controller =
            Libv2ray.newCoreController(
              object : CoreCallbackHandler {
                override fun startup(): Long {
                  Log.i(TAG, "Xray core startup callback")
                  VpnStateHolder.setConnected(profile)
                  requestTileUpdate(applicationContext)
                  promoteToForeground(
                    title = getString(R.string.vpn_notification_title),
                    subtitle = "${profile.locationFlag} ${profile.name}",
                  )
                  return 0L
                }

                override fun shutdown(): Long {
                  Log.i(TAG, "Xray core shutdown callback")
                  return 0L
                }

                override fun onEmitStatus(code: Long, message: String?): Long {
                  Log.d(TAG, "Xray status [$code]: ${message.orEmpty()}")
                  return 0L
                }
              }
            )
          coreController = controller

          val xrayConfigJson = XrayConfigBuilder.buildConfigJson(profile)
          controller.startLoop(xrayConfigJson, tunFd)

          if (controller.isRunning) {
            VpnStateHolder.setConnected(profile)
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
          Log.e(TAG, "Failed to establish VPN tunnel", t)
          stopCoreAndCloseTun()
          unregisterNetworkObserver()
          VpnStateHolder.setError(t.message ?: "Failed to start Xray VPN tunnel.")
          requestTileUpdate(applicationContext)
          stopForegroundCompat()
          stopSelf()
        }
      }
  }

  private fun registerNetworkObserver() {
    if (networkCallback != null) return
    val cm = getSystemService(ConnectivityManager::class.java) ?: return
    val request =
      NetworkRequest.Builder()
        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        .build()

    val callback =
      object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
          val handle = network.networkHandle
          val prev = lastNetworkHandle
          lastNetworkHandle = handle
          if (prev != null && prev != handle && !isDisconnecting) {
            scheduleNetworkChangeReconnect()
          }
        }
      }

    runCatching {
      cm.registerNetworkCallback(request, callback)
      networkCallback = callback
    }
  }

  private fun unregisterNetworkObserver() {
    val cb = networkCallback ?: return
    networkCallback = null
    val cm = getSystemService(ConnectivityManager::class.java) ?: return
    runCatching { cm.unregisterNetworkCallback(cb) }
  }

  private fun scheduleNetworkChangeReconnect() {
    val profile = currentProfile ?: return
    reconnectJob?.cancel()
    reconnectJob =
      serviceScope.launch {
        val autoReconnect = runCatching { storage.autoReconnectFlow.first() }.getOrDefault(false)
        if (!autoReconnect || isDisconnecting) return@launch
        delay(1_200L)
        if (!isDisconnecting && currentProfile?.id == profile.id) {
          Log.i(TAG, "Underlying network changed; auto-reconnecting Xray tunnel")
          VpnStateHolder.setConnecting(profile)
          requestTileUpdate(applicationContext)
          promoteToForeground(
            title = getString(R.string.vpn_notification_connecting),
            subtitle = "${profile.locationFlag} ${profile.name}",
          )
          startTunnel(profile)
        }
      }
  }

  private fun startTrafficPolling(controller: CoreController, profile: VpnProfile) {
    statsJob?.cancel()
    statsJob =
      serviceScope.launch {
        var lastTick = System.currentTimeMillis()
        while (isActive && controller.isRunning) {
          delay(1_000L)
          val now = System.currentTimeMillis()
          val elapsed = (now - lastTick).coerceAtLeast(250L)
          lastTick = now

          val rawStats =
            runCatching { controller.queryAllOutboundTrafficStats() }.getOrNull()
          val (deltaUp, deltaDown) = parseTrafficStatsString(rawStats)
          VpnStateHolder.addTrafficDelta(deltaUp, deltaDown, elapsed)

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

  private fun establishTunInterface(profile: VpnProfile): ParcelFileDescriptor {
    val builder =
      Builder()
        .setSession("Hyper Khit - ${profile.name}")
        .setMtu(1500)
        .addAddress("10.0.0.2", 30)
        .addRoute("0.0.0.0", 0)
        .addDnsServer("1.1.1.1")
        .addDnsServer("8.8.8.8")

    try {
      builder.addDisallowedApplication(packageName)
    } catch (e: Exception) {
      Log.w(TAG, "Could not disallow own package from VPN", e)
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      builder.setMetered(false)
    }

    return builder.establish()
      ?: throw IllegalStateException("Android VpnService.Builder.establish() returned null.")
  }

  private fun disconnectAndStop() {
    connectJob?.cancel()
    statsJob?.cancel()
    reconnectJob?.cancel()
    unregisterNetworkObserver()
    serviceScope.launch {
      stopCoreAndCloseTun()
      VpnStateHolder.setDisconnected()
      requestTileUpdate(applicationContext)
      stopForegroundCompat()
      stopSelf()
    }
  }

  private fun stopCoreAndCloseTun() {
    statsJob?.cancel()
    statsJob = null
    try {
      coreController?.let { controller ->
        if (controller.isRunning) {
          controller.stopLoop()
        }
      }
    } catch (e: Throwable) {
      Log.w(TAG, "Error stopping Xray core loop", e)
    } finally {
      coreController = null
    }

    try {
      vpnInterface?.close()
    } catch (e: Throwable) {
      Log.w(TAG, "Error closing TUN interface", e)
    } finally {
      vpnInterface = null
    }
  }

  override fun onRevoke() {
    super.onRevoke()
    isDisconnecting = true
    serviceScope.launch { storage.setWasConnectedByUser(false) }
    disconnectAndStop()
  }

  override fun onDestroy() {
    unregisterNetworkObserver()
    stopCoreAndCloseTun()
    VpnStateHolder.setDisconnected()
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
    val openAppIntent =
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val openAppPendingIntent =
      PendingIntent.getActivity(
        this,
        0,
        openAppIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val disconnectIntent =
      Intent(this, HyperKhitVpnService::class.java).apply { action = ACTION_DISCONNECT }
    val disconnectPendingIntent =
      PendingIntent.getService(
        this,
        1,
        disconnectIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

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
