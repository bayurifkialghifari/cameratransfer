package com.karuhundeveloper.cameratransfer.codec

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.Deflater
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Self-describing binary envelope carried over the Fountain Code stream.
 *
 * Format:
 *   [0..3]   magic "AGS1"
 *   [4]      flags (bit0 = deflated, bit1 = AES-256-GCM encrypted)
 *   [5..8]   original plaintext size (uint32 BE)
 *   [9..40]  SHA-256 of original plaintext bytes (32 bytes)
 *   [41..42] filename length (uint16 BE, capped at 255)
 *   [...]    filename UTF-8 bytes
 *   [1 B]    MIME type length (capped at 127)
 *   [...]    MIME type UTF-8 bytes
 *   If encrypted:
 *     [16 B] PBKDF2 salt
 *     [12 B] GCM nonce (IV)
 *     [...]  AES-256-GCM ciphertext + 16-byte tag
 *   Else:
 *     [...]  plaintext or deflated bytes
 */
object PayloadEnvelope {
    private val MAGIC = byteArrayOf('A'.code.toByte(), 'G'.code.toByte(), 'S'.code.toByte(), '1'.code.toByte())
    const val FLAG_COMPRESSED = 0x01
    const val FLAG_ENCRYPTED = 0x02

    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val GCM_TAG_BITS = 128
    private const val PBKDF2_ITERATIONS = 100_000

    data class Metadata(
        val fileName: String,
        val mimeType: String,
        val originalSize: Int,
        val sha256: ByteArray,
        val compressed: Boolean,
        val encrypted: Boolean,
        val headerEndOffset: Int,
    ) {
        val sha256Hex: String
            get() = sha256.joinToString("") { "%02x".format(it) }

        val shortHash: String
            get() = sha256Hex.take(12).uppercase()
    }

    data class Packed(
        val envelopeBytes: ByteArray,
        val originalSize: Int,
        val wireSize: Int,
        val compressed: Boolean,
        val encrypted: Boolean,
        val sha256: ByteArray,
    )

    data class Unpacked(
        val fileName: String,
        val mimeType: String,
        val payload: ByteArray,
        val sha256: ByteArray,
        val compressed: Boolean,
        val encrypted: Boolean,
        val hashVerified: Boolean,
    ) {
        val sha256Hex: String
            get() = sha256.joinToString("") { "%02x".format(it) }

        val shortHash: String
            get() = sha256Hex.take(12).uppercase()
    }

    sealed class UnpackResult {
        data class Success(val data: Unpacked) : UnpackResult()
        data object PassphraseRequired : UnpackResult()
        data class Error(val reason: String) : UnpackResult()
    }

    fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

    fun pack(
        fileName: String,
        mimeType: String,
        rawBytes: ByteArray,
        compress: Boolean = true,
        passphrase: String? = null,
    ): Packed {
        val plainHash = sha256(rawBytes)
        var flags = 0
        var body = rawBytes
        var usedCompression = false

        if (compress && rawBytes.isNotEmpty()) {
            val deflated = deflate(rawBytes)
            if (deflated.size < rawBytes.size) {
                body = deflated
                flags = flags or FLAG_COMPRESSED
                usedCompression = true
            }
        }

        val cleanPass = passphrase?.takeIf { it.isNotEmpty() }
        var usedEncryption = false
        var salt = ByteArray(0)
        var iv = ByteArray(0)
        if (cleanPass != null) {
            val rng = SecureRandom()
            salt = ByteArray(SALT_LEN).also { rng.nextBytes(it) }
            iv = ByteArray(IV_LEN).also { rng.nextBytes(it) }
            val key = deriveKey(cleanPass, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            body = cipher.doFinal(body)
            flags = flags or FLAG_ENCRYPTED
            usedEncryption = true
        }

        val nameBytes = fileName.toByteArray(Charsets.UTF_8).let {
            if (it.size > 255) it.copyOf(255) else it
        }
        val mimeBytes = mimeType.toByteArray(Charsets.UTF_8).let {
            if (it.size > 127) it.copyOf(127) else it
        }

        val totalSize = 4 + 1 + 4 + 32 + 2 + nameBytes.size + 1 + mimeBytes.size +
            (if (usedEncryption) SALT_LEN + IV_LEN else 0) + body.size
        val buf = ByteBuffer.allocate(totalSize)
        buf.put(MAGIC)
        buf.put(flags.toByte())
        buf.putInt(rawBytes.size)
        buf.put(plainHash)
        buf.putShort(nameBytes.size.toShort())
        buf.put(nameBytes)
        buf.put(mimeBytes.size.toByte())
        buf.put(mimeBytes)
        if (usedEncryption) {
            buf.put(salt)
            buf.put(iv)
        }
        buf.put(body)
        val out = buf.array()
        return Packed(
            envelopeBytes = out,
            originalSize = rawBytes.size,
            wireSize = out.size,
            compressed = usedCompression,
            encrypted = usedEncryption,
            sha256 = plainHash,
        )
    }

    fun inspect(envelopeBytes: ByteArray): Metadata? {
        if (envelopeBytes.size < 44) return null
        for (i in 0 until 4) {
            if (envelopeBytes[i] != MAGIC[i]) return null
        }
        val buf = ByteBuffer.wrap(envelopeBytes)
        buf.position(4)
        val flags = buf.get().toInt() and 0xFF
        val originalSize = buf.getInt()
        if (originalSize < 0) return null
        val hash = ByteArray(32).also { buf.get(it) }
        if (buf.remaining() < 2) return null
        val nameLen = buf.getShort().toInt() and 0xFFFF
        if (nameLen > 255 || buf.remaining() < nameLen + 1) return null
        val nameBytes = ByteArray(nameLen).also { buf.get(it) }
        val mimeLen = buf.get().toInt() and 0xFF
        if (mimeLen > 127 || buf.remaining() < mimeLen) return null
        val mimeBytes = ByteArray(mimeLen).also { buf.get(it) }
        return Metadata(
            fileName = String(nameBytes, Charsets.UTF_8).ifBlank { "airgap_file.bin" },
            mimeType = String(mimeBytes, Charsets.UTF_8).ifBlank { "application/octet-stream" },
            originalSize = originalSize,
            sha256 = hash,
            compressed = (flags and FLAG_COMPRESSED) != 0,
            encrypted = (flags and FLAG_ENCRYPTED) != 0,
            headerEndOffset = buf.position(),
        )
    }

    fun unpack(envelopeBytes: ByteArray, passphrase: String? = null): UnpackResult {
        val meta = inspect(envelopeBytes) ?: return UnpackResult.Error("Invalid CameraTransfer envelope header")
        var bodyOffset = meta.headerEndOffset
        var body = envelopeBytes.copyOfRange(bodyOffset, envelopeBytes.size)

        if (meta.encrypted) {
            val cleanPass = passphrase?.takeIf { it.isNotEmpty() }
                ?: return UnpackResult.PassphraseRequired
            if (body.size < SALT_LEN + IV_LEN + 16) {
                return UnpackResult.Error("Encrypted payload truncated")
            }
            val salt = body.copyOfRange(0, SALT_LEN)
            val iv = body.copyOfRange(SALT_LEN, SALT_LEN + IV_LEN)
            val ciphertext = body.copyOfRange(SALT_LEN + IV_LEN, body.size)
            body = try {
                val key = deriveKey(cleanPass, salt)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
                cipher.doFinal(ciphertext)
            } catch (_: Exception) {
                return UnpackResult.Error("Wrong passphrase or corrupted ciphertext")
            }
        }

        if (meta.compressed) {
            body = try {
                inflate(body, meta.originalSize)
            } catch (_: Exception) {
                return UnpackResult.Error("Decompression failed")
            }
        }

        if (body.size != meta.originalSize) {
            return UnpackResult.Error("Size mismatch: expected ${meta.originalSize}, got ${body.size}")
        }

        val computedHash = sha256(body)
        val verified = computedHash.contentEquals(meta.sha256)
        if (!verified) {
            return UnpackResult.Error("SHA-256 mismatch")
        }

        return UnpackResult.Success(
            Unpacked(
                fileName = meta.fileName,
                mimeType = meta.mimeType,
                payload = body,
                sha256 = computedHash,
                compressed = meta.compressed,
                encrypted = meta.encrypted,
                hashVerified = true,
            ),
        )
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val keyBytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }

    private fun deflate(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        deflater.setInput(input)
        deflater.finish()
        val out = ByteArrayOutputStream(input.size)
        val buf = ByteArray(4096)
        while (!deflater.finished()) {
            val count = deflater.deflate(buf)
            if (count == 0) break
            out.write(buf, 0, count)
        }
        deflater.end()
        return out.toByteArray()
    }

    private fun inflate(input: ByteArray, expectedSize: Int): ByteArray {
        val inflater = Inflater()
        inflater.setInput(input)
        val out = ByteArrayOutputStream(maxOf(expectedSize, 64))
        val buf = ByteArray(4096)
        while (!inflater.finished()) {
            val count = inflater.inflate(buf)
            if (count == 0) {
                if (inflater.needsInput() || inflater.needsDictionary()) break
            } else {
                out.write(buf, 0, count)
            }
            if (out.size() > expectedSize + 1024) {
                inflater.end()
                throw IllegalStateException("Decompressed output exceeds expected size")
            }
        }
        inflater.end()
        return out.toByteArray()
    }
}
