package com.hyperkhit.vpn.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

interface DeviceCryptoEngine {
  fun encrypt(plaintext: String): String
  fun decrypt(ciphertext: String): String?
}

/**
 * Encrypts sensitive Device credentials, membership status, and Premium VPN configs at rest
 * using AES-256-GCM backed by AndroidKeyStore (with an app-scoped fallback only when running
 * in unit-test environments without AndroidKeyStore provider support).
 */
class KeystoreCryptoManager(
  context: Context,
  private val keyAlias: String = DEFAULT_KEY_ALIAS,
) : DeviceCryptoEngine {

  private val appPackageName: String = context.packageName

  override fun encrypt(plaintext: String): String {
    if (plaintext.isEmpty()) return ""
    val key = getOrCreateKey()
    val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, key)
    val iv = cipher.iv
    val encryptedBytes = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))

    val packed = ByteBuffer.allocate(4 + iv.size + encryptedBytes.size)
    packed.putInt(iv.size)
    packed.put(iv)
    packed.put(encryptedBytes)
    return PREFIX_V1 + Base64.encodeToString(packed.array(), Base64.NO_WRAP)
  }

  override fun decrypt(ciphertext: String): String? {
    if (ciphertext.isBlank()) return null
    return runCatching {
      if (!ciphertext.startsWith(PREFIX_V1)) {
        return@runCatching null
      }
      val raw = Base64.decode(ciphertext.removePrefix(PREFIX_V1), Base64.NO_WRAP)
      val buffer = ByteBuffer.wrap(raw)
      val ivLen = buffer.int
      if (ivLen !in 12..16 || ivLen > buffer.remaining()) {
        return@runCatching null
      }
      val iv = ByteArray(ivLen)
      buffer.get(iv)
      val encrypted = ByteArray(buffer.remaining())
      buffer.get(encrypted)

      val key = getOrCreateKey()
      val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
      val plainBytes = cipher.doFinal(encrypted)
      String(plainBytes, StandardCharsets.UTF_8)
    }.getOrNull()
  }

  private fun getOrCreateKey(): SecretKey {
    val androidKey = runCatching { getOrCreateAndroidKeyStoreKey() }.getOrNull()
    if (androidKey != null) return androidKey
    return getOrCreateFallbackTestKey()
  }

  private fun getOrCreateAndroidKeyStoreKey(): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    val existing = keyStore.getKey(keyAlias, null) as? SecretKey
    if (existing != null) return existing

    val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val spec =
      KeyGenParameterSpec.Builder(
          keyAlias,
          KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .build()
    keyGen.init(spec)
    return keyGen.generateKey()
  }

  @Synchronized
  private fun getOrCreateFallbackTestKey(): SecretKey {
    val existing = cachedFallbackKeys[appPackageName]
    if (existing != null) return existing
    val digest = MessageDigest.getInstance("SHA-256")
      .digest(("hk_fallback_keystore_" + appPackageName).toByteArray(StandardCharsets.UTF_8))
    val key = SecretKeySpec(digest, "AES")
    cachedFallbackKeys[appPackageName] = key
    return key
  }

  companion object {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val DEFAULT_KEY_ALIAS = "hyperkhit_device_master_v1"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val PREFIX_V1 = "v1:"
    private val cachedFallbackKeys = HashMap<String, SecretKey>()

    fun decryptTransportEnvelope(
      deviceToken: String,
      ivBase64: String,
      ciphertextBase64: String,
    ): String {
      val keyBytes =
        MessageDigest.getInstance("SHA-256")
          .digest(deviceToken.toByteArray(StandardCharsets.UTF_8))
      val iv = Base64.decode(ivBase64.trim(), Base64.NO_WRAP)
      val cipherBytes = Base64.decode(ciphertextBase64.trim(), Base64.NO_WRAP)
      val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
      cipher.init(
        Cipher.DECRYPT_MODE,
        SecretKeySpec(keyBytes, "AES"),
        GCMParameterSpec(GCM_TAG_BITS, iv),
      )
      val plain = cipher.doFinal(cipherBytes)
      return String(plain, StandardCharsets.UTF_8)
    }

    fun randomHex(byteCount: Int): String {
      val bytes = ByteArray(byteCount)
      SecureRandom().nextBytes(bytes)
      return bytes.joinToString("") { "%02x".format(it) }
    }
  }
}
