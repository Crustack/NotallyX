---
title: Backups & Restore
description: Create manual or automatic AES-256 encrypted ZIP backups and restore notes across devices.
---

# Backups & Restore

<p class="badges">
  <span class="badge badge-android">Android</span>
  <span class="badge badge-desktop">Desktop</span>
</p>

NotallyX provides manual and automated backup tools to safeguard your notes, labels, and attachments in portable `.zip` archives.

## Manual Backup & Restore

### Exporting a Backup

1. Open **Settings → Backup**.
2. Select **Export backup**.
3. Choose a destination folder and filename, then save.

### Restoring from a Backup

1. Open **Settings → Backup**.
2. Select **Import backup** and pick your `.zip` backup file.
3. If the archive is password-protected, enter your encryption password when prompted.
4. Confirm to restore.

::: tip Non-Destructive Restore
Importing a backup merges restored notes and labels with your existing collection — it does **not** delete your current notes.
:::

## Backup Password Encryption

Protect exported backup archives with **AES-256 encryption**:

1. Open **Settings → Security → Backup password**.
2. Set and confirm your encryption password.
3. All subsequent backups will be encrypted automatically; you will be prompted for this password when restoring.

## Auto-Backup

Configure automatic local backups under **Settings → Auto Backups**:

1. Select **Backups Folder** and pick a target directory.
2. Enable **Backup on exit Note automatically** to update your backup whenever a modified note is closed.
3. Enable **Periodic Backups** to run scheduled backups at your chosen day interval, and configure **Max Backups** to automatically prune older archives.

## Using Cloud Storage / WebDAV {#using-cloud-storage-webdav}

You can store backup archives in cloud storage or synchronize them with external tools:

- **Synced Folder**: Point NotallyX's backup folder at a directory synced by **Syncthing**, **FolderSync**, **Nextcloud**, or similar tools.
- **Live Two-Way Sync**: If you want seamless real-time sync between Android and Desktop instead of whole-database backup files, use built-in [Cross-Device Synchronization](/sync-backups/sync).

::: info Android Only — SAF WebDAV Mounts & Periodic WorkManager
On **Android**, periodic background backups are scheduled via WorkManager, and you can mount a WebDAV server directly into Android's Storage Access Framework (SAF) using apps like [DAVx⁵](https://f-droid.org/en/packages/at.bitfire.davdroid/) or [RS File Explorer](https://play.google.com/store/search?q=rs+file+explorer&c=apps&hl=en):

1. In **DAVx⁵**, open **Menu → WebDAV mounts → +** and enter your server URL, display name, username, and password.
2. In NotallyX **Settings → Auto Backups → Backups Folder**, pick your WebDAV mount from the Android folder picker.
:::

<ThemedScreenshot
  light="/img/webdav.png"
  alt="Selecting a WebDAV mount in the Android file picker"
  variant="phone"
/>

## Related Guides

- [Cross-Device Synchronization](/sync-backups/sync)
- [Import from Other Apps](/quickstart/import-other-apps)
- [Security & Privacy](/settings/security-privacy)
