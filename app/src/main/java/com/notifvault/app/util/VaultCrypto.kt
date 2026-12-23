package com.notifvault.app.util

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts and decrypts sensitive notification text at rest using AES-256-GCM.
 *
 * Uses AndroidKeyStore hardware-backed keys in production and accepts an
 * injectable [KeyProvider] for deterministic JVM/Robolectric unit tests.
 * Existing unencrypted strings (without the "enc:v1:" prefix) pass through
 * transparently on read.
 */
class VaultCrypto(private val keyProvider: KeyProvider) {

    fun interface KeyProvider {
        fun getOrCreateKey(): SecretKey
    }

    private val keyLock = Any()

    @Volatile
    private var cachedKey: SecretKey? = null

    // Reuse one Cipher instance per thread to avoid repeated JCE provider lookups
    // during bulk decrypted scans and exports.
    private val cipherCache = ThreadLocal<Cipher>()

    private val decryptFailureCounter = java.util.concurrent.atomic.AtomicInteger(0)

    fun decryptFailureCount(): Int = decryptFailureCounter.get()

    fun resetDecryptFailureCount() {
        decryptFailureCounter.set(0)
    }

    private fun recordDecryptFailure(reason: String) {
        val count = decryptFailureCounter.incrementAndGet()
        if (count == 1 || count % 50 == 0) {
            runCatching { android.util.Log.w(TAG, "Decryption failure ($reason, count=$count)") }
        }
    }

    private fun cipher(): Cipher =
        cipherCache.get() ?: Cipher.getInstance(TRANSFORMATION).also { cipherCache.set(it) }

    private fun key(): SecretKey {
        cachedKey?.let { return it }
        return synchronized(keyLock) {
            cachedKey ?: keyProvider.getOrCreateKey().also { cachedKey = it }
        }
    }

    fun encrypt(plaintext: String?): String? {
        if (plaintext == null) return null
        if (plaintext.isEmpty()) return ""
        return try {
            encryptOnce(plaintext)
        } catch (e: GeneralSecurityException) {
            cachedKey = null
            cipherCache.remove()
            try {
                encryptOnce(plaintext)
            } catch (retryError: GeneralSecurityException) {
                android.util.Log.e(TAG, "Failed to encrypt notification field", retryError)
                throw retryError
            }
        }
    }

    private fun encryptOnce(plaintext: String): String {
        val c = cipher()
        c.init(Cipher.ENCRYPT_MODE, key())
        val iv = c.iv
        val encrypted = c.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val payload = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, payload, 0, iv.size)
        System.arraycopy(encrypted, 0, payload, iv.size, encrypted.size)
        return PREFIX + Base64.getEncoder().encodeToString(payload)
    }

    fun decrypt(stored: String?): String? {
        if (stored == null) return null
        if (!stored.startsWith(PREFIX)) return stored
        return try {
            val payload = Base64.getDecoder().decode(stored.removePrefix(PREFIX))
            if (payload.size <= GCM_IV_BYTES) {
                recordDecryptFailure("truncated")
                return ""
            }
            val iv = payload.copyOfRange(0, GCM_IV_BYTES)
            val encrypted = payload.copyOfRange(GCM_IV_BYTES, payload.size)
            val c = cipher()
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(c.doFinal(encrypted), Charsets.UTF_8)
        } catch (e: GeneralSecurityException) {
            recordDecryptFailure(e.javaClass.simpleName)
            ""
        } catch (e: java.security.ProviderException) {
            recordDecryptFailure(e.javaClass.simpleName)
            ""
        } catch (e: IllegalArgumentException) {
            recordDecryptFailure(e.javaClass.simpleName)
            ""
        }
    }

    fun isEncrypted(value: String?): Boolean = value?.startsWith(PREFIX) == true

    companion object {
        private const val TAG = "VaultCrypto"
        private const val PREFIX = "enc:v1:"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val DEFAULT_ALIAS = "noticifai_vault_aes256_v1"

        fun forAndroidKeyStore(alias: String = DEFAULT_ALIAS): VaultCrypto = VaultCrypto(
            KeyProvider {
                val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
                val existing = ks.getEntry(alias, null) as? KeyStore.SecretKeyEntry
                if (existing != null) return@KeyProvider existing.secretKey

                val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
                val spec = KeyGenParameterSpec.Builder(
                    alias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
                generator.init(spec)
                generator.generateKey()
            },
        )
    }
}
