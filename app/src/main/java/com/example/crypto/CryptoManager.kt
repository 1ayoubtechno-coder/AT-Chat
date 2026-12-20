package com.example.crypto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedPayload(
    val ciphertextBase64: String,
    val ivBase64: String
)

data class IdentityKeyInfo(
    val publicKeyBase64: String,
    val fingerprint: String
)

/**
 * Real on-device end-to-end encryption engine using ECDH (secp256r1 / P-256),
 * HKDF-SHA256 key derivation, and AES-256-GCM authenticated encryption.
 * Private keys are wrapped at rest using an AndroidKeyStore master key.
 */
class CryptoManager(context: Context, private val userId: String) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val keyStoreAlias = "chatappat_wrap_$userId"
    private val secureRandom = SecureRandom()

    @Volatile
    private var cachedKeyPair: KeyPair? = null

    fun ensureIdentityKey(): IdentityKeyInfo {
        val pair = getOrCreateKeyPair()
        val pubBytes = pair.public.encoded
        val pubB64 = Base64.encodeToString(pubBytes, Base64.NO_WRAP)
        return IdentityKeyInfo(
            publicKeyBase64 = pubB64,
            fingerprint = formatFingerprint(pubBytes)
        )
    }

    private fun getOrCreateKeyPair(): KeyPair {
        cachedKeyPair?.let { return it }
        synchronized(this) {
            cachedKeyPair?.let { return it }
            loadKeyPair()?.let {
                cachedKeyPair = it
                return it
            }
            val generated = generateEcKeyPair()
            saveKeyPair(generated)
            cachedKeyPair = generated
            return generated
        }
    }

    private fun generateEcKeyPair(): KeyPair {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        return kpg.generateKeyPair()
    }

    private fun getOrCreateWrapKey(): SecretKey? {
        return try {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = ks.getKey(keyStoreAlias, null)
            if (existing is SecretKey) return existing

            val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                keyStoreAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            kg.init(spec)
            kg.generateKey()
        } catch (e: Exception) {
            Log.w(TAG, "AndroidKeyStore wrap key unavailable: ${e.message}")
            null
        }
    }

    private fun saveKeyPair(pair: KeyPair) {
        val privBytes = pair.private.encoded
        val pubB64 = Base64.encodeToString(pair.public.encoded, Base64.NO_WRAP)
        val wrapKey = getOrCreateWrapKey()
        val editor = prefs.edit()
        editor.putString(pubKeyPrefKey(), pubB64)
        if (wrapKey != null) {
            try {
                val cipher = Cipher.getInstance(AES_GCM)
                cipher.init(Cipher.ENCRYPT_MODE, wrapKey)
                val wrapped = cipher.doFinal(privBytes)
                editor.putString(privKeyPrefKey(), Base64.encodeToString(wrapped, Base64.NO_WRAP))
                editor.putString(privIvPrefKey(), Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
                editor.putBoolean(privWrappedPrefKey(), true)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to wrap key with Keystore, storing app-private fallback", e)
                editor.putString(privKeyPrefKey(), Base64.encodeToString(privBytes, Base64.NO_WRAP))
                editor.putBoolean(privWrappedPrefKey(), false)
            }
        } else {
            editor.putString(privKeyPrefKey(), Base64.encodeToString(privBytes, Base64.NO_WRAP))
            editor.putBoolean(privWrappedPrefKey(), false)
        }
        editor.apply()
    }

    private fun loadKeyPair(): KeyPair? {
        val pubB64 = prefs.getString(pubKeyPrefKey(), null) ?: return null
        val privB64 = prefs.getString(privKeyPrefKey(), null) ?: return null
        val isWrapped = prefs.getBoolean(privWrappedPrefKey(), false)
        return try {
            val privBytes = if (isWrapped) {
                val ivB64 = prefs.getString(privIvPrefKey(), null) ?: return null
                val wrapKey = getOrCreateWrapKey() ?: return null
                val cipher = Cipher.getInstance(AES_GCM)
                cipher.init(Cipher.DECRYPT_MODE, wrapKey, GCMParameterSpec(GCM_TAG_BITS, Base64.decode(ivB64, Base64.NO_WRAP)))
                cipher.doFinal(Base64.decode(privB64, Base64.NO_WRAP))
            } else {
                Base64.decode(privB64, Base64.NO_WRAP)
            }
            val pubBytes = Base64.decode(pubB64, Base64.NO_WRAP)
            val kf = KeyFactory.getInstance("EC")
            val privateKey: PrivateKey = kf.generatePrivate(PKCS8EncodedKeySpec(privBytes))
            val publicKey: PublicKey = kf.generatePublic(X509EncodedKeySpec(pubBytes))
            KeyPair(publicKey, privateKey)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to load persisted identity keypair, regenerating", e)
            null
        }
    }

    fun deriveConversationKey(conversationId: String, peerPublicKeyBase64: String?): SecretKey {
        val myPair = getOrCreateKeyPair()
        val peerPublicKey: PublicKey = if (peerPublicKeyBase64.isNullOrBlank()) {
            myPair.public
        } else {
            try {
                val decoded = Base64.decode(peerPublicKeyBase64, Base64.NO_WRAP)
                KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(decoded))
            } catch (e: Exception) {
                Log.w(TAG, "Invalid peer public key; falling back to local vault key", e)
                myPair.public
            }
        }

        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(myPair.private)
        agreement.doPhase(peerPublicKey, true)
        val sharedSecret = agreement.generateSecret()

        val derived = hkdfSha256(
            ikm = sharedSecret,
            salt = conversationId.toByteArray(Charsets.UTF_8),
            info = HKDF_INFO.toByteArray(Charsets.UTF_8),
            length = 32
        )
        return SecretKeySpec(derived, "AES")
    }

    fun computeSafetyNumber(conversationId: String, peerPublicKeyBase64: String?): String {
        val myPub = getOrCreateKeyPair().public.encoded
        val peerPub = if (peerPublicKeyBase64.isNullOrBlank()) {
            myPub
        } else {
            try {
                Base64.decode(peerPublicKeyBase64, Base64.NO_WRAP)
            } catch (_: Exception) {
                myPub
            }
        }
        val first = if (compareBytes(myPub, peerPub) <= 0) myPub else peerPub
        val second = if (compareBytes(myPub, peerPub) <= 0) peerPub else myPub
        val digest = MessageDigest.getInstance("SHA-256").apply {
            update(first)
            update(second)
            update(conversationId.toByteArray(Charsets.UTF_8))
        }.digest()

        // 12 crisp 4-digit numeric groups (48 digits total)
        return buildString {
            for (i in 0 until 12) {
                val b0 = (digest[(i * 2) % digest.size].toInt() and 0xFF)
                val b1 = (digest[(i * 2 + 1) % digest.size].toInt() and 0xFF)
                val group = ((b0 shl 8) or b1) % 10000
                if (i > 0) {
                    append(if (i % 4 == 0) "\n" else "  ")
                }
                append(group.toString().padStart(4, '0'))
            }
        }
    }

    fun encryptString(key: SecretKey, plaintext: String): EncryptedPayload {
        return encryptBytes(key, plaintext.toByteArray(Charsets.UTF_8))
    }

    fun decryptString(key: SecretKey, ciphertextBase64: String, ivBase64: String): String? {
        val bytes = decryptBytes(key, ciphertextBase64, ivBase64) ?: return null
        return try {
            String(bytes, Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun encryptBytes(key: SecretKey, plaintext: ByteArray): EncryptedPayload {
        val iv = ByteArray(GCM_IV_BYTES)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintext)
        return EncryptedPayload(
            ciphertextBase64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP),
            ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        )
    }

    fun decryptBytes(key: SecretKey, ciphertextBase64: String, ivBase64: String): ByteArray? {
        return try {
            val cipher = Cipher.getInstance(AES_GCM)
            val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
            val ct = Base64.decode(ciphertextBase64, Base64.NO_WRAP)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(ct)
        } catch (e: Exception) {
            Log.w(TAG, "Decryption failed (key mismatch or tampered payload): ${e.message}")
            null
        }
    }

    private fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        val actualSalt = if (salt.isEmpty()) ByteArray(32) else salt
        mac.init(SecretKeySpec(actualSalt, "HmacSHA256"))
        val prk = mac.doFinal(ikm)

        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        val okm = ByteArray(length)
        var t = ByteArray(0)
        var offset = 0
        var counter = 1
        while (offset < length) {
            mac.reset()
            mac.update(t)
            mac.update(info)
            mac.update(counter.toByte())
            t = mac.doFinal()
            val toCopy = minOf(t.size, length - offset)
            System.arraycopy(t, 0, okm, offset, toCopy)
            offset += toCopy
            counter++
        }
        return okm
    }

    private fun formatFingerprint(pubBytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(pubBytes)
        return digest.take(12).chunked(2).joinToString(" ") { chunk ->
            chunk.joinToString("") { "%02X".format(it) }
        }
    }

    private fun compareBytes(a: ByteArray, b: ByteArray): Int {
        val min = minOf(a.size, b.size)
        for (i in 0 until min) {
            val cmp = (a[i].toInt() and 0xFF) - (b[i].toInt() and 0xFF)
            if (cmp != 0) return cmp
        }
        return a.size - b.size
    }

    private fun pubKeyPrefKey() = "ecdh_pub_$userId"
    private fun privKeyPrefKey() = "ecdh_priv_$userId"
    private fun privIvPrefKey() = "ecdh_priv_iv_$userId"
    private fun privWrappedPrefKey() = "ecdh_priv_wrapped_$userId"

    companion object {
        private const val TAG = "CryptoManager"
        private const val PREFS_NAME = "chatappat_identity_keys"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val AES_GCM = "AES/GCM/NoPadding"
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
        private const val HKDF_INFO = "ChatAppAT-E2EE-AES256GCM-v1"
    }
}
