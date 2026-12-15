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
