package com.philkes.notallyx.core.common.extensions

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.philkes.notallyx.core.database.NotallyDatabase.Companion.DATABASE_NAME
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.zip.CRC32
import net.lingala.zip4j.ZipFile

const val MIME_TYPE_ZIP = "application/zip"
const val MIME_TYPE_JSON = "application/json"

class ZipVerificationException(message: String, cause: Throwable? = null) :
    RuntimeException(message, cause)

fun ZipFile.verify(databaseFile: File) {
    if (!isValidZipFile) {
        throw ZipVerificationException("ZipFile '${file}' is not a valid ZIP!")
    }
    if (isEncrypted) {
        verifyEncryptedArchive()
    } else {
        verifyCrc(databaseFile)
    }
    verifySqliteIntegrity(databaseFile)
}

private fun verifySqliteIntegrity(databaseFile: File) {
    try {
        android.database.sqlite.SQLiteDatabase.openDatabase(
                databaseFile.path,
                null,
                android.database.sqlite.SQLiteDatabase.OPEN_READONLY,
            )
            .use { db ->
                val cursor = db.rawQuery("PRAGMA integrity_check", null)
                cursor.use {
                    if (!it.moveToFirst()) {
                        throw ZipVerificationException(
                            "SQLite integrity_check returned empty result on '${databaseFile.path}'"
                        )
                    }
                    val result = it.getString(0)
                    if (!result.equals("ok", ignoreCase = true)) {
                        throw ZipVerificationException(
                            "SQLite database corrupted in '${databaseFile.path}': $result"
                        )
                    }
                }
            }
    } catch (e: ZipVerificationException) {
        throw e
    } catch (e: Throwable) {
        throw ZipVerificationException(
            "SQLite database in '${databaseFile.path}' is invalid or corrupted",
            e,
        )
    }
}

private fun ZipFile.verifyCrc(databaseFile: File) {
    val dbEntry =
        fileHeaders.find { it.fileName == DATABASE_NAME }
            ?: throw ZipVerificationException("Database file missing in ZipFile '${file}'")
    // Compare CRC
    val originalCrc = calculateCrc(File(databaseFile.path).inputStream()).value
    if (dbEntry.crc != originalCrc) {
        throw ZipVerificationException(
            "ZipFile '${file}' contains mismatched CRC for '${DATABASE_NAME}'!"
        )
    }

    for (fileHeader in fileHeaders) {
        // Directories have no CRC
        if (fileHeader.isDirectory) continue
        // Get expected CRC from ZIP metadata
        val expected = fileHeader.crc
        // Compute actual CRC by reading the uncompressed stream
        val actual =
            try {
                calculateCrc(this.getInputStream(fileHeader)).value
            } catch (e: Exception) {
                throw ZipVerificationException(
                    "ZipFile '${file}' corrupted when reading '${fileHeader.fileName}'",
                    e,
                )
            }
        if (expected != actual) {
            throw ZipVerificationException(
                "ZipFile '${file}' contains mismatched CRC for '${fileHeader.fileName}'!"
            )
        }
    }
}

private fun calculateCrc(inputStream: InputStream): CRC32 =
    CRC32().apply {
        inputStream.use { input ->
            val buffer = ByteArray(1024 * 64)
            var read: Int
            while (input.read(buffer).also { read = it } != -1) {
                update(buffer, 0, read)
            }
        }
    }

private fun ZipFile.verifyEncryptedArchive() {
    for (fh in fileHeaders) {
        if (fh.isDirectory) continue
        try {
            getInputStream(fh).use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break // fully read → MAC verified
                }
            }
        } catch (e: Exception) {
            throw ZipVerificationException(
                "ZipFile '${file}' contains corrupt encrypted files!",
                e,
            ) // wrong password or corrupted entry
        }
    }
}

fun Context.sha256Hash(uri: Uri): ByteArray? {
    return contentResolver.openInputStream(uri)?.sha256Hash()
}

fun File.sha256Hash(): ByteArray {
    return inputStream().sha256Hash()
}

fun InputStream.sha256Hash(): ByteArray {
    val digest = MessageDigest.getInstance("SHA-256")
    use { fis ->
        val buffer = ByteArray(BUFFER_SIZE / 2)
        var bytes = fis.read(buffer)
        while (bytes != -1) {
            digest.update(buffer, 0, bytes)
            bytes = fis.read(buffer)
        }
    }
    return digest.digest()
}

/**
 * Copies [source] to [target] using [ContentResolver.openTruncatingOutputStream], computes the
 * streaming SHA-256 via [DigestOutputStream], and verifies the destination via read-back with
 * bounded backoff retries. For `content://` cloud SAF providers that upload asynchronously or do
 * not allow immediate read-back, falls back to the verified streaming digest + reported size check
 * while logging the underlying read-back exception.
 */
@Throws(IOException::class)
fun Context.writeAndVerifySha256(
    source: File,
    target: Uri,
    backoffMs: LongArray = longArrayOf(0L, 250L, 750L),
    logTag: String = "ZipVerification",
) {
    val sourceHash = source.sha256Hash()
    val streamDigest = MessageDigest.getInstance("SHA-256")
    contentResolver.openTruncatingOutputStream(target).use { out ->
        val digestOut = DigestOutputStream(out, streamDigest)
        FileInputStream(source).use { input -> input.copyToLarge(digestOut) }
        digestOut.flush()
    }
    val writtenHash = streamDigest.digest()
    if (!writtenHash.contentEquals(sourceHash)) {
        throw IOException(
            "Writing '$target' failed: streaming SHA-256 mismatch while copying '${source.name}'"
        )
    }

    var lastReadBackError: Throwable? = null
    var lastReadBackHash: ByteArray? = null
    val delays = if (backoffMs.isEmpty()) longArrayOf(0L) else backoffMs
    for (delayMs in delays) {
        if (delayMs > 0L) {
            try {
                Thread.sleep(delayMs)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw IOException("Interrupted while verifying '$target'", e)
            }
        }
        val readResult = runCatching { sha256Hash(target) }
        if (readResult.isSuccess) {
            val hash = readResult.getOrNull()
            if (hash != null && hash.contentEquals(sourceHash)) {
                return
            }
            lastReadBackHash = hash
            lastReadBackError =
                if (hash == null) IOException("openInputStream returned null for '$target'")
                else null
        } else {
            lastReadBackError = readResult.exceptionOrNull()
        }
    }

    val isContentUri = target.scheme == ContentResolver.SCHEME_CONTENT
    if (isContentUri && lastReadBackHash == null && lastReadBackError != null) {
        val reportedSize = queryUriSize(target)
        if (reportedSize == null || reportedSize == source.length()) {
            runCatching {
                log(
                    logTag,
                    msg =
                        "Read-back SHA-256 unavailable for cloud/content URI '$target'; " +
                            "accepting verified streaming write (size=${source.length()})",
                    throwable = lastReadBackError,
                )
            }
            return
        }
    }

    val detail =
        when {
            lastReadBackHash != null -> "content hash mismatch against '${source.name}'"
            lastReadBackError != null ->
                "unverifiable SHA-256 (${lastReadBackError.javaClass.simpleName}: ${lastReadBackError.message})"
            else -> "unverifiable SHA-256 hash"
        }
    throw IOException("Writing '$target' failed: $detail", lastReadBackError)
}

private fun Context.queryUriSize(uri: Uri): Long? {
    return runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (idx >= 0 && cursor.moveToFirst() && !cursor.isNull(idx)) {
                cursor.getLong(idx).takeIf { it > 0L }
            } else {
                null
            }
        }
    }
        .getOrNull()
}
