# Wateen project progress

Statuses: NOT STARTED, INVESTIGATING, READY, IN PROGRESS, BLOCKED, IMPLEMENTED, TESTING, VERIFIED, NEEDS REVISION.

Updated: 5 Dec 2026.

| Milestone | Status | Notes |
|---|---|---|
| M0 Audit and docs | VERIFIED | Approved by Mazen 5 Dec |
| M1 Restore lost functions, data gaps | TESTING | Commit 32572d6: build + core tests PASS (run 47537450869); full audit+crawl EN+AR running (run 47538103785); device check by Mazen pending |
| M2 One design system | BLOCKED | Needs WHOOP reference library design output (Q2 answered: light mode stays) |
| M3 Health screens | NOT STARTED | After M2 |
| M4 Nutrition, Coach, Lab | NOT STARTED | |
| M5 Settings, onboarding, band, alarm, intros | NOT STARTED | Intro art: WHOOP images, recreated where low quality (Q3 answered) |
| M6 Device verification | BLOCKED | Needs Mazen and the band |
| M7 Environmental health | REMOVED | Mazen 5 Dec: keep weather and environmental features out |
| M8 Final QA, release, handover | NOT STARTED | |

## Completed
- Read-only audit of `c780dba`, six core docs plus traceability, requirements, roadmap, progress, handover, QA and readiness skeletons.

## Current
- M1 code done (R32-R36). Full CI audit running. Not merged to main.

## Blockers
- Visual rebuild waits for the WHOOP reference library (separate thread on the Mac; stage 1 done, per-screen notes in progress).
- Device checks need Mazen.

## Risks
- Build 189 is installed on Mazen's phone with the Today regressions (no Hijri date, no briefing).
- Whoop membership ends 1 Jan 2027: ground-truth capture must continue.
- Two design systems: every shared-component change touches many screens.

## Next actions
1. Read audit + crawl results; fix anything M1 broke.
2. Report to Mazen; merge to main only on his go.
3. M2 once the WHOOP reference library has per-screen measurements.
