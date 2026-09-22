# Lissen Fork Guide

This is the operating contract for the permanently diverged personal fork of
[GrakovNe/lissen-android](https://github.com/GrakovNe/lissen-android). It records the
behavior and engineering decisions that future work must preserve.

The fork targets one power user's large Audiobookshelf library. Design priorities are,
in order: **reliability -> simplicity -> ownership**. Prefer fewer moving parts and
delete obsolete code when a feature replaces it.

Active work belongs in [ROADMAP.md](ROADMAP.md). Completed fork milestones live in
[HISTORY.md](HISTORY.md), and upstream review decisions live in
[UPSTREAM_REVIEWS.md](UPSTREAM_REVIEWS.md).

## Engineering rules

- Architecture: `channel/` -> `content/LissenMediaProvider.kt` -> `viewmodel/` ->
  Compose screens. Persistent downloads and metadata live under
  `content/cache/persistent/`; preferences live in
  `persistence/preferences/LissenSharedPreferences.kt`.
- Preferences use the existing `KEY_X` + save/get + `asFlow` pattern and surface
  through the relevant ViewModel.
- New user-facing strings go in `app/src/main/res/values/strings.xml`. Do not manually
  edit inherited `values-*` Weblate locales; English fallback is intentional.
- Room changes are additive: bump the database version, add a migration, and commit the
  exported schema JSON.
- Match existing Compose/Kotlin style and add stable `testTag`s to interactive UI.
- Before handoff run:

  ```bash
  ./gradlew formatKotlin lintKotlin testDebugUnitTest
  ./gradlew assembleDebugAndroidTest lintDebug
  ./gradlew assembleRelease assemblePersonal
  ```

- Run focused connected tests when UI/device behavior changes, then the full suite when
  its live demo dependency is relevant.
- Do not rebase public `main`. Do not push, publish, sign, or create releases unless Kyle
  explicitly requests it.

## Product contract

| Area | Durable behavior |
|---|---|
| Identity | Base `applicationId io.github.mcdaniel67.lissen`; the installed personal build adds `.personal`. Namespace remains `org.grakovne.lissen`; label is **Lissen Fork**; version scheme is `X.Y.Z-fork.N`. OAuth remains the hardcoded `lissen://oauth` flow. |
| Distribution | Keep the debug-signed `personal` APK. Stable signing, GitHub Releases, and Obtainium distribution are out of scope unless this stops being a personal app. |
| Libraries | Audiobook libraries only. Server enum/`UNKNOWN` handling remains for compatibility; podcast channels and UI are deleted. |
| Home | Full-width **All Audiobooks** and **Downloads** tabs replace the library-title dropdown. The multi-library picker lives in Quick Settings. |
| Folders | Local folders are exclusive in **All Audiobooks**: foldered books are removed from flat rows, grouped standalone rows, expanded series/author children, search results, and Continue Listening. |
| Folder ownership | Folder data belongs to the current server host. A successful login to a different host wipes it; same-host relogin and routine token expiry do not. Backup schema 2 stores denormalized book snapshots plus `foldersHost`. |
| Downloads | Downloads is a persisted user-selected local-only filter. It hides folder rows and intentionally lists every cached book, including foldered books, so downloaded content never becomes unreachable. Automatic offline mode uses the same local data without changing that selection. |
| Download state | Shared `BookDownloadState`: not downloaded, downloading with progress, downloaded. Library, recent cards, groups, and player controls consume the same state. |
| Downloaded first | In **All Audiobooks**, works in flat, `SERIES`, `AUTHOR`, and `AUTHOR_SMART` modes. Grouping remains intact: groups containing downloaded visible books lead; downloaded children lead inside expanded groups; the chosen order is stable within each partition. Foldered books do not influence priority. In Downloads every item is already downloaded, so no partition is applied. |
| Library catalog | Online, **All Audiobooks** is served from a local full-library snapshot (every item, series→books, authors→books by name match, finished IDs) pulled in 4 parallel ABS calls and persisted per host+library under `filesDir/catalog/`. Grouping, sorting, folders, hide-completed, downloaded-first, series/author expansion, and search all run in memory. The snapshot re-syncs on app foreground (at most once per 60 s), on first open after login, and on pull-to-refresh; the list only refreshes when content actually changed. With no snapshot yet, the first page waits for one sync. |
| Sorting | Title (prefix-stripped), Author (last name, then series order), Date added (default newest first), Published year (unknown years last), Length, Date modified (file mtime). Picking a new option applies its default direction; tapping again flips it. Author groupings always list authors by last name. |
| Hide completed | Hides finished books everywhere in All Audiobooks, including series/author children; a group whose books are all hidden disappears. Search still finds finished books. |
| Artwork | Cover cache keys and cached file names carry the source identity (ABS host + account), entity kind, requested width, and whether the image is local or served, so ids that collide across servers never share artwork. List surfaces request width-bounded covers (list 320px, cards 640px, mini player 192px, mosaic members 512px); player and details keep the original, and downloaded covers stay full quality. Cached artwork older than 7 days is refreshed on next use, a failed refresh keeps serving the stale file, and repeated failures back off exponentially (30s to 15min) instead of retrying per scroll. |
| Player | One fixed layout: compact header, controls, permanently visible scrollable chapter list, and bottom navigation. No expand/collapse state machine or Chapters toggle. |
| Playback compatibility | Hardware and bundled FFmpeg audio renderers coexist with decoder fallback enabled. Lissen persists stream codec/channel metadata, excludes incompatible containers from its per-book capability advertisement, and proactively requests ABS transcoding for surround or AC-3/E-AC-3/TrueHD/DTS streams. Negotiated track URLs retain their returned MIME type so HLS is routed to Media3's HLS parser; a terminal decoder failure remains a one-time transcode safety net. |
| Player download | One tap starts a full-book download; tapping progress stops it; tapping downloaded asks before deletion. Local files win even while online. |
| Timer/speed | Timer presets plus a 5-minute custom stepper; active timer and non-default speed use primary tint. |
| Bulk actions | Multi-select supports download, mark finished, and add/create folder. Mark-finished updates ABS and local cached progress; force-cache changes local state only. |
| Covers | A singleton Coil loader uses stable custom keys. Online covers use evictable short-term storage. Downloaded covers use app-specific persistent storage when available. Fast cache hits suppress shimmer; slow loads show it after 150ms. |
| Composite covers | Series/folder/author mosaics use up to four tiles. Complete and partial composites persist via temporary-file replacement under an ordered-ID hash, empty cache files are rejected, and ID/order changes invalidate the mosaic. |
| CI/metadata | Normal build CI uses GitHub-hosted runners. Instrumented tests are manually triggered on a hosted emulator. Fork-irrelevant store/funding art is removed; inherited phone screenshots remain reference assets only. |

## Cache and offline boundaries

- Ordinary online thumbnails are disposable: Android or the in-app clear-cache action
  may remove them, after which the next request refetches them.
- Downloaded audio, metadata, and covers normally live in app-specific external files.
  When that storage is unavailable, the implementation falls back to internal
  `cacheDir`, which Android may evict.
- When Android has no network, or Audiobookshelf reports a network failure, the app
  automatically shows downloaded books from Room and persistent app storage. An offline
  banner exposes that state and offers retry. This transport state does not overwrite
  the user's persisted **All Audiobooks** / **Downloads** selection.
- Offline search, recent books, library/group views, book details, audio, progress, and
  bookmarks use downloaded local data. Local progress and bookmark mutations remain
  durable; normal playback/bookmark activity retries remote synchronization after the
  server is reachable again.
- A downloaded cover fetch/write failure fails the download honestly. Cover writes and
  composite writes use temporary siblings and rename-on-success to avoid corrupt final
  files.
- Group priority uses cached detailed metadata: stable ABS IDs are preferred, with a
  case-insensitive display-name fallback for older/incomplete metadata. Duplicate group
  names can therefore be ambiguous.
- Grouped downloaded-first intentionally reads the full group-header set and cached
  detailed metadata before stable partitioning and logical paging. This costs more than
  direct server paging but prevents downloaded groups from changing pages as the user
  scrolls.
- A valid partial composite is cached like a complete one. A tile that failed transiently
  is retried only after clear-cache, membership/order change, or future freshness
  invalidation.

## Verification environment

- Local AVD: `lissen_api34`, API 34 Google APIs x86_64, KVM accelerated. Use native
  Pixel 6 dimensions normally; set 1080px/480dpi for exact 360dp checks.
- The public E2E fixture is `https://demo.lissenapp.org/` with `demo` / `demo`.
- On 2026-07-12, all 130 connected tests passed on `lissen_api34`. The run includes
  post-WP-16 grouping/folder coverage, Android Auto callback coverage, and permanent
  player-queue layout coverage.
- The E2E harness restores one captured authenticated session between tests and keeps
  unauthenticated landscape/login assertions in a separate class. Player layout checks
  target the permanent queue region rather than depending on mutable public-demo chapter
  metadata.
- On 2026-07-12, Kotlin lint/unit tests, Android lint, debug Android-test APK assembly,
  release assembly, and personal assembly also passed locally.
- Physical-device checks are handled by living with the app, not as a release gate.

## Operational checks

When investigating a report, cover the relevant parts of this list:

- login/password/OAuth and install alongside upstream;
- all grouping modes, folders, folder exclusivity, and multi-select actions;
- flat and grouped downloaded-first ordering plus restart persistence;
- download/start/stop/delete and live ring-to-badge transitions;
- Downloads refresh after cache add/remove;
- short-screen player layout, long titles, chapter centering, timer, speed, playback,
  progress sync, and kill/relaunch restoration;
- folder backup/restore and same-server versus changed-server ownership;
- Android Auto browse, playback controls, reconnect, and offline behavior.
