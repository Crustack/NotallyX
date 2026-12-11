---
title: Frequently Asked Questions
description: Common questions about NotallyX on Android and Desktop, privacy, sync, backups, and troubleshooting.
---

# Frequently Asked Questions

Didn't find your answer here? Search [GitHub Issues](https://github.com/Crustack/NotallyX/issues) or open a new issue.

## General

### What is NotallyX?
NotallyX is a minimalistic, open-source note-taking app for **Android** and **Desktop (Windows, macOS, Linux)**. It extends the original Notally project with rich text formatting, nested subtasks, reminders, encrypted backups, cross-device sync, and desktop support.

### Is NotallyX free?
Yes — completely free and open-source under GPL-3.0, with no ads, subscriptions, or in-app purchases. If you would like to support development, donations via [Ko-fi](https://ko-fi.com/crustack) are greatly appreciated.

### What devices are supported?
- **Android**: Android 7.0 (Nougat, API 24) and above.
- **Desktop**: Windows 10+ (`x64`), macOS 12+ (Apple Silicon & Intel), and Linux (`amd64` / `x86_64`).

See [Installation & Setup](/quickstart/installation) for download links and packages.

## Data, Privacy & Sync

### Where are my notes stored? Does NotallyX collect any data?
Your notes are stored locally on your device. NotallyX collects **zero** personal data, analytics, or telemetry. See [Security & Privacy](/settings/security-privacy) and the [Privacy Policy](https://github.com/Crustack/NotallyX/blob/main/Privacy-Policy.md).

### Can I sync notes across Android and Desktop?
Yes! Built-in offline-first two-way sync works over any standard **WebDAV** server or **Local Folder** (Syncthing, FolderSync, Nextcloud) with optional client-side end-to-end encryption. See [Cross-Device Synchronization](/sync-backups/sync).

### What happens if I uninstall NotallyX, or want to move to a new device?
Uninstalling the Android app deletes its private local database. Create a backup first (**Settings → Backup → Export backup**) or enable [Cross-Device Sync](/sync-backups/sync), then restore on your new device via **Import backup** (and optionally **Export / Import settings**).

## Features & Usage

### Can I recover deleted notes?
Deleted notes move to the **Deleted** folder (Bin) first and can be restored until permanently deleted (manually or via **Auto Remove Deleted Notes**). Permanently deleted notes can only be recovered from a backup.

### Why are checked list items moving to the bottom?
Auto-sorting checked items is enabled by default. Change or disable it under **Settings → Behavior → Sort List Items**.

### Can I use NotallyX as a password manager?
Even with Android App Lock enabled, NotallyX is not designed as a dedicated password manager — we recommend using a purpose-built password manager for credentials.

### Can I change the font in notes?
NotallyX uses your system font. You can customize font sizes independently for the Note Editor and Overview under **Settings → Appearance → Text Size**.

## Troubleshooting & Beta Releases

### The app crashed — how do I report a bug?
If NotallyX shows the crash screen, tap **Report bug with crash log**. Otherwise, open **Settings → About → Send Feedback → Report Bug** (which pre-fills useful diagnostics and logs) or open a [GitHub Issue](https://github.com/Crustack/NotallyX/issues/new/choose).

### My notes disappeared — where should I check?
1. Restart the app.
2. Check whether the navigation drawer is filtered to a specific label, **Archived**, or **Deleted**.
3. Use **Search** to locate the note.
4. Restore from a recent backup if needed.

### How can I try Beta releases?
Download the latest beta build from [GitHub Beta Releases](https://github.com/Crustack/NotallyX/releases/tag/beta). It installs side-by-side as **NotallyX BETA** with a completely separate data store and will not touch your regular NotallyX notes.
