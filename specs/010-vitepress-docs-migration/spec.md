# Feature Specification: Documentation Site Migration & Contextual In-App Help

**Feature Branch**: `010-vitepress-docs-migration`

**Created**: 2026-12-11

**Status**: Draft

**Input**: User description: "Look at /home/user/IdeaProjects/Clapi/docs — It's a documentation page for another application of mine, a Postman clone, called Clapi. I like its documentation better than NotallyX current one. I want to use vitepress the same way as for Clapi. It should follow same structure etc. Since NotallyX is available for android and desktop, in the documentation pages describing explicit features should be tagged with Desktop and/or Android badge to show which version supports it. Only for special functionality differences show hint boxes at corresponding places. For screenshots you could mostly stick with android screenshots, only for some promotional ones maybe include some general desktop ones. I want the same kind of generated screenshots to be in the documentation, but this is generally already in place in NotallyX I think. Migrate NotallyX docs to be more aligned with Clapi's. You do not need to include every little detail about each feature. Take what NotallyX current documentation already provides and make it more aligned with Clapi docs style. Also think about where in the UI's we could show question mark buttons or similar to link to corresponding docs pages."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Discover, Download, and Navigate NotallyX Documentation (Priority: P1)

A new or existing user opens the NotallyX documentation website to learn what the app offers, download the right build for their device, and quickly find answers using clean navigation and search.

On arrival, the user lands on a modern, dark-first (with light/dark theme toggle) homepage featuring NotallyX's name and logo, a concise value proposition, a promotional app showcase visual, primary call-to-action buttons, and a scannable grid of feature cards linking into core guides. The top navigation bar offers organized section dropdowns (where clicking a top-level section opens its first page), instant client-side fuzzy search, social/community links (GitHub and Ko-fi support), and a platform-aware **Download** button that detects whether the visitor is on Android, Windows, macOS, or Linux and recommends the matching store or installer while still exposing all platform downloads.

**Why this priority**: The homepage, navigation, search, and platform-aware download experience form the primary entry point for every documentation visitor and establish the Clapi-aligned structure and visual identity.

**Independent Test**: Open the built documentation site in a browser on desktop and mobile viewports, toggle light/dark mode, search for a keyword (e.g., "WebDAV" or "subtasks"), navigate across top-level sections and sidebar groups, and interact with the platform-aware Download button menu to verify all platform links and fallback behavior.

**Acceptance Scenarios**:

1. **Given** a visitor opens the documentation homepage, **When** the page loads, **Then** they see the NotallyX hero section (title, logo, tagline, promotional screenshot, primary action links) and a structured grid of clickable feature cards leading to core documentation pages.
2. **Given** a visitor views the top navigation bar on Android or on a desktop browser (Windows, macOS, or Linux), **When** they interact with the platform-aware Download control, **Then** on Android the primary Download button links directly to the Google Play Store (with F-Droid, IzzyOnDroid, and direct GitHub APK available in the dropdown), while on Desktop it behaves like Clapi's Smart Download button—detecting Windows, macOS, or Linux, highlighting the recommended installer at the top, resolving the latest release assets, and exposing all platform downloads plus links to the Installation page and GitHub Releases.
3. **Given** a visitor types a query into the documentation search box, **When** results appear, **Then** matching pages and headings from across the entire documentation site are returned immediately without requiring external search services.
4. **Given** a visitor clicks a top-level navigation group or navigates between subpages, **When** the destination page opens, **Then** the section-specific sidebar displays the relevant page hierarchy and automatically scrolls the active page into view.

---

### User Story 2 - Read Migrated Feature Guides with Platform Badges & Difference Callouts (Priority: P1)

A user using NotallyX on Android, Desktop, or both reads any feature documentation page to understand how a capability works on their platform without wading through unnecessary detail or guessing whether a feature exists on their device.

All existing NotallyX documentation content—Quick Start, Installation, Importing from Other Apps, Rich Text Formatting, Task Lists & Subtasks, Labels & Organization, Reminders, Customizing Edit Actions, Cross-Device Synchronization (WebDAV & Local Folder), Backups & Restore, Settings, Security & Privacy, FAQ, Contributing, and Desktop Architecture—is migrated into a clean, Clapi-aligned hierarchy with concise, scannable prose. Every page describing a user-facing feature displays clear **Android** and/or **Desktop** platform badges directly beneath the page title. Dedicated callout hint boxes appear **only** where notable platform-specific differences exist (for example, Android-only Biometric/PIN app lock, Secure Flag, Home Screen Widgets, Pin Note to Status Bar, Storage Access Framework WebDAV mounts, audio recording vs. playback, or Desktop keyboard shortcuts and OS data directories).

**Why this priority**: Clear, accurate, platform-aware documentation of existing features is the core purpose of the migration and directly answers what works on Android vs. Desktop.

**Independent Test**: Visit every migrated documentation page across all top-level sections, verify that existing NotallyX guidance is preserved concisely without broken internal links, verify that every feature page carries accurate Android and/or Desktop badges, and verify that platform-difference callouts appear only where behavior diverges between platforms.

**Acceptance Scenarios**:

1. **Given** a user opens any feature documentation page (e.g., Rich Text Formatting, Task Lists, Labels & Organization, Reminders, Customizing Edit Actions, Cross-Device Synchronization, Backups, Import from Other Apps, Settings, or Security & Privacy), **When** the page renders, **Then** platform availability badges (`Android`, `Desktop`, or both as applicable) are prominently displayed right under the page heading.
2. **Given** a feature behaves identically across Android and Desktop (e.g., basic rich text formatting or checklist creation), **When** the user reads the guide, **Then** the instructions remain concise and free of redundant platform callouts.
3. **Given** a feature has a meaningful platform difference (e.g., Android-only Home Screen Widgets, Biometric/PIN lock, Secure Flag, Pin to Status Bar, SAF WebDAV mounts, or Desktop-specific local storage paths), **When** the user reads that section, **Then** a visually distinct callout hint box clearly explains the platform-specific behavior or limitation right at the relevant place.
4. **Given** a user opens the Installation page, **When** they choose their platform (Android, Windows, macOS, or Linux), **Then** they find clear download links, copyable installation commands where applicable, system requirements, and release artifact details that reflect the latest release with a sensible fallback.

---

### User Story 3 - View Automated, Theme-Adaptive, Expandable Screenshots (Priority: P2)

A user reading the homepage or feature documentation views crisp, up-to-date product screenshots that match their chosen light or dark reading theme and can expand any screenshot into a full-resolution overlay to inspect UI details.

Feature pages primarily display automatically generated Android screenshots sourced from NotallyX's automated screenshot pipeline so visuals stay synchronized with the app over time. Selected promotional slots (such as the homepage hero and key multi-platform showcase areas like Overview/Sync) include general Desktop screenshots alongside or complementing Android visuals to illustrate NotallyX's cross-platform experience.

**Why this priority**: Visual clarity and automated screenshot freshness are signature strengths of Clapi's documentation and prevent documentation screenshots from going stale.

**Independent Test**: Trigger the automated screenshot copy/refresh workflow, build the documentation site, inspect screenshots across light and dark modes on the homepage and feature pages, and open/dismiss the high-resolution lightbox preview via click and keyboard Escape.

**Acceptance Scenarios**:

1. **Given** a user views a documentation page containing a theme-adaptive screenshot, **When** they switch the documentation site between Light and Dark themes, **Then** screenshots with both light and dark variants automatically switch to match the active theme.
2. **Given** a user clicks or taps an expandable screenshot, **When** the lightbox modal opens, **Then** a high-resolution view of the screenshot is displayed with its caption, and the user can close it by clicking the close button, clicking the backdrop, or pressing Escape.
3. **Given** a maintainer refreshes generated app screenshots, **When** the automated screenshot sync task runs, **Then** the generated Android screenshots (and any generated promotional Desktop screenshots) are placed into the documentation site's generated screenshots location without manual file renaming or copying.
4. **Given** a visitor views the homepage or cross-platform showcase pages, **When** the promotional visuals load, **Then** Desktop promotional screenshots are clearly presented while feature-detail pages remain focused primarily on Android screenshots.

---

### User Story 4 - Open Contextual Documentation Directly from NotallyX UI (Android & Desktop) (Priority: P2)

While configuring or using NotallyX on Android or Desktop, a user encounters an unfamiliar or advanced feature and taps or clicks a subtle, consistent question-mark (`?`) help button to jump straight to the exact corresponding documentation page in their web browser.

Help buttons are placed thoughtfully in high-value, non-intrusive locations across the shared UI (and platform-specific surfaces where appropriate) without cluttering note-taking or reading canvases:

1. **Settings screen — Top bar**: Opens the Settings documentation page.
2. **Settings screen — Complex section headers**: Inline `?` buttons beside the **Synchronization**, **Backup / Auto-Backup**, and **Security** section headers, linking directly to Cross-Device Synchronization, Backups & Restore, and Security & Privacy documentation respectively.
3. **Synchronization Settings screen — Top bar**: Opens the Cross-Device Synchronization (WebDAV & Local Folder) setup guide.
4. **Import Notes from Other Apps dialog — Dialog header**: Opens the Import from Other Apps guide (explaining export steps for Google Keep Takeout, Evernote, Quillpad, original Notally, Markdown, Plain Text, and JSON).
5. **Customize / Swap Edit Actions sheet — Header**: Opens the Customizing Edit Actions guide.
6. **Reminders Overview & Note Reminders screens — Top bar**: Opens the Reminders guide.
7. **Labels Management screen — Top bar**: Opens the Labels & Organization guide.
8. **Existing documentation entry points**: **Settings → About → Documentation** (available consistently on both Android and Desktop) and the Backup/WebDAV help prompt both link to the new documentation URLs through the same centralized link catalog.

**Why this priority**: Contextual help buttons dramatically reduce user friction on complex workflows (WebDAV sync, third-party imports, auto-backups, security, and action customization) and align NotallyX's UX with Clapi's in-app documentation integration.

**Independent Test**: On both Android and Desktop builds, navigate to each screen/dialog listed above, verify the `?` help button renders cleanly with an accessible label/tooltip without crowding existing controls, trigger each button, and confirm it requests the exact corresponding documentation URL (and handles missing-browser environments gracefully).

**Acceptance Scenarios**:

1. **Given** a user opens Synchronization Settings on Android or Desktop, **When** they tap or click the `?` help button in the header, **Then** their system browser opens directly to the Cross-Device Synchronization documentation page.
2. **Given** a user opens the Import Notes from Other Apps dialog or the Customize/Swap Edit Actions sheet, **When** they activate the `?` help button in the dialog/sheet header, **Then** their system browser opens directly to the Import from Other Apps or Customizing Edit Actions documentation page respectively.
3. **Given** a user browses the Settings screen, **When** they activate the `?` help button in the Settings top bar or beside the Synchronization, Backup/Auto-Backup, or Security section headers, **Then** their system browser opens to the matching Settings, Sync, Backups, or Security & Privacy documentation page.
4. **Given** a user opens the Labels Management screen or a Reminders screen, **When** they activate the `?` help button in the header, **Then** their system browser opens to the Labels & Organization or Reminders documentation page respectively.
5. **Given** a user taps **Settings → About → Documentation** or the WebDAV/cloud backup help link on Android or Desktop, **When** the link is triggered, **Then** the browser navigates to the updated documentation site URL rather than a broken legacy path.
6. **Given** a user is writing or reading inside the main Notes list or Note Editor canvas, **When** they view the screen, **Then** the primary writing canvas remains clean and uncluttered (no intrusive help icons inside the text/list editing area).

---

### User Story 5 - Automated Publishing & Backward-Compatible Documentation Links (Priority: P3)

A maintainer updates documentation content or visuals on the main branch and the documentation site automatically builds and publishes to the public NotallyX documentation URL, while existing external links (from older app versions, README badges, or community posts) remain valid or redirect cleanly.

**Why this priority**: Keeps documentation continuously deployable with zero manual steps and prevents breaking bookmarks or links embedded in already-released versions of NotallyX.

**Independent Test**: Run the documentation build and link verification check locally or via CI workflow, verify clean zero-error static output, and verify that key legacy `/docs/...` URLs (especially links shipped in earlier app versions such as `/docs/features/backups`) redirect to their corresponding new pages.

**Acceptance Scenarios**:

1. **Given** documentation changes are pushed to the main branch (or a manual deployment is triggered), **When** the automated publishing workflow runs, **Then** the new documentation site builds cleanly and deploys to the public GitHub Pages site at `/NotallyX/`.
2. **Given** an older version of NotallyX or an external bookmark opens a legacy documentation URL (such as `/NotallyX/docs/features/backups`, `/NotallyX/docs/quick-start`, or `/NotallyX/docs/settings`), **When** the browser visits that URL, **Then** the user is automatically redirected to the corresponding page in the migrated documentation site rather than hitting a 404 page.

---

### Edge Cases

- **Offline / rate-limited release lookup on the docs site**: If the live latest-release lookup on the documentation site fails due to offline access or API rate limits, the Smart Download button and Installation page MUST fall back gracefully to the configured build version and the public GitHub Releases page without broken links or UI errors.
- **Unrecognized or mobile browser OS detection**: If the visitor's platform cannot be reliably detected (or is iOS / another unsupported OS), the Smart Download button MUST fall back cleanly to displaying the full list of supported Android and Desktop installation options and the GitHub Releases link.
- **Single-theme screenshots**: If a specific screenshot only has a single theme capture available (e.g., an Android light-only or dark-only promo capture), it MUST still render cleanly in both light and dark documentation themes without broken image icons or invisible contrast.
- **Missing browser / URL launch failure in-app**: When a user activates an in-app `?` help button on a device or desktop environment without a default web browser (or where launching a browser fails), the app MUST fail gracefully (e.g., showing a non-crashing user feedback message) rather than crashing.
- **Platform-specific UI parity for help buttons**: On Desktop, where certain Android-only screens or settings (such as Biometric Lock or Home Screen Widgets) are hidden, help buttons MUST only appear on UI sections actually present on that platform, and every visible help button MUST point to a live, valid page on the migrated site.
- **Reduced motion & accessibility**: Decorative homepage animations MUST respect the user's reduced-motion preference, and all interactive controls (navigation menus, lightbox modal, download dropdown, in-app `?` help buttons) MUST provide accessible labels/tooltips and keyboard dismissibility where applicable.
- **Legacy site artifacts**: Sample boilerplate files from the previous documentation setup (such as unused sample blog posts and obsolete site configurations) MUST NOT leak into the migrated site or search index.

## Requirements *(mandatory)*

### Functional Requirements

#### Documentation Platform, Structure & Navigation
- **FR-001**: The NotallyX public documentation site under `documentation/` MUST be migrated from its previous site generator to VitePress, following the structure, visual design language, clean URLs, and interactive experience established by Clapi's documentation site, adapted to NotallyX's brand identity and color palette.
- **FR-002**: The site MUST provide a dark-first default appearance with a Light/Dark mode toggle and full visual styling support for both themes.
- **FR-003**: The homepage MUST present a hero section (NotallyX name with logo, concise headline and tagline, promotional visual, and primary action buttons) followed by a structured grid of clickable feature cards linking to core documentation pages.
- **FR-004**: Top-level navigation MUST organize content into clear, Clapi-aligned groups — **Quickstart** (Installation, Quick Start, Import from Other Apps), **Features** (Rich Text Formatting, Task Lists & Subtasks, Labels & Organization, Reminders, Customizing Edit Actions), **Sync & Backups** (Cross-Device Synchronization, Backups & Restore), and **Settings** (Application Settings, Security & Privacy, plus an **About** subgroup containing FAQ, Contributing, and Desktop Architecture).
- **FR-005**: Clicking a top-level navigation group in the header MUST navigate directly to that group's primary page (in addition to supporting hover/dropdown sub-item selection), and the section sidebar MUST automatically keep the currently active page scrolled into view.
- **FR-006**: The site MUST include built-in local full-text search with fuzzy matching and heading/title prioritization, operating without third-party search trackers or external SaaS dependencies.
- **FR-007**: The site header MUST include a platform-aware **Download** button that detects the visitor's platform (Android, Windows, macOS, Linux). On **Android**, the primary button MUST link directly to the Google Play Store while the dropdown menu provides F-Droid, IzzyOnDroid, and direct GitHub APK options. On **Desktop** (Windows, macOS, Linux), it MUST follow Clapi's Smart Download behavior—highlighting the detected OS's recommended installer (`Windows .msi`, `macOS .dmg`, `Linux .deb`/`.rpm`), resolving the latest release dynamically with graceful fallback to the configured app version and GitHub Releases, and keeping all platform options plus the Installation page accessible from the dropdown.
- **FR-008**: The site header/footer MUST preserve NotallyX's community and attribution links, including GitHub repository, Ko-fi support link, and GPL-3.0 license notice.

#### Migrated Content, Platform Badges & Difference Hint Boxes
- **FR-009**: All substantive user and contributor content from NotallyX's current documentation MUST be migrated and streamlined into the new structure without introducing unnecessary low-level minutiae beyond what current docs cover (while removing untouched template boilerplate such as sample blog posts).
- **FR-010**: Every documentation page describing an explicit application feature MUST display standardized platform badges (**Android** and/or **Desktop**) directly under the page title to indicate which platform(s) support that feature.
- **FR-011**: Platform-specific functionality differences MUST be communicated using visually distinct callout hint boxes placed **only** at the specific sections where Android and Desktop behavior diverges (such as Biometric/PIN app lock, Secure Flag, Home Screen Widgets, Pin Note to Status Bar, SAF WebDAV mounts, audio recording vs. playback, keyboard shortcuts, and OS storage paths).
- **FR-012**: The Installation page MUST document installation steps, system requirements, and release artifacts for both **Android** (Google Play, F-Droid, IzzyOnDroid, GitHub APK + signing fingerprint verification, Beta builds) and **Desktop** (Windows, macOS including Gatekeeper note if applicable, Linux `.deb` and `.rpm`) with dynamic latest-release links and copyable install commands where applicable.

#### Screenshots & Automated Visual Pipeline
- **FR-013**: Documentation screenshots MUST be rendered through a reusable theme-adaptive screenshot presentation component that supports Light/Dark theme switching (when dual-theme assets exist) and an expandable full-resolution lightbox modal (dismissible via close control, backdrop click, or Escape key).
- **FR-014**: Feature documentation pages MUST primarily use automatically generated Android screenshots, while selected promotional placements (such as the homepage hero and general cross-platform overview/sync sections) MUST include general Desktop screenshots to showcase NotallyX Desktop alongside Android.
- **FR-015**: NotallyX's existing automated screenshot-copy pipeline MUST be updated to export generated screenshots directly into the migrated documentation site's generated media directory so visual assets remain reproducible and up to date.

#### Contextual In-App Help Links (Android & Desktop)
- **FR-016**: NotallyX MUST provide a single, centralized documentation link registry shared across Android and Desktop containing typed link definitions for all targeted documentation pages, using the public documentation base URL (`https://crustack.github.io/NotallyX`) with support for a local development URL override.
- **FR-017**: NotallyX MUST provide a standardized, reusable question-mark (`?`) contextual help button component with localized accessible content description / tooltip text that opens the target documentation URL in the platform's default web browser (and handles browser-launch failures gracefully without crashing).
- **FR-018**: Contextual `?` help buttons MUST be integrated across both Android and Desktop UIs at the following high-value locations:
  1. **Settings screen** top bar → Settings documentation.
  2. **Settings screen** section headers for **Synchronization**, **Backup / Auto-Backup**, and **Security** → Cross-Device Synchronization, Backups & Restore, and Security & Privacy documentation respectively.
  3. **Cross-Device Synchronization settings screen** top bar → Cross-Device Synchronization documentation.
  4. **Import Notes from Other Apps dialog** header → Import from Other Apps documentation.
  5. **Customize / Swap Edit Actions sheet** header → Customizing Edit Actions documentation.
  6. **Reminders overview & Note Reminders screens** top bar → Reminders documentation.
  7. **Labels Management screen** top bar → Labels & Organization documentation.
- **FR-019**: All pre-existing in-app documentation links (including **Settings → About → Documentation** on both Android and Desktop, and the backup/WebDAV help link) MUST be routed through the centralized link registry and updated to point to valid pages in the migrated documentation site.
- **FR-020**: All new user-facing labels, tooltips, and error feedback strings introduced for contextual help buttons MUST use localized string resources rather than hardcoded text.

#### Publishing & Link Continuity
- **FR-021**: The automated documentation deployment workflow MUST be updated to build and publish the migrated VitePress site to GitHub Pages under `/NotallyX/` whenever documentation changes land on the main branch or when triggered manually.
- **FR-022**: Previously published legacy documentation paths (such as `/docs/quick-start`, `/docs/intro`, `/docs/settings`, `/docs/security-privacy`, `/docs/faq`, `/docs/contributing`, `/docs/features/*`, and `/docs/architecture/kmp-desktop`) MUST redirect seamlessly to their corresponding new pages so links from older app versions and external references do not break.
- **FR-023**: Repository documentation references (such as contributor guidance and project documentation notes that refer to the documentation toolchain or directory layout) MUST be updated to reflect the migrated documentation setup.

### Key Entities

- **Documentation Page**: A published guide or reference entry characterized by its title, description, section membership, clean URL path, platform availability tags (`Android`, `Desktop`, or both), optional platform-difference callouts, and associated screenshots.
- **Platform Badge**: A visual indicator placed beneath a feature page heading showing supported target platforms (`Android`, `Desktop`).
- **Release Asset Catalog**: The dynamically resolved (with static fallback) set of latest release downloads spanning Android stores/APK and Desktop installers (Windows, macOS, Linux) powering the Smart Download button and Installation commands.
- **Documentation Link Entry**: A centralized, named mapping from an in-app feature or screen context to its corresponding relative documentation path and resolved full URL.
- **Contextual Help Trigger**: A standardized question-mark (`?`) UI control placed in screen top bars, complex settings section headers, or configuration dialog headers that opens its associated Documentation Link Entry in the user's browser.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% of existing NotallyX documentation topics (all 15 current non-boilerplate pages) are migrated into the new site structure with zero broken internal links and zero build warnings/errors during static site generation.
- **SC-002**: 100% of feature documentation pages display accurate `Android` and/or `Desktop` platform badges beneath their title, and 100% of documented platform divergences are highlighted via callout hint boxes without cluttering platform-identical sections.
- **SC-003**: Visitors on Android, Windows, macOS, and Linux can locate and initiate the recommended download for their platform from the documentation header in at most 2 clicks/taps.
- **SC-004**: Users can search and locate any core feature topic (e.g., "WebDAV", "backup", "subtasks", "Google Keep", "biometric") via local search in under 5 seconds with relevant top-3 results.
- **SC-005**: 100% of screenshots displayed across the documentation site load cleanly in both Light and Dark themes, open in an expandable high-resolution preview when clicked, and are refreshable via the automated screenshot copy pipeline without manual renaming.
- **SC-006**: Every contextual `?` help button placed across Android and Desktop UI screens (all 7 placement areas plus existing About/WebDAV links) opens a valid, reachable destination page on the migrated documentation site and is verified by automated tests confirming URL correctness.
- **SC-007**: 100% of legacy documentation URLs previously shipped inside NotallyX releases (including `/docs/features/backups#using-cloud-storagewebdav` and root `/docs/*` pages) resolve cleanly to their migrated equivalents without returning a 404 error.
- **SC-008**: The automated GitHub Pages publishing workflow completes a clean build and deployment from a fresh checkout with zero manual intervention.

## Assumptions

- **Documentation directory location**: The migrated VitePress site replaces the existing Docusaurus site in-place inside `documentation/` (avoiding collision with the existing `docs/` folder, which holds internal engineering and migration notes).
- **Site hosting & base URL**: The site continues to be hosted on GitHub Pages at `https://crustack.github.io/NotallyX/` (base path `/NotallyX/` in production, `/` in local development).
- **Reference design & structure**: Clapi's documentation site (`/home/user/IdeaProjects/Clapi/docs`) serves as the structural, visual, and user-experience blueprint (VitePress with clean URLs, dark-first theme adapted to NotallyX's brand colors, platform-aware Smart Download button, theme-adaptive expandable screenshot viewer, copyable install commands, clickable navigation groups, auto-scrolling sidebar, and centralized in-app documentation links with standardized question-mark help buttons).
- **Content scope**: No exhaustive rewrite or deep documentation of undocumented micro-features is required; existing NotallyX documentation content is refined, updated where Android/Desktop parity warrants a badge or hint box, and reorganized to match Clapi's concise style.
- **Blog removal**: The untouched default sample blog posts from the previous documentation setup are removed rather than migrated.
- **Desktop promotional screenshots**: Where Desktop screenshot captures do not yet exist in the repository, a small set of general promotional Desktop screenshots (e.g., notes overview in light/dark mode and/or sync showcase) will be generated through the Desktop app's automated preview/screenshot workflow and included alongside the Android generated screenshots.
- **Governance alignment**: Because NotallyX's project constitution and `AGENTS.md` currently reference Docusaurus under `/documentation`, those references will be updated during implementation to reflect VitePress as the documentation platform.
- **Privacy & offline-first compliance**: Consistent with NotallyX's privacy-first ethos, the documentation site uses local search with zero third-party analytics or tracking, and in-app help buttons only open an external browser upon explicit user action (zero background network calls).
