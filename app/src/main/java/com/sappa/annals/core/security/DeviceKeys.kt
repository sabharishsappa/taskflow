package com.sappa.annals.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Device-bound keys for encryption at rest.
 *
 * A non-exportable AES-256 key lives in the Android Keystore (hardware-backed where available).
 * It wraps (encrypts) two random 256-bit data keys stored in private preferences:
 *  - the SQLCipher database key
 *  - the attachment file key
 * Copying the app's files to another device is useless without the Keystore key, which never
 * leaves this device. Moving to a new device is done with an encrypted backup instead.
 *
 * Also wraps the backup master password so scheduled backups can run in the background;
 * the password is never stored in plain text.
 */
class DeviceKeys(context: Context) {
    private val prefs = context.getSharedPreferences("annals_keys", Context.MODE_PRIVATE)

    private fun keystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    fun wrap(plain: ByteArray): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, keystoreKey())
        val iv = c.iv
        val ct = c.doFinal(plain)
        return Base64.encodeToString(iv + ct, Base64.NO_WRAP)
    }

    fun unwrap(wrapped: String): ByteArray {
        val raw = Base64.decode(wrapped, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(128, raw, 0, 12))
        return c.doFinal(raw, 12, raw.size - 12)
    }

    @Synchronized
    private fun dataKey(pref: String): ByteArray {
        prefs.getString(pref, null)?.let { return unwrap(it) }
        val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
        prefs.edit().putString(pref, wrap(key)).commit()
        return key
    }

    fun databaseKey(): ByteArray = dataKey("db_key")
    fun fileKey(): ByteArray = dataKey("file_key")
    /** Separate key for Vault values, so secrets get a second layer on top of SQLCipher. */
    fun vaultKey(): ByteArray = dataKey("vault_key")

    // ---- Backup master password (wrapped, never plain text) ----
    fun hasBackupPassword(): Boolean = prefs.contains("backup_pw")

    fun saveBackupPassword(password: CharArray) {
        val bytes = String(password).toByteArray(Charsets.UTF_8)
        prefs.edit().putString("backup_pw", wrap(bytes)).commit()
        bytes.fill(0)
    }

    fun backupPassword(): CharArray? = prefs.getString("backup_pw", null)?.let {
        val b = unwrap(it); val s = String(b, Charsets.UTF_8).toCharArray(); b.fill(0); s
    }

    fun clearBackupPassword() {
        prefs.edit().remove("backup_pw").commit()
    }

    companion object {
        private const val ALIAS = "annals_master_v1"
    }
}
