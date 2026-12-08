package com.hyperkhit.vpn.util

import java.util.Locale

object TrafficFormatter {

  fun formatSpeed(bytesPerSec: Long): String {
    val safe = bytesPerSec.coerceAtLeast(0L)
    return when {
      safe < 1024L -> "$safe B/s"
      safe < 1024L * 1024L -> String.format(Locale.US, "%.1f KB/s", safe / 1024.0)
      else -> String.format(Locale.US, "%.2f MB/s", safe / (1024.0 * 1024.0))
    }
  }

  fun formatBytes(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    return when {
      safe < 1024L -> "$safe B"
      safe < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
      safe < 1024L * 1024L * 1024L ->
        String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
      else -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
    }
  }
}
