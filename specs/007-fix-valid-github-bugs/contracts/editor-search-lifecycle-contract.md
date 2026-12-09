# Contract: Editor Lifecycle, Reminders Safety, Insets & In-Note Search

**Issues**: `#1173`, `#1163`, `#1194`, `#1183` (`FR-016`–`FR-019`, `FR-027`–`FR-032`)

---

## 1. `EditNoteViewModel` / `EditListViewModel` Initialization & Process-Death Contract

### Loading Guard (`#1173`)
- `init(key)` launches and stores `initJob = viewModelScope.launch { ... }` while `_isLoading.value = true`.
- `EditAction.REMINDERS` (and any other DB-mutating action reading `id`) awaits `initJob?.join()` before checking `id != 0L`.
- `EditNoteScreen` and `EditListScreen` disable mutating top-bar actions while `state.isLoading == true`.
- `NoteModel.resolveBaseNoteDao()` suspends on `database.filterNotNull().first().getBaseNoteDao()` rather than reading an asynchronously-initialized nullable field.
- When `setState(requestedId)` receives `requestedId != 0L` and `baseNoteDao.get(requestedId)` returns `null`, it MUST NOT call `createBaseNote()`; it returns `false` so the ViewModel shows `R.string.cant_find_note` and emits `SideEffect.NavigateBack`.

### Idle / Process-Death Persistence (`#1163`)
- Both `EditNoteViewModel` and `EditListViewModel` accept `savedStateHandle: SavedStateHandle`.
- Whenever a new note is persisted and receives `id > 0L`, `savedStateHandle[KEY_NOTE_ID] = id`.
- On `Init(key)`, effective ID is `key.noteId?.takeIf { it > 0L } ?: savedStateHandle.get<Long>(KEY_NOTE_ID) ?: 0L`.
- `AndroidEditNoteRoute` and `AndroidEditListRoute` attach `LifecycleEventEffect(Lifecycle.Event.ON_STOP)` calling `viewModel.saveOnBackground()` (asynchronous non-blocking save with `checkBackupOnSave = false`).
- `NoteModel` and editor ViewModels replace `imageRoot!!`, `filesRoot!!`, and `baseNoteDao!!` with safe null guards that emit user-visible error toasts instead of throwing `NullPointerException`.

---

## 2. Editor Insets & Unified Checklist Scrolling Contract (`#1194`)

- **Default Bottom Bar (`EditScreen.kt`)**: Applies `.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars).only(WindowInsetsSides.Bottom))` identically to `TextFormattingBar`.
- **Text Note Body (`EditScreen.kt`)**: Scrollable `Column` consumes `innerPadding` cleanly (`padding(innerPadding).consumeWindowInsets(innerPadding).imePadding()`) so the last line remains unobstructed whether IME is closed or open.
- **Unified Checklist (`EditListScreen.kt`)**: Replaces the two separate `LazyColumn`s with **one** `LazyColumn(state = listState, modifier = Modifier.weight(1f))` containing:
  1. `items(noteState.items, key = { it.id })`
  2. `item(key = "add_item_row")` (when editable)
  3. `item(key = "checked_divider")` (when `noteState.checkedItems.isNotEmpty()`)
  4. `items(noteState.checkedItems, key = { it.id })`

---

## 3. In-Note Search Navigation Contract (`#1183`)

- `SearchState` includes `val scrollTrigger: Int = 0`.
- `onNextSearchResult()` and `onPrevSearchResult()` always increment `scrollTrigger = current.scrollTrigger + 1` even when `resultsCount == 1` (`resultPos` stays `0`).
- `EditNoteScreen` and `EditListScreen` key their scroll `LaunchedEffect` on `(searchState.isActive, searchState.query, searchState.resultPos, searchState.scrollTrigger)`.
- Pure helper `countChecklistMatches(items: List<ListItem>, query: String): Int = items.sumOf { it.body.findAllOccurrences(query).size }` (no cross-item `joinToString(" ")`).
- Pure helper `resolveChecklistMatchLazyIndex(activeItems, checkedItems, query, resultPos, hasAddItemRow, hasCheckedDivider): Int?` maps `resultPos` accurately into the unified `LazyColumn` across both unchecked and checked items.
- Checked checklist item rows apply `createSearchHighlightListItemTransformation` matching unchecked rows.
- Common/Desktop `EditListRoute.kt` handles `EditAction.SEARCH`, `SearchQueryChanged`, `NextSearchResult`, `PrevSearchResult`, and `CloseSearch`.
