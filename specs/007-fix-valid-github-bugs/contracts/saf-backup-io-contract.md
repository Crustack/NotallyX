# Contract: Android SAF Backup I/O, Verification, Cancellation & Cache Cleanup

**Issues**: `#1190`, `#1181`, `#1189`, `#1179`, `#1172`, `#1171`, `#1154`, `#1162` (`FR-001`–`FR-008`)

---

## 1. Truncating SAF Output Stream Helper

**Location**: `shared/src/androidMain/kotlin/com/philkes/notallyx/core/common/extensions/AndroidExtensions.kt` (or `IOExtensions.kt`)

```kotlin
@Throws(IOException::class)
fun ContentResolver.openTruncatingOutputStream(uri: Uri): OutputStream
```

### Contract
1. Attempts `openOutputStream(uri, "wt")` first.
2. If the `DocumentProvider` throws `IllegalArgumentException` or `UnsupportedOperationException` for `"wt"`, falls back to `openOutputStream(uri, "w")`.
3. If the resulting `OutputStream` is `null`, throws `IOException("Could not open output stream for '$uri'")`.
4. When opened via fallback `"w"`, attempts `(stream as? FileOutputStream)?.channel?.truncate(0)` wrapped in `try { ... } catch (e: IOException)` that ignores non-seekable FD errors (`ESPIPE` / `"Illegal seek"` / `"Invalid argument"`), while rethrowing unrelated I/O errors.
5. **Required call sites**:
   - `ExportExtensions.kt` (`exportAsZip`)
   - `AutoBackupExtensions.kt` (`writeFileVerified`)
   - `DatabaseBackupExtensions.kt` (`exportRawDatabase`)
   - `AndroidPdfExporter.kt` / `NoteExportExtensions.kt` (PDF copy)

---

## 2. Verified Backup Write & Cloud Read-Back Resilience

**Locations**: `ExportExtensions.kt`, `AutoBackupExtensions.kt#writeFileVerified`

### Contract
1. Compute SHA-256 of bytes written on the fly using `DigestOutputStream` (confirming `writtenDigest.contentEquals(expectedDigest)`).
2. Close and flush the output stream cleanly before verification.
3. Attempt read-back verification (`sha256Hash(target)`) up to 3 attempts with short backoff (`0ms`, `250ms`, `750ms`):
   - Capture the exact `Throwable` via `runCatching` (never `.getOrNull()` silently).
   - If read-back hash matches `expectedDigest` → **success**.
   - If read-back returns a different hash after retries on a local `file://` URI → **throw `IOException`** with expected vs actual hashes.
   - If read-back throws a provider/cloud `IOException` / `FileNotFoundException` on a `content://` URI while `writtenDigest` matched `expectedDigest` and reported `OpenableColumns.SIZE` (when non-null and > 0) matches `source.length()` → log a warning with the read-back exception and treat write as succeeded.
   - Otherwise throw `IOException` with the preserved cause attached.

---

## 3. Coroutine Cancellation & Cloud Download Failure Handling

**Locations**: `AutoBackupExtensions.kt` (`createBackup`, `autoBackupOnSave`, `requireBackupFolder`), `AutoBackupWorker.kt`

### Contract
1. **Cancellation**: Every `try/catch` block in `createBackup`, `autoBackupOnSave`, and `requireBackupFolder` MUST have:
   ```kotlin
   } catch (e: CancellationException) {
       cleanupPartialArtifacts()
       throw e
   } catch (e: Exception) {
       ...
   }
   ```
   - `tryPostErrorNotification(e)` MUST NEVER be invoked for `CancellationException`.
2. **Cloud download failure on existing auto-backup read (`#1154`)**:
   - In `autoBackupOnSave`, catching `FileNotFoundException` / `IOException` when reading the previous `NotallyX_AutoBackup.zip` falls back to generating a fresh full backup archive and writing it via `replaceFileSafely` (using `"wt"`).
   - If writing to the cloud provider also fails due to offline/transient provider `FileNotFoundException` / `IOException`, log clearly and report a transient/provider failure message without encouraging a false bug report.

---

## 4. Cache Cleanup & Backup-on-Save Coalescing

**Locations**: `CacheCleanupManager.kt`, `NotallyXApplication.kt`, `AutoBackupExtensions.kt`, `ImportExtensions.kt`

### Contract
1. **Startup Sweep (`CacheCleanupManager.sweepOrphanedCache(cacheDir)`)**:
   - Runs asynchronously on `Dispatchers.IO` during app startup, acquiring `autoBackupOnSaveMutex` and `createBackupMutex` before deleting matching orphaned entries (`auto_backup_*`, `export*.tmp`, `NotallyDatabase*`, `previous*.zip`, `copy*.zip`, `import_*`, `backup/`, `exported/`).
   - Never deletes `audio_records/Temp.m4a` while an audio recording session is active.
2. **In-Place Incremental Staging**: `autoBackupOnSave` updates `previousDir` directly instead of calling `previousDir.copyRecursively(newDir)`.
3. **Coalesced Backup-on-Save**: `performCheckBackupOnSave()` enqueues a unique WorkManager `OneTimeWorkRequest` (`AutoBackupOnSaveWorker`, unique work name `"AutoBackupOnSave"`, `ExistingWorkPolicy.REPLACE`) with a brief coalescing delay so rapid note exits collapse into a single durable background job.
4. **Guaranteed `finally` cleanup**: `ImportExtensions.kt` clears `databaseFolder` inside `finally`.
