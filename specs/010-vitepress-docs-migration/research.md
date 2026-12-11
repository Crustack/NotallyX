# Phase 0 Research: Documentation Site Migration & Contextual In-App Help

**Feature**: `010-vitepress-docs-migration`  
**Date**: 2026-12-11  
**Reference Blueprint**: `/home/user/IdeaProjects/Clapi/docs`

---

## 1. Static Site Generator, Directory Placement & Theme Tokens

- **Decision**: Replace the existing Docusaurus site in-place inside `documentation/` with VitePress (`^1.6.3`, Node.js 22, `npm` lockfile), configured with `cleanUrls: true`, `appearance: 'dark'`, `base = process.env.GITHUB_PAGES ? '/NotallyX/' : '/'`, local MiniSearch fuzzy search, and NotallyX Material 3 brand tokens (`#7285D0` light brand / `#B7C4FF` dark brand, paired with a soft indigo-to-teal hero gradient).
- **Rationale**:
  - Keeping the site in `documentation/` avoids colliding with the repository's existing root `docs/` directory (which stores internal engineering/KMP migration notes).
  - Mirrors Clapi's exact VitePress setup (`.vitepress/config.mts`, `.vitepress/theme/index.ts`, `.vitepress/theme/custom.css`, custom Vue components, clickable nav groups that jump to their first child link, and auto-scrolling active sidebar items).
  - Reads `app.versionName` directly from root `gradle.properties` at Vite build time (`__NOTALLYX_APP_VERSION__`), mirroring Clapi's `gradle.properties` integration.
  - Preserves NotallyX's Ko-fi link alongside GitHub in the header/social area and GPL-3.0 notice in the footer.
- **Alternatives Considered**:
  - Moving to root `docs/`: Rejected because `docs/` already holds internal engineering docs (`docs/agents/`, `docs/kmp-migration/`, `docs/kmp-test-strategy.md`).
  - Keeping Docusaurus and reskinning it: Rejected because the user explicitly requested migrating to VitePress to match Clapi's structure, performance, and component model.

---

## 2. Platform-Aware Smart Download Button & Latest Release Resolution

- **Decision**: Port Clapi's `useLatestRelease.ts` composable, `SmartDownloadButton.vue`, and `InstallCommand.vue` to NotallyX with Android + Desktop platform awareness:
  - **Release API & Fallback**: Queries `https://api.github.com/repos/Crustack/NotallyX/releases/latest` (cached 15 minutes in `sessionStorage`), falling back cleanly to `__NOTALLYX_APP_VERSION__` (from `gradle.properties`) and `https://github.com/Crustack/NotallyX/releases/latest`.
  - **Exact GitHub Release Artifacts** (verified against `.github/workflows/release.yml`):
    - Android APK: `NotallyX-<version>.apk`
    - Windows (`x64`): `NotallyX-<version>-windows-x64.msi`
    - macOS Apple Silicon (`arm64`): `NotallyX-<version>-macos-arm64.dmg`
    - macOS Intel (`x64`): `NotallyX-<version>-macos-x64.dmg`
    - Linux Debian/Ubuntu (`amd64`): `NotallyX-<version>-linux-amd64.deb`
    - Linux Fedora/RHEL/openSUSE (`x86_64`): `NotallyX-<version>-linux-x86_64.rpm`
  - **Platform Detection & Primary Click Behavior**:
    - **Android** (`/android/i` UA): Primary **Download** button links directly to **Google Play Store** (`https://play.google.com/store/apps/details?id=com.philkes.notallyx`) in a new tab. The dropdown caret opens the full menu with **Android — Google Play Store** (Recommended), **Android — F-Droid** (`https://f-droid.org/en/packages/com.philkes.notallyx`), **Android — IzzyOnDroid** (`https://apt.izzysoft.de/fdroid/index/apk/com.philkes.notallyx`), and **Android — GitHub APK** (direct download), followed by Desktop installers and footer links (`Show all Installation Options`, `All Releases on GitHub ↗`).
    - **Desktop (Windows / macOS / Linux)**: Mirrors Clapi's `SmartDownloadButton` behavior — detects OS (plus `.deb` vs `.rpm` distro hints on Linux), promotes the matching OS installer(s) to the top of the dropdown marked **Recommended**, opens the platform dropdown on primary click for multi-variant OSes (macOS `arm64`/`x64`, Linux `.deb`/`.rpm`) or triggers direct installer download for single-variant OSes (Windows `.msi`), and keeps Android options accessible below.
    - **Unrecognized / iOS / Other**: Primary button opens the Installation page (or GitHub Releases), and dropdown lists all Android and Desktop options without a false recommendation badge.
- **Rationale**: Directly honors the user's instruction ("on android it should link to google play store (optionally link to F-Droid), for desktop similar behaviour to Clapi") while matching every real artifact published by NotallyX's release workflow.
- **Alternatives Considered**:
  - Linking Android directly to GitHub APK: Rejected because Play Store is the primary distribution channel requested by the user, with F-Droid/IzzyOnDroid/APK cleanly offered in the menu and Installation page.

---

## 3. Platform Badges & Difference Callout Strategy

- **Decision**:
  - Introduce lightweight styled platform badges in `custom.css` (and/or a tiny `PlatformBadges.vue` helper) rendered immediately beneath `# Title` on every feature page:
    - `<span class="badge badge-android">Android</span>`
    - `<span class="badge badge-desktop">Desktop</span>`
  - Use standard VitePress callout containers (`::: info Android-only`, `::: tip Desktop`, `::: info Platform Difference`) **strictly** at sections where Android and Desktop behavior diverges (verified directly from codebase):
    - **Biometric / PIN App Lock**: Android-only (`isBiometricsAvailable = false` on Desktop).
    - **Secure Flag (Disallow Screenshots)**: Android-only OS window flag.
    - **Home Screen Widgets**: Android-only Glance widgets (`:app`).
    - **Pin Note to Status Bar**: Android-only persistent notification.
    - **Reminders**: Reminder management and metadata sync work on both Android and Desktop; OS-level background `AlarmManager` notifications and Pin to Status Bar are Android-only.
    - **Audio Attachments**: Audio playback works on both Android and Desktop; in-app audio recording & camera capture are Android-only (Desktop supports attaching existing files/images).
    - **Auto-Backup & SAF WebDAV Mounts**: Manual backup export/import and WebDAV/Local Folder sync work on both; Android Storage Access Framework (SAF) mounts (DAVx⁵) and WorkManager periodic background scheduling are Android-specific, while Desktop uses standard OS directories (`~/.local/share/NotallyX`, `~/Library/Application Support/NotallyX`, `%APPDATA%\NotallyX`).
    - **Keyboard Shortcuts & Adaptive Split View**: Desktop-enhanced navigation (`Ctrl/Cmd+F`, `Ctrl/Cmd+N`, two-pane list-detail).
- **Rationale**: Keeps guides concise and readable for both single-platform and cross-device users, avoiding noisy repetition while accurately documenting real codebase differences.
- **Alternatives Considered**:
  - Separate Android and Desktop documentation trees: Rejected because >85% of features are identical via KMP/Compose Multiplatform, and the user explicitly requested shared pages with badges + localized difference hint boxes.

---

## 4. Automated Screenshot Pipeline (Android + Promotional Desktop)

- **Decision**:
  - **Android Screenshots (Primary Feature Visuals)**: Reuse NotallyX's existing Compose Preview Screenshot Tests (`app/src/screenshotTestDebug/kotlin/com/philkes/notallyx/misc/appstore/screenshots/`) and update `ScreenshotsPlugin.kt` + `CopyScreenshotsToDocumentationTask.kt` in `build-logic/` to output into `documentation/public/generated/screenshots/android/` (keeping `CopyScreenshotsToFastlaneTask` untouched).
  - **Desktop Promotional Screenshots (Selective Showcase Visuals)**: Add a lightweight, deterministic offscreen screenshot generator test in `desktopApp/src/desktopTest` using Compose Desktop's `ImageComposeScene` (already bundled via `compose.desktop.currentOs` + Skiko runtime in `desktopApp/build.gradle.kts` — zero new library dependencies!) plus a registered Gradle task `:desktopApp:copyDesktopScreenshotsToDocumentation` that renders and writes Light & Dark promotional PNGs (e.g., `DesktopNotesOverviewLight.png`, `DesktopNotesOverviewDark.png`, `DesktopSyncLight.png`, `DesktopSyncDark.png`) into `documentation/public/generated/screenshots/desktop/`.
  - **Theme-Adaptive Expandable Viewer (`ThemedScreenshot.vue`)**: Port Clapi's `ThemedScreenshot.vue` with two clean enhancements for NotallyX:
    1. Support `variant="phone" | "desktop"` (default `"desktop"`, `crop: false` by default since NotallyX screenshots don't need Clapi's 184px left-sidebar crop), with phone screenshots centered/bounded cleanly (e.g., `maxWidth="340px"` or side-by-side gallery support) so mobile portrait frames don't blow up to full desktop column width.
    2. Optional single-theme fallback (`dark` prop optional; if omitted, uses `light` in both themes) so single-variant Android promo captures still render cleanly in Light & Dark modes with full click-to-expand lightbox support.
- **Rationale**: Leverages NotallyX's existing screenshot infrastructure with minimal build churn and guarantees reproducible, up-to-date visuals for both Android and promotional Desktop slots.
- **Alternatives Considered**:
  - Adding Roborazzi JVM to `desktopApp`: Rejected as unnecessary dependency overhead when `ImageComposeScene` in Skiko/Compose Desktop renders deterministic PNGs directly in milliseconds during `desktopTest`.
  - Manually capturing desktop screenshots on developer machines: Rejected because it drifts out of sync with UI changes and contradicts the user's desire for generated screenshots.

---

## 5. Contextual In-App Help Links (`DocsLinks` + `DocsHelpButton`)

- **Decision**:
  - **`DocsLinks` Registry**: Create `composeApp/src/commonMain/kotlin/com/philkes/notallyx/core/ui/platform/DocsLinks.kt` (pure Kotlin, zero `android.*` imports, mirroring Clapi's `DocsLinks.kt`):
    - `PRODUCTION_BASE_URL = "https://crustack.github.io/NotallyX"`
    - `LOCAL_DEV_BASE_URL = "http://localhost:5173"`
    - Supports an optional `baseUrlOverride` / `expect fun platformDocsBaseUrlOverride(): String?` (e.g., JVM system property `notallyx.docs.baseUrl` on Desktop, `null` on Android release) so contributors can test against a local VitePress server.
    - Exposes typed properties for every documentation page (`home`, `installation`, `quickStart`, `importOtherApps`, `richText`, `taskLists`, `labels`, `reminders`, `editActions`, `sync`, `backups`, `backupsWebdav`, `settings`, `securityPrivacy`, `faq`, `contributing`, `kmpDesktop`).
  - **`DocsHelpButton` Composable**: Create `composeApp/src/commonMain/kotlin/com/philkes/notallyx/core/ui/components/DocsHelpButton.kt` in `commonMain`:
    - Renders a Material 3 `IconButton` wrapped in `TooltipBox` (showing localized tooltip text on Desktop hover & Android long-press) with a crisp question-mark outline icon (`Res.drawable.help_outline` vector drawable in `composeApp/src/commonMain/composeResources/drawable/` — zero dependency on heavy `material-icons-extended` on Android!).
    - Accepts `onClick: () -> Unit`, `contentDescription: String = stringResource(Res.string.open_documentation)`, `testTag: String = TestTags.DOCS_HELP_BUTTON`, and `modifier: Modifier = Modifier`.
    - Strictly stateless (hoisted callback) so it fits cleanly into NotallyX's MVI single-action-sink (`onAction(Action.OpenDocs(url))`) and works identically in previews, Robolectric, and Desktop tests.
  - **Safe URL Opening**: Both `AndroidShareHandler.openUrl(url)` and `DesktopShareHandler.openUrl(url)` already exist and return `Boolean` via `runCatching`. When `openUrl` returns `false`, routes emit a non-crashing user feedback message (existing `no_browser_found` or `error_occurred` string resource).
  - **7 Contextual UI Placements + Existing Links**:
    1. **Settings top bar** (Android `MainScreen` when `selectedNavKey is NotallyNavKey.Settings`, Desktop `SettingsRoute` `TopAppBar`) → `DocsLinks.settings`
    2. **Settings section headers** via optional `trailingContent: (@Composable () -> Unit)? = null` on `SectionHeaderItem` for **Synchronization** (`DocsLinks.sync`), **Backup** (`DocsLinks.backups`), and **Security** (`DocsLinks.securityPrivacy`) — dispatching `SettingsAction.OpenDocs(url)`!
    3. **Synchronization Settings (`SyncSettingsScreen`)** `TopAppBar` actions → `DocsLinks.sync` (via `SyncSettingsAction.OpenDocs` or route callback).
    4. **Import Notes from Other Apps dialog (`IconListDialog`)** — optional `onHelpClick: (() -> Unit)? = null` in the dialog title row, enabled for `SettingsDialogState.IconList` when showing Import Other Apps → `DocsLinks.importOtherApps`.
    5. **Customize / Swap Edit Actions sheet (`ActionSelectionBottomSheet` → `ActionModalBottomSheet`)** — optional `onHelpClick: (() -> Unit)? = null` in the header row next to Reset → `DocsLinks.editActions`.
    6. **Reminders Overview (`MainScreen` on Android when `NotallyNavKey.Reminders`; `RemindersRoute` on Desktop) & Note Reminders (`NoteRemindersScreen` `TopAppBar`)** → `DocsLinks.reminders`.
    7. **Labels Management (`MainScreen` on Android when `NotallyNavKey.Labels`; `LabelsRoute` on Desktop)** → `DocsLinks.labels`.
    8. **Existing links updated**: `SettingsViewModel.kt` (`SettingsAction.OpenDocumentation` → `DocsLinks.home`, WebDAV backup prompt → `DocsLinks.backupsWebdav`) AND Desktop `SettingsRoute.kt` (`SettingsAction.OpenDocumentation`, `SettingsAction.OpenDocs`, `SettingsAction.OpenSourceCode`, `SettingsAction.Donate` wired via `ShareHandler.openUrl`).
- **Rationale**: Reuses NotallyX's existing `ShareHandler` abstraction and MVI `Action` / `SideEffect` architecture cleanly with zero `android.*` leaks in `commonMain`/`desktopMain`.
- **Alternatives Considered**:
  - Calling `ShareHandler` directly inside `DocsHelpButton` via Koin lookup: Rejected because it violates MVI testability and makes `@Preview` / stateless screen testing harder; hoisting `onClick` keeps screens 100% pure and testable.
  - Adding `?` buttons inside the Note Editor writing canvas: Rejected to keep the note-taking experience minimalistic and distraction-free (help is placed on the Customize/Swap Actions sheet instead).

---

## 6. Legacy URL Redirects & GitHub Pages Deployment

- **Decision**:
  - Update `.github/workflows/deploy.yaml` to build VitePress using Node.js 22 (`npm ci`, `GITHUB_PAGES=true npm run docs:build` in `documentation/`) and upload `documentation/.vitepress/dist` to GitHub Pages (mirroring Clapi's `deploy-docs.yml`, triggered on pushes to `main` touching `documentation/**` or `.github/workflows/deploy.yaml`, plus `workflow_dispatch`).
  - Place lightweight static HTML redirect shims under `documentation/public/docs/` for every legacy Docusaurus URL (e.g., `docs/intro/index.html`, `docs/quick-start/index.html`, `docs/settings/index.html`, `docs/security-privacy/index.html`, `docs/faq/index.html`, `docs/contributing/index.html`, `docs/architecture/kmp-desktop/index.html`, `docs/features/rich-text/index.html`, `docs/features/task-lists/index.html`, `docs/features/labels/index.html`, `docs/features/reminders/index.html`, `docs/features/backups/index.html`, `docs/features/sync/index.html`, `docs/features/edit-actions/index.html`, `docs/features/import-other-apps/index.html`, `docs/category/features/index.html`). Each shim uses `<meta http-equiv="refresh">` + JS `window.location.replace(target + window.location.hash)` so fragment links like `/NotallyX/docs/features/backups#using-cloud-storagewebdav` redirect seamlessly with anchors intact.
- **Rationale**: GitHub Pages is purely static and does not support custom HTTP 301 rules; static HTML redirect stubs in `public/docs/` are zero-dependency, work on GitHub Pages under `/NotallyX/`, and preserve `#hash` fragments from older shipped NotallyX APKs.
- **Alternatives Considered**:
  - Only updating links inside new app versions without redirects: Rejected because existing users on older app versions and external web/GitHub links would hit 404 pages.

---

## 7. Constitution & Governance Alignment

- **Decision**: Amend `.specify/memory/constitution.md` (MINOR version `1.0.0` → `1.1.0`) and `AGENTS.md` to update the documentation platform constraint from Docusaurus to VitePress under `/documentation`.
- **Rationale**: The NotallyX Constitution (Architecture & Technology Constraints, line 91) currently mandates Docusaurus under `/documentation`. Updating it formally keeps governance synchronized with the user-requested migration to VitePress.
