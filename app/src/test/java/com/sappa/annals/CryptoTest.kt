package com.sappa.annals

import com.sappa.annals.core.crypto.BackupHeader
import com.sappa.annals.core.crypto.BackupKeys
import com.sappa.annals.core.crypto.IntegrityException
import com.sappa.annals.core.crypto.NotABackupException
import com.sappa.annals.core.crypto.StreamCipher
import com.sappa.annals.core.crypto.WrongPasswordException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom

class CryptoTest {
    private val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
    private val aad = "header".toByteArray()

    private fun enc(data: ByteArray, k: ByteArray = key): ByteArray {
        val bos = ByteArrayOutputStream()
        StreamCipher.encrypt(bos, k, aad).use { it.write(data) }
        return bos.toByteArray()
    }

    private fun dec(data: ByteArray, k: ByteArray = key, a: ByteArray = aad): ByteArray =
        StreamCipher.decrypt(ByteArrayInputStream(data), k, a).use { it.readBytes() }

    @Test fun roundTripAllSizes() {
        val seg = StreamCipher.SEGMENT_SIZE
        for (size in listOf(0, 1, 100, seg - 1, seg, seg + 1, 2 * seg, 5 * seg + 77)) {
            val data = ByteArray(size).also { SecureRandom().nextBytes(it) }
            assertArrayEquals("size $size", data, dec(enc(data)))
        }
    }

    @Test fun ciphertextDiffersEachTime() {
        val data = ByteArray(1000)
        val a = enc(data); val b = enc(data)
        assert(!a.contentEquals(b))
    }

    @Test fun detectsTampering() {
        val data = ByteArray(200_000).also { SecureRandom().nextBytes(it) }
        val c = enc(data)
        for (pos in listOf(3, 10, 70_000, c.size - 1)) {
            val t = c.copyOf(); t[pos] = (t[pos].toInt() xor 1).toByte()
            expectIntegrityFailure { dec(t) }
        }
    }

    @Test fun detectsTruncationAtSegmentBoundary() {
        val seg = StreamCipher.SEGMENT_SIZE
        val data = ByteArray(3 * seg + 10)
        val c = enc(data)
        val cut = StreamCipher.PREFIX_BYTES + 2 * (seg + StreamCipher.TAG_BYTES)
        expectIntegrityFailure { dec(c.copyOf(cut)) }
        expectIntegrityFailure { dec(c.copyOf(c.size - 5)) }
    }

    @Test fun detectsWrongKeyAndHeader() {
        val c = enc(ByteArray(10))
        expectIntegrityFailure { dec(c, ByteArray(32)) }
        expectIntegrityFailure { dec(c, key, "other".toByteArray()) }
    }

    @Test fun backupHeaderPasswordCheck() {
        val (header, encKey) = BackupKeys.newHeader("correct horse".toCharArray(), 123L, memoryKib = 1024, iterations = 1)
        val parsed = BackupHeader.read(ByteArrayInputStream(header.toBytes()))
        assertEquals(header, parsed)
        assertArrayEquals(encKey, BackupKeys.unlock("correct horse".toCharArray(), parsed))
        try { BackupKeys.unlock("wrong".toCharArray(), parsed); fail() } catch (_: WrongPasswordException) {}
        // A tampered header (e.g. changed date) is rejected too.
        val tampered = parsed.copy(createdAt = 999L)
        try { BackupKeys.unlock("correct horse".toCharArray(), tampered); fail() } catch (_: WrongPasswordException) {}
    }

    @Test fun rejectsNonBackupFiles() {
        try { BackupHeader.read(ByteArrayInputStream("PK\u0003\u0004 hello".toByteArray())); fail() } catch (_: NotABackupException) {}
        try { BackupHeader.read(ByteArrayInputStream(ByteArray(0))); fail() } catch (_: NotABackupException) {}
    }

    @Test fun argon2MatchesRfc9106Style() {
        // Deterministic for the same inputs, different for different salts.
        val s1 = ByteArray(16) { 1 }; val s2 = ByteArray(16) { 2 }
        val a = BackupKeys.derive("pw".toCharArray(), 1, s1, 1024, 1, 1)
        val b = BackupKeys.derive("pw".toCharArray(), 1, s1, 1024, 1, 1)
        val c = BackupKeys.derive("pw".toCharArray(), 1, s2, 1024, 1, 1)
        assertArrayEquals(a.encKey, b.encKey)
        assert(!a.encKey.contentEquals(c.encKey))
    }

    private fun expectIntegrityFailure(block: () -> Unit) {
        try { block(); fail("expected integrity failure") } catch (_: IntegrityException) {} catch (_: java.io.EOFException) {}
    }
}
