---
title: Application Settings
description: Customize appearance, sorting behavior, content density, sync, backups, security, and settings import/export.
---

# Application Settings

<p class="badges">
  <span class="badge badge-android">Android</span>
  <span class="badge badge-desktop">Desktop</span>
</p>

Tailor NotallyX's appearance, note density, editor defaults, and data management under **Settings**.

<div class="screenshot-row">
  <ThemedScreenshot
    light="/generated/screenshots/android/08_DarkMode.png"
    alt="Dark mode and appearance customization in NotallyX"
    variant="phone"
  />
  <ThemedScreenshot
    light="/generated/screenshots/android/06_Widgets.png"
    alt="NotallyX Home Screen Widgets on Android"
    variant="phone"
  />
</div>

## Appearance

- **View**: Switch between **List** and **Grid** layouts.
- **Theme**: Choose **Follow System**, **Light**, **Dark**, or **Super Dark (AMOLED)**, plus optional dynamic system colors.
- **Date & Time Formats**: Configure formats independently for the Overview and Note Editor.
- **Text Size**: Adjust font size separately for the Note Editor and Overview list.
- **Always Show Search Bar**: Keep the search bar expanded in the top app bar.

## Behavior

- **Notes Sort Order**: Sort by Creation Date, Modification Date, Title, or Color (ascending or descending).
- **Sort List Items**: Control whether checked task items automatically move to the bottom.
- **Start View**: Pick which screen or label opens at launch (`Notes`, `Unlabeled`, or any specific label).
- **Default List-Note View Mode**: Open task lists in **Edit**, **Read Only**, or **Last Used** mode.
- **Auto Save Note**: Automatically save after a configurable idle delay.
- **Auto Remove Deleted Notes**: Automatically purge notes from the Deleted folder (Bin) after a chosen number of days.

## Content Density

Control how much preview information each note card displays:

- **Max Title Lines**, **Max Lines** (body text), and **Max Items** (task lists).
- **Max Labels in Navigation**: Limit visible labels in the drawer before collapsing under "Show more".
- **Hide Labels / Images in Overview**: Keep overview cards minimal.

## Synchronization, Backups & Security

- **Synchronization**: Configure [Cross-Device Sync (WebDAV & Local Folder)](/sync-backups/sync). Legacy "Store data in public folder" installations on Android are automatically and non-destructively migrated back to private internal storage on startup.
- **Backups & Auto-Backups**: Configure manual export/import, automatic backups, and third-party app imports. See [Backups & Restore](/sync-backups/backups) and [Import from Other Apps](/quickstart/import-other-apps).
- **Security**: Configure backup encryption and Android device lock options. See [Security & Privacy](/settings/security-privacy).

::: info Android Only
**Home Screen Widgets**, **Biometric / PIN App Lock**, and **Secure Flag (Disallow Screenshots)** are available on **Android** only. To add a widget on Android, long-press your home screen → **Widgets** → **NotallyX**, then pick a note or list to display.
:::

## Exporting, Importing & Resetting Settings

Under **Settings → Settings**:

- **Export settings**: Save your preferences to a JSON file (sensitive encrypted values such as backup passwords are excluded).
- **Import settings**: Apply an exported configuration on another device.
- **Reset settings**: Restore default preferences without deleting notes.
- **Clear Data**: Permanently wipe all local notes and data.

## About

Access **Send Feedback** (bug reports / feature requests), **Rate**, **Donate**, **View Logs / Crash Logs**, **Documentation**, **Source Code**, and the installed app version.
