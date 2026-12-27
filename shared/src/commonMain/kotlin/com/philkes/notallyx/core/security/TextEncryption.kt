package com.philkes.notallyx.core.security

import java.security.NoSuchAlgorithmException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.io.encoding.Base64

/**
 * Password based encryption of exported text files.
 *
 * The result is still plain text, so it can be stored as `.txt`:
 * ```
 * NOTALLYX-ENCRYPTED:1:<iterations>
 * base64(salt[16] | iv[12] | AES-256-GCM ciphertext and tag)
 * ```
 *
 * The key is derived with PBKDF2-HMAC-SHA256. The header line is authenticated as GCM AAD.
 */
object TextEncryption {

    const val HEADER_PREFIX = "NOTALLYX-ENCRYPTED:1:"

    private const val ITERATIONS = 600_000
    private const val MAX_ITERATIONS = 10_000_000
    private const val SALT_LENGTH = 16
    private const val IV_LENGTH = 12
    private const val KEY_LENGTH = 32
    private const val TAG_BITS = 128

    fun isEncrypted(content: String): Boolean = content.startsWith(HEADER_PREFIX)

    fun encrypt(plainText: String, password: String): String {
        val random = SecureRandom()
        val salt = ByteArray(SALT_LENGTH).also(random::nextBytes)
        val iv = ByteArray(IV_LENGTH).also(random::nextBytes)
        val header = "$HEADER_PREFIX$ITERATIONS"
        val cipher = cipher(Cipher.ENCRYPT_MODE, password, salt, iv, ITERATIONS, header)
        val encrypted = cipher.doFinal(plainText.encodeToByteArray())
        return "$header\n${Base64.encode(salt + iv + encrypted)}\n"
    }

    /**
     * @throws javax.crypto.AEADBadTagException if the password is wrong or the file was modified
     * @throws IllegalArgumentException if [content] is not a valid encrypted file
     */
    fun decrypt(content: String, password: String): String {
        require(isEncrypted(content)) { "Not an encrypted NotallyX file" }
        val header = content.substringBefore('\n').trim()
        val iterations = header.removePrefix(HEADER_PREFIX).toInt()
        require(iterations in 1..MAX_ITERATIONS) { "Invalid iteration count: $iterations" }
        val payload = Base64.decode(content.substringAfter('\n').filterNot { it.isWhitespace() })
        require(payload.size >= SALT_LENGTH + IV_LENGTH + TAG_BITS / 8) { "File is truncated" }
        val salt = payload.copyOfRange(0, SALT_LENGTH)
        val iv = payload.copyOfRange(SALT_LENGTH, SALT_LENGTH + IV_LENGTH)
        val encrypted = payload.copyOfRange(SALT_LENGTH + IV_LENGTH, payload.size)
        val cipher = cipher(Cipher.DECRYPT_MODE, password, salt, iv, iterations, header)
        return cipher.doFinal(encrypted).decodeToString()
    }

    private fun cipher(
        mode: Int,
        password: String,
        salt: ByteArray,
        iv: ByteArray,
        iterations: Int,
        header: String,
    ): Cipher {
        val key = SecretKeySpec(deriveKey(password, salt, iterations), "AES")
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, key, GCMParameterSpec(TAG_BITS, iv))
            updateAAD(header.encodeToByteArray())
        }
    }

    private fun deriveKey(password: String, salt: ByteArray, iterations: Int): ByteArray =
        try {
            val spec = PBEKeySpec(password.toCharArray(), salt, iterations, KEY_LENGTH * 8)
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } catch (_: NoSuchAlgorithmException) {
            // Android 7 (API 24/25) does not ship PBKDF2WithHmacSHA256
            pbkdf2Fallback(password, salt, iterations)
        }

    /** PBKDF2-HMAC-SHA256 for a single output block, which is exactly [KEY_LENGTH] bytes. */
    internal fun pbkdf2Fallback(password: String, salt: ByteArray, iterations: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(password.encodeToByteArray(), "HmacSHA256"))
        var u = mac.doFinal(salt + byteArrayOf(0, 0, 0, 1))
        val result = u.copyOf()
        repeat(iterations - 1) {
            u = mac.doFinal(u)
            for (i in result.indices) result[i] = (result[i].toInt() xor u[i].toInt()).toByte()
        }
        return result
    }
}
