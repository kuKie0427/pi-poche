package com.pipocket.app.crypto

import android.util.Base64
import kotlinx.serialization.Serializable
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class EncryptedEnvelope(
    val v: Int = 1,
    val seq: Long = 0,
    val iv: String,
    val tag: String,
    val data: String,
)

data class X25519KeyPair(
    val publicKeySpkiBase64: String,
    val privateKeyPkcs8Base64: String,
)

/**
 * Byte-for-byte compatible with @pi-pocket/shared/src/e2ee.ts
 * (X25519 ECDH -> HKDF-SHA256 -> AES-256-GCM with AAD "pi-pocket-v1").
 */
object E2eeCrypto {
    private val AAD = "pi-pocket-v1".toByteArray(Charsets.UTF_8)
    private val HKDF_SALT = "pi-pocket-salt-v1".toByteArray(Charsets.UTF_8)
    private val HKDF_INFO = "pi-pocket-e2ee-aes256gcm-v1".toByteArray(Charsets.UTF_8)
    private val rng = SecureRandom()

    fun generateX25519KeyPair(): X25519KeyPair {
        val kpg = KeyPairGenerator.getInstance("X25519")
        val kp = kpg.generateKeyPair()
        return X25519KeyPair(
            publicKeySpkiBase64 = Base64.encodeToString(kp.public.encoded, Base64.NO_WRAP),
            privateKeyPkcs8Base64 = Base64.encodeToString(kp.private.encoded, Base64.NO_WRAP),
        )
    }

    fun deriveSharedAesKey(localPrivatePkcs8Base64: String, remotePublicSpkiBase64: String): ByteArray {
        val kf = KeyFactory.getInstance("X25519")
        val priv = kf.generatePrivate(PKCS8EncodedKeySpec(Base64.decode(localPrivatePkcs8Base64, Base64.DEFAULT)))
        val pub = kf.generatePublic(X509EncodedKeySpec(Base64.decode(remotePublicSpkiBase64, Base64.DEFAULT)))
        val ka = KeyAgreement.getInstance("X25519")
        ka.init(priv)
        ka.doPhase(pub, true)
        val secret = ka.generateSecret()
        return hkdfSha256(secret, HKDF_SALT, HKDF_INFO, 32)
    }

    fun encryptJson(aesKey: ByteArray, jsonPayload: String, seq: Long = 0): EncryptedEnvelope {
        val iv = ByteArray(12).also { rng.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(aesKey, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(AAD)
        val combined = cipher.doFinal(jsonPayload.toByteArray(Charsets.UTF_8))
        val ciphertext = combined.copyOfRange(0, combined.size - 16)
        val tag = combined.copyOfRange(combined.size - 16, combined.size)
        return EncryptedEnvelope(
            v = 1,
            seq = seq,
            iv = Base64.encodeToString(iv, Base64.NO_WRAP),
            tag = Base64.encodeToString(tag, Base64.NO_WRAP),
            data = Base64.encodeToString(ciphertext, Base64.NO_WRAP),
        )
    }

    fun decryptJson(aesKey: ByteArray, envelope: EncryptedEnvelope): String {
        val iv = Base64.decode(envelope.iv, Base64.DEFAULT)
        val ciphertext = Base64.decode(envelope.data, Base64.DEFAULT)
        val tag = Base64.decode(envelope.tag, Base64.DEFAULT)
        val combined = ByteArray(ciphertext.size + tag.size)
        System.arraycopy(ciphertext, 0, combined, 0, ciphertext.size)
        System.arraycopy(tag, 0, combined, ciphertext.size, tag.size)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKey, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(AAD)
        return String(cipher.doFinal(combined), Charsets.UTF_8)
    }

    private fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val extractMac = Mac.getInstance("HmacSHA256")
        extractMac.init(SecretKeySpec(salt, "HmacSHA256"))
        val prk = extractMac.doFinal(ikm)

        val expandMac = Mac.getInstance("HmacSHA256")
        expandMac.init(SecretKeySpec(prk, "HmacSHA256"))
        expandMac.update(info)
        expandMac.update(0x01.toByte())
        return expandMac.doFinal().copyOf(length)
    }
}
