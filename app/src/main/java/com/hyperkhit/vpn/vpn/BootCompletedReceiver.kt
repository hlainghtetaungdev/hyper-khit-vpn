package com.hyperkhit.vpn.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.util.Log
import com.hyperkhit.vpn.data.ProfileStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent?) {
    if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
    val pendingResult = goAsync()
    val appContext = context.applicationContext

    CoroutineScope(Dispatchers.IO).launch {
      try {
        val storage = ProfileStorage(appContext)
        val autoReconnect = storage.autoReconnectFlow.first()
        val wasConnected = storage.wasConnectedByUserFlow.first()
        if (!autoReconnect || !wasConnected) return@launch

        if (VpnService.prepare(appContext) != null) {
          Log.i("BootCompletedReceiver", "VPN permission not granted; skipping auto-reconnect")
          return@launch
        }

        val profile = storage.getSelectedOrFirstProfile() ?: return@launch
        HyperKhitVpnService.start(appContext, profile)
      } catch (t: Throwable) {
        Log.e("BootCompletedReceiver", "Failed to auto-reconnect VPN on boot", t)
      } finally {
        pendingResult.finish()
      }
    }
  }
}
