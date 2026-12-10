package com.philkes.notallyx.feature.sync.crypto

import com.philkes.notallyx.feature.sync.engine.EncryptedEnvelope
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface SyncCrypto {
    fun generateSalt(): ByteArray

    suspend fun deriveKey(
        passphrase: String,
        salt: ByteArray,
        iterations: Int = DEFAULT_PBKDF2_ITERATIONS,
    ): ByteArray

    suspend fun encrypt(plaintext: ByteArray, key: ByteArray, aad: String): EncryptedEnvelope

    suspend fun decrypt(envelope: EncryptedEnvelope, key: ByteArray, aad: String): ByteArray

    suspend fun createVerifier(key: ByteArray): EncryptedEnvelope

    suspend fun verifyKey(verifier: EncryptedEnvelope, key: ByteArray): Boolean

    suspend fun encryptBinary(plaintext: ByteArray, key: ByteArray, aad: String): ByteArray

    suspend fun decryptBinary(payload: ByteArray, key: ByteArray, aad: String): ByteArray

    companion object {
        val BINARY_MAGIC =
            byteArrayOf('N'.code.toByte(), 'X'.code.toByte(), 'E'.code.toByte(), '1'.code.toByte())
        const val DEFAULT_PBKDF2_ITERATIONS = 210_000
        const val SALT_BYTES = 32
        const val KEY_BYTES = 32
        const val IV_BYTES = 12
        const val GCM_TAG_BITS = 128
        const val VERIFIER_AAD = "manifest-verifier"
        const val VERIFIER_SENTINEL = "notallyx-sync-v1-ok"
    }
}

/**
 * Pure-JVM implementation of [SyncCrypto] using RFC 2898 PBKDF2-HMAC-SHA256 implemented directly
 * over `HmacSHA256` (so behavior is identical on Android API 24+ and Desktop JVM 17) and
 * AES-256-GCM AEAD with path-bound AAD.
 */
class JvmSyncCrypto(private val random: SecureRandom = SecureRandom()) : SyncCrypto {

    override fun generateSalt(): ByteArray =
        ByteArray(SyncCrypto.SALT_BYTES).also { random.nextBytes(it) }

    override suspend fun deriveKey(
        passphrase: String,
        salt: ByteArray,
        iterations: Int,
    ): ByteArray =
        withContext(Dispatchers.Default) {
            require(passphrase.isNotEmpty()) { "Passphrase must not be empty" }
            require(salt.isNotEmpty()) { "Salt must not be empty" }
            require(iterations > 0) { "Iterations must be positive" }
            pbkdf2HmacSha256(
                password = passphrase.encodeToByteArray(),
                salt = salt,
                iterations = iterations,
                keyLengthBytes = SyncCrypto.KEY_BYTES,
            )
        }

    @OptIn(ExperimentalEncodingApi::class)
    override suspend fun encrypt(
        plaintext: ByteArray,
        key: ByteArray,
        aad: String,
    ): EncryptedEnvelope =
        withContext(Dispatchers.Default) {
            require(key.size == SyncCrypto.KEY_BYTES) { "Key must be 32 bytes" }
            val iv = ByteArray(SyncCrypto.IV_BYTES).also { random.nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(key, "AES"),
                GCMParameterSpec(SyncCrypto.GCM_TAG_BITS, iv),
            )
            cipher.updateAAD(aad.encodeToByteArray())
            val ciphertext = cipher.doFinal(plaintext)
            EncryptedEnvelope(
                v = 1,
                alg = "AES-256-GCM",
                iv = Base64.encode(iv),
                ct = Base64.encode(ciphertext),
            )
        }

    @OptIn(ExperimentalEncodingApi::class)
    override suspend fun decrypt(
        envelope: EncryptedEnvelope,
        key: ByteArray,
        aad: String,
    ): ByteArray =
        withContext(Dispatchers.Default) {
            require(key.size == SyncCrypto.KEY_BYTES) { "Key must be 32 bytes" }
            val iv = Base64.decode(envelope.iv)
            val ciphertext = Base64.decode(envelope.ct)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(key, "AES"),
                GCMParameterSpec(SyncCrypto.GCM_TAG_BITS, iv),
            )
            cipher.updateAAD(aad.encodeToByteArray())
            cipher.doFinal(ciphertext)
        }

    override suspend fun createVerifier(key: ByteArray): EncryptedEnvelope =
        encrypt(
            plaintext = SyncCrypto.VERIFIER_SENTINEL.encodeToByteArray(),
            key = key,
            aad = SyncCrypto.VERIFIER_AAD,
        )

    override suspend fun verifyKey(verifier: EncryptedEnvelope, key: ByteArray): Boolean =
        runCatching {
            val plain = decrypt(verifier, key, SyncCrypto.VERIFIER_AAD)
            plain.contentEquals(SyncCrypto.VERIFIER_SENTINEL.encodeToByteArray())
        }
        .getOrDefault(false)

    override suspend fun encryptBinary(
        plaintext: ByteArray,
        key: ByteArray,
        aad: String,
    ): ByteArray =
        withContext(Dispatchers.Default) {
            require(key.size == SyncCrypto.KEY_BYTES) { "Key must be 32 bytes" }
            val iv = ByteArray(SyncCrypto.IV_BYTES).also { random.nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(key, "AES"),
                GCMParameterSpec(SyncCrypto.GCM_TAG_BITS, iv),
            )
            cipher.updateAAD(aad.encodeToByteArray())
            val ciphertext = cipher.doFinal(plaintext)
            val out = ByteArray(SyncCrypto.BINARY_MAGIC.size + iv.size + ciphertext.size)
            System.arraycopy(SyncCrypto.BINARY_MAGIC, 0, out, 0, SyncCrypto.BINARY_MAGIC.size)
            System.arraycopy(iv, 0, out, SyncCrypto.BINARY_MAGIC.size, iv.size)
            System.arraycopy(
                ciphertext,
                0,
                out,
                SyncCrypto.BINARY_MAGIC.size + iv.size,
                ciphertext.size,
            )
            out
        }

    override suspend fun decryptBinary(
        payload: ByteArray,
        key: ByteArray,
        aad: String,
    ): ByteArray =
        withContext(Dispatchers.Default) {
            require(key.size == SyncCrypto.KEY_BYTES) { "Key must be 32 bytes" }
            val headerSize = SyncCrypto.BINARY_MAGIC.size + SyncCrypto.IV_BYTES
            require(payload.size > headerSize) { "Encrypted binary payload is truncated" }
            for (i in SyncCrypto.BINARY_MAGIC.indices) {
                require(payload[i] == SyncCrypto.BINARY_MAGIC[i]) {
                    "Invalid encrypted binary magic header"
                }
            }
            val iv = payload.copyOfRange(SyncCrypto.BINARY_MAGIC.size, headerSize)
            val ciphertext = payload.copyOfRange(headerSize, payload.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(key, "AES"),
                GCMParameterSpec(SyncCrypto.GCM_TAG_BITS, iv),
            )
            cipher.updateAAD(aad.encodeToByteArray())
            cipher.doFinal(ciphertext)
        }

    private fun pbkdf2HmacSha256(
        password: ByteArray,
        salt: ByteArray,
        iterations: Int,
        keyLengthBytes: Int,
    ): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(password, "HmacSHA256"))
        val hashLen = mac.macLength
        val blockCount = (keyLengthBytes + hashLen - 1) / hashLen
        val output = ByteArray(blockCount * hashLen)
        val intBlock = ByteArray(4)

        for (blockIndex in 1..blockCount) {
            intBlock[0] = (blockIndex ushr 24).toByte()
            intBlock[1] = (blockIndex ushr 16).toByte()
            intBlock[2] = (blockIndex ushr 8).toByte()
            intBlock[3] = blockIndex.toByte()

            mac.update(salt)
            mac.update(intBlock)
            var u = mac.doFinal()
            val t = u.copyOf()

            for (i in 1 until iterations) {
                u = mac.doFinal(u)
                for (j in t.indices) {
                    t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
                }
            }
            System.arraycopy(t, 0, output, (blockIndex - 1) * hashLen, hashLen)
        }

        return output.copyOf(keyLengthBytes)
    }
}
