package com.hyperkhit.vpn.ssh

import android.util.Log
import com.hyperkhit.vpn.model.VpnProfile
import com.jcraft.jsch.ChannelDirectTCPIP
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.Properties
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SshTunnelManager {

  companion object {
    private const val TAG = "SshTunnelManager"
  }

  private val running = AtomicBoolean(false)
  private var session: Session? = null
  private var socksServerSocket: ServerSocket? = null
  private var socksScope: CoroutineScope? = null
  private var acceptJob: Job? = null

  @Volatile var localSocksPort: Int = -1
    private set

  val isConnected: Boolean
    get() = running.get() && session?.isConnected == true

  suspend fun start(
    profile: VpnProfile,
    protectSocket: (Socket) -> Boolean,
  ): Int =
    withContext(Dispatchers.IO) {
      stop()

      val jsch = JSch()
      val sshSession =
        jsch.getSession(profile.userId, profile.address, profile.port).apply {
          setPassword(profile.password)
          setConfig(
            Properties().apply {
              put("StrictHostKeyChecking", "no")
              put("PreferredAuthentications", "password,keyboard-interactive")
            }
          )
          serverAliveInterval = 20_000
          serverAliveCountMax = 3
          setSocketFactory(
            PayloadSocketFactory(
              targetHost = profile.address,
              targetPort = profile.port,
              payloadTemplate = profile.payload,
              protectSocket = protectSocket,
            )
          )
        }

      sshSession.connect(15_000)
      if (!sshSession.isConnected) {
        throw IllegalStateException("SSH session failed to establish.")
      }
      session = sshSession

      val serverSocket = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
      socksServerSocket = serverSocket
      localSocksPort = serverSocket.localPort
      running.set(true)

      val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
      socksScope = scope
      acceptJob =
        scope.launch {
          while (isActive && running.get() && !serverSocket.isClosed) {
            val client =
              try {
                serverSocket.accept()
              } catch (_: Throwable) {
                break
              }
            launch { handleSocks5Client(client, sshSession) }
          }
        }

      Log.i(TAG, "SSH tunnel connected; local SOCKS5 listening on 127.0.0.1:$localSocksPort")
      localSocksPort
    }

  private fun handleSocks5Client(client: Socket, sshSession: Session) {
    var channel: ChannelDirectTCPIP? = null
    try {
      client.tcpNoDelay = true
      client.soTimeout = 30_000
      val clientIn = client.getInputStream()
      val clientOut = client.getOutputStream()

      // 1. SOCKS5 Greeting
      val version = clientIn.read()
      if (version != 0x05) return
      val nMethods = clientIn.read()
      if (nMethods <= 0) return
      readExactly(clientIn, nMethods)
      clientOut.write(byteArrayOf(0x05, 0x00)) // No authentication
      clientOut.flush()

      // 2. SOCKS5 Request
      val header = readExactly(clientIn, 4)
      if (header[0].toInt() != 0x05) return
      val cmd = header[1].toInt() and 0xFF
      if (cmd != 0x01) { // CONNECT only
        clientOut.write(byteArrayOf(0x05, 0x07, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
        clientOut.flush()
        return
      }

      val addrType = header[3].toInt() and 0xFF
      val destHost =
        when (addrType) {
          0x01 -> {
            val ip = readExactly(clientIn, 4)
            InetAddress.getByAddress(ip).hostAddress ?: return
          }
          0x03 -> {
            val len = clientIn.read()
            if (len <= 0) return
            String(readExactly(clientIn, len), StandardCharsets.UTF_8)
          }
          0x04 -> {
            val ip = readExactly(clientIn, 16)
            InetAddress.getByAddress(ip).hostAddress ?: return
          }
          else -> {
            clientOut.write(byteArrayOf(0x05, 0x08, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
            clientOut.flush()
            return
          }
        }

      val portBytes = readExactly(clientIn, 2)
      val destPort = ((portBytes[0].toInt() and 0xFF) shl 8) or (portBytes[1].toInt() and 0xFF)

      // 3. Open SSH direct-tcpip channel
      val direct = sshSession.openChannel("direct-tcpip") as ChannelDirectTCPIP
      direct.setHost(destHost)
      direct.setPort(destPort)
      direct.connect(12_000)
      channel = direct

      val chIn = direct.inputStream
      val chOut = direct.outputStream

      // 4. Reply SOCKS5 success
      clientOut.write(byteArrayOf(0x05, 0x00, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
      clientOut.flush()
      client.soTimeout = 0

      // 5. Bidirectional relay
      val upstream =
        Thread(
          {
            pumpStream(clientIn, chOut)
            runCatching { direct.disconnect() }
          },
          "ssh-up",
        )
      upstream.isDaemon = true
      upstream.start()

      pumpStream(chIn, clientOut)
      runCatching { client.close() }
      runCatching { upstream.join(500L) }
    } catch (_: Throwable) {
      runCatching {
        client.getOutputStream().write(byteArrayOf(0x05, 0x04, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
        client.getOutputStream().flush()
      }
    } finally {
      runCatching { channel?.disconnect() }
      runCatching { client.close() }
    }
  }

  private fun pumpStream(input: InputStream, output: OutputStream) {
    val buffer = ByteArray(16 * 1024)
    try {
      while (running.get()) {
        val read = input.read(buffer)
        if (read == -1) break
        output.write(buffer, 0, read)
        output.flush()
      }
    } catch (_: Throwable) {
      // Stream closed cleanly
    }
  }

  private fun readExactly(input: InputStream, length: Int): ByteArray {
    val buf = ByteArray(length)
    var offset = 0
    while (offset < length) {
      val n = input.read(buf, offset, length - offset)
      if (n == -1) throw EOFException("Unexpected EOF reading SOCKS5 frame")
      offset += n
    }
    return buf
  }

  fun stop() {
    running.set(false)
    localSocksPort = -1
    acceptJob?.cancel()
    acceptJob = null
    socksScope?.cancel()
    socksScope = null
    runCatching { socksServerSocket?.close() }
    socksServerSocket = null
    runCatching { session?.disconnect() }
    session = null
  }
}
