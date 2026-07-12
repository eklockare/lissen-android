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
