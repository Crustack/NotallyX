# Quickstart Validation Guide: Cross-Device WebDAV Synchronization

**Feature**: `008-cross-device-webdav-sync`
**Date**: 2026-12-10
**References**: [spec.md](./spec.md) | [data-model.md](./data-model.md) | [webdav-protocol.md](./contracts/webdav-protocol.md) | [sync-engine-api.md](./contracts/sync-engine-api.md)

---

## 1. Prerequisites

- JDK 17+ and Android SDK (per repo setup)
- Gradle wrapper (`./gradlew`)
- Optional for live end-to-end manual testing: any WebDAV server — e.g. a local `wsgidav` container or Nextcloud instance:
  ```bash
  # Example ephemeral local WebDAV server (Linux/Windows/macOS via Docker)
  docker run --rm -p 8080:80 \
    -e AUTH_TYPE=Basic \
    -e USERNAME=notallyx \
    -e PASSWORD=secret \
    bytemark/webdav
  ```
  (Use `http://10.0.2.2:8080/` from an Android Emulator and `http://localhost:8080/` from Desktop, confirming the insecure HTTP LAN warning in Sync Settings.)

---

## 2. Automated Verification Commands

### 2.1 Database Schema Export & Migration Tests (v11 → v12)
```bash
./gradlew :shared:kspAndroidHostTestKotlin :shared:kspDesktopKotlin
./gradlew :shared:desktopTest :shared:testAndroidHostTest
```
**Expected**:
- Schema export generated at `shared/schemas/com.philkes.notallyx.core.database.NotallyDatabase/12.json`.
- `NotallyDatabaseMigrationsCommonTest` verifies non-destructive upgrade from v11 → v12 preserving all `BaseNote` and `Label` rows.
- `SyncEngineTest`, `SyncCryptoTest`, `ConflictResolutionTest`, `NoteLinkRemapTest`, and `OkHttpWebDavClientTest` (against `MockWebServer`) all pass identically on Desktop JVM and Android Host JVM.

### 2.2 Cross-Platform Compose UI Tests (Android Host + Desktop JVM)
```bash
./gradlew :composeApp:desktopTest :composeApp:testAndroidHostTest
```
**Expected**:
- `SyncSettingsScreenTest` verifies connection form validation, insecure HTTP confirmation dialog, E2EE passphrase toggle/mismatch dialog, sync status rendering, and disconnect confirmation on both Desktop JVM and Android Robolectric.

### 2.3 Desktop Packaging & Android Unit + Screenshot Gates
```bash
./gradlew :desktopApp:verifyDesktopBuild
./gradlew :app:testDebugUnitTest
./gradlew ktfmtFormat
```
**Expected**:
- Zero `android.*` imports in desktop source sets.
- All unit, Robolectric, and formatting gates pass with zero errors.

---

## 3. Manual End-to-End Validation Scenarios (Android + Desktop)

### Scenario A — Initial Sync & Zero-Loss Merge (US1)
1. Create Note A (formatted text) on Android and Note B (checklist) on Desktop while sync is disabled.
2. Verify zero network requests appear in the WebDAV server log before enabling sync (SC-007).
3. Open **Settings → Synchronization** on Android, enter server URL, folder `/NotallyX`, username, password, optionally enable E2EE with passphrase `"test-passphrase"`, tap **Test Connection** → verify green success feedback, then **Save & Enable**.
4. Open **Settings → Synchronization** on Desktop (`./gradlew :desktopApp:run`), enter the same WebDAV server, folder, credentials (and matching passphrase if E2EE was enabled), test connection, and save.
5. **Verify**: Desktop displays both Note A and Note B; trigger/wait for Android sync → Android displays both Note A and Note B.

### Scenario B — Ongoing Edits, Note Links, Labels & Permanent Deletions (US2)
1. On Android, create Note C linking to Note A, assign a new label `"Work"`, pin it, and add a reminder; wait for auto-sync (~5s).
2. On Desktop, verify Note C appears with `"Work"`, pinned state, and clickable link to Note A. Edit Note C's text on Desktop and sync back to Android → verify Android retains Note C's reminder and any existing attachment references intact (FR-006).
3. Move Note B to Deleted on Desktop, then Delete Forever; sync both devices → verify Note B is permanently removed on Android and does not resurrect on subsequent syncs.

### Scenario C — Offline Edits & Conflict Copy (US4)
1. Stop the WebDAV server (or disconnect both devices from network).
2. Edit Note A on Android (append `"from phone"`) and edit Note A on Desktop (append `"from pc"`). Edit Note C only on Desktop.
3. Reconnect both devices and trigger sync on Android, then Desktop, then Android.
4. **Verify**:
   - Note C updates cleanly with no conflict.
   - Note A has the newer edit as the primary note AND a clearly labeled conflict copy containing the competing edit — zero text lost on either device, and sync status displays the conflict copy notice.

### Scenario D — Passphrase Mismatch & Safe Disconnect (US5)
1. On a fresh Desktop data directory, connect to an E2EE-enabled WebDAV folder with the **wrong** passphrase.
2. **Verify**: Sync halts cleanly with an "Incorrect sync passphrase" error without overwriting remote files; entering the right passphrase resumes and downloads all notes.
3. Tap **Disconnect** on Desktop → verify all local notes remain intact and editable, credentials are cleared, and subsequent local edits produce zero WebDAV traffic.
