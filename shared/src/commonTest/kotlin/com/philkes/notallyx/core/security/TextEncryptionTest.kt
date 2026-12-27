package com.philkes.notallyx.core.security

import javax.crypto.AEADBadTagException
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TextEncryptionTest {

    private val text = "Secret note\nবাংলা লেখা 🔐"

    @Test
    fun roundTrip() {
        val encrypted = TextEncryption.encrypt(text, "পাসওয়ার্ড123")

        assertTrue(TextEncryption.isEncrypted(encrypted))
        assertFalse(encrypted.contains("Secret"))
        assertEquals(text, TextEncryption.decrypt(encrypted, "পাসওয়ার্ড123"))
    }

    @Test
    fun emptyTextAndWindowsLineEndings() {
        val encrypted = TextEncryption.encrypt("", "pw").replace("\n", "\r\n")

        assertEquals("", TextEncryption.decrypt(encrypted, "pw"))
    }

    @Test
    fun sameInputGivesDifferentOutput() {
        assertNotEquals(TextEncryption.encrypt(text, "pw"), TextEncryption.encrypt(text, "pw"))
    }

    @Test
    fun wrongPasswordFails() {
        val encrypted = TextEncryption.encrypt(text, "right")

        assertThrows(AEADBadTagException::class.java) {
            TextEncryption.decrypt(encrypted, "wrong")
        }
    }

    @Test
    fun modifiedHeaderFails() {
        val encrypted = TextEncryption.encrypt(text, "pw").replaceFirst("600000", "600001")

        assertThrows(AEADBadTagException::class.java) { TextEncryption.decrypt(encrypted, "pw") }
    }

    @Test
    fun plainTextIsNotEncrypted() {
        assertFalse(TextEncryption.isEncrypted(text))
    }

    @Test
    fun fallbackKeyDerivationMatchesPlatform() {
        val password = "পাসওয়ার্ড"
        val salt = ByteArray(16) { it.toByte() }
        val expected =
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(PBEKeySpec(password.toCharArray(), salt, 1000, 256))
                .encoded

        assertArrayEquals(expected, TextEncryption.pbkdf2Fallback(password, salt, 1000))
    }
}
