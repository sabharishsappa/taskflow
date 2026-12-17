package com.sappa.annals.core.crypto

import java.io.EOFException
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Chunked AES-256-GCM streaming encryption (the "segmented AEAD" construction used by Tink).
 *
 * Layout written after the caller's own header:
 *   noncePrefix (7 bytes, random) | segment_0 | segment_1 | ... | segment_n
 * Each segment is AES-GCM(key, nonce = prefix || counter(4, big endian) || lastFlag(1), aad = header)
 * over up to [SEGMENT_SIZE] plaintext bytes, followed by its 16 byte tag.
 *
 * Properties:
 *  - Memory use is bounded (one segment) regardless of file size, so large attachments stream.
 *  - Every segment is authenticated together with the header, so header tampering is detected.
 *  - Segment counter prevents reordering; the last-segment flag detects truncation.
 */
object StreamCipher {
    const val SEGMENT_SIZE = 64 * 1024
    const val TAG_BYTES = 16
    const val PREFIX_BYTES = 7
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private val random = SecureRandom()

    fun encrypt(out: OutputStream, key: ByteArray, aad: ByteArray): OutputStream {
        require(key.size == 32) { "AES-256 key required" }
        val prefix = ByteArray(PREFIX_BYTES).also { random.nextBytes(it) }
        out.write(prefix)
        return EncryptingStream(out, SecretKeySpec(key, "AES"), prefix, aad)
    }

    fun decrypt(input: InputStream, key: ByteArray, aad: ByteArray): InputStream {
        require(key.size == 32) { "AES-256 key required" }
        val prefix = ByteArray(PREFIX_BYTES)
        readFully(input, prefix)
        return DecryptingStream(input, SecretKeySpec(key, "AES"), prefix, aad)
    }

    internal fun nonce(prefix: ByteArray, counter: Int, last: Boolean): ByteArray =
        ByteBuffer.allocate(12).put(prefix).putInt(counter).put(if (last) 1.toByte() else 0.toByte()).array()

    internal fun readFully(input: InputStream, buf: ByteArray) {
        var off = 0
        while (off < buf.size) {
            val n = input.read(buf, off, buf.size - off)
            if (n < 0) throw EOFException("Unexpected end of encrypted data")
            off += n
        }
    }

    private class EncryptingStream(
        out: OutputStream,
        private val key: SecretKeySpec,
        private val prefix: ByteArray,
        private val aad: ByteArray,
    ) : FilterOutputStream(out) {
        private val buffer = ByteArray(SEGMENT_SIZE)
        private var filled = 0
        private var counter = 0
        private var closed = false

        override fun write(b: Int) {
            write(byteArrayOf(b.toByte()), 0, 1)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            if (closed) throw IOException("Stream closed")
            var o = off
            var remaining = len
            while (remaining > 0) {
                if (filled == SEGMENT_SIZE) flushSegment(last = false)
                val n = minOf(remaining, SEGMENT_SIZE - filled)
                System.arraycopy(b, o, buffer, filled, n)
                filled += n; o += n; remaining -= n
            }
        }

        private fun flushSegment(last: Boolean) {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BYTES * 8, nonce(prefix, counter, last)))
            cipher.updateAAD(aad)
            out.write(cipher.doFinal(buffer, 0, filled))
            counter++
            filled = 0
        }

        override fun flush() {
            out.flush()
        }

        override fun close() {
            if (closed) return
            flushSegment(last = true)
            closed = true
            out.flush()
            out.close()
        }
    }

    private class DecryptingStream(
        private val input: InputStream,
        private val key: SecretKeySpec,
        private val prefix: ByteArray,
        private val aad: ByteArray,
    ) : InputStream() {
        private val cipherBuf = ByteArray(SEGMENT_SIZE + TAG_BYTES)
        private var plain = ByteArray(0)
        private var pos = 0
        private var counter = 0
        private var finished = false
        private var peeked = -1

        private fun readSegment() {
            var len = 0
            if (peeked >= 0) {
                cipherBuf[0] = peeked.toByte(); len = 1; peeked = -1
            }
            while (len < cipherBuf.size) {
                val n = input.read(cipherBuf, len, cipherBuf.size - len)
                if (n < 0) break
                len += n
            }
            val last: Boolean = if (len < cipherBuf.size) true else {
                val next = input.read()
                if (next < 0) true else { peeked = next; false }
            }
            if (len < TAG_BYTES) throw IntegrityException("Encrypted data is truncated or corrupted")
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BYTES * 8, nonce(prefix, counter, last)))
            cipher.updateAAD(aad)
            plain = try {
                cipher.doFinal(cipherBuf, 0, len)
            } catch (e: AEADBadTagException) {
                throw IntegrityException("Encrypted data failed its integrity check (segment $counter)")
            }
            pos = 0
            counter++
            if (last) finished = true
        }

        override fun read(): Int {
            val one = ByteArray(1)
            val n = read(one, 0, 1)
            return if (n <= 0) -1 else one[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            while (pos >= plain.size) {
                if (finished) return -1
                readSegment()
            }
            val n = minOf(len, plain.size - pos)
            System.arraycopy(plain, pos, b, off, n)
            pos += n
            return n
        }

        override fun close() {
            input.close()
        }
    }
}

/** Thrown when authenticated decryption fails: the data was modified, truncated or corrupted. */
class IntegrityException(message: String) : IOException(message)

/** Thrown when a backup password does not match the backup's key check value. */
class WrongPasswordException : IOException("The password is incorrect")
