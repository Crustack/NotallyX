package com.philkes.notallyx.feature.sync

import com.philkes.notallyx.feature.sync.crypto.JvmSyncCrypto
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncCryptoTest {

    private val crypto = JvmSyncCrypto()

    @Test
    fun deriveKey_isDeterministicForSamePassphraseAndSalt() = runTest {
        val salt = ByteArray(32) { it.toByte() }
        val key1 = crypto.deriveKey("correct-horse-battery-staple", salt, iterations = 1_000)
        val key2 = crypto.deriveKey("correct-horse-battery-staple", salt, iterations = 1_000)
        val keyDifferent = crypto.deriveKey("wrong-passphrase", salt, iterations = 1_000)

        assertArrayEquals(key1, key2)
        assertFalse(key1.contentEquals(keyDifferent))
    }

    @Test
    fun encryptAndDecrypt_roundTripsAndRejectsWrongKeyOrWrongAad() = runTest {
        val salt = crypto.generateSalt()
        val key = crypto.deriveKey("my-secret-passphrase", salt, iterations = 1_000)
        val wrongKey = crypto.deriveKey("other-passphrase", salt, iterations = 1_000)
        val plaintext =
            """{"title":"Private Note","body":"Sensitive content 🔒"}""".encodeToByteArray()

        val env1 = crypto.encrypt(plaintext, key, aad = "notes/abc.json")
        val env2 = crypto.encrypt(plaintext, key, aad = "notes/abc.json")
        assertNotEquals("Each encryption must use a fresh random IV", env1.iv, env2.iv)

        val decrypted = crypto.decrypt(env1, key, aad = "notes/abc.json")
        assertArrayEquals(plaintext, decrypted)

        val wrongKeyResult = runCatching { crypto.decrypt(env1, wrongKey, aad = "notes/abc.json") }
        assertTrue(wrongKeyResult.isFailure)

        val swappedPathResult = runCatching { crypto.decrypt(env1, key, aad = "notes/other.json") }
        assertTrue(swappedPathResult.isFailure)
    }

    @Test
    fun verifier_acceptsMatchingKeyAndRejectsWrongKey() = runTest {
        val salt = crypto.generateSalt()
        val key = crypto.deriveKey("pass-1", salt, iterations = 1_000)
        val wrongKey = crypto.deriveKey("pass-2", salt, iterations = 1_000)

        val verifier = crypto.createVerifier(key)
        assertTrue(crypto.verifyKey(verifier, key))
        assertFalse(crypto.verifyKey(verifier, wrongKey))
    }
}
