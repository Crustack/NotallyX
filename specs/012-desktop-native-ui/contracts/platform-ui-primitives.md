# Contract: Tier 1 Platform UI Primitives (`composeApp`)

**Package**: `com.philkes.notallyx.core.ui.platform`
**Locations**:
- Declarations: `composeApp/src/commonMain/kotlin/com/philkes/notallyx/core/ui/platform/`
- Android actuals: `composeApp/src/androidMain/kotlin/com/philkes/notallyx/core/ui/platform/`
- Desktop actuals: `composeApp/src/desktopMain/kotlin/com/philkes/notallyx/core/ui/platform/`

These primitives allow shared `commonMain` composables to gain native Desktop ergonomics with **zero `if (isDesktop)` branches** and **zero runtime or visual overhead on Android**.

---

## 1. Scrollbar Containers (`PlatformScrollbars.kt`)

```kotlin
@Composable
expect fun PlatformVerticalScrollContainer(
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
)

@Composable
expect fun PlatformVerticalScrollContainer(
    listState: LazyListState,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
)

@Composable
expect fun PlatformVerticalScrollContainer(
    gridState: LazyGridState,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
)

@Composable
expect fun PlatformVerticalScrollContainer(
    staggeredGridState: LazyStaggeredGridState,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
)

@Composable
expect fun PlatformHorizontalScrollContainer(
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
)
```

- **Android `actual`**: Renders `Box(modifier = modifier) { content() }` directly.
- **Desktop `actual`**: Renders `Box(modifier = modifier)` with `content()` plus aligned `VerticalScrollbar` / `HorizontalScrollbar` using `rememberScrollbarAdapter(...)` (for `LazyStaggeredGridState`, uses a thin `ScrollbarAdapter` backed by `staggeredGridState.layoutInfo` so staggered note grids also have an accurate draggable scrollbar!).

---

## 2. Hover, Cursor & Tooltips (`PlatformHoverAndTooltips.kt`)

```kotlin
expect fun Modifier.clickableHoverIcon(enabled: Boolean = true): Modifier

expect fun Modifier.resizeHorizontalHoverIcon(): Modifier

@Composable
expect fun PlatformTooltip(
    text: String,
    shortcutHint: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
)
```

- **Android `actual`**:
  - `clickableHoverIcon` / `resizeHorizontalHoverIcon`: returns `this` unchanged.
  - `PlatformTooltip`: invokes `content()` directly (zero wrapper nodes).
- **Desktop `actual`**:
  - `clickableHoverIcon`: applies `pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)`.
  - `resizeHorizontalHoverIcon`: applies horizontal resize cursor (`Cursor.E_RESIZE_CURSOR`).
  - `PlatformTooltip`: wraps `content()` in Material 3 `TooltipBox` with `PlainTooltip` displaying `"$text ($shortcutHint)"` when `shortcutHint != null`, else `text`.

---

## 3. Contextual Action Menus & Right-Click (`PlatformMenus.kt`)

```kotlin
@Composable
expect fun PlatformActionMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    items: List<ContextualActionItem>,
    title: String? = null,
    modifier: Modifier = Modifier,
)

@Composable
expect fun PlatformContextMenu(
    items: List<ContextualActionItem>,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
)
```

- **Android `actual`**:
  - `PlatformActionMenu`: renders existing `ActionModalBottomSheet` when `expanded == true`.
  - `PlatformContextMenu`: invokes `content()` directly (no-op).
- **Desktop `actual`**:
  - `PlatformActionMenu`: renders an anchored Material 3 `DropdownMenu` with leading icons, localized text, optional trailing `shortcutHint`, destructive `error` tint, and section dividers.
  - `PlatformContextMenu`: intercepts `PointerEventType.Press` where `buttons.isSecondaryPressed`, records pointer offset, and opens a Material 3 `DropdownMenu` at the click position.

---

## 4. Modal Sheet Dialog (`PlatformModalSheetDialog.kt`)

```kotlin
@Composable
expect fun PlatformModalSheetDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
)
```

- **Android `actual`**: Delegates to existing edge-to-edge full-screen `Dialog(properties = DialogProperties(usePlatformDefaultWidth = false))` with `Surface(Modifier.fillMaxSize())` and `safeDrawingPadding()`.
- **Desktop `actual`**: Renders a centered Material 3 `Dialog` card (`Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp)` with `widthIn(min = 420.dp, max = 560.dp)` and `heightIn(max = 680.dp)`) supporting `Escape` and outside-click dismissal.

---

## 5. Drag Handle & Multi-Select Modifiers (`PlatformInteractions.kt`)

```kotlin
expect fun Modifier.platformDragHandle(
    key: Any?,
    onDragStart: () -> Unit,
    onDrag: (deltaY: Float) -> Unit,
    onDragEnd: () -> Unit,
): Modifier

expect fun Modifier.platformCardPointerSelect(
    enabled: Boolean,
    onCtrlClick: () -> Unit,
    onShiftClick: () -> Unit,
): Modifier
```

- **Android `actual`**: Both return `this` unchanged (preserving Android's long-press drag and long-press multi-select without interference).
- **Desktop `actual`**:
  - `platformDragHandle`: applies `PointerIcon.Hand` and immediate `detectDragGestures` (no long-press timeout).
  - `platformCardPointerSelect`: intercepts primary click when `Ctrl/Meta` or `Shift` is held (`keyboardModifiers`), consuming the event to fire `onCtrlClick` or `onShiftClick`.

---

## 6. Layout Defaults & Shortcut Formatting (`PlatformLayoutDefaults.kt`)

```kotlin
expect val PlatformLayoutConfig: PlatformLayoutDefaults

expect object PlatformShortcutFormatter {
    val isMacOs: Boolean
    fun formatPrimary(key: String): String       // e.g. "Ctrl+B" or "⌘B"
    fun formatPrimaryShift(key: String): String  // e.g. "Ctrl+Shift+N" or "⇧⌘N"
}
```

- **Android `actual`**: Unconstrained mobile defaults (`Dp.Unspecified`, `maxGridColumns = Int.MAX_VALUE`, `useCompactDesktopControls = false`); `PlatformShortcutFormatter` returns `""`.
- **Desktop `actual`**: Desktop bounds (`maxEditorContentWidth = 760.dp`, `maxOverviewListWidth = 840.dp`, `maxGridColumns = 5`, `minGridCardWidth = 220.dp`, `maxSettingsContentWidth = 720.dp`, `useCompactDesktopControls = true`, `useSubtleTransitions = true`); `PlatformShortcutFormatter` checks `System.getProperty("os.name")` for macOS.
