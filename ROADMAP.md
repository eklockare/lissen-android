# Lissen Fork Roadmap

This roadmap contains only active or conditional work. Durable behavior belongs in
[FORK_GUIDE.md](FORK_GUIDE.md); completed milestones belong in
[HISTORY.md](HISTORY.md).

## Working model

- **Now**: correctness or verification work that should be handled before starting new
  product features.
- **Next**: bounded improvements with clear user or maintenance value.
- **Later**: conditional work that needs real-world evidence or a change in distribution
  needs.
- A roadmap item is complete only when its acceptance criteria pass and its durable
  behavior is reflected in the guide or history where appropriate.

## Status

| ID | Horizon | Status | Outcome |
|---|---|---|---|
| RM-4 | Next | Planned | Artwork cannot leak between server/account identities. |
| RM-5 | Next | Planned | List artwork uses appropriately sized ABS responses. |
| RM-6 | Next | Planned | Persistent artwork refreshes and recovers without retry loops. |
| RM-7 | Next | In progress | Deferred coverage, dependency cleanup, and CI intent are resolved. |
| RM-8 | Later | Conditional | Android Auto hardening follows observed head-unit gaps. |
| RM-9 | Later | Conditional | Distribution changes only when the personal workflow changes. |

## Next

### RM-4 - Namespace artwork caches by source identity

**Why:** Current Coil and thumbnail-file keys can reuse stale artwork across servers or
accounts when entity IDs overlap.

**Scope:** Include canonical server/account identity, entity kind, and online/offline
source in cache keys and persistent thumbnail paths. Provide safe compatibility behavior
for existing cache files.

**Acceptance:** Switching between servers with overlapping IDs never shows artwork from
the previous server; downloaded artwork remains available offline; clear-cache behavior
still works.

### RM-5 - Request appropriately sized ABS thumbnails

**Why:** List surfaces currently fetch original covers when a width-aware ABS endpoint
can reduce network, decode, and storage cost.

**Scope:** Select requested widths by display role while keeping downloaded full-quality
cover behavior explicit.

**Acceptance:** List covers use bounded-width requests, detail/player quality does not
regress, and cached/downloaded cover behavior remains correct.

### RM-6 - Add artwork freshness and bounded recovery

**Why:** Persistent composites and downloaded covers deliberately favor stability, but
they lack freshness/versioning and bounded retry for transient failures.

**Scope:** Define invalidation inputs, persist a lightweight version/freshness marker,
and add bounded retry/backoff without creating request loops.

**Acceptance:** Updated server artwork eventually replaces stale persistent artwork;
transient failures recover; permanent failures do not retry indefinitely.

### RM-7 - Close test and CI hygiene gaps

**Scope:**

- Add a real cached-book fixture for the deferred library download-badge E2E assertion.
- Keep normal CI aligned with the documented handoff gates.

**Acceptance:** The deferred assertion is active and deterministic, dependency intent is
unambiguous, and CI/documented verification differ only where explicitly justified.

## Later

### RM-8 - Harden Android Auto from real-world evidence

Exercise browse, playback, reconnect, and offline/Downloads behavior on a real head unit
or emulator. Improve the existing tree and controls where concrete gaps appear; this is
not a from-zero integration.

### RM-9 - Revisit signing and distribution only when needed

Stable signing, GitHub Releases, and Obtainium remain out of scope while this is a
single-user, locally built app. Reopen only if the APK needs to move beyond that workflow.
