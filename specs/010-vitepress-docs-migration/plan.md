# Implementation Plan: Documentation Site Migration & Contextual In-App Help

**Branch**: `010-vitepress-docs-migration` | **Date**: 2026-12-11 | **Spec**: [spec.md](./spec.md)  
**Input**: Feature specification from `/specs/010-vitepress-docs-migration/spec.md`

---

## Summary

Migrate NotallyX's public documentation site in-place under `documentation/` from Docusaurus to **VitePress**, adopting Clapi's proven structure, visual polish, local fuzzy search, clickable navigation groups, auto-scrolling sidebar, theme-adaptive expandable screenshots (`ThemedScreenshot`), dynamic latest-release resolution (`useLatestRelease`), copyable install commands (`InstallCommand`), and platform-aware `SmartDownloadButton` (linking directly to **Google Play Store** on Android with **F-Droid / IzzyOnDroid / GitHub APK** in the menu, and mirroring Clapi's OS-detecting installer experience on Windows/macOS/Linux Desktop).

All 15 existing NotallyX documentation pages are consolidated cleanly into four Clapi-aligned sections (**Quickstart**, **Features**, **Sync & Backups**, **Settings & About**), tagging every feature page with `Android` and/or `Desktop` platform badges and placing callout hint boxes strictly where Android and Desktop behavior diverges. Automated screenshot pipelines export generated Android screenshots (updating `CopyScreenshotsToDocumentationTask`) plus selective promotional Desktop screenshots into `documentation/public/generated/screenshots/`. Static legacy redirect shims under `documentation/public/docs/` preserve backward compatibility with older app links.

Inside the NotallyX application (`:composeApp` and `:desktopApp`), introduce a shared, KMP-clean `DocsLinks` URL registry and standardized `DocsHelpButton` (`?`) composable across 7 high-value UI surfaces (Settings top bar, Settings Sync/Backup/Security section headers, Synchronization Settings, Import from Other Apps dialog, Swap/Customize Edit Actions sheet, Reminders screens, and Labels Management) plus updated About/WebDAV links, all following NotallyX's Compose-First MVI architecture.

---

## Technical Context

**Language/Version**: TypeScript / Vue 3 (VitePress `^1.6.3`, Node.js 22, npm 10) for `documentation/`; Kotlin 2.4.20 (JVM 17, KMP Android + Desktop) for `:composeApp`, `:desktopApp`, and `:build-logic`.  
**Primary Dependencies**:
- Docs site: `vitepress ^1.6.3` (built-in MiniSearch local search, Shiki syntax highlighting, Vue 3 SFC theme components).
- App UI: Jetpack Compose / Compose Multiplatform Material 3 (`:composeApp`), existing `ShareHandler.openUrl(url)` (`AndroidShareHandler` / `DesktopShareHandler`), Compose Resources (`Res.string.*`, `Res.drawable.*`).
- Screenshot pipelines: Existing Android Compose Preview Screenshot Testing plugin (`app/src/screenshotTestDebug` + `build-logic` `ScreenshotsPlugin`), Compose Desktop offscreen rendering (`ImageComposeScene` via existing Skiko runtime in `:desktopApp:desktopTest`).

**Storage**: Static Markdown/assets in `documentation/`; `sessionStorage` client cache (15-min TTL) for GitHub Releases API in docs site; zero Room database or preference schema changes in the app.  
**Testing**:
- Docs site: `GITHUB_PAGES=true npm run docs:build` (VitePress dead-link & production build validation) + Node/script link & redirect verification.
- App: Cross-platform unit & Compose UI tests (`:composeApp:testAndroidHostTest`, `:composeApp:desktopTest`, `:desktopApp:desktopTest`, `:app:testDebugUnitTest`), Roborazzi/Preview visual checks, and `ktfmtFormat`.

**Target Platform**: Static web site hosted on GitHub Pages (`https://crustack.github.io/NotallyX/`); NotallyX Android (API 24–37) and Desktop (Windows x64, macOS arm64/x64, Linux amd64/x86_64).  
**Project Type**: Static documentation web site + Kotlin Multiplatform mobile/desktop UI enhancement + Gradle build-logic screenshot pipeline update.  
**Performance Goals**: Instant local fuzzy search (<100ms query response), static site cold load with zero external analytics/trackers, zero main-thread blocking when launching documentation URLs in-app.  
**Constraints**:
- Zero third-party analytics/telemetry in docs or app (Privacy-First principle).
- Zero `android.*` imports in `commonMain`, `desktopMain`, `desktopApp/`.
- Zero XML layouts; 100% Compose Material 3 with localized string resources (`Res.string.*`).
- Zero breaking changes to existing Fastlane screenshot pipeline (`copyScreenshotsToFastlane`).
- Backward-compatible redirects for shipped legacy `/docs/*` URLs (including `#using-cloud-storagewebdav`).

**Scale/Scope**: 16 VitePress documentation pages (homepage + 15 migrated/consolidated guides), 16 legacy redirect shims, 4 custom Vue theme components + 1 composable, 1 updated Android screenshot Gradle task + 1 Desktop promotional screenshot generator task, 1 shared `DocsLinks` registry + 1 `DocsHelpButton` composable wired across 7 UI areas + 2 existing link call sites.

---

## Constitution Check

*GATE: Evaluated before Phase 0 research and re-checked after Phase 1 design.*

| Principle / Constraint | Pre-Research Status | Post-Design Status | Verification Notes |
|---|---|---|---|
| **I. Compose-First UI & Zero XML** | PASS | PASS | `DocsHelpButton` and all modified screens/dialogs/sheets are 100% Compose Material 3 with `@Preview` (light & dark) and localized `Res.string.*` resources. |
| **II. Feature-First MVI & 4-File Feature Quad** | PASS | PASS | Settings & Sync screens dispatch help clicks via single `onAction` (`SettingsAction.OpenDocs`, `SyncSettingsAction.OpenDocs`) emitting `OpenBrowser(url)` side effects. No fragmented lambda bags added to screens. |
| **III. Data Integrity & Non-Destructive Storage** | PASS | PASS | No Room entity, DAO, or preference storage modifications. |
| **IV. Privacy-First & Offline-First Security** | PASS | PASS | Local MiniSearch (zero external tracking/analytics); in-app browser launches occur strictly on explicit user tap/click. |
| **V. Strict Thread & Concurrency Discipline** | PASS | PASS | No blocking I/O on Main thread; `ShareHandler.openUrl` dispatches OS intent/browse cleanly in `runCatching`. |
| **VI. Comprehensive Multi-Layer Testing** | PASS | PASS | Unit tests for `DocsLinks` (including verifying every link matches a generated doc page), cross-platform Compose UI tests for `DocsHelpButton` placements on Android Host & Desktop, and VitePress production build verification. |
| **VII. Code Health, Formatting & Idiomatic Kotlin** | PASS | PASS | All Kotlin edits formatted with `./gradlew ktfmtFormat`; explicit `runCatching` handling in URL launchers; zero `android.*` imports in `commonMain`/`desktopMain`. |
| **Architecture Constraint: Documentation Toolchain** | **AMENDMENT REQUIRED** | **RESOLVED VIA PLANNED AMENDMENT** | Constitution v1.0.0 line 91 currently specifies "Docusaurus website under `/documentation`". User explicitly mandated migrating `/documentation` to VitePress. Tracked in Complexity Tracking below; constitution will be formally amended (`v1.0.0` → `v1.1.0`) alongside `AGENTS.md` during implementation. |

---

## Project Structure

### Documentation (this feature)

```text
specs/010-vitepress-docs-migration/
├── plan.md                             # This file
├── research.md                         # Phase 0 research decisions & rationale
├── data-model.md                       # Phase 1 entities, release model, DocsLinks schema
├── quickstart.md                       # Phase 1 runnable validation & test guide
├── contracts/
│   ├── docs-site-map.md                # Full VitePress nav/sidebar, badges, hints, redirects
│   └── in-app-help-contract.md         # DocsLinks, DocsHelpButton, UI placement & MVI contract
└── tasks.md                            # Phase 2 output (/speckit-tasks — not created yet)
```

### Source Code (repository root)

```text
documentation/                          # Migrated VitePress site (replaces Docusaurus in-place)
├── package.json                        # vitepress ^1.6.3, docs:dev / docs:build / docs:preview
├── package-lock.json                   # npm lockfile for deterministic CI (replaces yarn.lock)
├── .vitepress/
│   ├── config.mts                      # Site config, nav, sidebars, MiniSearch, gradle.properties version
│   └── theme/
│       ├── index.ts                    # Theme extension, nav group click-through, sidebar auto-scroll
│       ├── custom.css                  # NotallyX Material 3 brand tokens, badges, hero & layout CSS
│       ├── composables/
│       │   └── useLatestRelease.ts     # GitHub Releases API resolver + 15m cache + gradle fallback
│       └── components/
│           ├── SmartDownloadButton.vue # Android→Play Store (+ F-Droid/APK), Desktop→Clapi behavior
│           ├── InstallCommand.vue      # Copyable install commands + direct download links
│           └── ThemedScreenshot.vue    # Light/dark adaptive screenshot + phone/desktop framing + lightbox
├── public/
│   ├── logo.png                        # NotallyX app icon
│   ├── favicon.ico                     # Favicon
│   ├── img/
│   │   └── webdav.png                  # SAF WebDAV file picker guide image
│   ├── generated/
│   │   └── screenshots/
│   │       ├── android/                # Populated by :app:copyScreenshotsToDocumentation
│   │       └── desktop/                # Populated by :desktopApp:copyDesktopScreenshotsToDocumentation
│   └── docs/                           # Static HTML redirect shims for legacy Docusaurus URLs
│       ├── intro/index.html
│       ├── quick-start/index.html
│       ├── settings/index.html
│       ├── security-privacy/index.html
│       ├── faq/index.html
│       ├── contributing/index.html
│       ├── category/features/index.html
│       ├── architecture/kmp-desktop/index.html
│       └── features/
│           ├── rich-text/index.html
│           ├── task-lists/index.html
│           ├── labels/index.html
│           ├── reminders/index.html
│           ├── edit-actions/index.html
│           ├── backups/index.html      # Preserves & normalizes #using-cloud-storagewebdav
│           ├── sync/index.html
│           └── import-other-apps/index.html
├── index.md                            # Home layout: Hero (Desktop screenshot) + Feature cards
├── quickstart/
│   ├── installation.md                 # Android (Play/F-Droid/Izzy/APK) + Desktop (Win/macOS/Linux)
│   ├── quick-start.md                  # Getting started guide
│   └── import-other-apps.md            # Keep, Evernote, Quillpad, Notally, MD/TXT/JSON
├── features/
│   ├── rich-text.md                    # [Android] [Desktop]
│   ├── task-lists.md                   # [Android] [Desktop]
│   ├── labels.md                       # [Android] [Desktop]
│   ├── reminders.md                    # [Android] [Desktop] + Android-only alarms/status-bar hint
│   └── edit-actions.md                 # [Android] [Desktop] + platform media/action hint
├── sync-backups/
│   ├── sync.md                         # [Android] [Desktop] + LAN HTTP hint + Desktop screenshots
│   └── backups.md                      # [Android] [Desktop] + Android-only SAF/periodic hint
└── settings/
    ├── settings.md                     # [Android] [Desktop] + Android-only widgets/lock/secure hint
    ├── security-privacy.md             # [Android] [Desktop] + Android-only lock/flag + Desktop paths
    └── about/
        ├── faq.md
        ├── contributing.md
        └── kmp-desktop.md

build-logic/src/main/kotlin/com/philkes/notallyx/buildlogic/
├── ScreenshotsPlugin.kt                # Update copyScreenshotsToDocumentation output dir to VitePress public
└── tasks/
    └── CopyScreenshotsToDocumentationTask.kt

desktopApp/
├── build.gradle.kts                    # Register copyDesktopScreenshotsToDocumentation task
└── src/desktopTest/kotlin/com/philkes/notallyx/desktop/screenshot/
    └── DesktopDocsScreenshotGeneratorTest.kt   # Renders promotional Light/Dark Desktop PNGs via ImageComposeScene

composeApp/src/
├── commonMain/
│   ├── composeResources/
│   │   ├── drawable/help_outline.xml   # Crisp 24dp question-mark outline vector icon
│   │   └── values/strings.xml          # open_documentation, open_documentation_failed
│   └── kotlin/com/philkes/notallyx/
│       ├── core/ui/
│       │   ├── platform/DocsLinks.kt   # Centralized URL registry + expect platformDocsBaseUrlOverride()
│       │   ├── components/
│       │   │   ├── DocsHelpButton.kt   # Reusable Material 3 '?' help IconButton + TooltipBox
│       │   │   └── SectionHeaderItem.kt # Optional trailingContent slot for inline '?' buttons
│       │   ├── dialog/IconListDialog.kt # Optional onHelpClick header button
│       │   └── views/TestTags.kt       # Add DOCS_HELP_BUTTON test tags
│       └── feature/
│           ├── settings/               # SettingsModel (OpenDocs), SettingsScreen (section '?' + Import dialog helpUrl), SettingsRoute (Desktop TopAppBar '?' + OpenDocumentation/OpenDocs wiring)
│           ├── sync/                   # SyncSettingsModel/Screen/Route (TopAppBar '?')
│           ├── editor/bottomsheet/     # ActionModalBottomSheet & ActionSelectionBottomSheet (header '?')
│           ├── labels/                 # LabelsRoute (Desktop TopAppBar '?')
│           └── reminder/               # RemindersRoute (Desktop TopAppBar '?') & NoteRemindersScreen (TopAppBar '?')
├── androidMain/kotlin/com/philkes/notallyx/
│   ├── core/ui/platform/DocsLinks.android.kt
│   ├── core/ui/dialog/IconListDialog.kt        # Render optional DocsHelpButton in AlertDialog title row
│   └── feature/
│       ├── main/MainScreen.kt                  # Optional onHelpClick in TopAppBar for Settings/Labels/Reminders
│       ├── main/NotallyApp.kt                  # Wire DocsLinks URLs for Settings/Labels/Reminders TopAppBar
│       └── settings/SettingsViewModel.kt       # Handle OpenDocs, update OpenDocumentation & WebDAV URLs via DocsLinks
├── desktopMain/kotlin/com/philkes/notallyx/
│   ├── core/ui/platform/DocsLinks.desktop.kt   # System property / env var override support
│   └── core/ui/dialog/IconListDialog.kt        # Render optional DocsHelpButton in Desktop dialog header
└── commonTest/kotlin/com/philkes/notallyx/
    ├── core/ui/platform/DocsLinksTest.kt       # Unit tests for URL resolution, overrides, route validity
    └── core/ui/components/DocsHelpButtonTest.kt # Cross-platform Compose UI tests for '?' buttons

.github/workflows/deploy.yaml           # Updated from yarn/Docusaurus to npm/VitePress (Node 22)
.specify/memory/constitution.md         # Minor amendment v1.0.0 → v1.1.0 (Docusaurus → VitePress)
AGENTS.md                               # Update documentation section reference to VitePress
```

**Structure Decision**: Keep the VitePress site inside the existing `documentation/` directory to avoid colliding with internal engineering notes in `docs/`. Share `DocsLinks` and `DocsHelpButton` in `:composeApp/commonMain` so Android and Desktop share identical URL mappings, icons, localized tooltips, and tests with zero `android.*` leakage.

---

## Complexity Tracking

| Violation | Why Needed | Simpler Alternative Rejected Because |
|---|---|---|
| Constitution Amendment (Line 91: Docusaurus → VitePress under `/documentation`) | The user explicitly requested migrating NotallyX's documentation site from Docusaurus to VitePress to match Clapi's documentation experience and architecture. | Keeping Docusaurus directly contradicts the user's core requirement. Amending Constitution line 91 (MINOR `1.0.0` → `1.1.0`) and `AGENTS.md` keeps governance accurate and clean. |
