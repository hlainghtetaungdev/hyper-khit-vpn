package com.hyperkhit.vpn.model

import androidx.compose.runtime.Immutable

enum class PremiumState(val wireValue: String) {
  FREE("free"),
  ACTIVE("active"),
  EXPIRED("expired"),
  REVOKED("revoked");

  companion object {
    fun fromWire(raw: String?): PremiumState {
      return when (raw?.trim()?.lowercase()) {
        "active" -> ACTIVE
        "expired" -> EXPIRED
        "revoked" -> REVOKED
        else -> FREE
      }
    }
  }
}

@Immutable
data class PremiumMembershipStatus(
  val deviceId: String,
  val isPremium: Boolean = false,
  val status: PremiumState = PremiumState.FREE,
  val packageName: String = "Free Plan",
  val activatedAt: String = "",
  val expiresAt: String = "",
  val expiresAtEpochMs: Long = 0L,
  val remainingDays: Int = 0,
  val lastValidatedEpochMs: Long = 0L,
  val offlineGraceHours: Int = 6,
  val message: String = "Free plan active",
)

@Immutable
data class PremiumActivationResult(
  val success: Boolean,
  val code: String,
  val message: String,
  val membership: PremiumMembershipStatus,
)

/**
 * Sanitized metadata exposed to the WebView JS layer — NEVER contains raw URIs, SSH hosts,
 * passwords, or custom HTTP payloads.
 */
@Immutable
data class SanitizedServerMetadata(
  val id: String,
  val name: String,
  val protocol: String,
  val country: String,
  val accessTier: String = "premium",
  val locked: Boolean = true,
  val priority: Int = 0,
  val recommended: Boolean = false,
  val tag: String = "",
  val maintenance: Boolean = false,
)
