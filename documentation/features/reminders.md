---
title: Reminders
description: Schedule one-time or recurring reminders with native notifications on Android and Desktop, or pin notes to the Android status bar.
---

# Reminders

<p class="badges">
  <span class="badge badge-android">Android</span>
  <span class="badge badge-desktop">Desktop</span>
</p>

Attach one-time or recurring reminders to important notes and task lists so nothing slips through the cracks.

<ThemedScreenshot
  light="/generated/screenshots/android/07_Reminders.png"
  alt="Reminders in NotallyX"
  variant="phone"
/>

## Adding a Reminder to a Note

1. Open a note or list and select the **🔔** icon (or **⋮ → Reminders**).
2. Pick a **date and time**.
3. Optionally configure a **repeat interval** (minutes, hours, days, weeks, months including nth-weekday monthly schedules, or years).
4. Click **Save**.

## Reminders Overview

To inspect all notes with configured reminders in one place:

1. Open the navigation drawer and select **Reminders**.
2. Filter between **Upcoming**, **Elapsed**, or **All** reminders.
3. Select any note to open and update its reminder schedule.

## Native Desktop Notifications

<p class="badges">
  <span class="badge badge-desktop">Desktop</span>
</p>

NotallyX Desktop delivers native OS notifications on **Linux** (`notify-send`), **macOS** (Notification Center), and **Windows** (Windows Toast notifications) whenever a reminder becomes due while the app is open — including when the window is minimized or unfocused.

- **Click to open**: Activating a desktop notification (where supported by your OS) or the built-in in-app fallback alert brings NotallyX to the front and opens the associated note or checklist.
- **In-app fallback**: On minimal desktop environments without an active notification daemon, NotallyX falls back gracefully to an interactive Material 3 reminder banner inside the window.
- **Missed-reminder catch-up**: Closing NotallyX Desktop exits cleanly with no background tray daemon. On next launch, upcoming reminders are restored automatically and any unnotified reminders missed while the app was closed are surfaced concisely once (grouped into a summary if more than 3 were missed, and collapsing multiple missed repeating intervals into a single alert).
- **Live sync reconciliation**: Reminder changes synced from Android via [Cross-Device Sync](/sync-backups/sync) update your active Desktop notification schedule immediately without restarting.

## Pin Note to Status Bar

<p class="badges">
  <span class="badge badge-android">Android</span>
</p>

Keep an urgent note pinned as a persistent notification:

1. Inside a note, tap the **Pin to Status Bar** icon (or **⋮ → Pin to Status Bar**).
2. A persistent 📌 notification stays visible in your status bar until dismissed or unpinned.

::: info Android Only
**Pin Note to Status Bar** and background `AlarmManager` delivery while the app is completely closed are available on **Android** only. On **Desktop**, native notifications fire while NotallyX is running (including minimized) and missed reminders are caught up automatically when you reopen the app.
:::

## Related Guides

- [Cross-Device Synchronization](/sync-backups/sync)
- [Labels & Organization](/features/labels)
