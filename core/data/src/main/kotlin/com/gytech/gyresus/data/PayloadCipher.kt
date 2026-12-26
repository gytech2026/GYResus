package com.gytech.gyresus.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec

/** Encrypts free-text and structured payloads before they enter Room. */
interface PayloadCipher {
    fun encrypt(plaintext: String, associatedData: String): String
    fun decrypt(ciphertext: String, associatedData: String): String
    fun status(): CipherKeyStatus
}

data class CipherKeyStatus(
    val ready: Boolean,
    val hardwareBacked: Boolean? = null,
    val description: String = "",
)

class CipherException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * AES-256-GCM key held by Android Keystore. The key material is non-exportable, is not backed up,
 * and requires no user authentication so that an emergency record can be appended while the user
 * is attending to a patient. "Hardware-backed" is reported only when KeyInfo says so.
 */
class KeystorePayloadCipher(
    private val alias: String = DEFAULT_ALIAS,
) : PayloadCipher {
    override fun encrypt(plaintext: String, associatedData: String): String {
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            cipher.updateAAD(associatedData.toByteArray(Charsets.UTF_8))
            val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val packed = cipher.iv + encrypted
            return VERSION_PREFIX + Base64.encodeToString(packed, Base64.NO_WRAP)
        } catch (error: Exception) {
            throw CipherException("Unable to encrypt record payload with Android Keystore", error)
        }
    }

    override fun decrypt(ciphertext: String, associatedData: String): String {
        try {
            if (!ciphertext.startsWith(VERSION_PREFIX)) {
                throw CipherException("Unsupported encrypted payload version")
            }
            val packed = Base64.decode(ciphertext.removePrefix(VERSION_PREFIX), Base64.NO_WRAP)
            if (packed.size <= IV_LENGTH_BYTES) throw CipherException("Encrypted payload is truncated")
            val iv = packed.copyOfRange(0, IV_LENGTH_BYTES)
            val body = packed.copyOfRange(IV_LENGTH_BYTES, packed.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(associatedData.toByteArray(Charsets.UTF_8))
            return String(cipher.doFinal(body), Charsets.UTF_8)
        } catch (error: CipherException) {
            throw error
        } catch (error: Exception) {
            throw CipherException("Unable to decrypt record payload — key or ciphertext is unavailable", error)
        }
    }

    override fun status(): CipherKeyStatus {
        return try {
            val keyStore = loadKeyStore()
            if (!keyStore.containsAlias(alias)) {
                return CipherKeyStatus(ready = false, description = "Record encryption key has not been created yet")
            }
            val key = keyStore.getKey(alias, null) as? SecretKey
                ?: return CipherKeyStatus(ready = false, description = "Record encryption key is invalid")
            val hardware = try {
                val factory = SecretKeyFactory.getInstance(key.algorithm, ANDROID_KEYSTORE)
                (factory.getKeySpec(key, KeyInfo::class.java) as KeyInfo).isInsideSecureHardware
            } catch (_: Exception) {
                null
            }
            CipherKeyStatus(ready = true, hardwareBacked = hardware, description = "AES-256-GCM key present in Android Keystore")
        } catch (error: Exception) {
            CipherKeyStatus(ready = false, description = error.message ?: "Android Keystore unavailable")
        }
    }

    /** Creates the key if needed and returns its status. Called off the UI thread at startup. */
    fun ensureKey(): CipherKeyStatus {
        return try {
            getOrCreateKey()
            status()
        } catch (error: Exception) {
            CipherKeyStatus(ready = false, description = error.message ?: "Android Keystore unavailable")
        }
    }

    @Synchronized
    private fun getOrCreateKey(): SecretKey {
        val keyStore = loadKeyStore()
        val existing = keyStore.getKey(alias, null)
        if (existing is SecretKey) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .setUserAuthenticationRequired(false)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun loadKeyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    companion object {
        const val DEFAULT_ALIAS = "gyresus.record.v1"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val VERSION_PREFIX = "v1:"
        private const val IV_LENGTH_BYTES = 12
        private const val TAG_BITS = 128
    }
}

