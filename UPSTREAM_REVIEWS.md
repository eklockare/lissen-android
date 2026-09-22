# Upstream Review Log

The fork does not merge upstream wholesale. This file records which upstream ranges have
been reviewed and why individual changes were adopted, skipped, or deferred.

## Policy

1. `git fetch upstream`
2. Inspect `git log --oneline --no-merges upstream-reviewed..upstream/main`.
3. Prefer ABS API compatibility, playback/Media3, crash, security, and dependency fixes.
4. Skip upstream UI redesigns, podcast work, CI/store metadata, and routine version
   bumps.
5. If a valuable fix conflicts heavily, port the behavior manually and reference its
   SHA.
6. Run the verification commands in `FORK_GUIDE.md`.
7. Advance `upstream-reviewed` only after every commit in the range has a disposition.

`rerere` is enabled. Never rebase public `main`, and do not optimize fork work for
upstreamability.

## Review status

| Range | Status | Notes |
|---|---|---|
| Through `5c9da074` (2026-07-04) | Reviewed | Baseline consolidated before the completed fork roadmap. |
| `5c9da074..3f3295c4` (30 commits, through 2026-07-11) | Reviewed | Completed 2026-07-12; marker advanced after verification. |
| `3f3295c4..9b1e5ee9` (144 commits, 129 non-merge, through 2026-09-21) | Reviewed | Completed 2026-09-21 on `upstream-sync-2026-09`; 8 commits ported. A full merge was trialled and rejected (see below). |
| `9b1e5ee9..fd5c0417` (partial, 2026-09-22) | Partially reviewed | Pulled the Android Auto resumption fixes for upstream #532 only. The rest of the range, notably `7431ad5d` offline listening logging, is unreviewed; the marker stays at `9b1e5ee9`. |

## Review: `5c9da074..3f3295c4`

- Reviewed: 2026-07-12
- Upstream head: `3f3295c4`

| Change | Disposition | Reason |
|---|---|---|
| `3d87ba4d` dependency bumps | Skip | Independent maintenance churn; the fork's pinned graph passed every local gate. |
| `2c389e76` instrumented E2E stabilization | Partial adopt | Ported authenticated-session capture/restore and split unauthenticated landscape tests; retained stronger fork layout assertions and existing local provisioning. |
| `54bbb950` library-title wait | Skip | The full 130-test run passed the fork's existing title assertion without this extra wait. |
| `51100d93` Glance stable version | Skip | Would downgrade the fork from 1.2.0-rc01 to 1.1.1 with no observed widget defect. |
| `0ee6a02f`, `f4d72c4b`, `3108a184`, `8b67d2e0`, `5bb8ea6b` release bumps | Skip | Fork owns its version scheme. |
| `d6b441cd`, `81c2ed8c`, `b029ac1b`, `fd4c56f0`, `f7be855f`, `cce598e5`, `c0bf3b4f`, `b98f5c32`, `b710a253`, `3f3295c4` Weblate updates | Skip | Inherited locale files are intentionally frozen; English fallback covers fork strings. |
| `2561da3e` equalizer | Defer | New product surface with no personal-fork requirement. |
| `fba7226c` warning cleanup | Adopt | Ported the still-relevant deprecation suppressions and empty default branch. |
| `37034747` caching test lifecycle fix | Adopt | Joined newly launched ViewModel work so the unit test cannot finish with an active child. |
| `de33f5c3` equalizer/connection UI cleanup | Skip | Mostly follows the deferred equalizer feature and provides no fork bug fix. |
| `bde4780b` preference-store split | Defer | Large architectural churn across modified fork code; reconsider only for a concrete preferences defect. |
| `b2b726fc` build-tools/kotlinter bump | Skip | Current toolchain is green; take build tooling updates independently when required. |
| `91ceef32` Material 2 UI rework | Skip | Broad upstream UI direction conflicts with the fork's completed player/library work. |
| `b9a432a2`, `257bb48a` merge commits | Skip | Upstream branch bookkeeping; constituent commits were reviewed directly. |
| `91ff454a` Hilt patch bump | Skip | Independent dependency maintenance with no current Hilt defect. |
| `c93d0c01` Android Auto seek controls | Adopt | Ported playing-book registration and audiobook-conventional control slots with focused coverage. |

- Verification: `formatKotlin`, Kotlin lint/unit tests, Android-test APK assembly,
  Android lint, release/personal assembly, four focused connected regressions, and the
  full 130-test connected suite passed.
- Marker advanced: yes, to `3f3295c4`.

## Review: `3f3295c4..9b1e5ee9`

- Reviewed: 2026-09-21
- Upstream head: `9b1e5ee9` (2026-09-21, "Fix lint")
- Approach: a trial `git merge` of upstream produced 63 conflicted files, including a
  Room schema collision (both sides independently created versions 21 and 22 with
  different contents) and upstream's `bde4780b` preference-store split. Both are
  data-loss or large-rewrite risks for no personal-fork benefit, so the range was
  handled by selective ports per the policy above.

### Adopted

| Upstream | Local | Notes |
|---|---|---|
| `2da784c9` progress sync in "Downloaded only" | `7c82ca19` | Downloads is a filter, not offline: progress reaches ABS whenever reachable. Fork guard: the Downloads-mode session is sync-only (no transcode request, negotiated tracks dropped) so local surround files never hit the HLS parser. |
| `930f9cb9` wall-clock listened time (#481) | `af2f2d34` | Fork adaptation: automatic offline reports `NetworkError`, so offline listening time stays queued instead of being discarded. |
| `563a40c5` slider range for corrupted durations | `bdb369ff` | Clean cherry-pick. |
| `9080d3a0` sanitize corrupted clip bounds | `edc56cf4` | Kept the fork's negotiated remote URI/MIME on the media item. |
| `eb7fb955` stream covers to disk (OOM) | `d5885365` | Kept temp-then-rename for downloaded covers; `withBlur()` made fail-soft; repro test uses `LissenSharedPreferences`. |
| `ee8c87d3` resume last book on Android Auto connect (#490) | `fb51a6d7` | Fork adaptation: resumed queue is built from the negotiated session so surround/AC-3 books resume transcoded. |
| `12222119`, `9ea2051d` now-playing cover not shown | `bfc0207e`, `3d9c3103`, `3e428aa4` | Fork had the identical `super.openAssetFile` bug in `ExternalCoverProvider`. The ported cache-path test also exposed unhashed cover file names; hashed in a follow-up commit. |

### Already present in the fork

| Upstream | Notes |
|---|---|
| `22edc771` clear playing item on main dispatcher | Same change already at `PlayerViewModel.kt:76`. |
| `6305a452`, `33e70f80`, `e80df8dd` force-cache playback / offline fetch fallback | Superseded by WP-17 automatic offline mode and its downloaded-book fallback. |
| `96ccfffa` keep playing book when toggling downloaded-only | Fork re-prepares the playing book on toggle (WP-14/WP-17). |

### Deferred

| Upstream | Trigger for reconsideration |
|---|---|
| `a3c9cc74`, `1d0f98ca`, `9a4192e9`, `54e0ccaa`, `c4424730`, `d621026a`, `09ad7c2b` sleep-timer fade-out + settings screen | Product feature; adopt if wanted. Rides on the preference split, so it is a manual port. |
| `cfe5ba75`, `c2a417f2` keep playback when switching libraries | 36 files; adopt on an observed library-switch playback drop. |
| `d421bc7c` automated stabilization pass (84 files, schema 21) | Too broad to port wholesale and carries the colliding schema; mine individual fixes only against concrete fork defects. |
| `2fe150d9` caching-session registry fix | Download-session bookkeeping diverged in the fork; reconsider on a download-state bug. |
| `3df6148b`, `52600f72`, `f35f459e`, `1132c4f0`, `373db5a8`, `2d7f7afc`, `282ed658`, `16fff0f0`, `a80480cb`, `7c895bbf`, `d4b3cb97`, `ae5cc90d`, `7dae402b`, `81fbb7a6`, `1fec294e`, `919d54b3`, `30fb2695`, `18a4845e`, `387b4d79` Android Auto tree rework (recent/continue, collapsed series, offline tree) | RM-8: evaluate on a real head unit before porting. |
| `de007e47` disable session periodic position updates | One line, but its motivation is undocumented; take with the RM-8 Android Auto pass. |
| `ab104f12`, `df0726b7`, `a1f20706`, `1c248dcb`, `417fc4da`, `d4ecbb2f`, `a31901aa`, `73f2979e`, `3b3aec1e`, `18fef978`, `ed752c6e`, `88576f1e`, `f1908844` ETag conditional caching | Largely superseded by the WP-18 local catalog; reconsider only if the catalog sync cost matters on mobile data. |

### Skipped

| Upstream | Reason |
|---|---|
| `bde4780b` preference-store split (landed before `3f3295c4`, re-evaluated) | Still large churn across fork code; the source of most merge conflicts. |
| `67904e1d`, `46323c9d` episode ordering / podcast date parser | Podcast support is removed in the fork. |
| `fe704801` external storage location (#482) | No personal-fork requirement; downloads already use app-specific external storage. |
| `e9537037`, `60901f01`, `5a97bfc0`, `00c31f62`, `f153c18b`, `ce8745fd`, `66d4ca91`, `b55be7a8` R8 minification and its E2E plan/CI | Fork ships `personal` unminified; upstream CI/LXC provisioning does not apply. |
| `a4b529ae`, `196ff28d`, `8c722ae3`, `aa834b57`, `b990360a` upstream E2E/coverage rounds | Tests target upstream UI and podcast flows. |
| `7ff1d210` Continue Listening header spacing, `16e0e0a0` pop-back animation | Upstream UI; fork layouts differ. |
| `9b1e5ee9`, `c3129433` lint fixes | Apply to upstream-only code. |
| `9c2b0019`, `bc8051d8`, `343a6ed2`, `018a2555`, `864ed0a5`, `617253f1`, `8e2623c9`, `32514676`, `a6e52fb8`, `3876e436` toolchain/dependency bumps | Independent maintenance; current graph is green. Take build tooling updates when required. |
| `07f33141`, `f30bf9be` README / signing fingerprint | Upstream documentation. |
| `6965e4fb` remove unneeded translations | Locale files are frozen in the fork. |
| 19 `chore: bump version` commits (`077da6eb` … `87c8aace`) | Fork owns its version scheme. |
| 20 Weblate commits (`8b335ac4` … `8138e283`) | Inherited locale files are intentionally frozen. |
| 15 merge commits (`33f1890e` … `5057f859`) | Upstream branch bookkeeping; constituent commits reviewed directly. |

- Verification: `formatKotlin` (no changes), `lintKotlin`, all unit tests, Android-test
  compilation, focused connected runs of `MediaLibrarySessionCallbackTest`,
  `CoverOomReproTest`, `LocalCacheStorageMigrationTest`, `LissenMediaSourceFactoryTest`,
  and `LocalFallbackDataSourceTest` (37/37), plus the full connected suite on the
  `lissen_api34` emulator (147/147, before the two cover commits; those are covered by
  unit tests).
- Marker advanced: yes, to `9b1e5ee9` (local tag; push with `git push -f origin upstream-reviewed`).
- Fetch note: the `upstream` SSH remote failed this session; the range was fetched over
  HTTPS (`git fetch https://github.com/GrakovNe/lissen-android.git main`).

## Review: `9b1e5ee9..fd5c0417` (partial)

- Reviewed: 2026-09-22
- Trigger: upstream issue #532, "Android Auto playback resumes from wrong position", which lands
  on the resumption path ported in `fb51a6d7`.

| Upstream | Local | Notes |
|---|---|---|
| `9a449ad4` resume from the latest local progress | ported | The stored playing item keeps the progress of the moment it was stored; when the server refresh times out, resumption now takes the fresher of the stored item and the local cache. |
| `fd5c0417` share the playback preparation tail (#533) | partially ported | Only the failure-tolerant wrapper applies: the fork has no chapter-ordering/availability layer, so there is no shared preparation tail to extract. |

- Not reviewed in this range: `7431ad5d` (offline listening logging and server syncing, 49 files)
  overlaps WP-17 and the ported wall-clock listened time and needs its own pass; plus Weblate and
  version-bump commits.
- Verification: unit tests, `MediaLibrarySessionCallbackTest` (18/18) on `lissen_api34`.
- Marker advanced: no. Upstream #532 is still open pending reporter confirmation.

## Review entry template

Copy this section for future batches:

```markdown
## Review: `<old-marker>..<new-upstream>`

- Reviewed: YYYY-MM-DD
- Upstream head: `<sha>`
- Adopted: `<sha>` - reason and local commit
- Skipped: `<sha>` - reason
- Deferred: `<sha>` - trigger for reconsideration
- Verification: commands/results
- Marker advanced: yes/no
```
