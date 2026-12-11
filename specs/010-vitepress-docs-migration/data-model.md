# Phase 1 Data Model: Documentation Site Migration & Contextual In-App Help

**Feature**: `010-vitepress-docs-migration`  
**Date**: 2026-12-11

---

## 1. Documentation Content Model (VitePress Site)

### `DocumentationPage`
Represents a single Markdown page in `documentation/`.

| Field | Type | Required | Constraints / Notes |
|---|---|---|---|
| `routePath` | `String` | Yes | Clean URL path without `.html` (e.g., `/sync-backups/sync`) |
| `title` | `String` | Yes | YAML frontmatter `title` & H1 heading |
| `description` | `String` | Yes | YAML frontmatter `description` for SEO & search snippets |
| `navGroup` | `NavGroup` | Yes | One of `Quickstart`, `Features`, `Sync & Backups`, `Settings` |
| `platforms` | `Set<Platform>` | Feature pages | Subset of `{ANDROID, DESKTOP}`; rendered as top-of-page badges |
| `differenceCallouts` | `List<PlatformCallout>` | No | Included ONLY where Android and Desktop behavior diverges |
| `screenshots` | `List<ScreenshotRef>` | No | Theme-adaptive screenshot components (`phone` or `desktop` variant) |

### `Platform` (Enum)
- `ANDROID` — Displayed with `.badge.badge-android` ("Android")
- `DESKTOP` — Displayed with `.badge.badge-desktop` ("Desktop")

### `PlatformCallout`
- `kind`: `info` | `tip` | `warning` (VitePress custom container)
- `scopeLabel`: e.g., `Android Only`, `Desktop`, `Platform Difference`
- `body`: Concise description of the platform divergence at the exact relevant section.

---

## 2. Dynamic Release & Smart Download Model (VitePress Client)

### `ReleaseAssetInfo`
| Field | Type | Description |
|---|---|---|
| `name` | `String` | Exact filename (e.g., `NotallyX-7.11.4-windows-x64.msi`) |
| `url` | `String` | Direct GitHub release download URL |

### `ReleaseAssets`
Resolved dynamically via GitHub Releases API (`https://api.github.com/repos/Crustack/NotallyX/releases/latest`, 15-min `sessionStorage` cache) with static fallback derived from `gradle.properties` (`app.versionName`).

| Field | Type | Asset Suffix Pattern |
|---|---|---|
| `tagName` | `String` | e.g., `v7.11.4` |
| `version` | `String` | e.g., `7.11.4` |
| `releaseUrl` | `String` | `https://github.com/Crustack/NotallyX/releases/latest` (or resolved `html_url`) |
| `resolvedFromApi` | `Boolean` | `true` when GitHub API succeeded; `false` on build-time fallback |
| `androidApk` | `ReleaseAssetInfo` | `.apk` (`NotallyX-<version>.apk`) |
| `windowsMsi` | `ReleaseAssetInfo` | `-windows-x64.msi` / `.msi` |
| `macosArm64Dmg` | `ReleaseAssetInfo` | `-macos-arm64.dmg` |
| `macosX64Dmg` | `ReleaseAssetInfo` | `-macos-x64.dmg` |
| `linuxDeb` | `ReleaseAssetInfo` | `-linux-amd64.deb` / `.deb` |
| `linuxRpm` | `ReleaseAssetInfo` | `-linux-x86_64.rpm` / `.rpm` |

### `DetectedPlatform` & Primary Button State Machine
| Detected Platform | Detection Rule | Primary Button Action | Recommended Dropdown Option(s) |
|---|---|---|---|
| `android` | UA matches `/android/i` | Direct external link to Google Play Store (`https://play.google.com/store/apps/details?id=com.philkes.notallyx`) | Google Play Store (Recommended), followed by F-Droid, IzzyOnDroid, GitHub APK, then Desktop options |
| `windows` | Platform/UA matches `win` (not mobile) | Direct download of `windowsMsi` (or fallback to Releases page if API unresolved) | Windows `.msi` (Recommended), followed by macOS, Linux, Android |
| `macos` | Platform/UA matches `mac` (not mobile) | Opens dropdown menu (`arm64` Apple Silicon vs `x64` Intel) | macOS Apple Silicon `.dmg` & Intel `.dmg` (Recommended), followed by Windows, Linux, Android |
| `linux` | Platform/UA matches `linux`/`x11` (not Android) | Opens dropdown menu (`.deb` vs `.rpm`) | Linux `.deb` and/or `.rpm` (distro-hinted Recommended), followed by Windows, macOS, Android |
| `other` | iOS / unrecognized / SSR | Navigates to `/quickstart/installation` | All Android & Desktop options (none forced as Recommended) |

---

## 3. Automated Screenshot Asset Model

### `ScreenshotAsset`
| Field | Type | Description |
|---|---|---|
| `sourcePipeline` | `ANDROID_PREVIEW_TEST` \| `DESKTOP_COMPOSE_RENDER` | Origin task |
| `variant` | `phone` \| `desktop` | Controls `ThemedScreenshot` container framing (`maxWidth`) |
| `lightPath` | `String` | Public URL under `/generated/screenshots/{android\|desktop}/...` |
| `darkPath` | `String?` | Optional dark-theme counterpart (falls back to `lightPath` if omitted) |
| `alt` | `String` | Accessible alt text & lightbox header caption |

---

## 4. In-App Contextual Help Model (Shared KMP `:composeApp`)

### `DocsLinks` (Singleton Object — `commonMain`)
Centralized URL registry with zero `android.*` dependencies.

| Property | Relative Path | Production URL |
|---|---|---|
| `home` | `/` | `https://crustack.github.io/NotallyX` |
| `installation` | `/quickstart/installation` | `https://crustack.github.io/NotallyX/quickstart/installation` |
| `quickStart` | `/quickstart/quick-start` | `https://crustack.github.io/NotallyX/quickstart/quick-start` |
| `importOtherApps` | `/quickstart/import-other-apps` | `https://crustack.github.io/NotallyX/quickstart/import-other-apps` |
| `richText` | `/features/rich-text` | `https://crustack.github.io/NotallyX/features/rich-text` |
| `taskLists` | `/features/task-lists` | `https://crustack.github.io/NotallyX/features/task-lists` |
| `labels` | `/features/labels` | `https://crustack.github.io/NotallyX/features/labels` |
| `reminders` | `/features/reminders` | `https://crustack.github.io/NotallyX/features/reminders` |
| `editActions` | `/features/edit-actions` | `https://crustack.github.io/NotallyX/features/edit-actions` |
| `sync` | `/sync-backups/sync` | `https://crustack.github.io/NotallyX/sync-backups/sync` |
| `backups` | `/sync-backups/backups` | `https://crustack.github.io/NotallyX/sync-backups/backups` |
| `backupsWebdav` | `/sync-backups/backups#using-cloud-storage-webdav` | `https://crustack.github.io/NotallyX/sync-backups/backups#using-cloud-storage-webdav` |
| `settings` | `/settings/settings` | `https://crustack.github.io/NotallyX/settings/settings` |
| `securityPrivacy` | `/settings/security-privacy` | `https://crustack.github.io/NotallyX/settings/security-privacy` |
| `faq` | `/settings/about/faq` | `https://crustack.github.io/NotallyX/settings/about/faq` |
| `contributing` | `/settings/about/contributing` | `https://crustack.github.io/NotallyX/settings/about/contributing` |
| `kmpDesktop` | `/settings/about/kmp-desktop` | `https://crustack.github.io/NotallyX/settings/about/kmp-desktop` |

**Resolution Rule**:
1. Check `platformDocsBaseUrlOverride()?.trim()?.trimEnd('/')`.
2. If non-empty, use override (e.g., `http://localhost:5173` during local VitePress preview).
3. Otherwise, use `PRODUCTION_BASE_URL` (`https://crustack.github.io/NotallyX`).
4. Preserve leading/trailing slash normalization so no double slashes occur (`base/path`).

### `LegacyRedirectEntry`
Maps every pre-migration Docusaurus URL under `/docs/...` to its new VitePress `routePath`, preserving any `#hash` anchor on client redirect.
