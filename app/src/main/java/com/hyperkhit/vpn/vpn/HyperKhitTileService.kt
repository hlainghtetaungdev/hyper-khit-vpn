package com.hyperkhit.vpn.vpn

import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.hyperkhit.vpn.MainActivity
import com.hyperkhit.vpn.R
import com.hyperkhit.vpn.data.ProfileStorage
import com.hyperkhit.vpn.model.ConnectionState
import com.hyperkhit.vpn.network.SubscriptionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class HyperKhitTileService : TileService() {

  private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var stateCollectorJob: Job? = null

  override fun onStartListening() {
    super.onStartListening()
    stateCollectorJob?.cancel()
    stateCollectorJob =
      tileScope.launch {
        VpnStateHolder.connectionState.collect { state ->
          updateTileAppearance(state, VpnStateHolder.activeServerName.value)
        }
      }
  }

  override fun onStopListening() {
    stateCollectorJob?.cancel()
    stateCollectorJob = null
    super.onStopListening()
  }

  override fun onClick() {
    super.onClick()
    val currentState = VpnStateHolder.connectionState.value
    if (currentState == ConnectionState.DISCONNECTING) {
      return
    }
    if (
      currentState == ConnectionState.CONNECTED || currentState == ConnectionState.CONNECTING
    ) {
      HyperKhitVpnService.stop(applicationContext)
      updateTileAppearance(ConnectionState.DISCONNECTING, null)
      return
    }

    val prepareIntent = VpnService.prepare(applicationContext)
    if (prepareIntent != null) {
      launchMainActivity()
      return
    }

    tileScope.launch(Dispatchers.IO) {
      val storage = ProfileStorage(applicationContext)
      var profile = storage.getSelectedOrFirstProfile()
      if (profile == null) {
        val bundle = SubscriptionRepository.fetchEncryptedApi().getOrNull()
        if (bundle != null && bundle.servers.isNotEmpty()) {
          storage.saveCachedDecodedApiJson(bundle.decodedJson)
          val simWifi =
            bundle.servers.filter {
              it.safeCategory == com.hyperkhit.vpn.model.ServerCategory.ALL_SIM_WIFI
            }
          val mec =
            bundle.servers.filter {
              it.safeCategory == com.hyperkhit.vpn.model.ServerCategory.MEC
            }
          storage.replaceCategoryProfiles(
            com.hyperkhit.vpn.model.ServerCategory.ALL_SIM_WIFI,
            simWifi,
          )
          val merged = storage.replaceCategoryProfiles(com.hyperkhit.vpn.model.ServerCategory.MEC, mec)
          profile = merged.firstOrNull()
        }
      }

      if (profile != null) {
        HyperKhitVpnService.start(applicationContext, profile)
      } else {
        launchMainActivity()
      }
    }
  }

  private fun launchMainActivity() {
    val intent =
      Intent(applicationContext, MainActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
      }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      val pendingIntent =
        PendingIntent.getActivity(
          applicationContext,
          2,
          intent,
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
      startActivityAndCollapse(pendingIntent)
    } else {
      @Suppress("DEPRECATION")
      startActivityAndCollapse(intent)
    }
  }

  private fun updateTileAppearance(state: ConnectionState, serverName: String?) {
    val tile = qsTile ?: return
    tile.label = getString(R.string.app_name)
    when (state) {
      ConnectionState.CONNECTED -> {
        tile.state = Tile.STATE_ACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          tile.subtitle = serverName ?: getString(R.string.status_connected)
        }
      }
      ConnectionState.CONNECTING -> {
        tile.state = Tile.STATE_ACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          tile.subtitle = getString(R.string.action_connecting)
        }
      }
      ConnectionState.DISCONNECTING -> {
        tile.state = Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          tile.subtitle = getString(R.string.status_disconnecting)
        }
      }
      ConnectionState.DISCONNECTED,
      ConnectionState.ERROR -> {
        tile.state = Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          tile.subtitle = getString(R.string.status_disconnected)
        }
      }
    }
    tile.updateTile()
  }

  override fun onDestroy() {
    stateCollectorJob?.cancel()
    tileScope.cancel()
    super.onDestroy()
  }
}
