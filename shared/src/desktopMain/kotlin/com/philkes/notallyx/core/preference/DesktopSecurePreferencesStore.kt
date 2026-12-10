package com.philkes.notallyx.core.preference

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.FileStorage
import androidx.datastore.core.Serializer
import com.philkes.notallyx.core.platform.PathProvider
import com.philkes.notallyx.core.preference.model.SecurePreferences
import com.philkes.notallyx.core.preference.model.SecurePreferencesCorruptionHandler
import com.philkes.notallyx.core.preference.model.SecurePreferencesSerializer
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Desktop implementation of [SecurePreferencesStore] encrypting [SecurePreferences] at rest using
 * AES-256-GCM with a locally generated 256-bit key stored in the user's OS application data
 * directory with owner-only POSIX file permissions (where supported).
 */
class DesktopSecurePreferencesStore(
    private val pathProvider: PathProvider,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : SecurePreferencesStore {

    private val keyFile: File
        get() = File(pathProvider.getPreferencesDirectory(), DESKTOP_KEY_FILE_NAME)

    override val dataStore: DataStore<SecurePreferences> by lazy {
        val targetFile = pathProvider.getDataStoreFile(SECURE_PREFERENCES_FILE_NAME)
        activeStores.computeIfAbsent(targetFile.canonicalPath) {
            val secretKey = loadOrCreateSecretKey(keyFile)
            DataStoreFactory.create(
                storage =
                    FileStorage(
                        serializer =
                            AesGcmPreferencesSerializer(
                                secretKey = secretKey,
                                associatedData = SECURE_PREFERENCES_FILE_NAME.encodeToByteArray(),
                                wrapped = SecurePreferencesSerializer,
                            ),
                        produceFile = { targetFile },
                    ),
                corruptionHandler = SecurePreferencesCorruptionHandler,
                scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            )
        }
    }

    companion object {
        private val activeStores =
            java.util.concurrent.ConcurrentHashMap<String, DataStore<SecurePreferences>>()
        private const val DESKTOP_KEY_FILE_NAME = ".notallyx_desktop_key.bin"
        private const val AES_KEY_BYTES = 32
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128

        private fun loadOrCreateSecretKey(keyFile: File): SecretKeySpec {
            val rawKey =
                if (keyFile.exists() && keyFile.length() == AES_KEY_BYTES.toLong()) {
                    keyFile.readBytes()
                } else {
                    ByteArray(AES_KEY_BYTES).also { bytes ->
                        SecureRandom().nextBytes(bytes)
                        keyFile.parentFile?.mkdirs()
                        keyFile.writeBytes(bytes)
                        restrictFilePermissions(keyFile)
                    }
                }
            return SecretKeySpec(rawKey, "AES")
        }

        private fun restrictFilePermissions(file: File) {
            runCatching {
                Files.setPosixFilePermissions(
                    file.toPath(),
                    setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
                )
            }
                .onFailure {
                    file.setReadable(false, false)
                    file.setWritable(false, false)
                    file.setReadable(true, true)
                    file.setWritable(true, true)
                }
        }
    }

    private class AesGcmPreferencesSerializer(
        private val secretKey: SecretKeySpec,
        private val associatedData: ByteArray,
        private val wrapped: Serializer<SecurePreferences>,
    ) : Serializer<SecurePreferences> {

        private val random = SecureRandom()

        override val defaultValue: SecurePreferences
            get() = wrapped.defaultValue

        override suspend fun readFrom(input: InputStream): SecurePreferences {
            val allBytes = input.readBytes()
            if (allBytes.size <= GCM_IV_BYTES) {
                throw CorruptionException("Encrypted secure preferences file is truncated")
            }
            val iv = allBytes.copyOfRange(0, GCM_IV_BYTES)
            val ciphertext = allBytes.copyOfRange(GCM_IV_BYTES, allBytes.size)
            val plaintext =
                try {
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(
                        Cipher.DECRYPT_MODE,
                        secretKey,
                        GCMParameterSpec(GCM_TAG_BITS, iv),
                    )
                    cipher.updateAAD(associatedData)
                    cipher.doFinal(ciphertext)
                } catch (e: Exception) {
                    throw CorruptionException("Failed to decrypt desktop secure preferences", e)
                }
            return wrapped.readFrom(ByteArrayInputStream(plaintext))
        }

        override suspend fun writeTo(t: SecurePreferences, output: OutputStream) {
            val plainOut = ByteArrayOutputStream()
            wrapped.writeTo(t, plainOut)
            val iv = ByteArray(GCM_IV_BYTES).also { random.nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(associatedData)
            val ciphertext = cipher.doFinal(plainOut.toByteArray())
            output.write(iv)
            output.write(ciphertext)
        }
    }
}
