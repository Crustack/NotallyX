# Contract: VitePress Documentation Site Map, Platform Badges & Redirects

**Feature**: `010-vitepress-docs-migration`  
**Base URL (Production)**: `https://crustack.github.io/NotallyX/` (`base: '/NotallyX/'`)  
**Base URL (Local Dev)**: `http://localhost:5173/` (`base: '/'`)

---

## 1. Top Navigation & Sidebar Hierarchy

### Top Navbar Groups (4 Groups, Clicking Group Navigates to First Item)

1. **Quickstart** (`activeMatch: '/quickstart/'`)
   - Installation → `/quickstart/installation`
   - Quick Start → `/quickstart/quick-start`
   - Import from Other Apps → `/quickstart/import-other-apps`
2. **Features** (`activeMatch: '/features/'`)
   - **Notes & Editing**:
     - Rich Text Formatting → `/features/rich-text`
     - Task Lists & Subtasks → `/features/task-lists`
     - Customizing Edit Actions → `/features/edit-actions`
   - **Organization & Alerts**:
     - Labels & Organization → `/features/labels`
     - Reminders → `/features/reminders`
3. **Sync & Backups** (`activeMatch: '/sync-backups/'`)
   - Cross-Device Sync (WebDAV & Local Folder) → `/sync-backups/sync`
   - Backups & Restore → `/sync-backups/backups`
4. **Settings** (`activeMatch: '/settings/'`)
   - Application Settings → `/settings/settings`
   - Security & Privacy → `/settings/security-privacy`
   - **About**:
     - FAQ → `/settings/about/faq`
     - Contributing → `/settings/about/contributing`
     - Desktop Architecture (KMP) → `/settings/about/kmp-desktop`

### Header Controls
- **Logo + Site Title**: NotallyX icon (`/logo.png` or `/logo.svg`) + `NotallyX`
- **Local Search**: VitePress built-in MiniSearch (`detailedView: true`, `fuzzy: 0.2`, `prefix: true`, `boost: { title: 4, heading: 2, content: 1 }`)
- **Smart Download Button**: Immediately after Search (matching Clapi's `nav-bar-content-before` slot + CSS ordering)
- **Theme Switcher**: Dark-first default (`appearance: 'dark'`), light/dark toggle
- **Social Links**: GitHub (`https://github.com/Crustack/NotallyX`) + Ko-fi (`https://ko-fi.com/crustack`)

---

## 2. Page-by-Page Badges, Difference Callouts & Screenshots

| Route | Source Legacy Page(s) | Badges | Platform-Difference Hint Boxes (Only Where Divergent) | Screenshots |
|---|---|---|---|---|
| `/` (`index.md`) | `src/pages/index.tsx` + `intro.md` highlights | None (Hero) | None | Hero promotional Desktop Light/Dark showcase (`DesktopNotesOverviewLight.png` / `DesktopNotesOverviewDark.png`) |
| `/quickstart/installation` | `faq.md` (download) + `README.md` + `release.yml` | `Android`, `Desktop` | `::: tip macOS First Launch Note` (Gatekeeper quarantine); Android APK SHA-256 verification & Beta builds note | None (uses `InstallCommand` + store badges/download buttons) |
| `/quickstart/quick-start` | `quick-start.md` + `intro.md` | `Android`, `Desktop` | `::: tip Desktop` (keyboard shortcuts / two-pane split layout) | Android generated screenshots (`04_RichText.png`, `03_TaskLists.png`, `01_ManageAndOrganize.png`) + promotional Desktop overview screenshot |
| `/quickstart/import-other-apps` | `features/import-other-apps.mdx` | `Android`, `Desktop` | `::: info Importing from Original Notally` (existing note preserved) | None needed |
| `/features/rich-text` | `features/rich-text.mdx` | `Android`, `Desktop` | None (feature is unified across platforms) | Android `04_RichText.png` (phone variant) |
| `/features/task-lists` | `features/task-lists.mdx` | `Android`, `Desktop` | `::: tip Desktop` (subtask indent/outdent controls alongside touch swipe) | Android `03_TaskLists.png` (phone variant) |
| `/features/labels` | `features/labels.mdx` | `Android`, `Desktop` | None (labels, colors, pinning behave identically) | Android `01_ManageAndOrganize.png`, `02_ManageAndOrganize.png`, `05_ImagesAndFiles.png` |
| `/features/reminders` | `features/reminders.mdx` | `Android`, `Desktop` | `::: info Android Only` (system `AlarmManager` notifications & **Pin Note to Status Bar** are Android-only; Desktop manages & syncs reminder schedules) | Android `07_Reminders.png` (phone variant) |
| `/features/edit-actions` | `features/edit-actions.mdx` | `Android`, `Desktop` | `::: info Platform Differences` (in-app audio recording, camera capture, and Pin to Status Bar are Android-only; Desktop supports image/file attachment and audio playback) | Android `04_RichText.png`, `05_ImagesAndFiles.png` |
| `/sync-backups/sync` | `features/sync.mdx` | `Android`, `Desktop` | `::: warning Local-Network HTTP` (existing HTTPS/LAN confirmation note) | Desktop promotional Sync screenshots (`DesktopSyncLight.png` / `DesktopSyncDark.png`) |
| `/sync-backups/backups` | `features/backups.mdx` | `Android`, `Desktop` | `::: info Android Only` (SAF WebDAV mounts via DAVx⁵ & background WorkManager periodic scheduling) | Existing `/img/webdav.png` (phone variant) |
| `/settings/settings` | `settings.mdx` | `Android`, `Desktop` | `::: info Android Only` (Home Screen Widgets, Biometric/PIN App Lock, and Secure Flag are Android-only) | Android `06_Widgets.png`, `08_DarkMode.png` (phone variant) |
| `/settings/security-privacy` | `security-privacy.mdx` | `Android`, `Desktop` | `::: info Android Only` (Biometric/PIN App Lock & Secure Flag are Android-only); `::: info Database Encryption Sunset` (preserved); `::: tip Desktop Storage Paths` (OS directories) | Android `09_FingerprintLock.png` (phone variant) |
| `/settings/about/faq` | `faq.md` | None (Meta) | Updated "What devices does NotallyX support?" to cover Android 7.0+ and Desktop (Windows, macOS, Linux) | None |
| `/settings/about/contributing` | `contributing.md` | None (Meta) | None | None |
| `/settings/about/kmp-desktop` | `architecture/kmp-desktop.md` | `Desktop` | Developer engineering reference | None |

---

## 3. Legacy Docusaurus Redirect Map (`documentation/public/docs/...`)

Every legacy path shipped in older NotallyX builds or published on Docusaurus maps to a static HTML redirect page preserving `window.location.hash`:

| Legacy Path (`/NotallyX/...`) | Target VitePress Path |
|---|---|
| `/docs/intro` | `/quickstart/quick-start` |
| `/docs/quick-start` | `/quickstart/quick-start` |
| `/docs/settings` | `/settings/settings` |
| `/docs/security-privacy` | `/settings/security-privacy` |
| `/docs/faq` | `/settings/about/faq` |
| `/docs/contributing` | `/settings/about/contributing` |
| `/docs/category/features` | `/features/rich-text` |
| `/docs/features/rich-text` | `/features/rich-text` |
| `/docs/features/task-lists` | `/features/task-lists` |
| `/docs/features/labels` | `/features/labels` |
| `/docs/features/reminders` | `/features/reminders` |
| `/docs/features/edit-actions` | `/features/edit-actions` |
| `/docs/features/backups` | `/sync-backups/backups` (note: legacy anchor `#using-cloud-storagewebdav` → include matching anchor alias or heading id `#using-cloud-storagewebdav` / redirect mapping) |
| `/docs/features/sync` | `/sync-backups/sync` |
| `/docs/features/import-other-apps` | `/quickstart/import-other-apps` |
| `/docs/architecture/kmp-desktop` | `/settings/about/kmp-desktop` |

> **Special Anchor Continuity**: Because shipped Android releases contain the hardcoded URL `https://crustack.github.io/NotallyX/docs/features/backups#using-cloud-storagewebdav`, the `/docs/features/backups/index.html` redirect shim MUST normalize `#using-cloud-storagewebdav` to `#using-cloud-storage-webdav` (or the heading in `backups.md` MUST carry explicit `{#using-cloud-storagewebdav}` / clean anchor matching) so existing users jump straight to the WebDAV section!
