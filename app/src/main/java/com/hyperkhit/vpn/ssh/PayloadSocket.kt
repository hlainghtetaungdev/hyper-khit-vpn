package com.hyperkhit.vpn.ssh

import com.jcraft.jsch.SocketFactory
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets

object PayloadFormatter {

  private const val DEFAULT_USER_AGENT = "Dalvik/2.1.0 (Linux; U; Android)"

  /**
   * Formats HTTP payload templates such as:
   * `PUT [host_port] [protocol][crlf]Host: www.mectel.com.mm[crlf][crlf]`
   */
  fun format(template: String, host: String, port: Int): String {
    val formatted =
      template
        .replace("[host_port]", "$host:$port", ignoreCase = true)
        .replace("[ssh]", "$host:$port", ignoreCase = true)
        .replace("[host]", host, ignoreCase = true)
        .replace("[port]", port.toString(), ignoreCase = true)
        .replace("[protocol]", "HTTP/1.1", ignoreCase = true)
        .replace("[crlf]", "\r\n", ignoreCase = true)
        .replace("[lf]", "\n", ignoreCase = true)
        .replace("[cr]", "\r", ignoreCase = true)
        .replace("[ua]", DEFAULT_USER_AGENT, ignoreCase = true)
        .replace("[raw]", "CONNECT $host:$port HTTP/1.1\r\n\r\n", ignoreCase = true)

    return if (formatted.endsWith("\r\n\r\n") || formatted.endsWith("\n\n")) {
      formatted
    } else if (formatted.endsWith("\r\n")) {
      "$formatted\r\n"
    } else {
      "$formatted\r\n\r\n"
    }
  }

  fun splitSegments(formattedPayload: String): List<Pair<String, Long>> {
    val splitRegex = Regex("\\[(delay_split|instant_split|split)]", RegexOption.IGNORE_CASE)
    val matches = splitRegex.findAll(formattedPayload).toList()
    if (matches.isEmpty()) return listOf(formattedPayload to 0L)

    val segments = mutableListOf<Pair<String, Long>>()
    var cursor = 0
    for (match in matches) {
      val chunk = formattedPayload.substring(cursor, match.range.first)
      val delayMs = if (match.value.contains("delay", ignoreCase = true)) 120L else 25L
      if (chunk.isNotEmpty()) {
        segments.add(chunk to delayMs)
      }
      cursor = match.range.last + 1
    }
    if (cursor < formattedPayload.length) {
      segments.add(formattedPayload.substring(cursor) to 0L)
    }
    return segments
  }
}

class PayloadSocketFactory(
  private val targetHost: String,
  private val targetPort: Int,
  private val payloadTemplate: String,
  private val protectSocket: (Socket) -> Boolean,
) : SocketFactory {

  override fun createSocket(host: String, port: Int): Socket {
    val rawSocket = Socket()
    protectSocket(rawSocket)
    rawSocket.tcpNoDelay = true
    rawSocket.keepAlive = true
    rawSocket.soTimeout = 15_000
    rawSocket.connect(InetSocketAddress(host, port), 15_000)

    val wrappedInput = performPayloadHandshake(rawSocket)
    // Reset read timeout to infinite for persistent SSH tunnel session (handled by ServerAliveInterval)
    rawSocket.soTimeout = 0
    return WrappedStreamSocket(rawSocket, wrappedInput)
  }

  override fun getInputStream(socket: Socket): InputStream = socket.getInputStream()

  override fun getOutputStream(socket: Socket): OutputStream = socket.getOutputStream()

  private fun performPayloadHandshake(socket: Socket): InputStream {
    val out = socket.getOutputStream()
    val formatted = PayloadFormatter.format(payloadTemplate, targetHost, targetPort)
    val segments = PayloadFormatter.splitSegments(formatted)
    for ((chunk, delayAfterMs) in segments) {
      out.write(chunk.toByteArray(StandardCharsets.UTF_8))
      out.flush()
      if (delayAfterMs > 0L) {
        Thread.sleep(delayAfterMs)
      }
    }

    val pushback = PushbackInputStream(socket.getInputStream(), 8192)
    val probe = ByteArray(5)
    var readCount = 0
    while (readCount < probe.size) {
      val n = pushback.read(probe, readCount, probe.size - readCount)
      if (n == -1) break
      readCount += n
      val prefix = String(probe, 0, readCount, StandardCharsets.US_ASCII)
      if (prefix.startsWith("SSH-")) {
        pushback.unread(probe, 0, readCount)
        return pushback
      }
      if (readCount >= 4 && !prefix.startsWith("HTTP")) {
        pushback.unread(probe, 0, readCount)
        return pushback
      }
    }

    if (readCount == 0) {
      throw IOException("Server closed connection after sending HTTP payload.")
    }

    val prefix = String(probe, 0, readCount, StandardCharsets.US_ASCII)
    if (!prefix.startsWith("HTTP/")) {
      pushback.unread(probe, 0, readCount)
      return pushback
    }

    // Consume HTTP upgrade/proxy response headers until \r\n\r\n (or \n\n)
    val headerBuffer = ByteArrayOutputStream()
    headerBuffer.write(probe, 0, readCount)
    var consecutiveCrLf = 0
    var prev = 0
    while (headerBuffer.size() < 8192) {
      val b = pushback.read()
      if (b == -1) {
        throw IOException("Unexpected EOF while reading proxy HTTP response.")
      }
      headerBuffer.write(b)
      if (b == '\n'.code) {
        if (prev == '\n'.code || consecutiveCrLf >= 1) {
          break
        }
        consecutiveCrLf++
      } else if (b != '\r'.code) {
        consecutiveCrLf = 0
      }
      prev = b
    }

    val headerText = headerBuffer.toString(StandardCharsets.US_ASCII.name())
    val statusLine = headerText.lineSequence().firstOrNull().orEmpty()
    val statusCode = statusLine.split(' ').getOrNull(1)?.toIntOrNull()
    if (statusCode != null && statusCode !in 100..299) {
      throw IOException("Payload proxy rejected connection ($statusLine).")
    }

    return pushback
  }

  private class WrappedStreamSocket(
    private val delegate: Socket,
    private val wrappedInputStream: InputStream,
  ) : Socket() {
    override fun getInputStream(): InputStream = wrappedInputStream
    override fun getOutputStream(): OutputStream = delegate.getOutputStream()
    override fun close() = delegate.close()
    override fun isClosed(): Boolean = delegate.isClosed
    override fun isConnected(): Boolean = delegate.isConnected
    override fun getInetAddress(): InetAddress = delegate.inetAddress
    override fun getLocalAddress(): InetAddress = delegate.localAddress
    override fun getPort(): Int = delegate.port
    override fun getLocalPort(): Int = delegate.localPort
    override fun setSoTimeout(timeout: Int) {
      delegate.soTimeout = timeout
    }
    override fun getSoTimeout(): Int = delegate.soTimeout
    override fun setTcpNoDelay(on: Boolean) {
      delegate.tcpNoDelay = on
    }
    override fun getTcpNoDelay(): Boolean = delegate.tcpNoDelay
    override fun setKeepAlive(on: Boolean) {
      delegate.keepAlive = on
    }
    override fun getKeepAlive(): Boolean = delegate.keepAlive
    override fun shutdownInput() = delegate.shutdownInput()
    override fun shutdownOutput() = delegate.shutdownOutput()
  }
}
