---
title: Installation & Setup
description: How to download and install NotallyX on Android, Windows, macOS, and Linux.
---

# Installation & Setup

<p class="badges">
  <span class="badge badge-android">Android</span>
  <span class="badge badge-desktop">Desktop</span>
</p>

## Android

NotallyX supports **Android 7.0 (Nougat, API 24)** and above. Choose your preferred app store or install the signed APK directly from GitHub Releases:

<div class="store-badges">
  <a href="https://play.google.com/store/apps/details?id=com.philkes.notallyx" target="_blank" rel="noopener noreferrer">
    <img alt="Get it on Google Play" src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" />
  </a>
  <a href="https://f-droid.org/en/packages/com.philkes.notallyx" target="_blank" rel="noopener noreferrer">
    <img alt="Get it on F-Droid" src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" />
  </a>
  <a href="https://apt.izzysoft.de/fdroid/index/apk/com.philkes.notallyx" target="_blank" rel="noopener noreferrer">
    <img alt="Get it on IzzyOnDroid" src="https://gitlab.com/IzzyOnDroid/repo/-/raw/master/assets/IzzyOnDroid.png" />
  </a>
</div>

### Direct APK Download (GitHub)

<InstallCommand target="android-apk" />

::: info APK Signing Certificate Fingerprint
To verify a downloaded `.apk` file, check its SHA-256 certificate fingerprint:

```text
D2:14:B6:05:7B:79:F8:25:09:DD:CD:1E:35:19:65:B3:C6:EC:C4:B2:A3:89:6E:5C:DF:88:5A:70:A0:B6:1D:FD
```
:::

::: tip Beta Releases
Want to test upcoming features early? Download the latest preview from [GitHub Beta Releases](https://github.com/Crustack/NotallyX/releases/tag/beta). Beta builds install side-by-side as **NotallyX BETA** with a completely separate local data store, so your regular notes remain untouched.
:::

---

## Desktop

NotallyX Desktop ships as a self-contained native application for Windows, macOS, and Linux with its own bundled runtime — **no separate Java installation is required**.

### Windows (`x64`)

Download and run the latest `.msi` installer:

<InstallCommand target="windows-msi" />

### macOS

#### Apple Silicon (`arm64` — M1 / M2 / M3 / M4)

Download and open the `.dmg`, then drag **NotallyX** into `/Applications`:

<InstallCommand target="macos-arm64" />

#### Intel (`x64`)

<InstallCommand target="macos-x64" />

::: tip macOS First Launch Note
NotallyX is distributed without a paid Apple Developer certificate, so macOS Gatekeeper may warn you on first launch. To allow it, run:

```bash
xattr -dr com.apple.quarantine /Applications/NotallyX.app
```

Alternatively, attempt to launch NotallyX once and approve it under **System Settings → Privacy & Security → Open Anyway**.
:::

### Linux

#### Debian / Ubuntu / Linux Mint (`.deb`)

<InstallCommand target="linux-deb" />

#### Fedora / RHEL / openSUSE (`.rpm`)

<InstallCommand target="linux-rpm" />

---

## System Requirements

| Platform | Architecture | Minimum |
|---|---|---|
| **Android** | `arm64-v8a` / `armeabi-v7a` / `x86_64` | Android 7.0 (API 24) |
| **Windows** | `x64` | Windows 10 |
| **macOS** | Apple Silicon (`arm64`) or Intel (`x64`) | macOS 12 (Monterey) |
| **Linux** | `amd64` / `x86_64` | Ubuntu 20.04+, Fedora 38+, Debian, openSUSE |

## Release Artifacts

| Platform | Format | Filename / Store |
|---|---|---|
| **Android (Stores)** | Play Store / F-Droid / IzzyOnDroid | `com.philkes.notallyx` |
| **Android (Direct)** | Signed APK (`.apk`) | `NotallyX-<version>.apk` |
| **Windows (`x64`)** | MSI Installer (`.msi`) | `NotallyX-<version>-windows-x64.msi` |
| **macOS (Apple Silicon)** | Disk Image (`.dmg`) | `NotallyX-<version>-macos-arm64.dmg` |
| **macOS (Intel)** | Disk Image (`.dmg`) | `NotallyX-<version>-macos-x64.dmg` |
| **Linux (Debian / Ubuntu)** | Debian Package (`.deb`) | `NotallyX-<version>-linux-amd64.deb` |
| **Linux (Fedora / RHEL / openSUSE)** | RPM Package (`.rpm`) | `NotallyX-<version>-linux-x86_64.rpm` |

All release binaries are published on [GitHub Releases](https://github.com/Crustack/NotallyX/releases/latest). The download buttons and commands above automatically resolve to the latest published version.
