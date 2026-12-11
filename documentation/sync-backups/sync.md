---
title: Cross-Device Synchronization
description: Offline-first two-way sync between NotallyX on Android and Desktop via WebDAV or a local synced folder.
---

# Cross-Device Synchronization

<p class="badges">
  <span class="badge badge-android">Android</span>
  <span class="badge badge-desktop">Desktop</span>
</p>

NotallyX supports offline-first, two-way synchronization between **Android** and **Desktop (Windows, macOS, Linux)** using either:

- **WebDAV** — any standard WebDAV server (Nextcloud, ownCloud, Synology, Koofr, Hetzner Storage Box, or self-hosted WebDAV), with optional client-side end-to-end encryption
- **Local Folder** — any local folder synchronized by third-party tools such as **Syncthing**, **FolderSync**, **Nextcloud Desktop**, or **Dropbox**

Each device keeps its own private local SQLite database and synchronizes individual per-note records and binary attachments incrementally — avoiding SQLite file-locking or whole-database overwrite conflicts.

<ThemedScreenshot
  light="/generated/screenshots/desktop/DesktopSyncLight.png"
  dark="/generated/screenshots/desktop/DesktopSyncDark.png"
  alt="Cross-Device Synchronization Settings in NotallyX Desktop"
/>

## Setup

1. Open **Settings → Synchronization** on your first device.
2. Choose your sync target:
   - **WebDAV**: Enter your **WebDAV server URL**, **Remote folder path** (e.g., `/NotallyX`), **Username**, and **Password** (app-specific password recommended).
   - **Local Folder**: Choose any local folder synced by Syncthing, FolderSync, Nextcloud Desktop, or Dropbox.
3. Optionally enable **End-to-End Encryption** and enter a shared passphrase.
4. Tap **Test connection** to verify access and write permissions.
5. Tap **Save & enable** to complete your initial sync.
6. Repeat the same steps on your other Android or Desktop devices using the exact same folder (and encryption passphrase, if enabled). Existing notes on both devices merge safely without wiping local data.

::: warning Local-Network HTTP Servers
HTTPS is enforced by default. If you self-host WebDAV over unencrypted `http://` on a trusted LAN, NotallyX displays an explicit warning dialog requiring confirmation before connecting.
:::

## What Synchronizes

- **Text notes**: title, body, rich-text formatting (bold, italic, strikethrough, monospace, web links, and cross-device note-to-note links)
- **Task lists**: items, checked states, nested subtasks, and ordering
- **Organization & metadata**: Notes, Archived, and Deleted folders, pinned status, colors, labels (additions, renames, ordering, deletions), reminder schedules, and permanent deletions
- **Binary attachments**: images, attached files, and audio recordings (transferred only when missing on a peer device)

UI appearance preferences remain local to each device.

## Offline Editing & Conflict Copies

- Edits to **different notes** made offline on Android and Desktop merge automatically with zero conflicts.
- Concurrent edits to the **same note** on both devices preserve **both versions**: the newer edit stays as the primary note and the competing version is saved as a clearly labeled conflict copy (`<Title> (Conflict YYYY-MM-DD HH:mm)`).
- If a note is permanently deleted on one device while edited offline on another, the unsynced edit is preserved.

## Pausing & Disconnecting

- **Pause synchronization**: Toggle **Enable synchronization** off to stop all sync activity while keeping your settings saved.
- **Disconnect**: Select **Disconnect** to remove stored WebDAV credentials from the device. All local notes and labels remain intact and editable.

## Related Guides

- [Backups & Restore](/sync-backups/backups)
- [Security & Privacy](/settings/security-privacy)
