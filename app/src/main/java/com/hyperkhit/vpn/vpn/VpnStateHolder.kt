package com.hyperkhit.vpn.vpn

import androidx.compose.runtime.Immutable
import com.hyperkhit.vpn.model.ConnectionState
import com.hyperkhit.vpn.model.VpnProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class TrafficStats(
  val uploadSpeedBytesPerSec: Long = 0L,
  val downloadSpeedBytesPerSec: Long = 0L,
  val totalUploadBytes: Long = 0L,
  val totalDownloadBytes: Long = 0L,
)

object VpnStateHolder {
  private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
  val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

  private val _activeProfileId = MutableStateFlow<String?>(null)
  val activeProfileId: StateFlow<String?> = _activeProfileId.asStateFlow()

  private val _activeServerName = MutableStateFlow<String?>(null)
  val activeServerName: StateFlow<String?> = _activeServerName.asStateFlow()

  private val _connectedSinceMillis = MutableStateFlow<Long?>(null)
  val connectedSinceMillis: StateFlow<Long?> = _connectedSinceMillis.asStateFlow()

  private val _trafficStats = MutableStateFlow(TrafficStats())
  val trafficStats: StateFlow<TrafficStats> = _trafficStats.asStateFlow()

  private val _lastError = MutableStateFlow<String?>(null)
  val lastError: StateFlow<String?> = _lastError.asStateFlow()

  fun setConnecting(profile: VpnProfile) {
    _lastError.value = null
    _activeProfileId.value = profile.id
    _activeServerName.value = profile.name
    _connectedSinceMillis.value = null
    _trafficStats.value = TrafficStats()
    _connectionState.value = ConnectionState.CONNECTING
  }

  fun setConnected(profile: VpnProfile) {
    _lastError.value = null
    _activeProfileId.value = profile.id
    _activeServerName.value = profile.name
    if (_connectedSinceMillis.value == null) {
      _connectedSinceMillis.value = System.currentTimeMillis()
    }
    _connectionState.value = ConnectionState.CONNECTED
  }

  fun addTrafficDelta(deltaUploadBytes: Long, deltaDownloadBytes: Long, intervalMillis: Long) {
    val safeInterval = intervalMillis.coerceAtLeast(250L)
    val upPerSec = (deltaUploadBytes * 1000L) / safeInterval
    val downPerSec = (deltaDownloadBytes * 1000L) / safeInterval
    val prev = _trafficStats.value
    _trafficStats.value =
      TrafficStats(
        uploadSpeedBytesPerSec = upPerSec,
        downloadSpeedBytesPerSec = downPerSec,
        totalUploadBytes = prev.totalUploadBytes + deltaUploadBytes,
        totalDownloadBytes = prev.totalDownloadBytes + deltaDownloadBytes,
      )
  }

  fun setDisconnected() {
    _connectionState.value = ConnectionState.DISCONNECTED
    _connectedSinceMillis.value = null
    _trafficStats.value = TrafficStats()
  }

  fun setError(message: String) {
    _lastError.value = message
    _connectedSinceMillis.value = null
    _trafficStats.value = TrafficStats()
    _connectionState.value = ConnectionState.ERROR
  }

  fun clearError() {
    _lastError.value = null
    if (_connectionState.value == ConnectionState.ERROR) {
      _connectionState.value = ConnectionState.DISCONNECTED
    }
  }
}
