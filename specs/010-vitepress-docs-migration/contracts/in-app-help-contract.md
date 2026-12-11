# Contract: In-App Contextual Documentation Help (`DocsLinks` & `DocsHelpButton`)

**Feature**: `010-vitepress-docs-migration`  
**Module**: `:composeApp` (`commonMain`, `androidMain`, `desktopMain`) + `:desktopApp`

---

## 1. `DocsLinks` API Contract

**Location**: `composeApp/src/commonMain/kotlin/com/philkes/notallyx/core/ui/platform/DocsLinks.kt`

```kotlin
object DocsLinks {
    const val PRODUCTION_BASE_URL: String = "https://crustack.github.io/NotallyX"
    const val LOCAL_DEV_BASE_URL: String = "http://localhost:5173"

    val baseUrl: String
    fun url(path: String, base: String = baseUrl): String

    val home: String
    val installation: String
    val quickStart: String
    val importOtherApps: String
    val richText: String
    val taskLists: String
    val labels: String
    val reminders: String
    val editActions: String
    val sync: String
    val backups: String
    val backupsWebdav: String
    val settings: String
    val securityPrivacy: String
    val faq: String
    val contributing: String
    val kmpDesktop: String
}
```

**Platform Override Contract**:
- `expect fun platformDocsBaseUrlOverride(): String?`
  - `desktopMain`: Reads `System.getProperty("notallyx.docs.baseUrl") ?: System.getenv("NOTALLYX_DOCS_BASE_URL")`.
  - `androidMain`: Returns `null` (always uses `PRODUCTION_BASE_URL` unless overridden in tests via `DocsLinks.url(path, base)`).

---

## 2. `DocsHelpButton` Composable Contract

**Location**: `composeApp/src/commonMain/kotlin/com/philkes/notallyx/core/ui/components/DocsHelpButton.kt`

```kotlin
@Composable
fun DocsHelpButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = stringResource(Res.string.open_documentation),
    tooltip: String = contentDescription,
    testTag: String = TestTags.DOCS_HELP_BUTTON,
)
```

**UI & Accessibility Requirements**:
- Uses vector drawable `Res.drawable.help_outline` (`composeApp/src/commonMain/composeResources/drawable/help_outline.xml`) — 24dp question-mark outline icon tinted with `MaterialTheme.colorScheme.onSurfaceVariant` (consistent, unobtrusive).
- Wraps Material 3 `IconButton` inside `TooltipBox` (`PlainTooltip`) so Desktop users see a clear hover tooltip and Android users get long-press tooltip feedback.
- Applies `modifier.testTag(testTag)` for deterministic cross-platform UI testing.
- Provides `@Preview` composables for both Light and Dark themes (`NotallyXTheme`).
- Strictly stateless (no direct `ShareHandler` or Koin lookup inside the component).

**String Resources (`composeApp/src/commonMain/composeResources/values/strings.xml` and `shared/src/androidMain/res/values/strings.xml` if needed)**:
- `open_documentation`: `"Open documentation"`
- `open_documentation_failed`: `"Could not open documentation in browser"` (used if `ShareHandler.openUrl(url)` returns `false`)

---

## 3. UI Placement & MVI Wiring Matrix

| # | UI Surface | Android Host | Desktop Host | Target URL (`DocsLinks`) | Wiring Pattern |
|---|---|---|---|---|---|
| 1 | **Settings Top Bar** | `MainScreen` (when `selectedNavKey is NotallyNavKey.Settings`) | `SettingsRoute` (`commonMain`) `TopAppBar` actions | `DocsLinks.settings` | Opens via `ShareHandler.openUrl` / `onHelpClick` |
| 2a | **Settings — Synchronization Section Header** | `SettingsScreen` (`commonMain`) | `SettingsScreen` (`commonMain`) | `DocsLinks.sync` | `SectionHeaderItem(trailingContent = { DocsHelpButton(...) })` → `SettingsAction.OpenDocs(DocsLinks.sync)` |
| 2b | **Settings — Backup Section Header** | `SettingsScreen` (`commonMain`) | `SettingsScreen` (`commonMain`) | `DocsLinks.backups` | `SectionHeaderItem(trailingContent = { DocsHelpButton(...) })` → `SettingsAction.OpenDocs(DocsLinks.backups)` |
| 2c | **Settings — Security Section Header** | `SettingsScreen` (`commonMain`) | `SettingsScreen` (`commonMain`) | `DocsLinks.securityPrivacy` | `SectionHeaderItem(trailingContent = { DocsHelpButton(...) })` → `SettingsAction.OpenDocs(DocsLinks.securityPrivacy)` |
| 3 | **Synchronization Settings Top Bar** | `SyncSettingsScreen` (`commonMain`) | `SyncSettingsScreen` (`commonMain`) | `DocsLinks.sync` | `SyncSettingsAction.OpenDocs` → `SyncSettingsSideEffect.OpenBrowser(DocsLinks.sync)` (or route `onOpenUrl` callback) |
| 4 | **Import Notes from Other Apps Dialog** | `IconListDialog` (`androidMain`) triggered by `SettingsDialogState.IconList` | `IconListDialog` (`desktopMain`) triggered by `SettingsDialogState.IconList` | `DocsLinks.importOtherApps` | Optional `onHelpClick: (() -> Unit)? = null` on `IconListDialog` + `helpUrl: String? = null` on `SettingsDialogState.IconList` → `SettingsAction.OpenDocs(helpUrl)` |
| 5 | **Customize / Swap Edit Actions Bottom Sheet** | `ActionSelectionBottomSheet` → `ActionModalBottomSheet` (`commonMain`) | `ActionSelectionBottomSheet` → `ActionModalBottomSheet` (`commonMain`) | `DocsLinks.editActions` | Optional `onHelpClick: (() -> Unit)? = null` rendered beside Reset button in `ActionBottomSheetContent` header |
| 6a | **Reminders Overview Top Bar** | `MainScreen` (when `selectedNavKey is NotallyNavKey.Reminders`) | `RemindersRoute` (`commonMain`) `TopAppBar` actions | `DocsLinks.reminders` | `DocsHelpButton` in `TopAppBar` `actions` |
| 6b | **Note Reminders Top Bar** | `NoteRemindersScreen` (`commonMain`) | `NoteRemindersScreen` (`commonMain`) | `DocsLinks.reminders` | `DocsHelpButton` in `TopAppBar` `actions` |
| 7 | **Labels Management Top Bar** | `MainScreen` (when `selectedNavKey is NotallyNavKey.Labels`) | `LabelsRoute` (`commonMain`) `TopAppBar` actions | `DocsLinks.labels` | `DocsHelpButton` in `TopAppBar` `actions` |
| 8a | **Settings → About → Documentation** | `SettingsViewModel` (`androidMain`) | `SettingsRoute` (`commonMain` — previously unhandled!) | `DocsLinks.home` | `SettingsAction.OpenDocumentation` → `OpenBrowser(DocsLinks.home)` |
| 8b | **Backup Folder WebDAV Help Button** | `SettingsViewModel` (`androidMain`, line 981) | N/A (Android SAF dialog) | `DocsLinks.backupsWebdav` | Replaces legacy hardcoded `/docs/features/backups#using-cloud-storagewebdav` |

---

## 4. Browser Launch & Failure Handling Contract

- **Android**: `AndroidShareHandler.openUrl(url)` starts `Intent(Intent.ACTION_VIEW, Uri.parse(url))` inside `runCatching`. If `false` (no browser activity available), the Route shows a non-crashing toast/snackbar using `Res.string.open_documentation_failed` (or `Res.string.no_browser_found`).
- **Desktop**: `DesktopShareHandler.openUrl(url)` invokes `Desktop.getDesktop().browse(URI(url))` inside `runCatching`. If `false`, the Route shows a non-crashing snackbar using `Res.string.open_documentation_failed`.
- **Zero background calls**: URLs are ONLY opened on explicit user click/tap.
