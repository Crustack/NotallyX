---
title: Desktop Architecture (Kotlin Multiplatform)
description: Engineering overview, module layout, Room 3 parity, and cross-platform Compose testing for NotallyX Desktop.
---

# Desktop Architecture (Kotlin Multiplatform)

<p class="badges">
  <span class="badge badge-desktop">Desktop</span>
</p>

NotallyX targets both **Android** and **Desktop (Linux, macOS, Windows)** using Kotlin Multiplatform and Compose Multiplatform for Desktop (JVM 17).

## Module Structure

```text
NotallyX/
├── shared/              # KMP Domain & Data Module
│   ├── commonMain/      # Domain models (BaseNote, Label), DAOs, Room migrations
│   ├── desktopMain/     # DesktopDatabaseDriverFactory, DesktopFileStorage, DesktopLogger
│   └── androidMain/     # AndroidDatabaseDriverFactory, AndroidPathProvider
├── composeApp/          # KMP Presentation & Shared UI Module
│   ├── commonMain/      # Compose Multiplatform screens, shared ViewModels, theme, dialogs
│   ├── desktopMain/     # DesktopFilePicker, DesktopShareHandler, DesktopPermissionChecker
│   ├── androidMain/     # AndroidFilePicker, AndroidShareHandler, AndroidPermissionChecker
│   └── commonTest/      # Cross-platform Compose UI tests (runComposeUiTest)
├── desktopApp/          # Desktop Application Host (singleWindowApplication, DI, packaging)
└── app/                 # Android Application Host (Biometrics, Glance widgets, alarms)
```

## Storage & Room 3 Binary Parity

Desktop uses the identical Room 3 schema and migration chain as Android, backed by `BundledSQLiteDriver` (`androidx.sqlite:sqlite-bundled`) for deterministic cross-OS behavior. On window close, `NotallyDatabase.checkpoint()` executes `PRAGMA wal_checkpoint(TRUNCATE)` on `Dispatchers.IO` to flush the WAL cleanly.

| OS | Application Data Path |
|---|---|
| **Linux** | `~/.local/share/NotallyX/NotallyDatabase` |
| **macOS** | `~/Library/Application Support/NotallyX/NotallyDatabase` |
| **Windows** | `%APPDATA%\NotallyX\NotallyDatabase` |

## Mobile Feature Decoupling

Android hardware/OS capabilities remain cleanly confined to Android targets:

- **Biometric Authentication & Secure Flag**: Omitted on Desktop.
- **System Alarms & Status-Bar Pinning**: Confined to Android (`AlarmManager` / notifications); Desktop manages and syncs reminder metadata.
- **Home Screen Widgets**: Jetpack Glance widgets reside strictly in `:app`.
- **Static Import Invariant**: Desktop and common source sets (`desktopApp/`, `shared/src/desktopMain/`, `composeApp/src/desktopMain/`, `composeApp/src/commonMain/`) maintain zero `android.*` imports.

## Developer Commands

```bash
# Run NotallyX Desktop locally
./gradlew :desktopApp:run

# Run Desktop against a local VitePress docs server
./gradlew :desktopApp:run -Dnotallyx.docs.baseUrl=http://localhost:5173

# Compile and package Desktop targets
./gradlew :shared:compileKotlinDesktop :composeApp:compileKotlinDesktop :desktopApp:assemble

# Run cross-platform & JVM test suites
./gradlew :shared:desktopTest :composeApp:desktopTest :composeApp:testAndroidHostTest :desktopApp:desktopTest

# Format Kotlin source files
./gradlew ktfmtFormat
```
