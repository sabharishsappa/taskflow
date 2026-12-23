package com.sappa.annals.core.vault

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypts individual Vault values with AES-256-GCM. Format: base64("v1" | iv(12) | ciphertext+tag).
 * The field id is bound as associated data, so a value cannot be swapped onto another field.
 */
class VaultCipher(key: ByteArray) {
    private val spec = SecretKeySpec(key.copyOf(), "AES")
    private val rnd = SecureRandom()

    fun encrypt(fieldId: String, plain: String): String {
        val iv = ByteArray(12).also { rnd.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, spec, GCMParameterSpec(128, iv))
        c.updateAAD(fieldId.toByteArray(Charsets.UTF_8))
        val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(MAGIC + iv + ct)
    }

    fun decrypt(fieldId: String, enc: String): String {
        if (enc.isEmpty()) return ""
        val raw = Base64.getDecoder().decode(enc)
        require(raw.size >= 2 + 12 + 16 && raw[0] == MAGIC[0] && raw[1] == MAGIC[1]) { "Not a vault value" }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, spec, GCMParameterSpec(128, raw, 2, 12))
        c.updateAAD(fieldId.toByteArray(Charsets.UTF_8))
        return String(c.doFinal(raw, 14, raw.size - 14), Charsets.UTF_8)
    }

    companion object {
        private val MAGIC = byteArrayOf('v'.code.toByte(), '1'.code.toByte())
    }
}
