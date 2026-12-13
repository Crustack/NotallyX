---
name: release-notallyx
description: Prepare and validate a NotallyX release across Android and Desktop. Use when bumping the release version, checking release readiness, drafting or translating Fastlane and CHANGELOG.md release notes, or tagging a v* release for GitHub Actions.
---

Prepare and verify a NotallyX release so pushing tag `v<versionName>` produces a clean GitHub Release with signed Android + Desktop artifacts and matching store changelogs.

## Step 1: Confirm version numbers in `gradle.properties`

Inspect `gradle.properties` and the latest `v*` git tag (`git tag --list 'v*' --sort=-version:refname | head -n 5`).

- `app.versionName` must be numeric `MAJOR.MINOR.PATCH` (no suffix — `jpackage` MSI/DMG requires strict numeric semver) and strictly newer than the latest `v*` tag.
- `app.versionCode` must be strictly greater than the previous tag's `app.versionCode` and follow `major * 10000 + minor * 100 + patch * 10 + build` (e.g. `7.11.4` → `71140`, `8.0.0` → `80000`; increment the last digit only for hotfix rebuilds of the same versionName).
- Keep `app.lastVersionName` pointing at the previous released version until `CHANGELOG.md` is finalized; after `CHANGELOG.md` is ready for the new release, update `app.lastVersionName` to match `app.versionName`.

Completion criterion: `app.versionName` and `app.versionCode` in `gradle.properties` match the intended release.

## Step 2: Verify or write the `CHANGELOG.md` entry

Check the top of `CHANGELOG.md` for a heading matching `## [v<versionName>](https://github.com/Crustack/NotallyX/tree/v<versionName>) (YYYY-MM-DD)` with a `[Full Changelog]` compare link and non-empty `### Added Features` / `### Fixed Bugs` bullets.

- If drafting from GitHub issues/PRs locally, you may run `./gradlew :app:generateChangelogs` (which uses `generate-changelogs.sh` with `app.lastVersionName` and then updates `app.lastVersionName`), or write/curate the section directly from git history.
- Keep the new version as the topmost `## [v...]` section in `CHANGELOG.md`; `.github/workflows/release.yml` extracts this exact section as the GitHub Release body.

Completion criterion: `CHANGELOG.md` starts with the curated, non-empty section for `v<versionName>`.

## Step 3: Verify or create Fastlane changelogs for every configured locale

Discover all configured locales from both `fastlane/metadata/android/*/` and `translateFastlane.targetLanguages` in `app/build.gradle.kts` (currently `en-US`, `de-DE`, `ru-RU`).

For **every** configured locale, ensure `fastlane/metadata/android/<locale>/changelogs/<versionCode>.txt`:
- Exists and is non-empty.
- Summarizes the user-facing changes from `CHANGELOG.md` in that locale's language.
- Stays within **500 characters** (Google Play's hard limit per locale).

Completion criterion: every configured locale has a valid, ≤ 500-character `<versionCode>.txt` file.

## Step 4: Run the release readiness script and test suite

Run the bundled validator:

```bash
python3 .github/scripts/check_release.py --expected-version <versionName>
```

Every check (versionName, versionCode, `CHANGELOG.md` extraction, and all Fastlane locale files) must exit `0` (`Release check PASSED`).

Then verify formatting and tests:

```bash
./gradlew ktfmtCheck :shared:desktopTest :shared:testAndroidHostTest :composeApp:testAndroidHostTest :desktopApp:verifyDesktopBuild :app:testDebugUnitTest
```

Completion criterion: validator exits `0` and all Gradle checks pass.

## Step 5: Commit, tag, and trigger CI release

Present a concise summary of the version, extracted release notes, and Fastlane files, then ask for explicit user confirmation before pushing.

Once confirmed:
1. Commit the release preparation files (`gradle.properties`, `CHANGELOG.md`, `fastlane/metadata/android/*/changelogs/<versionCode>.txt`).
2. Create and push tag `v<versionName>` (`git tag v<versionName> && git push origin <branch> v<versionName>`).

Pushing `v<versionName>` triggers `.github/workflows/release.yml`, which builds and publishes:
- GitHub Release assets:
  - `NotallyX-<versionName>.apk`
  - `NotallyX-<versionName>-linux-amd64.deb` and `NotallyX-<versionName>-linux-x86_64.rpm`
  - `NotallyX-<versionName>-windows-x64.msi`
  - `NotallyX-<versionName>-macos-arm64.dmg` (built via Codemagic `macos-release` workflow in `codemagic.yaml`)
- Google Play `internal` track upload via `fastlane android upload_internal` (uploads `NotallyX-<versionName>.aab`, ProGuard mapping, native debug symbols, and `fastlane/metadata/android` changelogs when `GOOGLE_PLAY_JSON_KEY` is configured; skips cleanly if unset). Promote to production manually in Play Console.

**CI secrets required for tagged releases:** `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` (Android signing, mandatory on `v*` tags), `CODEMAGIC_APP_ID` and `CODEMAGIC_API_TOKEN` (macOS DMG builds via Codemagic), and `GOOGLE_PLAY_JSON_KEY` (optional, enables automatic Google Play internal track upload via Fastlane).

## Beta Pre-Releases (`beta` tag)

To publish a preview build without deploying to Google Play, trigger `.github/workflows/beta-release.yml` manually (`workflow_dispatch`) from GitHub Actions on the target branch:
- **Inputs**:
  - `version_name` (optional, `MAJOR.MINOR.PATCH`): overrides `app.versionName` for the beta version label (`v<version>-BETA`).
  - `release_notes` (optional): custom Markdown changelog; if omitted, uses any unreleased `CHANGELOG.md` section matching the version or auto-generates from commits/PRs since the latest `v*` tag via `.github/scripts/generate_beta_notes.py`.
  - `skip_tests` (optional, default `false`): skips the unit & desktop test gate.
- **What CI builds & publishes (GitHub only)**:
  - Signed Android BETA APK (`:app:assembleBeta`, `com.philkes.notallyx.beta`, `NotallyX-<version>-BETA.apk`)
  - Side-by-side Desktop BETA installers (`-Pnotallyx.beta=true`, separate `NotallyX-BETA` data directory & package IDs: `.deb`, `.rpm`, `.msi`, and `macos-arm64.dmg` via Codemagic `macos-beta` workflow)
  - Replaces any existing `beta` GitHub Release and moves the `beta` tag to the triggered commit, publishing a GitHub Pre-Release (`prerelease: true`, `make_latest: false`). No Google Play upload occurs.
