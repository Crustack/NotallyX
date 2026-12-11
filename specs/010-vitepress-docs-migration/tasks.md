---
description: "Dependency-ordered implementation tasks for Documentation Site Migration & Contextual In-App Help"
---

# Tasks: Documentation Site Migration & Contextual In-App Help

**Input**: Design documents from `/specs/010-vitepress-docs-migration/`  
**Prerequisites**: `plan.md`, `spec.md`, `research.md`, `data-model.md`, `contracts/docs-site-map.md`, `contracts/in-app-help-contract.md`, `quickstart.md`

**Tests**: Unit and cross-platform Compose UI tests ARE included for `DocsLinks`, `DocsHelpButton`, and in-app help wiring (as mandated by SC-006 and Constitution Principle VI), plus VitePress production build verification for SC-001/SC-007.

**Organization**: Tasks are grouped by user story (`US1`–`US5`) so each story can be implemented and validated independently.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: User story label (`[US1]`, `[US2]`, `[US3]`, `[US4]`, `[US5]`) — omitted for Setup, Foundational, and Polish phases
- Exact file paths included in every task

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Prepare `documentation/` for VitePress by preserving reusable visual assets, removing legacy Docusaurus scaffolding/boilerplate, and initializing the VitePress npm workspace.

- [ ] T001 Copy reusable branding and guide assets (`logo.png`, `favicon.ico`, `webdav.png`, `kofi_donate.svg`) from `documentation/static/img/` into `documentation/public/` (`documentation/public/logo.png`, `documentation/public/favicon.ico`, `documentation/public/img/webdav.png`, `documentation/public/img/kofi_donate.svg`)
- [ ] T002 Remove legacy Docusaurus configuration, source files, lockfiles, and unused sample blog (`documentation/docusaurus.config.ts`, `documentation/sidebars.ts`, `documentation/tsconfig.json`, `documentation/yarn.lock`, `documentation/blog/`, `documentation/src/`, `documentation/docs/`, `documentation/static/`, `documentation/.docusaurus/`, `documentation/build/`)
- [ ] T003 Create VitePress `documentation/package.json` (`"type": "module"`, scripts `docs:dev`, `docs:build`, `docs:preview`, devDependency `vitepress: "^1.6.3"`) and run `npm install` in `documentation/` to generate `documentation/package-lock.json`
- [ ] T004 [P] Update `documentation/.gitignore` to ignore `node_modules/`, `.vitepress/cache/`, and `.vitepress/dist/`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Core VitePress configuration, Material 3 NotallyX theme tokens, platform badge styles, navigation/sidebar setup, and theme bootstrap that ALL documentation stories depend on.

**⚠️ CRITICAL**: No documentation page or component story work can be verified until this phase is complete.

- [ ] T005 Implement VitePress configuration in `documentation/.vitepress/config.mts`: read `app.versionName` from root `gradle.properties` as `__NOTALLYX_APP_VERSION__` (fallback `'1.0.0'`), set `base = process.env.GITHUB_PAGES ? '/NotallyX/' : '/'`, `cleanUrls: true`, `appearance: 'dark'`, local MiniSearch (`detailedView: true`, `fuzzy: 0.2`, `prefix: true`, `boost: { title: 4, heading: 2, content: 1 }`), 4 top nav groups (`Quickstart`, `Features`, `Sync & Backups`, `Settings`) and section-scoped sidebars matching `specs/010-vitepress-docs-migration/contracts/docs-site-map.md`, GitHub + Ko-fi social links, and GPL-3.0 footer
- [ ] T006 [P] Create NotallyX Material 3 theme styles in `documentation/.vitepress/theme/custom.css`: NotallyX light (`#7285D0`) and dark (`#B7C4FF`) brand tokens, animated hero gradient & slide-up respecting `prefers-reduced-motion`, `.badge`, `.badge-android`, and `.badge-desktop` pill styles, hero layout sizing, light/dark screenshot visibility rules (`.screenshot-light` / `.screenshot-dark`), centered nav dropdowns, and navbar flex ordering (`VPNavBarSearch` order 1, `.nav-search-cta` order 2, menu/controls order 3)
- [ ] T007 Implement VitePress theme entrypoint in `documentation/.vitepress/theme/index.ts` extending `DefaultTheme`: register global components (`ThemedScreenshot`, `InstallCommand`), inject `SmartDownloadButton` into `nav-bar-content-before` slot, add click-through listener on `.VPNavBarMenuGroup > .button` to jump to the group's first link, and add active sidebar auto-scroll on initial load and route changes

**Checkpoint**: VitePress core theme, navigation skeleton, search, and styling foundation ready.

---

## Phase 3: User Story 1 - Discover, Download, and Navigate NotallyX Documentation (Priority: P1) 🎯 MVP

**Goal**: Deliver the Clapi-aligned homepage, platform-aware Smart Download button (Android → Google Play Store primary link with F-Droid / IzzyOnDroid / GitHub APK in menu; Desktop → Clapi-style OS-detecting installer menu), and complete multi-platform Installation guide.

**Independent Test**: Run `cd documentation && npm run docs:dev`, inspect the homepage hero and feature cards in Light & Dark modes, test the Smart Download button under Android, Windows, macOS, Linux, and unknown user agents, test local fuzzy search and nav group click-through, and verify `/quickstart/installation` links and copyable commands.

### Implementation for User Story 1

- [ ] T008 [P] [US1] Implement dynamic GitHub release resolver composable in `documentation/.vitepress/theme/composables/useLatestRelease.ts`: query `https://api.github.com/repos/Crustack/NotallyX/releases/latest` with 15-minute `sessionStorage` cache, fallback to `__NOTALLYX_APP_VERSION__` and `https://github.com/Crustack/NotallyX/releases/latest`, and resolve exact artifacts (`NotallyX-<ver>.apk`, `-windows-x64.msi`, `-macos-arm64.dmg`, `-macos-x64.dmg`, `-linux-amd64.deb`, `-linux-x86_64.rpm`)
- [ ] T009 [P] [US1] Implement copyable install command & direct download component in `documentation/.vitepress/theme/components/InstallCommand.vue` supporting targets `android-apk`, `windows-msi`, `macos-arm64`, `macos-x64`, `linux-deb`, `linux-rpm` with copy-to-clipboard feedback and live release URL resolution via `useLatestRelease`
- [ ] T010 [US1] Implement platform-aware download button in `documentation/.vitepress/theme/components/SmartDownloadButton.vue` (depends on T008): on **Android** (`/android/i` UA) primary button links directly to Google Play Store (`https://play.google.com/store/apps/details?id=com.philkes.notallyx`) while dropdown shows Google Play (Recommended), F-Droid, IzzyOnDroid, GitHub APK, and Desktop options; on **Desktop** mirrors Clapi's `SmartDownloadButton` (detects Windows/macOS/Linux + `.deb`/`.rpm` distro hints, promotes matching OS option(s) as Recommended, direct download for Windows `.msi`, opens menu for multi-variant macOS/Linux, with Android options below and footer links to `/quickstart/installation` and GitHub Releases)
- [ ] T011 [P] [US1] Author VitePress homepage in `documentation/index.md` (`layout: home`): hero section with NotallyX name, concise tagline, hero light/dark image slots, primary CTA buttons (`Get Started` → `/quickstart/installation`, `Quick Start` → `/quickstart/quick-start`, `Cross-Device Sync` → `/sync-backups/sync`), and scannable feature card grid linking into core documentation pages
- [ ] T012 [P] [US1] Author multi-platform Installation guide in `documentation/quickstart/installation.md` with `Android` and `Desktop` badges: Android installation (Google Play Store, F-Droid, IzzyOnDroid, direct GitHub APK via `<InstallCommand target="android-apk" />`, APK SHA-256 certificate fingerprint verification, Beta releases), Desktop installation (Windows `.msi`, macOS Apple Silicon & Intel `.dmg` with `::: tip macOS First Launch Note` Gatekeeper quarantine instructions, Linux `.deb` & `.rpm`), System Requirements table, and Release Artifacts table

**Checkpoint**: User Story 1 (MVP) delivers a functional, searchable, Clapi-aligned VitePress landing page, Smart Download button, and Installation guide.

---

## Phase 4: User Story 2 - Read Migrated Feature Guides with Platform Badges & Difference Callouts (Priority: P1)

**Goal**: Migrate all remaining existing NotallyX documentation content concisely into the new Clapi-aligned structure, tagging every explicit feature page with `Android` and/or `Desktop` badges and placing callout hint boxes ONLY where platform functionality diverges.

**Independent Test**: Navigate to every page under `/quickstart/`, `/features/`, `/sync-backups/`, and `/settings/`, verify zero broken internal links via `npm run docs:build`, confirm every feature page renders accurate `Android`/`Desktop` badges under its H1, and verify callout hint boxes appear only on genuinely divergent platform capabilities.

### Implementation for User Story 2

- [ ] T013 [P] [US2] Migrate Quick Start guide to `documentation/quickstart/quick-start.md` (consolidating legacy `quick-start.md` & `intro.md`) with `Android` and `Desktop` badges, creating text/list notes, pinning/labeling/coloring, searching, and a concise `::: tip Desktop` callout for keyboard shortcuts and adaptive split view
- [ ] T014 [P] [US2] Migrate Import from Other Apps guide to `documentation/quickstart/import-other-apps.md` with `Android` and `Desktop` badges (Google Keep Takeout, Evernote `.enex`, Quillpad `.zip`, Markdown/TXT/JSON, and preserved `::: info Importing from Original Notally` callout)
- [ ] T015 [P] [US2] Migrate Rich Text Formatting guide to `documentation/features/rich-text.md` with `Android` and `Desktop` badges (bold, italic, strikethrough, monospace, auto/manual clickable links, clear formatting, undo/redo up to 1,000 changes; no redundant platform callouts)
- [ ] T016 [P] [US2] Migrate Task Lists guide to `documentation/features/task-lists.md` with `Android` and `Desktop` badges (checklists, subtasks, auto-sorting checked items, bulk actions, moving parent+subtask groups, convert to text note, and concise `::: tip Desktop` hint for subtask indent/outdent controls alongside touch swipe)
- [ ] T017 [P] [US2] Migrate Labels & Organization guide to `documentation/features/labels.md` with `Android` and `Desktop` badges (labels CRUD & visibility, hiding labels in overview cards, Start View pinning, custom colors, note pinning)
- [ ] T018 [P] [US2] Migrate Reminders guide to `documentation/features/reminders.md` with `Android` and `Desktop` badges, adding `::: info Android Only` hint boxes noting that system alarm notifications and **Pin Note to Status Bar** are Android-only while Desktop manages and syncs reminder schedules
- [ ] T019 [P] [US2] Migrate Customizing Edit Actions guide to `documentation/features/edit-actions.md` with `Android` and `Desktop` badges (swapping toolbar/bottom-bar actions, Reset, More Options menu, Adding Media & Files) with a `::: info Platform Differences` hint box noting Android-only audio recording, camera capture, and Pin to Status Bar vs. Desktop file/image attachment and audio playback
- [ ] T020 [P] [US2] Migrate Cross-Device Synchronization guide to `documentation/sync-backups/sync.md` with `Android` and `Desktop` badges (WebDAV & Local Folder setup, what synchronizes, offline editing & conflict copies, pausing/disconnecting, preserved `::: warning Local-Network HTTP` callout)
- [ ] T021 [P] [US2] Migrate Backups & Restore guide to `documentation/sync-backups/backups.md` with `Android` and `Desktop` badges (Auto-Backup, Manual Export/Import, AES-256 Backup Password Encryption, Cloud Storage/WebDAV with explicit heading anchor `#using-cloud-storage-webdav` and `::: info Android Only` callout for SAF WebDAV mounts via DAVx⁵ and periodic background WorkManager backups)
- [ ] T022 [P] [US2] Migrate Application Settings guide to `documentation/settings/settings.md` with `Android` and `Desktop` badges (Appearance, Behavior, Content Density, Synchronization, Backups, Security, Import/Export/Reset Settings, About) with `::: info Android Only` hint box for Home Screen Widgets, Biometric/PIN App Lock, and Secure Flag
- [ ] T023 [P] [US2] Migrate Security & Privacy guide to `documentation/settings/security-privacy.md` with `Android` and `Desktop` badges, `::: info Android Only` callouts on Biometric/PIN App Lock and Secure Flag, preserved `::: info Database Encryption Sunset` callout, Backup Password encryption, permissions overview, and `::: tip Desktop Storage Paths` callout listing Linux/macOS/Windows database paths
- [ ] T024 [P] [US2] Migrate About reference pages in `documentation/settings/about/faq.md` (updated device support to cover Android 7.0+ and Desktop), `documentation/settings/about/contributing.md`, and `documentation/settings/about/kmp-desktop.md` (tagged with `Desktop` badge)

**Checkpoint**: All 15 existing NotallyX topics are cleanly migrated with platform badges and targeted platform-difference callouts.

---

## Phase 5: User Story 3 - View Automated, Theme-Adaptive, Expandable Screenshots (Priority: P2)

**Goal**: Provide a theme-adaptive expandable screenshot viewer, update NotallyX's Android screenshot copy task to target VitePress, add an automated promotional Desktop screenshot generator task, and wire generated Android + promotional Desktop screenshots into the homepage and feature pages.

**Independent Test**: Run `./gradlew :app:copyScreenshotsToDocumentation` and `./gradlew :desktopApp:copyDesktopScreenshotsToDocumentation`, run `cd documentation && GITHUB_PAGES=true npm run docs:build`, inspect light/dark switching on homepage & feature pages, and open/dismiss the lightbox modal via click and Escape.

### Implementation for User Story 3

- [ ] T025 [P] [US3] Implement theme-adaptive expandable screenshot component in `documentation/.vitepress/theme/components/ThemedScreenshot.vue`: support `light: string`, optional `dark?: string` (graceful single-theme fallback), `alt?: string`, `variant?: 'desktop' | 'phone'` (default `'desktop'`; phone variant bounded cleanly via max-width framing), `crop?: boolean` (default `false`), `expandable?: boolean` (default `true`), `maxWidth?: string`, and accessible high-resolution Teleport lightbox modal dismissible via close button, backdrop click, or `Escape` key
- [ ] T026 [P] [US3] Update `build-logic/src/main/kotlin/com/philkes/notallyx/buildlogic/ScreenshotsPlugin.kt` and `build-logic/src/main/kotlin/com/philkes/notallyx/buildlogic/tasks/CopyScreenshotsToDocumentationTask.kt` so `:app:copyScreenshotsToDocumentation` outputs generated English Android screenshots into `documentation/public/generated/screenshots/android` (updating task description from Docusaurus to VitePress without altering `copyScreenshotsToFastlane`)
- [ ] T027 [P] [US3] Create Compose Desktop offscreen promotional screenshot generator test in `desktopApp/src/desktopTest/kotlin/com/philkes/notallyx/desktop/screenshot/DesktopDocsScreenshotGeneratorTest.kt` using `ImageComposeScene` to render deterministic Light & Dark promotional PNGs (`DesktopNotesOverviewLight.png`, `DesktopNotesOverviewDark.png`, `DesktopSyncLight.png`, `DesktopSyncDark.png`) into a configurable output directory (`notallyx.desktop.screenshots.outputDir`)
- [ ] T028 [US3] Register Gradle task `copyDesktopScreenshotsToDocumentation` in `desktopApp/build.gradle.kts` (group `"documentation"`) that runs `DesktopDocsScreenshotGeneratorTest` targeting `documentation/public/generated/screenshots/desktop` (depends on T027)
- [ ] T029 [US3] Run `./gradlew :app:copyScreenshotsToDocumentation` (or copy current verified Android screenshots from `app/src/screenshotTestDebug` / `fastlane/metadata/android/en-US/images/phoneScreenshots` via the updated task) and `./gradlew :desktopApp:copyDesktopScreenshotsToDocumentation` to populate `documentation/public/generated/screenshots/android/` and `documentation/public/generated/screenshots/desktop/` (depends on T026, T028)
- [ ] T030 [US3] Embed `<ThemedScreenshot>` visuals in `documentation/index.md` (promotional Desktop Light/Dark hero), `documentation/quickstart/quick-start.md`, `documentation/features/rich-text.md`, `documentation/features/task-lists.md`, `documentation/features/labels.md`, `documentation/features/reminders.md`, `documentation/features/edit-actions.md`, `documentation/sync-backups/sync.md` (promotional Desktop Sync Light/Dark), `documentation/sync-backups/backups.md` (WebDAV SAF picker), `documentation/settings/settings.md`, and `documentation/settings/security-privacy.md` (depends on T025, T029)

**Checkpoint**: Automated Android + promotional Desktop screenshots render cleanly in Light/Dark themes with expandable lightbox previews.

---

## Phase 6: User Story 4 - Open Contextual Documentation Directly from NotallyX UI (Android & Desktop) (Priority: P2)

**Goal**: Implement centralized `DocsLinks` and reusable `DocsHelpButton` (`?`) across `:composeApp` (shared Android & Desktop), wire contextual help into all 7 high-value UI areas + existing About/WebDAV links, and verify everything with unit and cross-platform Compose UI tests.

**Independent Test**: Run `./gradlew :composeApp:testAndroidHostTest :composeApp:desktopTest :desktopApp:desktopTest :app:testDebugUnitTest` to verify every `DocsLinks` URL matches a real VitePress route and every `?` button across Settings, Sync, Import Other Apps, Swap Edit Actions, Reminders, and Labels triggers the expected documentation URL without crashing when browser launch fails.

### Tests for User Story 4

- [ ] T031 [P] [US4] Write unit tests for `DocsLinks` in `composeApp/src/commonTest/kotlin/com/philkes/notallyx/core/ui/platform/DocsLinksTest.kt` verifying `PRODUCTION_BASE_URL`, `url(path, base)` slash normalization, custom base override behavior, and that every constant matches its contracted VitePress route
- [ ] T032 [P] [US4] Write cross-platform Compose UI tests in `composeApp/src/commonTest/kotlin/com/philkes/notallyx/core/ui/components/DocsHelpButtonTest.kt` verifying `DocsHelpButton` rendering, localized accessibility label/testTag, click invocation, and contextual help buttons on `SettingsScreen`, `SyncSettingsScreen`, `NoteRemindersScreen`, and `ActionSelectionBottomSheet`

### Shared Core Infrastructure for User Story 4

- [ ] T033 [P] [US4] Add question-mark outline vector icon in `composeApp/src/commonMain/composeResources/drawable/help_outline.xml` and localized strings (`open_documentation`, `open_documentation_failed`) in `composeApp/src/commonMain/composeResources/values/strings.xml` (and mirror in `shared/src/androidMain/res/values/strings.xml` if Android `R.string` callers need them)
- [ ] T034 [P] [US4] Create centralized `DocsLinks` registry in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/core/ui/platform/DocsLinks.kt` with `expect fun platformDocsBaseUrlOverride(): String?`, plus platform actuals in `composeApp/src/androidMain/kotlin/com/philkes/notallyx/core/ui/platform/DocsLinks.android.kt` (returns `null`) and `composeApp/src/desktopMain/kotlin/com/philkes/notallyx/core/ui/platform/DocsLinks.desktop.kt` (reads `notallyx.docs.baseUrl` system property / `NOTALLYX_DOCS_BASE_URL` env var)
- [ ] T035 [P] [US4] Add `DOCS_HELP_BUTTON` (and section-specific help tags as needed) to `composeApp/src/commonMain/kotlin/com/philkes/notallyx/core/ui/views/TestTags.kt`
- [ ] T036 [US4] Create stateless Material 3 `DocsHelpButton` composable (with `TooltipBox`, `Res.drawable.help_outline`, localized `Res.string.open_documentation`, and Light/Dark `@Preview` functions) in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/core/ui/components/DocsHelpButton.kt` (depends on T033, T035)
- [ ] T037 [US4] Extend `SectionHeaderItem` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/core/ui/components/SectionHeaderItem.kt` with an optional `trailingContent: (@Composable () -> Unit)? = null` slot while keeping existing call sites source-compatible (depends on T036)

### UI Wiring Across All 7 Surfaces + Existing Links for User Story 4

- [ ] T038 [US4] Update `SettingsModel.kt` (`composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/settings/SettingsModel.kt`) to add `SettingsAction.OpenDocs(val url: String)` and optional `helpUrl: String? = null` on `SettingsDialogState.IconList`, then wire inline `DocsHelpButton` onto Synchronization (`DocsLinks.sync`), Backup (`DocsLinks.backups`), and Security (`DocsLinks.securityPrivacy`) section headers plus Import Other dialog `onHelpClick` in `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/settings/SettingsScreen.kt` (depends on T034, T036, T037)
- [ ] T039 [P] [US4] Extend `IconListDialog` expect/actual declarations (`composeApp/src/commonMain/kotlin/com/philkes/notallyx/core/ui/dialog/IconListDialog.kt`, `composeApp/src/androidMain/kotlin/com/philkes/notallyx/core/ui/dialog/IconListDialog.kt`, and `composeApp/src/desktopMain/kotlin/com/philkes/notallyx/core/ui/dialog/IconListDialog.kt`) with optional `onHelpClick: (() -> Unit)? = null` rendering `DocsHelpButton` in the dialog header row (depends on T036)
- [ ] T040 [US4] Update Android `SettingsViewModel.kt` (`composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/settings/SettingsViewModel.kt`) to handle `SettingsAction.OpenDocs(url)`, attach `helpUrl = DocsLinks.importOtherApps` when constructing the Import Other Apps `IconList` dialog, and replace hardcoded documentation URLs (`OpenDocumentation` → `DocsLinks.home`, WebDAV backup prompt → `DocsLinks.backupsWebdav`) (depends on T034, T038, T039)
- [ ] T041 [US4] Update Desktop `SettingsRoute.kt` (`composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/settings/SettingsRoute.kt`) and `desktopApp/src/desktopMain/kotlin/com/philkes/notallyx/desktop/DesktopNavDisplay.kt` to add `DocsHelpButton` (`DocsLinks.settings`) to Settings `TopAppBar` actions and handle `SettingsAction.OpenDocs`, `SettingsAction.OpenDocumentation`, `SettingsAction.OpenSourceCode`, and `SettingsAction.Donate` safely via `ShareHandler.openUrl` with graceful snackbar/feedback on launch failure (depends on T034, T036, T038)
- [ ] T042 [P] [US4] Wire `DocsHelpButton` (`DocsLinks.sync`) into Synchronization Settings top bar via `SyncSettingsModel.kt`, `SyncSettingsViewModel.kt`, `SyncSettingsScreen.kt`, and `SyncSettingsRoute.kt` under `composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/sync/` (opening via `ShareHandler.openUrl` with graceful failure feedback) (depends on T034, T036)
- [ ] T043 [P] [US4] Add optional `onHelpClick: (() -> Unit)? = null` to `ActionModalBottomSheet.kt` and `ActionSelectionBottomSheet.kt` (`composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/bottomsheet/`) rendering `DocsHelpButton` beside the Reset button in the sheet header, and wire `DocsLinks.editActions` in `EditorDialogs.kt` (`composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/editor/screens/EditorDialogs.kt`) and `AndroidEditorDialogs.kt` (`composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/editor/screens/AndroidEditorDialogs.kt`) (depends on T034, T036)
- [ ] T044 [P] [US4] Wire `DocsHelpButton` (`DocsLinks.reminders`) into `NoteRemindersScreen.kt` (`TopAppBar` actions), `CommonNoteRemindersRoute.kt`, `RemindersRoute.kt` (`composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/reminder/`), and `NoteRemindersRoute.kt` (`composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/reminder/NoteRemindersRoute.kt`), and wire `DocsHelpButton` (`DocsLinks.labels`) into Desktop `LabelsRoute.kt` (`composeApp/src/commonMain/kotlin/com/philkes/notallyx/feature/labels/LabelsRoute.kt`) (depends on T034, T036)
- [ ] T045 [US4] Add optional `onHelpClick: (() -> Unit)? = null` action to `MainScreen.kt` (`composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/main/MainScreen.kt`) `TopAppBar` and wire it in `NotallyApp.kt` (`composeApp/src/androidMain/kotlin/com/philkes/notallyx/feature/main/NotallyApp.kt`) for `NotallyNavKey.Settings` (`DocsLinks.settings`), `NotallyNavKey.Labels` (`DocsLinks.labels`), and `NotallyNavKey.Reminders` (`DocsLinks.reminders`) using `ShareHandler.openUrl` with toast fallback on failure (depends on T034, T036)
- [ ] T046 [US4] Add a JVM/host verification test in `composeApp/src/desktopTest/kotlin/com/philkes/notallyx/core/ui/platform/DocsLinksRouteIntegrityTest.kt` verifying that every route path in `DocsLinks` corresponds to an existing Markdown page under `documentation/` (preventing link drift between app and docs) (depends on T012, T024, T034)

**Checkpoint**: Contextual `?` help buttons work cleanly across Android and Desktop on all 7 UI areas plus updated About/WebDAV links, verified by automated tests.

---

## Phase 7: User Story 5 - Automated Publishing & Backward-Compatible Documentation Links (Priority: P3)

**Goal**: Publish the VitePress site automatically via GitHub Pages and provide zero-404 redirects (preserving hash fragments) for every legacy Docusaurus `/docs/*` URL.

**Independent Test**: Build with `cd documentation && GITHUB_PAGES=true npm run docs:build`, verify `documentation/.vitepress/dist/docs/features/backups/index.html` and all 15 other redirect shims exist and target valid built pages (with `#using-cloud-storagewebdav` normalized to `#using-cloud-storage-webdav`), and inspect `.github/workflows/deploy.yaml`.

### Implementation for User Story 5

- [ ] T047 [P] [US5] Create static HTML redirect shims under `documentation/public/docs/` covering all 16 legacy Docusaurus routes listed in `specs/010-vitepress-docs-migration/contracts/docs-site-map.md` (`intro`, `quick-start`, `settings`, `security-privacy`, `faq`, `contributing`, `category/features`, `architecture/kmp-desktop`, and `features/{rich-text,task-lists,labels,reminders,edit-actions,backups,sync,import-other-apps}`), preserving `window.location.hash` and normalizing `#using-cloud-storagewebdav` → `#using-cloud-storage-webdav` in `documentation/public/docs/features/backups/index.html`
- [ ] T048 [P] [US5] Update `.github/workflows/deploy.yaml` from yarn/Docusaurus to Node.js 22 + `npm ci` + `GITHUB_PAGES=true npm run docs:build` in `documentation/`, uploading `documentation/.vitepress/dist` to GitHub Pages (triggered on `main` pushes modifying `documentation/**` or `.github/workflows/deploy.yaml`, plus `workflow_dispatch`)

**Checkpoint**: Automated GitHub Pages deployment and legacy link continuity are ready.

---

## Phase 8: Polish & Cross-Cutting Concerns

**Purpose**: Governance alignment, code formatting, and full end-to-end validation per `quickstart.md`.

- [ ] T049 [P] Amend `.specify/memory/constitution.md` (MINOR `v1.0.0` → `v1.1.0`, updating Documentation constraint from Docusaurus to VitePress under `/documentation`) and update the App Documentation & Directory Map sections in `AGENTS.md`
- [ ] T050 [P] Verify and update `README.md` if any broken documentation image or URL references (e.g., `documentation/static/img/kofi_donate.svg` or legacy `/docs/` paths) were affected by the migration
- [ ] T051 Run `./gradlew ktfmtFormat` and execute full verification suite from `specs/010-vitepress-docs-migration/quickstart.md`: `cd documentation && npm ci && GITHUB_PAGES=true npm run docs:build`, `./gradlew :composeApp:testAndroidHostTest :composeApp:desktopTest :desktopApp:desktopTest :app:testDebugUnitTest`, and static audit confirming zero `android.*` imports in `commonMain`/`desktopMain`/`desktopApp/`

---

## Dependencies & Execution Order

### Phase Dependencies

- **Phase 1 (Setup)**: No dependencies — start immediately.
- **Phase 2 (Foundational)**: Depends on Phase 1 (`T001`–`T004`) — BLOCKS all documentation stories (`US1`, `US2`, `US3`, `US5`).
- **Phase 3 (US1 — Homepage, Smart Download & Installation)**: Depends on Phase 2 (`T005`–`T007`).
- **Phase 4 (US2 — Migrated Feature Guides)**: Depends on Phase 2 (`T005`–`T007`); can run in parallel with `US1` and `US4`.
- **Phase 5 (US3 — Automated Screenshots & `ThemedScreenshot`)**: `T025`–`T028` depend on Phase 2 (can start in parallel with `US1`/`US2`); `T030` embeds screenshots into pages from `US1`/`US2`.
- **Phase 6 (US4 — In-App Contextual `?` Help)**: Independent of VitePress build for core UI (`T031`–`T045`), except `T046` (route integrity test against `documentation/`) which runs after `US1` & `US2` pages exist.
- **Phase 7 (US5 — CI Deploy & Legacy Redirects)**: Depends on Phase 2 (`T005`) and final route names from `US1`/`US2`.
- **Phase 8 (Polish)**: Depends on all desired user stories being complete.

### Parallel Opportunities

- **Within US1**: `T008` (`useLatestRelease.ts`), `T009` (`InstallCommand.vue`), `T011` (`index.md`), and `T012` (`installation.md`) can run in parallel.
- **Within US2**: All 12 Markdown migration tasks (`T013`–`T024`) edit distinct files and can execute in parallel!
- **Within US3**: `T025` (`ThemedScreenshot.vue`), `T026` (`build-logic` Android copy task), and `T027` (Desktop screenshot generator test) can run in parallel.
- **Within US4**: `T031`, `T032`, `T033`, `T034`, `T035` can all run in parallel; after `T036`/`T037`, UI integrations `T039`, `T042`, `T043`, `T044` can run in parallel.
- **Within US5**: `T047` (redirect shims) and `T048` (`deploy.yaml`) can run in parallel.

---

## Parallel Example: User Story 2 (Migrating Feature Guides)

```bash
# All independent feature guides can be authored concurrently once Phase 2 is done:
Task T015: "Migrate Rich Text Formatting guide to documentation/features/rich-text.md"
Task T016: "Migrate Task Lists guide to documentation/features/task-lists.md"
Task T017: "Migrate Labels & Organization guide to documentation/features/labels.md"
Task T018: "Migrate Reminders guide to documentation/features/reminders.md"
Task T019: "Migrate Customizing Edit Actions guide to documentation/features/edit-actions.md"
Task T020: "Migrate Cross-Device Synchronization guide to documentation/sync-backups/sync.md"
Task T021: "Migrate Backups & Restore guide to documentation/sync-backups/backups.md"
```

---

## Implementation Strategy

### MVP First (User Story 1 + User Story 2)
1. Complete **Phase 1 (Setup)** + **Phase 2 (Foundational)**.
2. Complete **Phase 3 (US1)** → Validate homepage, Smart Download button (Android Play Store + Desktop Clapi behavior), local search, and Installation guide.
3. Complete **Phase 4 (US2)** → Validate all 15 migrated pages with `Android`/`Desktop` badges and difference callout boxes via `npm run docs:build`.

### Full Delivery (Incremental)
4. Add **Phase 5 (US3)** → Automated Android + promotional Desktop screenshots & expandable theme-adaptive `ThemedScreenshot`.
5. Add **Phase 6 (US4)** → Shared `DocsLinks` + `DocsHelpButton` (`?`) across all 7 UI areas on Android & Desktop + automated unit/UI/route-integrity tests.
6. Add **Phase 7 (US5)** → Legacy `/docs/*` redirect shims + updated GitHub Pages workflow.
7. Finish **Phase 8 (Polish)** → Constitution/AGENTS/README alignment, `ktfmtFormat`, and full verification run.
