package com.hyperkhit.vpn.vpn

import androidx.compose.runtime.Immutable
import com.hyperkhit.vpn.model.ConnectionState
import com.hyperkhit.vpn.model.TrafficSample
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
  private const val MAX_TRAFFIC_SAMPLES = 45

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

  private val _trafficHistory = MutableStateFlow<List<TrafficSample>>(emptyList())
  val trafficHistory: StateFlow<List<TrafficSample>> = _trafficHistory.asStateFlow()

  private val _activeDnsServers = MutableStateFlow(listOf("1.1.1.1", "8.8.8.8"))
  val activeDnsServers: StateFlow<List<String>> = _activeDnsServers.asStateFlow()

  private val _lastError = MutableStateFlow<String?>(null)
  val lastError: StateFlow<String?> = _lastError.asStateFlow()

  private val _premiumExpiredMessage = MutableStateFlow<String?>(null)
  val premiumExpiredMessage: StateFlow<String?> = _premiumExpiredMessage.asStateFlow()

  @Volatile
  var lastDisconnectWasUserRequested: Boolean = true
    private set

  private val historyBuffer = ArrayDeque<TrafficSample>(MAX_TRAFFIC_SAMPLES + 1)

  @Synchronized
  fun setConnecting(profile: VpnProfile, dnsServers: List<String> = listOf("1.1.1.1", "8.8.8.8")) {
    lastDisconnectWasUserRequested = false
    _lastError.value = null
    _premiumExpiredMessage.value = null
    _activeProfileId.value = profile.id
    _activeServerName.value = profile.name
    _activeDnsServers.value = dnsServers
    _connectedSinceMillis.value = null
    _trafficStats.value = TrafficStats()
    historyBuffer.clear()
    _trafficHistory.value = emptyList()
    _connectionState.value = ConnectionState.CONNECTING
  }

  @Synchronized
  fun setConnected(profile: VpnProfile, dnsServers: List<String> = _activeDnsServers.value) {
    lastDisconnectWasUserRequested = false
    _lastError.value = null
    _activeProfileId.value = profile.id
    _activeServerName.value = profile.name
    _activeDnsServers.value = dnsServers
    if (_connectedSinceMillis.value == null) {
      _connectedSinceMillis.value = System.currentTimeMillis()
    }
    _connectionState.value = ConnectionState.CONNECTED
  }

  @Synchronized
  fun setDisconnecting(userRequested: Boolean = true) {
    lastDisconnectWasUserRequested = userRequested
    _connectionState.value = ConnectionState.DISCONNECTING
  }

  @Synchronized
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

    if (historyBuffer.size >= MAX_TRAFFIC_SAMPLES) {
      historyBuffer.removeFirst()
    }
    historyBuffer.addLast(
      TrafficSample(
        timestampMillis = System.currentTimeMillis(),
        uploadBytesPerSec = upPerSec,
        downloadBytesPerSec = downPerSec,
      )
    )
    _trafficHistory.value = historyBuffer.toList()
  }

  @Synchronized
  fun setDisconnected(userRequested: Boolean = true) {
    lastDisconnectWasUserRequested = userRequested
    _connectionState.value = ConnectionState.DISCONNECTED
    _connectedSinceMillis.value = null
    _trafficStats.value = TrafficStats()
    historyBuffer.clear()
    _trafficHistory.value = emptyList()
  }

  @Synchronized
  fun setError(message: String) {
    _lastError.value = message
    _connectedSinceMillis.value = null
    _trafficStats.value = TrafficStats()
    historyBuffer.clear()
    _trafficHistory.value = emptyList()
    _connectionState.value = ConnectionState.ERROR
  }

  fun notifyPremiumExpired(message: String) {
    _premiumExpiredMessage.value = message
    setError(message)
  }

  fun clearPremiumExpired() {
    _premiumExpiredMessage.value = null
  }

  fun clearError() {
    _lastError.value = null
    if (_connectionState.value == ConnectionState.ERROR) {
      _connectionState.value = ConnectionState.DISCONNECTED
    }
  }
}
