# Quickstart Validation Guide: SMB (NAS / Network Share) Synchronization Support

**Feature**: `010-smb-sync-support`

## Automated Verification Commands

### 1. Shared SMB Client, Parser, Error Mapping & Two-Device Sync Tests
```bash
./gradlew :shared:desktopTest --tests "com.philkes.notallyx.feature.sync.*" :shared:testAndroidHostTest --tests "com.philkes.notallyx.feature.sync.*"
```
Validates:
- `SmbTargetParser` (host/port, IPv6, UNC `\\fritz.box\FRITZ.NAS\NotallyX`, `smb://` shorthand, backslash normalization, path traversal rejection).
- `SmbSyncClient` (testConnection, nested `ensureCollection`, `listResources` filtering `.tmp`, conditional `get`/`put` ETags, atomic writes, delete, guest auth, error mapping for auth/missing share/permission/disk-full/offline/SMBv1).
- Two-device `SyncEngine` roundtrip over SMB (notes, checklists, labels, conflict copies, binary attachments, cross-backend interop with Local Folder layout, offline roaming & disconnect secret wipe).

### 2. Compose UI, Desktop Build & Android Screenshot Verification
```bash
./gradlew :composeApp:desktopTest --tests "com.philkes.notallyx.feature.sync.*" :composeApp:testAndroidHostTest --tests "com.philkes.notallyx.feature.sync.*" :desktopApp:verifyDesktopBuild :app:testDebugUnitTest --tests "com.philkes.notallyx.feature.sync.*" :app:verifyRoborazziDebug --tests "com.philkes.notallyx.feature.sync.SyncSettingsScreenshotTest" ktfmtFormat
```

## Manual Real-World FRITZ!NAS Test (Android + Windows 11 + Linux)
1. In your FRITZ!Box admin panel (`http://fritz.box`):
   - **Home Network → USB / Storage**: Ensure **Home Network Share (SMB)** is enabled (SMBv2/v3).
   - **System → FRITZ!Box Users**: Ensure your NAS user has read/write access to the desired USB/internal storage directory.
2. In **NotallyX** (Android, Windows 11, and Linux) → **Settings → Synchronization**:
   - Select the **SMB / NAS** chip.
   - Enter:
     - **Server host**: `fritz.box` *(or `192.168.178.1`)*
     - **Share name**: `FRITZ.NAS`
     - **Folder path**: `/NotallyX` *(or `/YourUsbDriveName/NotallyX`)*
     - **Username & Password**: your FRITZ!Box NAS user credentials
   - Tap **Test connection** → confirm **Connection successful**.
   - Tap **Save & enable** → confirm initial sync completes and notes appear across all devices.
3. Disconnect Android from Wi-Fi (or disable WireGuard VPN), edit a note, confirm clean **Offline** status, reconnect Wi-Fi/VPN, and confirm pending edits sync automatically.
