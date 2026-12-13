# Quickstart & Verification Guide: Desktop Reminder Notifications

**Feature**: `011-desktop-reminder-notifications` | **Date**: 2026-12-11

---

## 1. Automated Verification Commands

Run all Desktop and shared tests (headless-safe):

```bash
# 1. Desktop unit, scheduler, formatter, presenter, UI & DI verification tests
./gradlew :desktopApp:desktopTest

# 2. Shared & ComposeApp tests (verifies monthly nth-weekday fix & no regressions)
./gradlew :shared:desktopTest :composeApp:desktopTest :composeApp:testAndroidHostTest

# 3. Code formatting check
./gradlew ktfmtFormat ktfmtCheck

# 4. Full Desktop build verification (tests + jar + assemble)
./gradlew :desktopApp:verifyDesktopBuild

# 5. VitePress documentation build (verifies updated Reminders docs & zero broken links)
cd documentation && npm run docs:build
```

---

## 2. Manual End-to-End Desktop Smoke Test

Launch NotallyX Desktop locally:

```bash
./gradlew :desktopApp:run
```

### Scenario A — Live One-Time Reminder (US1 & US3)
1. Create a new text note titled `"Dentist Appointment"` with body `"Bring insurance card"`.
2. Open **🔔 Reminders → Add Reminder**, pick today and **+1 minute** from now, repeat **None**, and save.
3. Minimize or unfocus the NotallyX Desktop window.
4. Wait ~60 seconds.
5. **Expected**:
   - Native OS desktop notification appears within 5 seconds of the scheduled minute showing `"Dentist Appointment"` and `"Bring insurance card"`.
   - Clicking the notification (on Linux with libnotify 0.8+ / Windows Toast / or via the in-app fallback alert's **Open Note** button) focuses the NotallyX window and opens `"Dentist Appointment"`.

### Scenario B — Repeating Reminder & Lifecycle Sync (US2)
1. Create a task list titled `"Hydrate"` with unchecked items `"Drink water"` and `"Stretch"`.
2. Add a custom repeating reminder: **Every 1 minute**.
3. Wait for two consecutive notifications (~2 minutes) — verify both fire cleanly without duplicates.
4. Edit the reminder to 10 minutes later — verify the 1-minute notifications stop immediately.
5. Archive or delete the note — verify no notification fires when the edited time arrives.
6. Restore the note (if reminder is still upcoming) — verify the reminder fires at the scheduled time.

### Scenario C — Missed-Reminder Catch-Up & Clean Exit (US4)
1. Create Note 1 with a reminder set **+1 minute** from now, and Note 2 with a reminder set **+10 minutes** from now.
2. Close the NotallyX Desktop window.
3. **Expected**: Process exits cleanly within 2 seconds; no system-tray icon or lingering Java process remains (`pgrep -af notallyx` returns nothing).
4. Wait ~90 seconds so Note 1's reminder elapses while closed.
5. Relaunch `./gradlew :desktopApp:run`.
6. **Expected**:
   - Note 1's missed reminder surfaces once on launch.
   - Note 2's upcoming reminder remains scheduled and fires at +10 minutes.
7. Close and relaunch a second time — verify Note 1's already-surfaced reminder does **NOT** fire again.

### Scenario D — In-App Fallback & No "Pin to Status Bar" (US1, US5)
1. Run in an environment without `notify-send` (or with `DISPLAY` / notification daemon disabled) — verify NotallyX renders the Material 3 in-app reminder alert overlay with **Open Note** and **Dismiss** buttons without crashing.
2. Open any note or checklist editor and inspect the top bar, bottom bar, and `⋮` overflow menu — verify **Reminders** is present and **Pin to status bar** is absent.
