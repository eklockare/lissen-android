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
| RM-7 | Next | In progress | Deferred coverage, dependency cleanup, and CI intent are resolved. |
| RM-8 | Later | Conditional | Android Auto hardening follows observed head-unit gaps. |
| RM-9 | Later | Conditional | Distribution changes only when the personal workflow changes. |

## Next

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
