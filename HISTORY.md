# Lissen Fork History

This ledger records completed fork milestones. It is intentionally separate from the
active [ROADMAP.md](ROADMAP.md) and the durable behavior in
[FORK_GUIDE.md](FORK_GUIDE.md).

## Completed work packages

| Package | Completed | Outcome |
|---|---:|---|
| WP-0 | 2026-07-07 | Consolidated upstream and fork branches onto `main`; enabled rerere and created `upstream-reviewed`. |
| WP-1 | 2026-07-08 | Fork identity, versioning, launcher label, and README. |
| WP-2 | 2026-07-07 | Shared three-state download model and icon. |
| WP-3 | 2026-07-07 | Fixed player layout and scrollable chapter queue. |
| WP-4 | 2026-07-08 | One-tap player download/stop/delete plus active speed/timer styling. |
| WP-5 | 2026-07-07 | Timer presets and stepper; wheel removed. |
| WP-6 | 2026-07-08 | ABS finished-state API plus local progress update. |
| WP-7 | 2026-07-08 | Bulk download, mark-finished, and folder actions. |
| WP-8 | 2026-07-08 | Safe folder wipe on actual server change. |
| WP-9 | 2026-07-09 | Downloaded-first verification and cached created/updated sorting fix. |
| WP-10 | 2026-07-09 | Dead-code, CI, resource, and metadata simplification sweep. |
| WP-11 | 2026-07-08 | Live download indicators across library/recent/group surfaces. |
| WP-12 | 2026-07-07 | Podcast implementation removed; book-library selection enforced. |
| WP-13 | 2026-07-08 | Folder backup/restore with denormalized book snapshots. |
| WP-14 | 2026-07-09 | All/Downloads home tabs, relocated library picker, correct folded paging. |
| WP-15 | 2026-07-10 | Cover shimmer/offline correctness and author-cover identity. |
| WP-16 | 2026-07-11 | Persistent composite mosaics, folder exclusivity in grouped feeds, and grouped downloaded-first ordering. |
| WP-17 | 2026-08-16 | Automatic downloaded-library offline mode plus codec-aware direct-play advertisement, proactive surround transcoding, MIME-correct negotiated HLS playback, hardware/software decoder fallback, and one-time transcode recovery. |
| WP-18 | 2026-09-21 | Local full-library catalog (in-memory browse/sort/group/search, foreground sync) plus date-added, published-year, and length sort options. |

## Roadmap completion

The original fork roadmap closed with WP-16. On 2026-07-12, `FORK_PLAN.md` was retired
in favor of a durable fork guide, this completion ledger, a current roadmap, and a
separate upstream-review log.

## Completed roadmap milestones

| Milestone | Completed | Outcome |
|---|---:|---|
| RM-1 | 2026-07-12 | Ported upstream Android Auto playing-book registration and promoted configurable rewind/forward controls to the primary slots, with focused callback coverage. |
| RM-2 | 2026-07-12 | Stabilized authenticated E2E setup, separated unauthenticated landscape coverage, and passed all 130 connected tests on `lissen_api34`. |
| RM-3 | 2026-07-12 | Reviewed all 30 upstream commits through `3f3295c4`; adopted the relevant playback, E2E, warning, and test-lifecycle fixes and recorded every disposition. |
| RM-4/5/6 | 2026-09-22 | Artwork pass: cache keys and cover file names namespaced by server+account identity, entity kind, width, and local/remote source; list surfaces request width-bounded ABS covers (~95% smaller); short-term covers and composites refresh past a 7-day TTL and back off exponentially after failures while still serving the stale image. |
| RM-10 | 2026-09-21 | Reviewed all 144 upstream commits through `9b1e5ee9` by selective port (full merge rejected: Room schema 21/22 collision and preference split). Adopted Downloads-mode progress sync, wall-clock listened time, corrupted-duration guards, streamed covers, Android Auto resume, and the now-playing cover fix; five never-running tests restored. |

RM-7 also advanced on 2026-07-12: the duplicate Material3 declaration was removed and
normal CI was aligned with the documented build, test-APK, lint, release, and personal
assembly gates. Its cached-book E2E fixture remains active work.
