# Quickstart Validation Guide: Cross-Platform User-Experience E2E Test Suite

**Feature**: `006-cross-platform-e2e-tests` | **Date**: 2026-12-09

Use this guide to run and validate every layer of the cross-platform test suite locally once implemented. For detailed journey requirements and harness rules, see [e2e-journey-matrix.md](contracts/e2e-journey-matrix.md), [test-harness-contract.md](contracts/test-harness-contract.md), and [data-model.md](data-model.md).

---

## Prerequisites

- JDK 17+ configured (`JAVA_HOME`)
- Android SDK (API 37 compile SDK) configured for `:app`, `:composeApp`, and `:shared` Android targets
- An Android emulator or connected physical device (API 28–36) for running `:app:connectedDebugAndroidTest`

---

## 1. Validate Shared Storage, DAO, Export & Migration Parity (`:shared`)

Runs all `commonTest` contracts (`BaseNoteDaoCommonTest`, `NotallyDatabaseCommonTest`, `NotallyDatabaseMigrationsCommonTest`, `NoteExportFormattingCommonTest`, `NoteRepairUtilsDbTest`, `NoteSplitUtilsDbTest`, `CrossDriverStorageCompatibilityTest`) on **both** Android Host JVM and Desktop JVM:

```bash
./gradlew :shared:testAndroidHostTest :shared:desktopTest
```

**Expected outcome**: All tests pass on both targets, confirming v1→v11 step-by-step schema upgrades (including `Migration6` `modifiedTimestamp == timestamp`), exact search/label filtering, HTML/TXT/Markdown/JSON exports, and bidirectional storage compatibility.

---

## 2. Validate Shared Compose UI & ViewModel Suites (`:composeApp`)

Runs all `commonTest` route/screen/navigation tests on both Desktop Skiko and Android Robolectric, plus all `androidHostTest` ViewModel and logic tests (with deterministic synchronization):

```bash
./gradlew :composeApp:desktopTest :composeApp:testAndroidHostTest
```

**Expected outcome**: All tests pass with zero skipped assertions or `Thread.sleep` flakiness.

---

## 3. Validate Desktop Full-App E2E Journeys (`:desktopApp`)

Runs all file-backed Desktop E2E workflows (`J1`–`J7`, `D1`–`D4`), including cold-restart persistence, keyboard shortcuts, two-pane/compact resizing, drawer navigation, and Koin DI verification:

```bash
./gradlew :desktopApp:desktopTest
```

And verify the Desktop distribution build gate (which now includes `desktopTest`):

```bash
./gradlew :desktopApp:verifyDesktopBuild
```

**Expected outcome**: All Desktop E2E tests pass consecutively with zero leftover temp directories, proving on-disk durability across full app close/relaunch cycles.

---

## 4. Validate Android Host Unit, DI & Screenshot Suites (`:app`)

Runs Android unit/Robolectric tests (including real Koin `CheckModulesTest` verification) and both visual regression gates (Roborazzi and Compose Preview screenshots):

```bash
./gradlew :app:testDebugUnitTest :app:verifyRoborazziDebug :app:validateDebugScreenshotTest
```

**Expected outcome**: All unit tests pass, Koin DI graph resolves cleanly, and both visual regression gates pass with zero unintended visual diffs.

---

## 5. Validate Android On-Device E2E Journeys (`:app:connectedDebugAndroidTest`)

With an Android emulator or device connected:

```bash
# Run full Android E2E suite (J1–J7 + A1–A4 + remediated legacy tests)
./gradlew :app:connectedDebugAndroidTest

# Or run a specific new E2E journey class, e.g.:
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.philkes.notallyx.activity.edit.EditFormattingAndLinksE2ETest
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.philkes.notallyx.activity.main.SearchE2ETest
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.philkes.notallyx.activity.main.NotesOrganizationE2ETest
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.philkes.notallyx.activity.edit.ChecklistWorkflowE2ETest
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.philkes.notallyx.activity.main.SettingsVisualAndBackupE2ETest
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.philkes.notallyx.activity.main.SystemIntegrationE2ETest
```

**Expected outcome**: Every Android E2E journey passes cleanly in isolation and back-to-back without state contamination.

---

## 6. Consecutive-Run Determinism, Formatting & Non-CI Verification Check

Verify cross-module consecutive-run determinism (`SC-005`) with zero residual state leaks across all JVM/Desktop/Android host suites:

```bash
for i in 1 2; do
  ./gradlew :shared:testAndroidHostTest :shared:desktopTest \
    :composeApp:desktopTest :composeApp:testAndroidHostTest \
    :desktopApp:desktopTest :app:testDebugUnitTest --rerun-tasks
done
```

(When an Android emulator/device is connected, also run `./gradlew :app:connectedDebugAndroidTest` twice consecutively.)

Ensure all modified Kotlin files follow `ktfmt` standard style and confirm no CI workflows were touched:

```bash
./gradlew ktfmtCheck
git status -- .github/workflows/
```

**Expected outcome**: Both consecutive runs pass identically with zero state leaks, `ktfmtCheck` succeeds with zero violations, and `.github/workflows/` shows no modified or untracked files.
