package com.sappa.annals.core.crypto

import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Password based key derivation. Argon2id is the default; PBKDF2 is kept for PINs and old formats. */
object PasswordKdf {
    const val KDF_ARGON2ID: Int = 1
    const val KDF_PBKDF2_SHA256: Int = 2

    /** Default Argon2id cost: 64 MiB, 3 passes, 1 lane (RFC 9106 "second recommended" profile). */
    const val ARGON_MEMORY_KIB = 64 * 1024
    const val ARGON_ITERATIONS = 3
    const val ARGON_PARALLELISM = 1

    fun argon2id(password: CharArray, salt: ByteArray, memoryKib: Int, iterations: Int, parallelism: Int, outLen: Int): ByteArray {
        val params = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withSalt(salt)
            .withMemoryAsKB(memoryKib)
            .withIterations(iterations)
            .withParallelism(parallelism)
            .build()
        val gen = Argon2BytesGenerator()
        gen.init(params)
        val out = ByteArray(outLen)
        val pw = String(password).toByteArray(Charsets.UTF_8)
        try {
            gen.generateBytes(pw, out)
        } finally {
            pw.fill(0)
        }
        return out
    }

    fun pbkdf2(password: CharArray, salt: ByteArray, iterations: Int, outLen: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, outLen * 8)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    fun randomBytes(n: Int): ByteArray = ByteArray(n).also { SecureRandom().nextBytes(it) }

    fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean = MessageDigest.isEqual(a, b)
}

/**
 * Fixed size header at the start of every encrypted backup (.annals) file.
 * Everything here is public metadata needed to derive the key; nothing secret is stored.
 */
data class BackupHeader(
    val formatVersion: Int,
    val kdf: Int,
    val memoryKib: Int,
    val iterations: Int,
    val parallelism: Int,
    val salt: ByteArray,
    val createdAt: Long,
    val keyCheck: ByteArray,
) {
    /** Bytes covered by the key check (everything except the check value itself). */
    fun bodyBytes(): ByteArray {
        val bos = ByteArrayOutputStream()
        DataOutputStream(bos).apply {
            write(MAGIC)
            writeByte(formatVersion)
            writeByte(kdf)
            writeInt(memoryKib)
            writeInt(iterations)
            writeByte(parallelism)
            writeByte(salt.size)
            write(salt)
            writeLong(createdAt)
            flush()
        }
        return bos.toByteArray()
    }

    fun toBytes(): ByteArray = bodyBytes() + keyCheck

    companion object {
        val MAGIC = "ANNALSBK".toByteArray(Charsets.US_ASCII)
        const val CURRENT_VERSION = 1
        const val SALT_BYTES = 16
        const val CHECK_BYTES = 32

        fun read(input: InputStream): BackupHeader {
            val din = DataInputStream(input)
            val magic = ByteArray(MAGIC.size)
            try {
                din.readFully(magic)
            } catch (e: Exception) {
                throw NotABackupException()
            }
            if (!magic.contentEquals(MAGIC)) throw NotABackupException()
            val version = din.readUnsignedByte()
            if (version > CURRENT_VERSION) throw java.io.IOException("This backup was made by a newer version of Annals. Update the app to restore it.")
            val kdf = din.readUnsignedByte()
            val mem = din.readInt()
            val iters = din.readInt()
            val par = din.readUnsignedByte()
            val saltLen = din.readUnsignedByte()
            if (saltLen !in 8..64 || mem <= 0 || mem > 1024 * 1024 || iters <= 0 || iters > 10_000_000) {
                throw IntegrityException("Backup header is corrupted")
            }
            val salt = ByteArray(saltLen).also { din.readFully(it) }
            val created = din.readLong()
            val check = ByteArray(CHECK_BYTES).also { din.readFully(it) }
            return BackupHeader(version, kdf, mem, iters, par, salt, created, check)
        }
    }

    override fun equals(other: Any?): Boolean = other is BackupHeader && toBytes().contentEquals(other.toBytes())
    override fun hashCode(): Int = toBytes().contentHashCode()
}

class NotABackupException : java.io.IOException("This file is not an Annals backup")

/** Derives the encryption key for a backup and verifies the password against the header. */
object BackupKeys {
    data class Derived(val encKey: ByteArray, val checkKey: ByteArray)

    fun derive(password: CharArray, kdf: Int, salt: ByteArray, memoryKib: Int, iterations: Int, parallelism: Int): Derived {
        val raw = when (kdf) {
            PasswordKdf.KDF_ARGON2ID -> PasswordKdf.argon2id(password, salt, memoryKib, iterations, parallelism, 64)
            PasswordKdf.KDF_PBKDF2_SHA256 -> PasswordKdf.pbkdf2(password, salt, iterations, 64)
            else -> throw IntegrityException("Unknown key derivation function")
        }
        val d = Derived(raw.copyOfRange(0, 32), raw.copyOfRange(32, 64))
        raw.fill(0)
        return d
    }

    /** Creates a header with a fresh random salt for a new backup, plus its derived key. */
    fun newHeader(
        password: CharArray,
        createdAt: Long,
        memoryKib: Int = PasswordKdf.ARGON_MEMORY_KIB,
        iterations: Int = PasswordKdf.ARGON_ITERATIONS,
        parallelism: Int = PasswordKdf.ARGON_PARALLELISM,
    ): Pair<BackupHeader, ByteArray> {
        val salt = PasswordKdf.randomBytes(BackupHeader.SALT_BYTES)
        val draft = BackupHeader(BackupHeader.CURRENT_VERSION, PasswordKdf.KDF_ARGON2ID, memoryKib, iterations, parallelism, salt, createdAt, ByteArray(BackupHeader.CHECK_BYTES))
        val keys = derive(password, draft.kdf, salt, memoryKib, iterations, parallelism)
        val check = PasswordKdf.hmacSha256(keys.checkKey, draft.bodyBytes())
        keys.checkKey.fill(0)
        return draft.copy(keyCheck = check) to keys.encKey
    }

    /** Returns the encryption key or throws [WrongPasswordException]. */
    fun unlock(password: CharArray, header: BackupHeader): ByteArray {
        val keys = derive(password, header.kdf, header.salt, header.memoryKib, header.iterations, header.parallelism)
        val expected = PasswordKdf.hmacSha256(keys.checkKey, header.bodyBytes())
        keys.checkKey.fill(0)
        if (!PasswordKdf.constantTimeEquals(expected, header.keyCheck)) {
            keys.encKey.fill(0)
            throw WrongPasswordException()
        }
        return keys.encKey
    }
}
