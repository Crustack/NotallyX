# Quickstart & End-to-End Validation Guide: Documentation Site Migration & Contextual In-App Help

**Feature**: `010-vitepress-docs-migration`  
**References**: [data-model.md](./data-model.md) · [docs-site-map.md](./contracts/docs-site-map.md) · [in-app-help-contract.md](./contracts/in-app-help-contract.md)

---

## Prerequisites

- **Node.js 22+** and **npm 10+** (`node -v`, `npm -v`)
- **JDK 17 / 21** and project Gradle wrapper (`./gradlew`)

---

## 1. Validate the Migrated VitePress Documentation Site

### Install Dependencies & Build (Production GitHub Pages Base)
```bash
cd documentation
npm ci
GITHUB_PAGES=true npm run docs:build
```

**Expected Outcome**:
- Exits with code `0`, zero dead-link errors, and generates static output in `documentation/.vitepress/dist/`.
- Legacy redirect stubs exist under `documentation/.vitepress/dist/docs/` (e.g., `docs/features/backups/index.html`, `docs/quick-start/index.html`, `docs/settings/index.html`).

### Interactive Local Preview
```bash
cd documentation
npm run docs:dev
```
Open `http://localhost:5173` and verify:
1. **Homepage**: Dark-first default theme, NotallyX hero with logo & promotional Desktop screenshot (adapts when toggling Light/Dark), primary CTA buttons, and clickable feature cards.
2. **Smart Download Button**:
   - In browser DevTools device emulation for **Android**, clicking **Download** navigates to Google Play Store, and the dropdown lists Google Play (Recommended), F-Droid, IzzyOnDroid, GitHub APK, and Desktop installers.
   - On **Windows / macOS / Linux** desktop user agents, the matching OS option is promoted to the top and marked **Recommended**, with GitHub Release asset resolution and fallback.
3. **Navigation & Local Search**:
   - Clicking top-level nav groups (`Quickstart`, `Features`, `Sync & Backups`, `Settings`) jumps to the group's first page and scrolls the active sidebar item into view.
   - Searching `"WebDAV"`, `"subtasks"`, `"Google Keep"`, and `"biometric"` returns accurate top results immediately.
4. **Platform Badges & Difference Callouts**:
   - Every feature page under `/features/`, `/sync-backups/`, `/settings/`, and `/quickstart/import-other-apps` displays `Android` and/or `Desktop` badges beneath its H1.
   - Hint boxes appear only on divergent platform sections (e.g., Biometric Lock, Widgets, Pin to Status Bar, SAF WebDAV mounts, macOS Gatekeeper).
5. **Expandable Theme-Adaptive Screenshots**:
   - Clicking any screenshot opens the high-resolution lightbox modal; pressing `Escape`, clicking `✕`, or clicking the backdrop closes it.
6. **Legacy URL Redirects**:
   - Visiting `http://localhost:5173/docs/features/backups#using-cloud-storagewebdav` redirects to `/sync-backups/backups#using-cloud-storage-webdav`.

---

## 2. Validate Automated Screenshot Generation & Copy Pipeline

```bash
# Refresh Android generated screenshots into documentation/public/generated/screenshots/android/
./gradlew :app:copyScreenshotsToDocumentation

# Generate promotional Desktop screenshots into documentation/public/generated/screenshots/desktop/
./gradlew :desktopApp:copyDesktopScreenshotsToDocumentation
```

**Expected Outcome**:
- Android screenshots (`01_ManageAndOrganize.png` .. `09_FingerprintLock.png`) populate `documentation/public/generated/screenshots/android/`.
- Promotional Desktop Light & Dark screenshots populate `documentation/public/generated/screenshots/desktop/`.
- Re-running `cd documentation && GITHUB_PAGES=true npm run docs:build` succeeds with all referenced images present.

---

## 3. Validate Contextual In-App Help Buttons (Android & Desktop)

### Automated Unit & Cross-Platform UI Tests
```bash
# Shared & Android Host unit/UI tests (DocsLinks, DocsHelpButton, Settings/Sync/Labels/Reminders/Import/SwapAction wiring)
./gradlew :composeApp:testAndroidHostTest :composeApp:desktopTest :desktopApp:desktopTest :app:testDebugUnitTest

# Verify formatting
./gradlew ktfmtFormat
```

**Expected Outcome**:
- Every test verifying `DocsLinks` confirms every constant resolves to a real, non-404 route matching `contracts/docs-site-map.md`.
- Compose UI tests on both Android Host (Robolectric) and Desktop JVM assert that `?` help buttons render with accessible descriptions/test tags across all 7 UI surfaces and invoke the expected `DocsLinks.*` URL on click.
- Zero `android.*` imports exist in `composeApp/src/commonMain`, `composeApp/src/desktopMain`, or `desktopApp/`.

### Manual Desktop Local-Preview Smoke Check
```bash
# Terminal 1: serve VitePress locally
cd documentation && npm run docs:dev

# Terminal 2: launch Desktop app pointed at local docs server
./gradlew :desktopApp:run -Dnotallyx.docs.baseUrl=http://localhost:5173
```
Navigate to **Settings**, **Synchronization**, **Import from other app**, **Labels**, **Reminders**, and **Edit Note → long-press toolbar icon (Swap Action)**, click each `?` button, and confirm the matching local VitePress page opens cleanly.
