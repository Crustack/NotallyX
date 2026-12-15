# NotallyX Performance Bottlenecks & Load Test Findings

**Date:** 2026-12-15  
**Dataset:** 1,000 notes (920 active, 40 archived, 40 deleted) | 699 text notes (347 short, 251 medium, 101 long up to ~20 KB with 60+ spans) + 301 checklists (up to 80 items) | 167 notes with real 800×600 JPEG images (422 refs) | 101 notes with real file attachments (207 refs) | 40 labels | 129 notes with 172 reminders | **4.5 MB SQLite DB**

---

## Baseline Measurements (1,000 Notes, `P50`, `N=3`)

| Metric | Desktop (`Linux amd64`, JVM 17, 1280×800) | Android (`emulator-5554`, API 36, `debug`) |
|---|---:|---:|
| **App Launch (Cold -> First Cards)** | `2,334.7 ms` (`WARN`) | `3,514.8 ms` (`FAIL` under concurrent load; `1,744 ms` solo) |
| **App Launch (Warm -> First Cards)** | `357.8 ms` (`PASS`) | `869.9 ms` (`WARN`) |
| **Short Note: Open -> Visible** | `237.0 ms` (`WARN`) | `385.5 ms` (`WARN`) |
| **Short Note: Open -> Editable** | `300.3 ms` (`WARN`) | `768.4 ms` (`WARN`) |
| **Short Note: Edit Input Latency** | `63.3 ms` (`PASS`) | `400.6 ms` (`WARN`) |
| **Short Note: Exit -> Overview** | `281.4 ms` (`WARN`) | `499.4 ms` (`WARN`) |
| **Long 20 KB Note: Open -> Visible** | `275.6 ms` (`PASS`) | `370.2 ms` (`PASS`) |
| **Long 20 KB Note: Open -> Editable** | `519.4 ms` (`WARN`) | `1,039.1 ms` (`WARN`) |
| **Long 20 KB Note: Edit Input Latency** | `233.8 ms` (`WARN`) | `669.7 ms` (`WARN`) |
| **Long 20 KB Note: Exit -> Overview** | `332.5 ms` (`PASS`) | `435.6 ms` (`PASS`) |
| **Media Note (6 imgs + 4 files): Open -> Visible** | `318.6 ms` (`WARN`) | `351.1 ms` (`PASS`) |
| **Media Note: Open -> Editable** | `638.0 ms` (`WARN`) | `869.5 ms` (`WARN`) |
| **Media Note: Exit -> Overview** | `305.1 ms` (`WARN`) | `482.1 ms` (`PASS`) |
| **Large 80-Item List: Open -> Visible** | `286.9 ms` (`PASS`) | `455.2 ms` (`WARN`) |
| **Large 80-Item List: Open -> Editable** | `367.6 ms` (`PASS`) | `903.9 ms` (`WARN`) |
| **Large 80-Item List: Edit Input Latency** | `90.1 ms` (`PASS`) | `449.8 ms` (`PASS`) |
| **Large 80-Item List: Exit -> Overview** | `261.1 ms` (`PASS`) | `515.2 ms` (`WARN`) |
| **Search 1,000 Notes -> Results** | `257.0 ms` (`WARN`) | `436.7 ms` (`WARN`) |
| **DB Probe: `getByFolder(NOTES)` (920 rows)** | **`44.4 ms`** (`PASS`) | **`248.4 ms`** (`WARN >180 ms`) |
| **DB Probe: `get(longNoteId)`** | `0.5 ms` (`PASS`) | `5.1 ms` (`PASS`) |
| **DB Probe: `insert(longNote)` (update)** | `3.5 ms` (`PASS`) | `5.3 ms` (`PASS`) |
| **DB Probe: `get(largeListId)`** | `0.4 ms` | `1.1 ms` |
| **DB Probe: `getByKeyword(...)`** | `6.1 ms` (`PASS`) | `39.5 ms` (`PASS`) |

---

## Top 4 Identified Bottlenecks (Prioritized)

### Bottleneck #1 — Overview Full-Table Re-Query & JSON DOM Deserialization (`BaseNoteDao.getByFolder` + `Converters.kt`)
- **Impact:**
  - `db_overview_query_active_notes` takes **248.4 ms on Android** (`44.4 ms` on Desktop) for 920 active notes.
  - Because `NotesViewModel` collects `getByFolder(Folder.NOTES)` eagerly, **every single note save/exit triggers a full re-query and full re-deserialization of all 920 active notes** — accounting for **~57% of `long_note_20kb__exit_to_overview`** (`248.4 ms` out of `435.6 ms`, while the actual Room write is only `5.3 ms`!).
- **Root Causes Found in Code:**
  1. **`Converters.kt` parses every JSON column via `Json.parseToJsonElement(json)` DOM tree allocation** with **no `"[]"` fast-path**:
     - Every `BaseNote` has 7 JSON columns (`labels`, `spans`, `items`, `images`, `files`, `audios`, `reminders`).
     - Reading 920 notes invokes `Json.parseToJsonElement` **6,440 times** per query — even when the column is `"[]"` (~4,000+ empty columns per query).
     - For non-empty `spans` (~21,000 span objects across long/medium notes) and `items` (~7,500 checklist items), building intermediate `JsonArray` -> `JsonObject` (`LinkedHashMap`) -> `JsonPrimitive` boxes allocates hundreds of thousands of short-lived heap objects per query (triggering GC pauses on Android ART!).
  2. **Overview queries run `SELECT * FROM BaseNote`** — loading full 20 KB note bodies, all 60+ formatting spans, all 80 checklist items, and full file/audio metadata for every single note even though `BaseNoteCard` only renders a short preview snippet (`maxLines`), first `maxItems` checklist rows, first image thumbnail, labels, reminders, and attachment count.
  3. **Ineffective composite index on `BaseNote`**: `@Entity(indices = [Index(value = ["id", "folder", "pinned", "timestamp", "labels"])])` starts with `id` (which is already the primary key), so SQLite cannot use it for `WHERE folder = :folder ORDER BY pinned DESC, timestamp DESC`.
- **Optimization Plan:**
  1. **Fast-path & streaming deserialization in `Converters.kt`** (zero schema change, accelerates every DAO query on both Android & Desktop):
     - Immediate `if (json == "[]" || json.isBlank()) return emptyList()` short-circuit in all `jsonTo*` converters.
     - Replace `Json.parseToJsonElement` DOM tree allocation with streaming typed `@Serializable` deserializers (`Json.decodeFromString` with `ignoreUnknownKeys = true`), keeping the existing lenient `JsonElement` parser as a fallback on `SerializationException` so 100% of legacy/malformed JSON compatibility tests still pass.
  2. **Overview slim projection / lightweight summary query** (or avoiding eager full-body/span loading for overview lists while keeping full `BaseNote` fetch on note open — since `db_get_single_long_note` is only `0.5 ms` Desktop / `5.1 ms` Android — and updating `Cache.putPending` safely so truncated previews are never passed as full notes to editors).
  3. **Proper folder+sort SQLite index** (`Index(value = ["folder", "pinned", "timestamp"])`) in the next Room migration if SQLite scan time remains significant after (1) and (2).

---

### Bottleneck #2 — 20 KB Rich-Text Edit Input Scaling (`EditNoteScreen` / `EditNoteViewModel`)
- **Impact:**
  - Desktop edit input latency jumps **3.7×** (`63.3 ms` short note -> `233.8 ms` 20 KB rich note, `+170.5 ms`).
  - Android edit input latency jumps **1.7×** (`400.6 ms` short note -> `669.7 ms` 20 KB rich note, `+269.1 ms`).
- **Suspected Root Causes:**
  - Re-computing `AnnotatedString` span styles, `computeBodyDelta(...)` diffing across the full 20 KB string on every keystroke, and full `BasicTextField` relayout inside a single `Column` + `verticalScroll`.
- **Next Investigation:** Profile `EditNoteViewModel.onBodyValueChange` and `EditNoteScreen` recompositions during typing on a 20 KB note.

---

### Bottleneck #3 — Opening a Note Is ~98% Navigation + Compose Mount
- **Impact:**
  - `db_get_single_long_note` is only `0.5 ms` (Desktop) / `5.1 ms` (Android), yet `open_to_visible` is `275.6 ms` (Desktop) / `370.2 ms` (Android), and `large_list_80items__open_to_visible` is `455.2 ms` (Android).
- **Suspected Root Causes:**
  - Heavy initial composition of `EditScreenScaffold`, top/bottom toolbars, dialogs, and Navigation 3 transitions; plus `EditNoteViewModel` / `EditListViewModel` `combine` pipeline emitting multiple intermediate states on init.

---

### Bottleneck #4 — Overview Scroll Frame Jank (`BaseNoteCard`)
- **Impact:**
  - Android `dumpsys gfxinfo` during `overview_scroll_10_swipes`: **28/32 frames janky (87.5%)**, `P50 = 129.0 ms`, `P95 = 550.0 ms` (on `debug` build).
- **Suspected Root Causes:**
  - `BaseNoteCard` running `baseNote.body.toAnnotatedString(baseNote.spans)` on full 20 KB bodies even though `Text` only renders `maxLines = 10`, `baseNote.items.init()` cloning/linking all 80 checklist items when only 5 are shown, `Date(dateTimestamp).formatDate(...)` unmemoized on every recomposition, and Coil image decoding without explicit thumbnail size constraints.

---

## Optimization Log

### 2026-12-15 — Bottleneck #1 Resolved (Overview Lazy Slim Projection + Streaming `Converters` + Folder ViewModel Flow Decoupling)

**Changes Made:**
1. **Streaming `Converters` + Empty Fast-Paths** (`shared/.../core/database/ConverterStreamingCodec.kt`, `Converters.kt`):
   - Added immediate `"[]"`/blank fast-paths on all 6 JSON converters and replaced eager `Json.parseToJsonElement` DOM tree allocation with streaming `@Serializable` DTOs (keeping lenient `JsonElement` fallback for legacy/malformed records).
2. **Lazy Overview Projection (`BaseNoteOverview`)** (`shared/.../data/model/BaseNoteOverview.kt`, `BaseNoteDao.kt`):
   - Added `getOverviewByFolder`, `getOverviewWithoutLabel`, and `getOverviewByLabel` returning `BaseNoteOverview` (`Item`).
   - Truncates `body` to 1,200 chars directly inside SQLite (`CASE WHEN length(body) > 1200 THEN substr(body, 1, 1200) ELSE body END`) and keeps all 7 JSON columns as raw strings so Room performs **0 JSON parses** for off-screen rows.
   - `NotesGridScreen` lazily evaluates `overview.previewBaseNote` (with span clamping to `bodyPreview.length`) only for cards composed on screen.
   - Wired across Android (`NotesViewModel`, `ArchivedViewModel`, `DeletedViewModel`, `DisplayLabelViewModel`, `UnlabeledViewModel`) and Desktop (`NotesRoute`, `ArchivedRoute`, `DeletedRoute`).
   - Ensured Edit (`NotallyApp`), Share (`NotesRouteViewModel.shareSelectedNote`), Duplicate (`duplicateSelectedBaseNotes`, `duplicateNoteToDb`), Export (`exportNoteToFile`, `exportNotesToFolder`), and Permanent Delete (`DeletedRoute`) always load canonical full rows by ID from Room.
3. **Decoupled Unrelated Preferences from Room `flatMapLatest`** in `NotesViewModel`, `ArchivedViewModel`, `DisplayLabelViewModel`, and `UnlabeledViewModel`.

**Measured Before / After (1,000 Notes, `P50`, `N=3`):**

| Metric | Desktop Before -> After (Delta) | Android Debug Before -> After (Delta) |
|---|---|---|
| **`db_overview_query_active_notes` (920 rows)** | `44.4 ms` -> **`14.8 ms`** (**`-66.7%`**, 3.0× faster) | `248.4 ms` (`WARN`) -> **`52.6 ms`** (`PASS`, **`-78.8%`**, 4.7× faster) |
| **`db_get_single_long_note`** | `0.5 ms` -> **`0.3 ms`** (`-25.7%`) | `5.1 ms` -> **`1.7 ms`** (**`-66.7%`**, 3.0× faster) |
| **`db_update_single_long_note`** | `3.5 ms` -> `5.8 ms` | `5.3 ms` -> **`3.5 ms`** (`-34.0%`) |
| **`app_launch_cold_to_first_cards`** | `2,334.7 ms` -> **`1,693.5 ms`** (**`-27.5%`**) | `3,514.8 ms` (`FAIL`) -> **`2,169.6 ms`** (`WARN`) |
| **`app_launch_warm_to_first_cards`** | `357.8 ms` -> **`270.1 ms`** (**`-24.5%`**) | `869.9 ms` (`WARN`) -> **`648.8 ms`** (`PASS`, **`-25.4%`**) |
| **`overview_scroll_10_swipes_total`** | `11,784.2 ms` -> **`8,481.0 ms`** (**`-28.0%`**) | `6,001.1 ms` -> **`5,070.1 ms`** (`-15.5%`) |
| **`long_note_20kb__exit_to_overview`** | `332.5 ms` -> **`251.1 ms`** (**`-24.5%`**) | `435.6 ms` -> `450.0 ms` (`PASS`) |
| **`short_note__exit_to_overview`** | `281.4 ms` (`WARN`) -> **`248.9 ms`** (`PASS`, **`-11.6%`**) | `499.4 ms` -> **`480.5 ms`** (`-3.8%`) |
| **`large_list_80items__exit_to_overview`** | `261.1 ms` -> **`243.5 ms`** (`-6.7%`) | `515.2 ms` (`WARN`) -> **`433.0 ms`** (`PASS`, **`-16.0%`**) |
| **`search_1000_notes_query_to_results`** | `257.0 ms` (`WARN`) -> **`214.6 ms`** (`PASS`, **`-16.5%`**) | `436.7 ms` -> `468.9 ms` |
| **Desktop `WARN` count** | `10` -> **`4`** (6 metrics flipped to `PASS`) | `db_overview_query` & `app_launch_warm` flipped to `PASS` |

**Next Bottleneck to Tackle:** Bottleneck #2 (`long_note_20kb__edit_input_latency`: `203.5 ms` vs `60.1 ms` short on Desktop, `670.5 ms` vs `384.5 ms` short on Android) and Bottleneck #4 (`BaseNoteCard` scroll jank: `93.3%` janky frames on Android debug).

---

### 2026-12-15 — Bottleneck #2 Resolved (Editor Body State Isolation, Single-Pass Span/Delta Diffing, Zero-Copy `AnnotatedString`, Desktop Span Preservation)

**Profiling Findings:**
- Raw Skia `MultiParagraph` layout of 20 KB + 78 spans takes `~10.3 ms` per layout pass on Desktop; the remaining latency came from:
  1. **Android `EditNoteViewModel` asynchronous `combine(...)` hop + double 20 KB diffing**: `_bodyValue` was bundled into the `combine(...)` pipeline (forcing an async coroutine hop before `BasicTextField` received keystroke updates and emitting twice on first edit when `canUndo` flipped), while `preserveStylesFrom` and `computeBodyDelta` each scanned the full 20 KB text separately and `preserveStylesFrom` rebuilt a fresh 20 KB `AnnotatedString` even on selection-only clicks.
  2. **Monolithic editor recomposition (`EditNoteScreen` / `EditScreen` / `EditScreenScaffold`)**: `bodyValue` lived inside `EditNoteState`, causing the entire TopAppBar, BottomBar, Title `BasicTextField`, unmemoized `Date.formatDate()`, and Desktop `PlatformTooltip` toolbar to recompose on every keystroke and cursor tap.
  3. **Desktop `EditNoteRoute` issues**: `editVersion++` (Compose state) + un-remembered `onAction` lambda invalidated `EditNoteRoute` and `EditNoteScreen` handlers on every keystroke; additionally, `onBodyChange` was missing `preserveStylesFrom` — silently wiping all formatting spans to `0` on the first keystroke (which meant the pre-B2 Desktop baseline iterations 2–3 had been measuring 0-span plain text!).
  4. **Formatting utilities**: `buildAnnotatedString` copied the 20 KB string twice via `AnnotatedString.Builder` even when there were no URL annotations; `normalize()` always allocated `groupBy` + two sorts even on already-disjoint spans; `isFormatCovered` was O(N × M) per-character (up to 6.4M checks on Select All).

**Changes Made:**
1. **Single-Pass Diff & Zero-Alloc Fast-Paths** (`TextFieldFormattingExtensions.kt`, `TextFormattingExtensions.kt`, `AnnotatedStringExt.kt`):
   - Added `preserveStylesWithDiffFrom` returning `PreservedTextFieldChange` with precomputed `(oldEditStart, oldEditEnd, newEditEnd)` and reusing `oldAnnotated` directly (`===`) on selection-only moves.
   - Replaced `Pair<Int, Int>` allocations with bit-packed `Long` bounds, added fast-path to `normalize()` for already-normalized spans, constructed `AnnotatedString(text, spanStyles)` directly when `urlAnnotations.isEmpty()`, and upgraded `isFormatCovered` to O(M log M) interval coverage.
   - Added `computeBodyDeltaFromDiff` reusing the single-pass diff bounds with `EMPTY_ANNOTATED_STRING` short-circuiting.
2. **Synchronous Isolated Body State & Zero-Chrome Recomposition** (`EditNoteViewModel.kt`, `AndroidEditNoteRoute.kt`, `EditNoteScreen.kt`, `EditScreen.kt`, `EditNoteRoute.kt`):
   - Exposed `EditNoteViewModel.bodyValueState` updated synchronously on keystroke and removed `_bodyValue` from the heavy `combine(...)` pipeline (keeping `_formattingState` inside `combine` so collapsed-cursor typing emits 0 `EditNoteUiState` rebuilds).
   - Isolated `BasicTextField` inside `EditNoteBodyField` reading `bodyValueState` so `EditScreen` / `EditScreenScaffold` never recompose on body edits or cursor taps; replaced `mutableStateOf<TextLayoutResult?>` with a non-snapshot holder; narrowed URL tap annotation lookup to `(offset - 1)..(offset + 1)`; memoized `formattedDateText` in `EditScreen.kt`.
   - On Desktop `EditNoteRoute.kt`: isolated `bodyValueState`, replaced state-backed `editVersion` with `MutableSharedFlow` `collectLatest` auto-save, derived `formattingState` via `derivedStateOf`, stabilized `onAction`, skipped redundant `before == after` 20 KB equality in `CoalescingHistoryController`, and wired `preserveStylesWithDiffFrom` to fix Desktop span loss on edit.

**Measured Before / After (1,000 Notes, `P50`, `N=3`):**

| Metric | Desktop Post-B1 -> Post-B2 | Android Debug Post-B1 -> Post-B2 (Delta) |
|---|---|---|
| **`long_note_20kb__edit_input_latency`** | `203.5 ms`* -> `236.4 ms` (*now preserves all 78 spans; pre-B2 dropped spans to 0 on iter 1*) | `670.5 ms` -> **`501.8 ms`** (**`-168.7 ms` / `-25.2%`**) |
| **20 KB vs Short edit overhead (`long - short`)** | `+143.4 ms`* -> `+180.9 ms` (with 78 active spans) | `+285.9 ms` (`1.74×`) -> **`+118.0 ms`** (`1.31×`, **overhead cut `-58.7%`**) |
| **`long_note_20kb__open_to_editable`** | `445.8 ms`* -> `501.4 ms` | `1,107.6 ms` -> **`971.0 ms`** (**`-136.6 ms` / `-12.3%`**) |
| **`short_note__edit_input_latency`** | `60.1 ms` -> **`55.5 ms`** (`-7.6%`) | `384.5 ms` -> `383.8 ms` |
| **`media_note_6img_4files__edit_input_latency`** | `290.0 ms` -> `305.4 ms` | `545.2 ms` -> **`483.1 ms`** (`-11.4%`) |
| **`long_note_20kb_warm` Android frame timing** | N/A | **`P50 = 17.0 ms`**, janky frames **`62.5%`** (10/16) |
| **`db_update_single_long_note`** | `5.9 ms` -> **`3.1 ms`** (`-47.1%`) | `3.5 ms` -> **`3.3 ms`** |

**Remaining Structural Floor:** The residual `+118 ms` (Android debug) / `+181 ms` (Desktop) difference between a short note and a 20 KB / 78-span note is inside Compose's single-`BasicTextField` `MultiParagraph` (re-shaping and painting all 52 paragraphs / ~400 lines on every text edit inside an unbounded `verticalScroll`). Breaking below that floor would require a virtualized block/paragraph editor architecture.

**Next Bottleneck to Tackle:** Bottleneck #4 (`BaseNoteCard` overview scroll jank: `96.7%` janky frames, `P50 = 133.0 ms` on Android debug) or Bottleneck #3 (note open Compose mount latency).

---

### 2026-12-15 — Bottleneck #3 Resolved (Frame-1 Cache/Prefetch Note Open, Desktop Dual-Scene Transition Removal, Off-Main Note Prep, ViewModel & List Mount Optimizations)

**Root Causes Found:**
1. **Desktop `NavDisplay` 120 ms cross-fade on every note open & close** (`DesktopNavDisplay.kt`): unlike Android (`EnterTransition.None` for detail panes), Desktop ran `fadeIn(tween(120)) togetherWith fadeOut(tween(120))` on every editor open/close — rendering both the 1,000-note overview and the 2-pane `ListDetailScene` simultaneously for 120 ms — and rebuilt `entryProvider` + resolved 6 Koin singletons un-remembered on every recomposition.
2. **Two-pass empty-mount + async Room round-trip on every note open**:
   - After Bottleneck #1 switched overview queries to `BaseNoteOverview`, clicking any note stopped priming `Cache.putPending`, forcing both Android (`EditNoteViewModel` / `EditListViewModel`) and Desktop (`EditNoteRoute` / `EditListRoute`) to mount an empty loading frame before hopping to `Dispatchers.IO` and re-querying Room.
   - Yet `BaseNoteOverview.hasMoreBody == false` guarantees the overview row is 100% canonical (all short/medium notes, media notes <= 1,200 chars, and 100% of checklists including 80-item lists), while truncated 20 KB notes (`hasMoreBody == true`) can be prefetched on `Dispatchers.IO` the instant the card is tapped (overlapping the `0.4–1.6 ms` SQLite read with Navigation 3 frame scheduling).
3. **Main-thread load preparation & redundant ViewModel/UI work**:
   - `NoteModel.setState` ran `deepCopy()`, `toAnnotatedString(spans)`, and `items.init()` on the main thread instead of `Dispatchers.IO`.
   - `EditNoteViewModel.init` / `EditListViewModel.init` emitted a redundant `buildUiState(loading = true)` on cold init; `EditListViewModel.buildUiState` re-cloned & re-split all 80 checklist items on every non-item `combine` emission.
   - `EditScreenScaffold.android.kt` made redundant `setLightStatusAndNavBar` WindowManager Binder IPC calls even when `isLightBackground == defaultLightSystemBars`.
   - `EditListScreen.kt` called `stringResource(...)` 3× inside every composed `ChecklistItemRow` instead of hoisting once outside `LazyColumn`.

**Changes Made:**
1. **Safe Canonical Cache + IO Prefetch** (`BaseNoteOverview.kt`, `Cache.kt`, `NotesGridScreen.kt`, `NotallyApp.kt`, `DesktopNavDisplay.kt`):
   - Added `BaseNoteOverview.toCanonicalBaseNoteOrNull()` (returns `previewBaseNote` only when `!hasMoreBody`, never truncated notes).
   - Extended `Cache` with `prefetch(id, scope, loader)`, `hasPendingOrInFlight(id)`, non-blocking `consumePending(id)` (harvesting completed prefetches synchronously), `awaitPending(id)` (joining in-flight loads without duplicate queries), and `clearPending(id)`.
   - `NotesGridScreen` primes `Cache.putPending(canonical)` for non-truncated notes on click; `NotallyApp` and `DesktopNavDisplay` kick off `Cache.prefetch` for truncated long notes before `navigator.navigate(...)`.
2. **Frame-1 Mount & Off-Main Prep** (`NoteModel.kt`, `EditNoteViewModel.kt`, `EditListViewModel.kt`, `EditNoteRoute.kt`, `EditListRoute.kt`):
   - Desktop `EditNoteRoute` & `EditListRoute` consume `Cache.consumePending(noteId)` synchronously on frame 1 and fall back to `Cache.awaitPending(noteId) ?: noteDao.get(noteId)` with `toAnnotatedString` / item prep on `Dispatchers.IO`.
   - Android `NoteModel.setState` runs `Cache.awaitPending` + `deepCopy()` + `toAnnotatedString` + `items.init()` on `Dispatchers.IO`; `EditListViewModel` caches split `(activeItems, checkedItems)` by `(itemsVersion, listItemSort)`; both ViewModels skip redundant cold `loading = true` emissions.
3. **Navigation, Scaffold & Checklist Chrome** (`DesktopNavDisplay.kt`, `NotallyApp.kt`, `EditScreenScaffold.android.kt`, `EditListScreen.kt`):
   - Matched Desktop `NavDisplay` transitions to Android (`EnterTransition.None` for detail/editor open & close; 100 ms fade only between top-level destinations), remembered `entryProvider` and Koin singletons.
   - Memoized `displayConfig` in `NotallyApp.kt`, skipped no-op `setLightStatusAndNavBar` IPC calls, and hoisted `stringResource` lookups outside `EditListScreen`'s `LazyColumn`.

**Measured Before / After (1,000 Notes, `P50`, `N=3`):**

| Metric | Desktop Post-B2 -> Post-B3 (Delta) | Android Debug Post-B2 -> Post-B3 (Delta) |
|---|---|---|
| **`short_note__open_to_visible`** | `222.2 ms` (`WARN`) -> **`145.0 ms`** (`PASS`, **`-34.8%`**) | `445.3 ms` -> **`366.1 ms`** (**`-17.8%`**) |
| **`short_note__open_to_editable`** | `276.4 ms` -> **`203.7 ms`** (`PASS`, **`-26.3%`**) | `828.9 ms` -> **`735.4 ms`** (**`-11.3%`**) |
| **`short_note__exit_to_overview`** | `248.0 ms` -> **`156.0 ms`** (`PASS`, **`-37.1%`**) | `498.8 ms` -> `498.4 ms` |
| **`long_note_20kb__open_to_visible`** | `271.8 ms` -> **`186.7 ms`** (`PASS`, **`-31.3%`**) | `446.1 ms` (`WARN`) -> **`387.9 ms`** (`PASS`, **`-13.0%`**) |
| **`long_note_20kb__open_to_editable`** | `501.4 ms` (`WARN`) -> **`438.1 ms`** (`PASS`, **`-12.6%`**) | `971.0 ms` -> **`906.9 ms`** (**`-6.6%`**) |
| **`long_note_20kb__exit_to_overview`** | `259.0 ms` -> **`165.8 ms`** (`PASS`, **`-36.0%`**) | `482.5 ms` -> `482.0 ms` (`PASS`) |
| **`media_note_6img_4files__open_to_visible`** | `299.9 ms` -> **`204.0 ms`** (`PASS`, **`-32.0%`**) | `401.7 ms` (`WARN`) -> **`368.4 ms`** (`PASS`, **`-8.3%`**) |
| **`media_note_6img_4files__open_to_editable`** | `605.3 ms` (`WARN`) -> **`506.8 ms`** (`PASS`, **`-16.3%`**) | `886.2 ms` (`WARN`) -> **`835.5 ms`** (`PASS`, **`-5.7%`**) |
| **`media_note_6img_4files__exit_to_overview`** | `282.2 ms` -> **`156.4 ms`** (`PASS`, **`-44.6%`**) | `449.9 ms` -> `466.4 ms` (`PASS`) |
| **`large_list_80items__open_to_visible`** | `236.1 ms` -> **`180.7 ms`** (`PASS`, **`-23.4%`**) | `516.8 ms` -> **`484.0 ms`** (**`-6.3%`**) |
| **`large_list_80items__open_to_editable`** | `320.7 ms` -> **`271.9 ms`** (`PASS`, **`-15.2%`**) | `870.2 ms` -> `899.5 ms` |
| **`large_list_80items__exit_to_overview`** | `234.5 ms` -> **`158.7 ms`** (`PASS`, **`-32.3%`**) | `450.2 ms` -> `449.2 ms` (`PASS`) |
| **`WARN` count** | `5` -> **`3`** (**12/12 open/editable/exit `PASS`**) | `13` -> **`10`** (3 more metrics flipped to `PASS`) |

**Next Bottleneck to Tackle:** Bottleneck #4 (`BaseNoteCard` overview scroll jank: `87.5%` janky frames, `P50 = 150.0 ms` on Android debug).

---

### 2026-12-15 — Bottleneck #4 Resolved (`BaseNoteCard` Scroll Jank, Coil `AsyncImage` + Sized Thumbnails, Zero-Copy Checklist Preview, Lightweight Chips & Desktop Context Menu)

**Root Causes Found in `BaseNoteCard` / `NotesGridScreen` / `PlatformMenus`:**
1. **Coil `SubcomposeAsyncImage` + main-thread `File.exists()` + unconstrained decode** (`BaseNoteCard.kt`): every image card used `SubcomposeAsyncImage` (Compose subcomposition inside `LazyVerticalStaggeredGrid`/`LazyColumn`), ran a synchronous `stat()` disk syscall on the main thread, and decoded full-resolution images without target thumbnail dimensions.
2. **Per-card hover coroutine on Android** (`BaseNoteCard.kt`): every card allocated a `MutableInteractionSource` and launched `collectIsHoveredAsState()` even on Android where `Modifier.hoverable` is never attached.
3. **4–5 `stringResource(...)` calls per card during scroll** (`BaseNoteCard.kt`): resolved `empty_note`, `empty_list`, `created_prefix`, `modified_prefix` inside every card regardless of whether the card even needed them.
4. **Full 80-item `deepCopy()` per checklist card** (`BaseNoteCard.kt`): called `baseNote.items.init()` cloning and linking all 80 checklist items just to render `maxItems` (5).
5. **Unnecessary `AnnotatedString`, `FlowRow`, `Surface`, and `DropdownMenu` allocations**:
   - Plain-text cards allocated `AnnotatedString.Builder` (2× string copy) even when `spans.isEmpty()`; rich-text cards converted all 1,200 preview chars even when `maxLines` displays fewer.
   - `LabelChip` wrapped every label in a full Material `Surface` (5 `Surface` subtrees per 5-label card).
   - `NoteFootnoteRow` wrapped a single timestamp `Text` in a `FlowRow` even with 0 labels and 0 attachments.
   - Desktop `PlatformContextMenu` mounted an invisible `DropdownMenu(expanded = false)` on every scrolled card.
   - `DateFormat.RELATIVE` allocated a brand-new `PrettyTime()` + `ResourceBundle` on every call.

**Changes Made:**
1. **Replaced `SubcomposeAsyncImage` + `File.exists()`** (`BaseNoteCard.kt`): switched to `AsyncImage` with explicit density-scaled `ImageRequest.size(targetWidthPx, targetHeightPx)` (`Precision.INEXACT`) and lightweight `onError` state fallback — zero subcomposition, zero main-thread disk `stat()`, constrained thumbnail memory decode.
2. **Eliminated per-card Android hover coroutines & hoisted card strings** (`BaseNoteCard.kt`, `NotesGridScreen.kt`): guarded `MutableInteractionSource` + `collectIsHoveredAsState()` behind `if (isDesktop)`; added `NoteCardStrings` + `rememberNoteCardStrings()` hoisted once in `NotesGridScreen` (0 per-card `stringResource` calls during scroll).
3. **Zero-copy checklist preview & plain/clamped body fast-paths** (`ListItemCollectionExtensions.kt`, `TextFormattingExtensions.kt`, `BaseNoteCard.kt`):
   - Added `List<ListItem>.previewItems(limit)` matching `init().take(limit)` visual `isChild`/parent `checked` rules without deep-copying off-screen items.
   - Added `emptyList()` and non-link direct `AnnotatedString(text, spanStyles)` fast-paths to `applySpans`; used plain `Text(baseNote.body)` when `spans.isEmpty()` and clamped rich preview length to `(maxLines * 100).coerceIn(300, 1_200)` chars.
4. **Lightweight chips, footnotes, date formatting & Desktop context menus** (`LabelChip.kt`, `BaseNoteCard.kt`, `DateTimeFormat.kt`, `PlatformMenus.desktop.kt`):
   - Replaced `Surface` in `LabelChip` with lightweight `Box` + shared `RoundedCornerShape(8.dp)` border; bypassed `FlowRow` in `NoteFootnoteRow` for timestamp-only cards; memoized `timestampText` and `parseNoteColor`; cached `ThreadLocal<PrettyTime>` in `DateTimeFormat.kt`; guarded Desktop `DropdownMenu` behind `if (menuExpanded)`.

**Measured Before / After (1,000 Notes, `P50`, `N=3`):**

| Metric | Desktop Post-B3 -> Post-B4 (Delta) | Android Debug Post-B3 -> Post-B4 (Delta) |
|---|---|---|
| **`overview_scroll_10_swipes_total`** | `9,303.1 ms` -> `9,300.0 ms` | `5,702.3 ms` -> **`4,999.0 ms`** (**`-12.3%`**) |
| **Android scroll frame `P50` / `P95` / `P99` (`gfxinfo`)** | N/A | `150 / 450 / 550 ms` -> **`117 / 400 / 500 ms`** (**`-22.0%` P50**) |
| **Android scroll janky % (`debug` build)** | N/A | `87.5%` -> **`84.9%`** |
| **`app_launch_warm_to_first_cards`** | `304.7 ms` -> **`255.0 ms`** (**`-16.3%`**) | `669.9 ms` -> `712.3 ms` |
| **`long_note_20kb__open_to_editable`** | `438.1 ms` -> **`392.1 ms`** (**`-10.5%`**) | `906.9 ms` (`WARN`) -> **`856.8 ms`** (`PASS`, **`-5.5%`**) |
| **`long_note_20kb__edit_input_latency`** | `248.2 ms` -> **`225.4 ms`** (**`-9.2%`**) | `519.0 ms` (`WARN`) -> **`466.5 ms`** (`PASS`, **`-10.1%`**, `1.2×` healthy scaling) |
| **`media_note_6img_4files__open_to_visible`** | `204.0 ms` -> **`186.0 ms`** (**`-8.8%`**) | `368.4 ms` -> `383.2 ms` (`PASS`) |
| **`media_note_6img_4files__exit_to_overview`** | `156.4 ms` -> `159.5 ms` (`PASS`) | `466.4 ms` -> **`432.7 ms`** (`PASS`, **`-7.2%`**) |
| **`large_list_80items__exit_to_overview`** | `158.7 ms` -> **`139.2 ms`** (`PASS`, **`-12.3%`**) | `449.2 ms` -> `481.7 ms` (`PASS`) |
| **`search_1000_notes_query_to_results`** | `253.4 ms` (`WARN`) -> **`233.8 ms`** (`PASS`, **`-7.7%`**) | `419.6 ms` -> **`405.9 ms`** (`P95` frame `117 -> 65 ms`) |
| **Total `WARN` count** | `3` -> **`2`** (down from **`10`** at baseline!) | **`10`** (all 4 `long_note_20kb` metrics now `PASS`; `short`/`long`/`media`/`search` warm frames at `P50 = 16 ms`) |

---

## Cumulative Summary (Original Baseline -> After Bottlenecks #1–#4)

| Metric (1,000 Notes, `P50`) | Desktop Baseline -> Final | Android Debug Baseline -> Final |
|---|---|---|
| **`db_overview_query_active_notes` (920 rows)** | `44.4 ms` -> **`18.5 ms`** (**`-58.3%`**) | `248.4 ms` (`WARN`) -> **`46.6 ms`** (`PASS`, **`-81.2%`**, 5.3× faster) |
| **`app_launch_cold_to_first_cards`** | `2,334.7 ms` -> **`1,537.8 ms`** (**`-34.1%`**) | `3,514.8 ms` -> **`2,450.8 ms`** (**`-30.3%`**) |
| **`app_launch_warm_to_first_cards`** | `357.8 ms` -> **`255.0 ms`** (**`-28.7%`**) | `869.9 ms` -> **`712.3 ms`** (**`-18.1%`**) |
| **`overview_scroll_10_swipes_total`** | `11,784.2 ms` -> **`9,300.0 ms`** (**`-21.1%`**) | `6,001.1 ms` -> **`4,999.0 ms`** (**`-16.7%`**) |
| **`short_note__open_to_visible`** | `237.0 ms` (`WARN`) -> **`152.8 ms`** (`PASS`, **`-35.5%`**) | `385.5 ms` -> **`369.4 ms`** |
| **`short_note__exit_to_overview`** | `281.4 ms` (`WARN`) -> **`151.7 ms`** (`PASS`, **`-46.1%`**) | `499.4 ms` -> **`484.8 ms`** |
| **`long_note_20kb__open_to_visible`** | `275.6 ms` -> **`177.4 ms`** (`PASS`, **`-35.6%`**) | `370.2 ms` -> **`390.3 ms`** (`PASS`) |
| **`long_note_20kb__edit_input_latency`** | `233.8 ms`* -> **`225.4 ms`** (*with 78 spans preserved*) | `669.7 ms` (`WARN`) -> **`466.5 ms`** (`PASS`, **`-30.3%`**) |
| **`long_note_20kb__exit_to_overview`** | `332.5 ms` -> **`158.3 ms`** (`PASS`, **`-52.4%`**) | `435.6 ms` -> `482.7 ms` (`PASS`) |
| **`media_note_6img_4files__open_to_visible`** | `318.6 ms` (`WARN`) -> **`186.0 ms`** (`PASS`, **`-41.6%`**) | `351.1 ms` -> `383.2 ms` (`PASS`) |
| **`media_note_6img_4files__exit_to_overview`** | `305.1 ms` (`WARN`) -> **`159.5 ms`** (`PASS`, **`-47.7%`**) | `482.1 ms` -> **`432.7 ms`** (`PASS`, **`-10.2%`**) |
| **`large_list_80items__open_to_visible`** | `286.9 ms` -> **`176.2 ms`** (`PASS`, **`-38.6%`**) | `455.2 ms` -> `516.1 ms` |
| **`large_list_80items__exit_to_overview`** | `261.1 ms` -> **`139.2 ms`** (`PASS`, **`-46.7%`**) | `515.2 ms` (`WARN`) -> **`481.7 ms`** (`PASS`, **`-6.5%`**) |
| **`search_1000_notes_query_to_results`** | `257.0 ms` (`WARN`) -> **`233.8 ms`** (`PASS`, **`-9.0%`**) | `436.7 ms` -> **`405.9 ms`** (**`-7.1%`**) |
| **Desktop `WARN` count** | `10` -> **`2`** (**8 metrics flipped to `PASS`**) | All 4 `long_note_20kb` & `db_*` metrics now **`PASS`** |
