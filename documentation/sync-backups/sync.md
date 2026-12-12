---
title: Cross-Device Synchronization
description: Offline-first two-way sync between NotallyX on Android and Desktop via WebDAV, SMB / NAS, or a local synced folder.
---

# Cross-Device Synchronization

<p class="badges">
  <span class="badge badge-android">Android</span>
  <span class="badge badge-desktop">Desktop</span>
</p>

NotallyX supports offline-first, two-way synchronization between **Android** and **Desktop (Windows, macOS, Linux)** using any of three backends:

- **WebDAV / Nextcloud** — any standard WebDAV server (Nextcloud, ownCloud, Synology, Koofr, Hetzner Storage Box, or self-hosted WebDAV)
- **SMB / NAS** — direct SMBv2/SMBv3 connection to home routers and network shares such as **FRITZ!Box (FRITZ!NAS)**, **Synology**, **QNAP**, **Windows**, or **Linux Samba** shares (no third-party sync app or OS drive mount required)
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
   - **WebDAV / Nextcloud**: Enter your **WebDAV server URL**, **Remote folder path** (e.g., `/NotallyX`), **Username**, and **Password** (app-specific password recommended).
   - **SMB / NAS**: Enter your **Server host or IP** (e.g., `fritz.box` or `192.168.178.1`, optionally with `:port`), **Share name** (e.g., `FRITZ.NAS`), **Remote folder path** (e.g., `/NotallyX` or `/USB-Stick/NotallyX`), **Username** (leave blank for guest shares), **Password**, and optional **Domain / Workgroup**. You can also paste a Windows UNC path (`\\fritz.box\FRITZ.NAS\NotallyX`) or `smb://` URI into the host field to auto-fill all three fields.
   - **Local Folder**: Choose any local folder synced by Syncthing, FolderSync, Nextcloud Desktop, or Dropbox.
3. Tap **Test connection** to verify access and write permissions.
4. Tap **Save & enable** to complete your initial sync.
5. Repeat the same steps on your other Android or Desktop devices using the exact same folder. Existing notes on both devices merge safely without wiping local data.

### FRITZ!Box (FRITZ!NAS) & Remote Access via VPN

- Enable **SMB** in your FRITZ!Box UI under **Home Network → Storage (NAS)** and create a FRITZ!Box user with **Access to NAS contents** enabled.
- Use `fritz.box` (or your router IP such as `192.168.178.1`), share name `FRITZ.NAS`, and folder path `/NotallyX` (or a folder on your attached USB drive).
- Only **SMBv2 and SMBv3** are supported; legacy SMBv1 is rejected for security.
- When you leave your home Wi-Fi, NotallyX remains fully usable offline and shows **Offline** status until you reconnect to home Wi-Fi or turn on your **FRITZ!Box WireGuard VPN** to sync securely from anywhere.

::: tip Cross-Backend Compatibility
All three backends use the exact same folder layout (`manifest.json`, `labels.json`, `notes/`, `attachments/`). For example, you can connect Android via **SMB / NAS** and Windows 11 via either **SMB / NAS** or a mapped **Local Folder** pointing to the exact same NAS directory.
:::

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
- **Disconnect**: Select **Disconnect** to remove stored sync credentials (WebDAV or SMB) from the device. All local notes and labels remain intact and editable.

## Related Guides

- [Backups & Restore](/sync-backups/backups)
- [Security & Privacy](/settings/security-privacy)
