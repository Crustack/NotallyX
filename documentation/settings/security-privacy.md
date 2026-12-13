---
title: Security & Privacy
description: Protect your notes with offline-first local storage, AES-256 backup encryption, and Android biometric/PIN locking.
---

# Security & Privacy

<p class="badges">
  <span class="badge badge-android">Android</span>
  <span class="badge badge-desktop">Desktop</span>
</p>

NotallyX is built **privacy-first and offline-first**: zero analytics, zero telemetry, zero ads, and no cloud account required.

<ThemedScreenshot
  light="/generated/screenshots/android/09_FingerprintLock.png"
  alt="Biometric lock and security settings in NotallyX"
  variant="phone"
/>

## App Lock (Biometric / PIN)

::: info Android Only
**Biometric / PIN App Lock** and **Secure Flag** are available on **Android** only. On Desktop, rely on your operating system's user account login and full-disk encryption (FileVault, BitLocker, LUKS).
:::

Require fingerprint, face unlock, or device PIN whenever opening NotallyX on Android:

1. Open **Settings → Security**.
2. Tap **Lock app with device biometric or PIN**.
3. If your device has no screen lock configured yet, Android will prompt you to set one up first.

::: info Database Encryption Sunset
To ensure reliable cross-platform database compatibility (Room 3 + bundled SQLite across Android and Desktop) and prevent keystore-related data loss, experimental SQLCipher on-disk database encryption has been sunset. Any previously encrypted database is automatically and non-destructively decrypted to standard SQLite on startup while keeping Biometric / PIN app lock active. For encrypted archives or synced payloads, use **Backup Password Encryption** (AES-256 ZIP) or **Sync End-to-End Encryption**.
:::

## Secure Flag (Hide Screen Content)

Prevent screenshots, screen recordings, and app-switcher content previews on Android:

1. Open **Settings → Security**.
2. Enable **Disallow screenshots**.

## Backup & Sync Encryption

- **Backup Password**: Set a password under **Settings → Security → Backup password** to encrypt exported `.zip` backups with **AES-256**.
- **Sync End-to-End Encryption**: Optionally enable client-side encryption with a passphrase under **Settings → Synchronization** so remote WebDAV or synced folders never store plaintext notes.

## Data Storage & Privacy

All notes stay strictly local on your device unless you explicitly configure [Cross-Device Synchronization](/sync-backups/sync) or export a backup.

::: tip Desktop Storage Paths
On Desktop, NotallyX stores its local database and attachments in standard per-user OS directories:
- **Linux**: `~/.local/share/NotallyX/`
- **macOS**: `~/Library/Application Support/NotallyX/`
- **Windows**: `%APPDATA%\NotallyX\`
:::

### Android Permissions (Minimal & Optional)

- **Biometric**: Optional — only when App Lock is enabled.
- **Microphone**: Optional — only when recording audio notes.
- **Alarms & Notifications**: Optional — only for scheduled reminders and backup/status-bar notifications.

For full legal details, see the [Privacy Policy](https://github.com/Crustack/NotallyX/blob/main/Privacy-Policy.md).

## Related Guides

- [Backups & Restore](/sync-backups/backups)
- [Cross-Device Synchronization](/sync-backups/sync)
- [Application Settings](/settings/settings)
