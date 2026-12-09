# Contract: E2E Test Harness, Isolation & Assertion Rules

**Feature**: `006-cross-platform-e2e-tests` | **Date**: 2026-12-09

Every E2E test and shared harness in `:desktopApp`, `:composeApp`, `:app`, `:test-lib`, and `:shared` MUST comply with the following rules:

## 1. Real User Interaction Rule
- **MUST** interact with UI exclusively through Compose semantics (`performClick`, `performTextInput`, `performTextReplacement`, `performTouchInput`, `performKeyInput`, `performScrollTo`, `performImeAction`) or Espresso/UiAutomator for Android system components (pickers, permissions, launcher).
- **MUST NOT** mutate `preferences`, `preferencesStore`, `database`, `application.locked`, or ViewModel fields mid-scenario to simulate user actions.
- **PERMITTED**: Seeding initial preconditions via DAO/preferences **before** launching the UI entrypoint, and querying DAO/files **after** UI interactions to verify durability.

## 2. Assertion Strength Rule
- **Order assertions**: Sorting and pinning tests MUST assert actual rendered card ordering (e.g., comparing `fetchSemanticsNodes()` `boundsInRoot.top`/`left` or ordered child indices), never just node count.
- **Dismissal assertions**: Closing an editor or dialog in two-pane layouts MUST assert the dismissed element no longer exists (`assertDoesNotExist()`), never relying on an always-visible background pane.
- **Intermediate state assertions**: Multi-step toggles (Check All → Uncheck All, Pin → Unpin, Indent → Outdent) MUST assert the UI/DB state after **each** step.
- **No pass-through fallbacks**: Catch blocks or `else` branches that silently perform the expected DB mutation or swallow assertion failures are strictly forbidden.
- **Localization safety**: All UI selectors MUST use `context.getString(R.string.*)` (Android), `getString(Res.string.*)` (Desktop/commonTest), or `TestTags.*` constants — never hardcoded English labels or raw string tags like `"ConfirmDialog_Confirm"`.

## 3. Hermetic Teardown & Resource Lifecycle Rule
- **Desktop (`DesktopComposeUiTestBase` & `CommonComposeUiTestBase`)**:
  - `@After` MUST close `database.close()`, call `NotallyDatabase.clearInstance()`, call `stopKoin()`, and delete `tempDir` recursively.
  - `restartDesktopApp()` MUST invoke `database.checkpoint()`, close `database`, reload `DesktopPreferencesStore(pathProvider)` from disk, and reopen `NotallyDatabase.createDatabase(driverFactory, inMemory = false)` against the same `tempDir`.
- **Android (`UiTestBase`)**:
  - `@After` MUST clear `BaseNote` and `Label` tables, reset `NotallyXPreferences` to defaults, call `AuthenticatorProvider.reset()`, reset `NotallyXApplication.locked.value = false`, cancel active app notifications, and clean temporary test files.
  - All `ActivityScenario.launch(...)` and `Intents.init()` calls MUST be wrapped in `try { ... } finally { scenario.close(); Intents.release() }`.

## 4. Deterministic Synchronization Rule
- **MUST** use `composeTestRule.waitUntil(timeoutMs) { ... }` / `ComposeUiTest.waitUntil(timeoutMillis) { ... }` / coroutine `runTest` + `advanceUntilIdle()` for asynchronous operations.
- **MUST NOT** introduce new `Thread.sleep(...)` or `SystemClock.sleep(...)` polling loops in ViewModel or Compose tests; existing `Thread.sleep(10)` loops in `composeApp/src/androidHostTest/` ViewModel tests MUST be replaced with coroutine test dispatchers / Flow synchronization.
