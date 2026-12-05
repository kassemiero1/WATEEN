# Wateen project progress

Statuses: NOT STARTED, INVESTIGATING, READY, IN PROGRESS, BLOCKED, IMPLEMENTED, TESTING, VERIFIED, NEEDS REVISION.

Updated: 5 Dec 2026.

| Milestone | Status | Notes |
|---|---|---|
| M0 Audit and docs | IMPLEMENTED | Docs on branch `claude/project-thread-5iaeg8`, draft PR; awaiting Mazen's approval |
| M1 Restore lost functions, data gaps | READY | Starts after approval |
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
- Waiting for approval of the audit and roadmap, and (Q1-Q3 all answered 5 Dec).

## Blockers
- Visual rebuild waits for the WHOOP reference library (separate thread on the Mac; stage 1 done, per-screen notes in progress).
- Device checks need Mazen.

## Risks
- Build 189 is installed on Mazen's phone with the Today regressions (no Hijri date, no briefing).
- Whoop membership ends 1 Jan 2027: ground-truth capture must continue.
- Two design systems: every shared-component change touches many screens.

## Next actions
1. Mazen approves or edits the roadmap .
2. Start M1 on a new branch.
