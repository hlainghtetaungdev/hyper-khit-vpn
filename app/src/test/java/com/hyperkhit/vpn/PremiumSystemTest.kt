package com.hyperkhit.vpn

import android.content.Context
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.hyperkhit.vpn.bridge.AndroidBridge
import com.hyperkhit.vpn.data.PremiumStorage
import com.hyperkhit.vpn.model.PremiumMembershipStatus
import com.hyperkhit.vpn.model.PremiumState
import com.hyperkhit.vpn.model.SanitizedServerMetadata
import com.hyperkhit.vpn.model.ServerCategory
import com.hyperkhit.vpn.model.VpnProfile
import com.hyperkhit.vpn.model.VpnProtocol
import com.hyperkhit.vpn.network.PremiumRepository
import com.hyperkhit.vpn.security.KeystoreCryptoManager
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PremiumSystemTest {

  @Test
  fun `app-scoped device id is stable and uses HK prefix`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val storage = PremiumStorage(context)

    val id1 = storage.getOrCreateDeviceId()
    val id2 = storage.getOrCreateDeviceId()

    assertTrue(id1.startsWith("HK-"))
    assertEquals(id1, id2)
  }

  @Test
  fun `premium vault encrypts credentials and wipes on inactive membership`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val storage = PremiumStorage(context)
    val now = 1_750_000_000_000L

    storage.saveDeviceToken("tok_secret_123456")
    assertEquals("tok_secret_123456", storage.getDeviceToken())

    val activeStatus =
      PremiumMembershipStatus(
        deviceId = storage.getOrCreateDeviceId(),
        isPremium = true,
        status = PremiumState.ACTIVE,
        packageName = "1 Month",
        activatedAt = "2026-01-01T00:00:00Z",
        expiresAt = "2026-02-01T00:00:00Z",
        expiresAtEpochMs = now + 86_400_000L * 30,
        remainingDays = 30,
        lastValidatedEpochMs = now,
        offlineGraceHours = 6,
      )
    storage.saveMembershipStatus(activeStatus)

    val vipProfile =
      VpnProfile(
        id = "vip-sg-1",
        name = "SG Premium 01",
        protocol = VpnProtocol.VLESS,
        address = "sg-vip.example.com",
        port = 443,
        category = ServerCategory.ALL_SIM_WIFI,
        rawLink = "vless://11111111-1111-1111-1111-111111111111@sg-vip.example.com:443#SGVIP",
      )
    storage.savePremiumServers(listOf(vipProfile))

    assertTrue(storage.isPremiumActiveNow(now))
    assertEquals(1, storage.getPremiumServers(now).size)
    assertEquals("SG Premium 01", storage.getPremiumServerById("vip-sg-1", now)?.name)

    // Saving non-premium status must immediately clear encrypted Premium servers
    storage.saveMembershipStatus(activeStatus.copy(isPremium = false, status = PremiumState.REVOKED))
    assertFalse(storage.isPremiumActiveNow(now))
    assertTrue(storage.getPremiumServers(now).isEmpty())
    assertNull(storage.getPremiumServerById("vip-sg-1", now))
  }

  @Test
  fun `evaluateEffectiveStatus blocks expired, revoked, offline-stale, and clock-rolled-back states`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val storage = PremiumStorage(context)
    val base = 1_750_000_000_000L

    val active =
      PremiumMembershipStatus(
        deviceId = "HK-TEST-1234",
        isPremium = true,
        status = PremiumState.ACTIVE,
        expiresAtEpochMs = base + 86_400_000L * 10,
        lastValidatedEpochMs = base,
        offlineGraceHours = 6,
      )

    // Within grace and before expiry
    assertTrue(storage.evaluateEffectiveStatus(active, base + 3_600_000L).isPremium)

    // Beyond 6-hour offline grace window
    val offlineExceeded = storage.evaluateEffectiveStatus(active, base + 7 * 3_600_000L)
    assertFalse(offlineExceeded.isPremium)

    // Past expiresAtEpochMs
    val expired = storage.evaluateEffectiveStatus(active, base + 86_400_000L * 11)
    assertFalse(expired.isPremium)
    assertEquals(PremiumState.EXPIRED, expired.status)

    // System clock rolled back > 2 min before lastValidatedEpochMs
    val tampered = storage.evaluateEffectiveStatus(active, base - 300_000L)
    assertFalse(tampered.isPremium)
    assertEquals(PremiumState.EXPIRED, tampered.status)

    // Revoked
    val revoked = storage.evaluateEffectiveStatus(active.copy(status = PremiumState.REVOKED), base)
    assertFalse(revoked.isPremium)
    assertEquals(PremiumState.REVOKED, revoked.status)
  }

  @Test
  fun `decryptTransportEnvelope decrypts AES-256-GCM payload encrypted with device token`() {
    val token = "device_token_abc987654321"
    val plaintext = """{"servers":[{"id":"p1","name":"JP VIP","protocol":"vless"}]}"""
    val keyBytes =
      MessageDigest.getInstance("SHA-256").digest(token.toByteArray(StandardCharsets.UTF_8))
    val iv = ByteArray(12) { idx -> (idx + 1).toByte() }
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
    val encryptedBytes = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))

    val decrypted =
      KeystoreCryptoManager.decryptTransportEnvelope(
        deviceToken = token,
        ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP),
        ciphertextBase64 = Base64.encodeToString(encryptedBytes, Base64.NO_WRAP),
      )
    assertEquals(plaintext, decrypted)
  }

  @Test
  fun `activation key format validator enforces HK-VPN-XXXXXX`() {
    assertTrue(PremiumRepository.isValidKeyFormat("HK-VPN-FF1234"))
    assertTrue(PremiumRepository.isValidKeyFormat("hk-vpn-x8k2m5"))
    assertTrue(PremiumRepository.isValidKeyFormat("  HK-VPN-A7P9Q2 "))
    assertFalse(PremiumRepository.isValidKeyFormat("HK-VPN-12345"))
    assertFalse(PremiumRepository.isValidKeyFormat("HK-VPN-1234567"))
    assertFalse(PremiumRepository.isValidKeyFormat("VIP-FF1234"))
    assertFalse(PremiumRepository.isValidKeyFormat("HK-VPN-FF12-4"))
  }

  @Test
  fun `sanitized premium metadata never exposes tunnel secrets`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val storage = PremiumStorage(context)
    storage.savePublicPremiumDirectory(
      listOf(
        SanitizedServerMetadata(
          id = "vip-1",
          name = "Singapore VIP 1",
          protocol = "vless",
          country = "Singapore",
          accessTier = "premium",
          locked = true,
        )
      )
    )

    val sanitized = storage.getSanitizedPremiumMetadata()
    assertEquals(1, sanitized.size)
    assertTrue(sanitized[0].locked)

    var activatedKey = ""
    var connectedId = ""
    val bridge =
      AndroidBridge(
        onConnectRequested = {},
        onConnectError = {},
        onDisconnectRequested = {},
        onGetVpnStatus = { "DISCONNECTED" },
        onOpenExternalUrl = {},
        onGetDeviceId = { storage.getOrCreateDeviceId() },
        onGetPremiumStatus = { """{"isPremium":false,"status":"FREE"}""" },
        onActivatePremium = { activatedKey = it },
        onGetPremiumServers = {
          JSONArray()
            .put(
              org.json.JSONObject().apply {
                put("id", sanitized[0].id)
                put("name", sanitized[0].name)
                put("protocol", sanitized[0].protocol)
                put("country", sanitized[0].country)
                put("access_tier", "premium")
                put("locked", sanitized[0].locked)
              }
            )
            .toString()
        },
        onConnectServerById = { connectedId = it },
        onGetAppVersion = { "1.0" },
      )

    assertTrue(bridge.getDeviceId().startsWith("HK-"))
    val serversJson = bridge.getPremiumServers()
    assertFalse(serversJson.contains("raw_uri"))
    assertFalse(serversJson.contains("password"))
    assertFalse(serversJson.contains("payload"))
    assertFalse(serversJson.contains("vless://"))

    bridge.activatePremium(" HK-VPN-A7P9Q2 ")
    assertEquals("HK-VPN-A7P9Q2", activatedKey)

    bridge.connectServerById("vip-1")
    assertEquals("vip-1", connectedId)
    assertNotNull(bridge.getAppVersion())
  }

  @Test
  fun `assets index html includes three server tabs and premium bridge hooks`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val html = context.assets.open("index.html").bufferedReader().use { it.readText() }
    assertTrue(html.contains("data-filter=\"v2ray\""))
    assertTrue(html.contains("data-filter=\"ssh\""))
    assertTrue(html.contains("data-filter=\"premium\""))
    assertTrue(html.contains("HK-VPN-XXXXXX"))
    assertTrue(html.contains("activatePremium"))
    assertTrue(html.contains("connectServerById"))
    assertTrue(html.contains("getDeviceId"))
    assertTrue(html.contains("getPremiumServers"))
  }
}
